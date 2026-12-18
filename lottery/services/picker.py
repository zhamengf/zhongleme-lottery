"""Number picker: fixed / excluded numbers, optional shape constraints, weighted draw."""

from __future__ import annotations

from collections import Counter
from itertools import combinations
from typing import Any

import numpy as np

from analysis.engine import slice_rows
from analysis.game_meta import meta
from analysis.modules_catalog import WINDOW_MAP
from sources.storage import load_rows
from services.smart_algo import generate_smart, sample_smart_draws

MAX_TICKETS = 100
MAX_LOOPS = 5000
MAX_ATTEMPTS_PER_TICKET = 4000
MAX_ATTEMPTS_PER_LOOP = 250
STRATEGIES = {"random", "hot", "cold", "omission", "htc", "smart"}
PICK_MODES = {"free", "rules", "ai"}
CONSECUTIVE_MODES = {"any", "with", "without"}


class PickError(ValueError):
    """Invalid picker parameters."""


def _num_list(raw: Any, hi: int, label: str) -> list[int]:
    out: list[int] = []
    for x in raw or []:
        try:
            n = int(x)
        except (TypeError, ValueError) as exc:
            raise PickError(f"{label}含非法号码") from exc
        if n < 1 or n > hi:
            raise PickError(f"{label}号码需在 1-{hi}")
        out.append(n)
    if len(set(out)) != len(out):
        raise PickError(f"{label}有重复号码")
    return out


def _opt_int(raw: Any, label: str) -> int | None:
    if raw is None or raw == "":
        return None
    try:
        return int(raw)
    except (TypeError, ValueError) as exc:
        raise PickError(f"{label}需为整数") from exc


def _range(p: dict, key: str, lo: int, hi: int, label: str) -> tuple[int, int]:
    a = _opt_int(p.get(f"{key}_min"), label)
    b = _opt_int(p.get(f"{key}_max"), label)
    a = lo if a is None else a
    b = hi if b is None else b
    if a > b:
        raise PickError(f"{label}范围下限大于上限")
    return a, b


def _field_set(p: dict, key: str) -> bool:
    return p.get(f"{key}_min") not in (None, "") or p.get(f"{key}_max") not in (None, "")


def _omission_weights(all_rows: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    last = np.full(max_n, -1)
    for i, row in enumerate(all_rows):
        for f in fields:
            last[int(row[f]) - 1] = i
    omit = np.where(last >= 0, len(all_rows) - 1 - last, len(all_rows))
    return omit.astype(float) + 1.0


def _freq_weights(window_rows: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    counts = np.zeros(max_n)
    for row in window_rows:
        for f in fields:
            counts[int(row[f]) - 1] += 1
    return counts


def _htc_weights(window_rows: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    """主流热温冷：按窗口频率分三档，热>温>冷加权（约 3:2:1）。"""
    counts = _freq_weights(window_rows, fields, max_n)
    order = np.argsort(-counts, kind="stable")
    w = np.ones(max_n)
    third = max(1, max_n // 3)
    for i, idx in enumerate(order):
        if i < third:
            w[idx] = 3.0
        elif i < 2 * third:
            w[idx] = 2.0
        else:
            w[idx] = 1.0
    return w


def _cooccur_boost(window_rows: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    """共现加分：窗口内高频搭档略抬权重（弱信号，防过拟合）。"""
    pair_hits: Counter[tuple[int, int]] = Counter()
    for row in window_rows:
        nums = sorted(int(row[f]) for f in fields)
        pair_hits.update(combinations(nums, 2))
    score = np.ones(max_n)
    if not pair_hits:
        return score
    top = pair_hits.most_common(max(8, max_n // 3))
    peak = top[0][1] or 1
    for (a, b), c in top:
        bump = 1.0 + 0.35 * (c / peak)
        score[a - 1] *= bump
        score[b - 1] *= bump
    return score


def _smart_weights(
    window_rows: list[dict[str, str]],
    all_rows: list[dict[str, str]],
    fields: list[str],
    max_n: int,
) -> np.ndarray:
    """内置智能：热温冷 × 温和遗漏 × 共现微抬；极端超长遗漏略降权。"""
    if not window_rows:
        return np.ones(max_n)
    htc = _htc_weights(window_rows, fields, max_n)
    omit = _omission_weights(all_rows, fields, max_n)
    # 遗漏归一到温和区间，避免“越冷越抽”
    omit_n = omit / (omit.mean() or 1.0)
    omit_soft = np.clip(omit_n, 0.55, 1.65)
    co = _cooccur_boost(window_rows, fields, max_n)
    # 超长遗漏（> 窗口均遗漏的 2.5 倍）略降权，减少赌徒谬误
    damp = np.where(omit > omit.mean() * 2.5, 0.72, 1.0)
    return htc * omit_soft * co * damp


def _weights(
    window_rows: list[dict[str, str]],
    all_rows: list[dict[str, str]],
    fields: list[str],
    max_n: int,
    strategy: str,
) -> np.ndarray:
    if strategy == "random":
        return np.ones(max_n)
    if strategy == "omission":
        return _omission_weights(all_rows, fields, max_n)
    if strategy == "htc":
        return _htc_weights(window_rows, fields, max_n) if window_rows else np.ones(max_n)
    if strategy == "smart":
        return _smart_weights(window_rows, all_rows, fields, max_n)
    counts = _freq_weights(window_rows, fields, max_n)
    if strategy == "hot":
        return counts + 1.0
    if strategy == "cold":
        return (counts.max() - counts + 1.0) if window_rows else np.ones(max_n)
    return np.ones(max_n)


def _percentile_bounds(values: list[int], lo: float = 15.0, hi: float = 85.0) -> tuple[int, int]:
    if not values:
        return 0, 0
    arr = np.asarray(values, dtype=float)
    a = int(np.floor(np.percentile(arr, lo)))
    b = int(np.ceil(np.percentile(arr, hi)))
    return a, max(a, b)


def _window_shape_stats(
    window_rows: list[dict[str, str]],
    m: dict[str, Any],
) -> dict[str, tuple[int, int]]:
    """分析页形态模块口径：和值 / 奇偶 / 大小 / 跨度 / 重号常见带。"""
    odds: list[int] = []
    bigs: list[int] = []
    sums: list[int] = []
    spans: list[int] = []
    reps: list[int] = []
    split = m["size_split"]
    fields = m["main_fields"]
    prev: set[int] | None = None
    for row in window_rows:
        nums = sorted(int(row[f]) for f in fields)
        odds.append(sum(1 for n in nums if n % 2))
        bigs.append(sum(1 for n in nums if n >= split))
        sums.append(sum(nums))
        spans.append(nums[-1] - nums[0])
        if prev is not None:
            reps.append(len(set(nums) & prev))
        prev = set(nums)
    return {
        "odd": _percentile_bounds(odds),
        "big": _percentile_bounds(bigs),
        "sum": _percentile_bounds(sums),
        "span": _percentile_bounds(spans),
        "repeat": _percentile_bounds(reps) if reps else (0, min(2, m["main_count"])),
    }


def _zone_counts(nums: list[int], zones: list[tuple[int, int]]) -> list[int]:
    out = []
    for a, b in zones:
        out.append(sum(1 for n in nums if a <= n <= b))
    return out


def _road_counts(nums: list[int]) -> list[int]:
    return [sum(1 for n in nums if n % 3 == r) for r in (0, 1, 2)]


def _draw_zone(
    rng: np.random.Generator,
    need: int,
    fixed: list[int],
    pool: list[int],
    weights: np.ndarray,
) -> list[int]:
    k = need - len(fixed)
    if k <= 0:
        return sorted(fixed)
    w = np.array([weights[n - 1] for n in pool], dtype=float)
    if w.sum() <= 0:
        w = np.ones(len(pool))
    picked = rng.choice(pool, size=k, replace=False, p=w / w.sum())
    return sorted(fixed + [int(x) for x in picked])


def _consecutive(nums: list[int]) -> bool:
    return any(b - a == 1 for a, b in zip(nums, nums[1:]))


def _opt_loops(raw: Any) -> int | None:
    if raw is None or raw == "":
        return None
    try:
        loops = int(raw)
    except (TypeError, ValueError) as exc:
        raise PickError("循环次数需为整数") from exc
    if loops < 1 or loops > MAX_LOOPS:
        raise PickError(f"循环次数需在 1-{MAX_LOOPS}")
    return loops


def _pack_ticket(main: list[int], special: list[int], split: int) -> dict[str, Any]:
    return {
        "main": [f"{n:02d}" for n in main],
        "special": [f"{n:02d}" for n in special],
        "sum": sum(main),
        "odd": sum(1 for n in main if n % 2),
        "big": sum(1 for n in main if n >= split),
    }


def _ranked(counter: Counter[int], pool: list[int]) -> list[int]:
    return sorted(pool, key=lambda n: (-counter[n], n))


def _tickets_by_frequency(
    samples: list[tuple[list[int], list[int]]],
    *,
    count: int,
    main_need: int,
    sp_need: int,
    main_fixed: list[int],
    sp_fixed: list[int],
    main_pool: list[int],
    sp_pool: list[int],
    split: int,
    history: set[tuple[tuple[int, ...], tuple[int, ...]]],
) -> tuple[list[dict[str, Any]], list[str]]:
    """主号、特别号分别按出现次数从高到低切成多注。固定号每注都保留。"""
    warnings: list[str] = []
    if not samples:
        warnings.append("循环没有得到有效选号")
        return [], warnings

    main_fixed_set = set(main_fixed)
    sp_fixed_set = set(sp_fixed)
    main_hits: Counter[int] = Counter()
    sp_hits: Counter[int] = Counter()
    for main, special in samples:
        main_hits.update(n for n in main if n not in main_fixed_set)
        sp_hits.update(n for n in special if n not in sp_fixed_set)

    ranked_main = _ranked(main_hits, main_pool)
    ranked_sp = _ranked(sp_hits, sp_pool)
    main_slots = main_need - len(main_fixed)
    sp_slots = sp_need - len(sp_fixed)
    tickets: list[dict[str, Any]] = []
    main_off = 0
    sp_off = 0
    seen: set[tuple[tuple[int, ...], tuple[int, ...]]] = set()

    while len(tickets) < count:
        if main_slots and main_off + main_slots > len(ranked_main):
            break
        if sp_slots and sp_off + sp_slots > len(ranked_sp):
            break
        main = sorted(main_fixed + ranked_main[main_off:main_off + main_slots])
        special = sorted(sp_fixed + ranked_sp[sp_off:sp_off + sp_slots])
        main_off += main_slots
        sp_off += sp_slots
        key = (tuple(main), tuple(special))
        if key in seen or key in history:
            if main_slots == 0 and sp_slots == 0:
                break
            continue
        seen.add(key)
        tickets.append(_pack_ticket(main, special, split))
        if main_slots == 0 and sp_slots == 0:
            break

    if len(tickets) < count:
        warnings.append(f"按出现次数仅组成 {len(tickets)} 注")
    return tickets, warnings


def _resolve_strategy(mode: str, raw: Any) -> str:
    user = raw if raw in STRATEGIES else "random"
    if mode == "free":
        # 用户偏好原样；随机偏好即纯随机加权
        return user if user != "smart" else "random"
    if mode == "rules":
        # 分析规则默认热温冷；若用户显式选热/冷/遗漏则尊重偏好
        if user in {"hot", "cold", "omission"}:
            return user
        return "htc"
    # 内置智能：默认 smart；用户显式热/冷/遗漏时仍尊重偏好加权
    if user in {"hot", "cold", "omission"}:
        return user
    return "smart"


def generate(game: str, params: dict[str, Any]) -> dict[str, Any]:
    m = meta(game)
    main_need, main_max = m["main_count"], m["main_max"]
    sp_need, sp_max = m["special_count"], m["special_max"]

    count = _opt_int(params.get("count"), "注数") or 1
    if count < 1 or count > MAX_TICKETS:
        raise PickError(f"注数需在 1-{MAX_TICKETS}")
    loops = _opt_loops(params.get("loops"))

    main_fixed = _num_list(params.get("main_fixed"), main_max, m["main_label"] + "固定")
    main_excl = _num_list(params.get("main_excluded"), main_max, m["main_label"] + "排除")
    sp_fixed = _num_list(params.get("special_fixed"), sp_max, m["special_label"] + "固定")
    sp_excl = _num_list(params.get("special_excluded"), sp_max, m["special_label"] + "排除")

    if set(main_fixed) & set(main_excl):
        raise PickError(f"{m['main_label']}存在既固定又排除的号码")
    if set(sp_fixed) & set(sp_excl):
        raise PickError(f"{m['special_label']}存在既固定又排除的号码")
    if len(main_fixed) > main_need:
        raise PickError(f"{m['main_label']}固定号码最多 {main_need} 个")
    if len(sp_fixed) > sp_need:
        raise PickError(f"{m['special_label']}固定号码最多 {sp_need} 个")

    main_pool = [n for n in range(1, main_max + 1) if n not in main_fixed and n not in main_excl]
    sp_pool = [n for n in range(1, sp_max + 1) if n not in sp_fixed and n not in sp_excl]
    if len(main_pool) < main_need - len(main_fixed):
        raise PickError(f"{m['main_label']}可选号码不足，请减少排除")
    if len(sp_pool) < sp_need - len(sp_fixed):
        raise PickError(f"{m['special_label']}可选号码不足，请减少排除")

    mode = params.get("mode") or "free"
    if mode not in PICK_MODES:
        raise PickError("选号模式无效")

    odd_lo, odd_hi = _range(params, "odd", 0, main_need, "奇数个数")
    big_lo, big_hi = _range(params, "big", 0, main_need, "大号个数")
    sum_lo, sum_hi = _range(params, "sum", 0, 10**6, "和值")
    rep_lo, rep_hi = _range(params, "repeat", 0, main_need, "重号个数")
    span_lo, span_hi = 0, main_max
    consecutive = params.get("consecutive") or "any"
    if consecutive not in CONSECUTIVE_MODES:
        raise PickError("连号选项无效")

    window = str(params.get("window") or "100")
    if window not in WINDOW_MAP:
        raise PickError("窗口无效")

    all_rows = load_rows(game)
    window_rows = slice_rows(all_rows, window) if all_rows else []

    history: set[tuple[tuple[int, ...], tuple[int, ...]]] = set()
    if params.get("avoid_history"):
        for row in all_rows:
            history.add(
                (
                    tuple(sorted(int(row[f]) for f in m["main_fields"])),
                    tuple(sorted(int(row[f]) for f in m["special_fields"])),
                )
            )

    smart_params = {
        "count": count,
        "window": window,
        "main_fixed": main_fixed,
        "main_excluded": main_excl,
        "special_fixed": sp_fixed,
        "special_excluded": sp_excl,
        "odd_range": (odd_lo, odd_hi),
        "big_range": (big_lo, big_hi),
        "sum_range": (sum_lo, sum_hi),
        "repeat_range": (rep_lo, rep_hi),
        "consecutive": consecutive,
        "history": history,
    }
    # 内置智能：未填循环次数时分彩种双算法 + 置信度排序
    if mode == "ai" and loops is None:
        try:
            return generate_smart(game, smart_params)
        except ValueError as exc:
            raise PickError(str(exc)) from exc

    strategy = _resolve_strategy(mode, params.get("strategy"))
    if strategy not in STRATEGIES:
        raise PickError("策略无效")

    # 分析规则：用分析页形态口径补齐用户未填条件
    rules_zone = False
    rules_road = False
    if mode == "rules" and window_rows:
        stats = _window_shape_stats(window_rows, m)
        if not _field_set(params, "odd"):
            odd_lo, odd_hi = stats["odd"]
        if not _field_set(params, "big"):
            big_lo, big_hi = stats["big"]
        if not _field_set(params, "sum"):
            sum_lo, sum_hi = stats["sum"]
        if not _field_set(params, "repeat"):
            rep_lo, rep_hi = stats["repeat"]
        span_lo, span_hi = stats["span"]
        rules_zone = True
        rules_road = main_need >= 4

    main_w = _weights(window_rows, all_rows, m["main_fields"], main_max, strategy)
    sp_w = _weights(window_rows, all_rows, m["special_fields"], sp_max, strategy)

    last_main = {int(all_rows[-1][f]) for f in m["main_fields"]} if all_rows else set()

    rng = np.random.default_rng()
    split = m["size_split"]
    zones = m["zones"]

    def _one_draw() -> tuple[list[int], list[int]] | None:
        main = _draw_zone(rng, main_need, main_fixed, main_pool, main_w)
        odd = sum(1 for n in main if n % 2)
        big = sum(1 for n in main if n >= split)
        total = sum(main)
        span = main[-1] - main[0]
        rep = len(set(main) & last_main)
        if not (odd_lo <= odd <= odd_hi and big_lo <= big <= big_hi):
            return None
        if not (sum_lo <= total <= sum_hi and rep_lo <= rep <= rep_hi):
            return None
        if mode == "rules" and not (span_lo <= span <= span_hi):
            return None
        if rules_zone and any(c == 0 for c in _zone_counts(main, zones)):
            return None
        if rules_road and any(c == 0 for c in _road_counts(main)):
            return None
        has_run = _consecutive(main)
        if (consecutive == "with" and not has_run) or (consecutive == "without" and has_run):
            return None
        special = _draw_zone(rng, sp_need, sp_fixed, sp_pool, sp_w)
        key = (tuple(main), tuple(special))
        if key in history:
            return None
        return main, special

    if loops is not None:
        samples: list[tuple[list[int], list[int]]] = []
        if mode == "ai":
            try:
                samples = sample_smart_draws(game, smart_params, loops)
            except ValueError as exc:
                raise PickError(str(exc)) from exc
        else:
            for _ in range(loops):
                for _try in range(MAX_ATTEMPTS_PER_LOOP):
                    drawn = _one_draw()
                    if drawn:
                        samples.append(drawn)
                        break
        tickets, warnings = _tickets_by_frequency(
            samples,
            count=count,
            main_need=main_need,
            sp_need=sp_need,
            main_fixed=main_fixed,
            sp_fixed=sp_fixed,
            main_pool=main_pool,
            sp_pool=sp_pool,
            split=split,
            history=history,
        )
        if len(samples) < loops:
            warnings.insert(0, f"有效循环 {len(samples)}/{loops} 次")
        return {
            "game": game,
            "mode": mode,
            "strategy": "builtin_smart" if mode == "ai" else strategy,
            "loops": loops,
            "sampled": len(samples),
            "requested": count,
            "generated": len(tickets),
            "tickets": tickets,
            "warnings": warnings,
        }

    tickets: list[dict[str, Any]] = []
    seen: set[tuple[tuple[int, ...], tuple[int, ...]]] = set()
    attempts = 0
    budget = MAX_ATTEMPTS_PER_TICKET * count

    while len(tickets) < count and attempts < budget:
        attempts += 1
        main = _draw_zone(rng, main_need, main_fixed, main_pool, main_w)
        odd = sum(1 for n in main if n % 2)
        big = sum(1 for n in main if n >= split)
        total = sum(main)
        span = main[-1] - main[0]
        rep = len(set(main) & last_main)
        if not (odd_lo <= odd <= odd_hi and big_lo <= big <= big_hi):
            continue
        if not (sum_lo <= total <= sum_hi and rep_lo <= rep <= rep_hi):
            continue
        if mode == "rules" and not (span_lo <= span <= span_hi):
            continue
        if rules_zone and any(c == 0 for c in _zone_counts(main, zones)):
            continue
        if rules_road and any(c == 0 for c in _road_counts(main)):
            continue
        has_run = _consecutive(main)
        if (consecutive == "with" and not has_run) or (consecutive == "without" and has_run):
            continue
        special = _draw_zone(rng, sp_need, sp_fixed, sp_pool, sp_w)
        key = (tuple(main), tuple(special))
        if key in seen or key in history:
            continue
        seen.add(key)
        tickets.append(
            {
                "main": [f"{n:02d}" for n in main],
                "special": [f"{n:02d}" for n in special],
                "sum": total,
                "odd": odd,
                "big": big,
            }
        )

    warnings: list[str] = []
    if len(tickets) < count:
        warnings.append(f"仅生成 {len(tickets)} 注，条件过严或候选组合不足")
    return {
        "game": game,
        "mode": mode,
        "strategy": strategy,
        "requested": count,
        "generated": len(tickets),
        "tickets": tickets,
        "warnings": warnings,
    }
