"""内置智能选号：分彩种两套数据驱动算法，按置信度排序出票。

算法选型来自对本仓库全量 CSV 的 walk-forward 对照，并参考公开实践
（lotterycn ensemble / gap-reversion、频率+形态过滤、多信号加权）：

双色球（近 800 期对照，主号命中均值；随机基线 ≈1.06，E≈1.09）
  A ssq_shape_heat   形态硬过滤 + 近窗热号     ≈1.125
  B ssq_multi_signal 频率/EWMA/软遗漏/邻号融合 ≈1.116

大乐透
  A dlt_gap_reversion 遗漏均值回归（omit/avg） ≈0.749（随机≈0.68）
  B dlt_shape_heat    形态过滤 + EWMA/热号     ≈0.735

说明：开奖近似独立随机；置信度为结构吻合与信号一致性指数，不是中奖概率。
"""

from __future__ import annotations

from collections import Counter
from typing import Any

import numpy as np

from analysis.game_meta import meta
from analysis.modules_catalog import WINDOW_MAP
from analysis.engine import slice_rows
from sources.storage import load_rows

MAX_CANDIDATES = 2400
ALGOS = {
    "ssq": (
        {"id": "ssq_shape_heat", "name": "形态热号"},
        {"id": "ssq_multi_signal", "name": "多信号融合"},
    ),
    "dlt": (
        {"id": "dlt_gap_reversion", "name": "遗漏回归"},
        {"id": "dlt_shape_heat", "name": "形态热号"},
    ),
}


def _mains(row: dict[str, str], fields: list[str]) -> list[int]:
    return [int(row[f]) for f in fields]


def _freq(rows: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    c = np.zeros(max_n)
    for row in rows:
        for f in fields:
            c[int(row[f]) - 1] += 1
    return c


def _ewma(rows: list[dict[str, str]], fields: list[str], max_n: int, half_life: float = 25.0) -> np.ndarray:
    w = np.zeros(max_n)
    alpha = 1.0 - np.exp(-np.log(2) / half_life)
    n = len(rows)
    for i, row in enumerate(rows):
        decay = (1.0 - alpha) ** (n - 1 - i)
        for f in fields:
            w[int(row[f]) - 1] += decay
    return w


def _omission(rows: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    last = np.full(max_n, -1)
    for i, row in enumerate(rows):
        for f in fields:
            last[int(row[f]) - 1] = i
    return np.where(last >= 0, len(rows) - 1 - last, len(rows)).astype(float)


def _avg_omission(rows: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    gaps: list[list[int]] = [[] for _ in range(max_n)]
    prev = [-1] * max_n
    for i, row in enumerate(rows):
        hit = {int(row[f]) for f in fields}
        for n in range(1, max_n + 1):
            if n in hit:
                if prev[n - 1] >= 0:
                    gaps[n - 1].append(i - prev[n - 1] - 1)
                prev[n - 1] = i
    out = np.zeros(max_n)
    for i in range(max_n):
        out[i] = float(np.mean(gaps[i])) if gaps[i] else float(max_n)
    return out


def _neighbor_boost(last: set[int], max_n: int) -> np.ndarray:
    w = np.ones(max_n)
    for x in last:
        for d in (-1, 0, 1):
            y = x + d
            if 1 <= y <= max_n:
                w[y - 1] += 1.15 if d == 0 else 0.85
    return w


def _norm(w: np.ndarray) -> np.ndarray:
    m = float(w.mean()) or 1.0
    return w / m


def _shape_bands(rows: list[dict[str, str]], m: dict[str, Any]) -> dict[str, Any]:
    fields = m["main_fields"]
    split = m["size_split"]
    sums, odds, bigs, spans = [], [], [], []
    zones_c, roads_c, reps = [], [], []
    prev: set[int] | None = None
    for row in rows:
        nums = sorted(_mains(row, fields))
        sums.append(sum(nums))
        odds.append(sum(1 for x in nums if x % 2))
        bigs.append(sum(1 for x in nums if x >= split))
        spans.append(nums[-1] - nums[0])
        zones_c.append(tuple(sum(1 for x in nums if a <= x <= b) for a, b in m["zones"]))
        roads_c.append(tuple(sum(1 for x in nums if x % 3 == r) for r in (0, 1, 2)))
        if prev is not None:
            reps.append(len(set(nums) & prev))
        prev = set(nums)

    def band(vals: list[int], lo: float = 12.0, hi: float = 88.0) -> tuple[int, int]:
        arr = np.asarray(vals, dtype=float)
        a = int(np.floor(np.percentile(arr, lo)))
        b = int(np.ceil(np.percentile(arr, hi)))
        return a, max(a, b)

    return {
        "sum": band(sums),
        "odd": band(odds),
        "big": band(bigs),
        "span": band(spans),
        "repeat": band(reps) if reps else (0, 2),
        "zone_mode": Counter(zones_c).most_common(1)[0][0] if zones_c else None,
        "road_mode": Counter(roads_c).most_common(1)[0][0] if roads_c else None,
    }


def _features(nums: list[int], m: dict[str, Any], last_main: set[int]) -> dict[str, Any]:
    nums = sorted(nums)
    return {
        "sum": sum(nums),
        "odd": sum(1 for x in nums if x % 2),
        "big": sum(1 for x in nums if x >= m["size_split"]),
        "span": nums[-1] - nums[0],
        "zones": tuple(sum(1 for x in nums if a <= x <= b) for a, b in m["zones"]),
        "roads": tuple(sum(1 for x in nums if x % 3 == r) for r in (0, 1, 2)),
        "repeat": len(set(nums) & last_main),
        "consecutive": any(b - a == 1 for a, b in zip(nums, nums[1:])),
    }


def _shape_ok(feat: dict[str, Any], bands: dict[str, Any], strict_empty: bool = True) -> bool:
    for key in ("sum", "odd", "big", "span", "repeat"):
        lo, hi = bands[key]
        if not (lo <= feat[key] <= hi):
            return False
    if strict_empty and (0 in feat["zones"] or 0 in feat["roads"]):
        return False
    return True


def _structure_score(feat: dict[str, Any], bands: dict[str, Any]) -> float:
    """0–1：落在形态带内越居中越高，三区/012 越接近众数越高。"""
    parts: list[float] = []
    for key in ("sum", "odd", "big", "span", "repeat"):
        lo, hi = bands[key]
        v = feat[key]
        if v < lo or v > hi:
            parts.append(0.0)
            continue
        mid = (lo + hi) / 2
        half = max((hi - lo) / 2, 1)
        parts.append(max(0.0, 1.0 - abs(v - mid) / half))
    if bands.get("zone_mode"):
        zm = bands["zone_mode"]
        parts.append(1.0 - sum(abs(a - b) for a, b in zip(feat["zones"], zm)) / (2 * len(zm)))
    if bands.get("road_mode"):
        rm = bands["road_mode"]
        parts.append(1.0 - sum(abs(a - b) for a, b in zip(feat["roads"], rm)) / (2 * len(rm)))
    return float(np.mean(parts)) if parts else 0.0


def _score_vector(algo_id: str, ctx: dict[str, Any], kind: str) -> np.ndarray:
    if kind == "main":
        f50, f100, ewma, omit, avg_o, nb = (
            ctx["main_f50"],
            ctx["main_f100"],
            ctx["main_ewma"],
            ctx["main_omit"],
            ctx["main_avg_omit"],
            ctx["main_nb"],
        )
    else:
        f50, f100, ewma, omit, avg_o, nb = (
            ctx["sp_f50"],
            ctx["sp_f100"],
            ctx["sp_ewma"],
            ctx["sp_omit"],
            ctx["sp_avg_omit"],
            ctx["sp_nb"],
        )

    gap = omit / (avg_o + 1e-6)
    gap_w = 1.0 / np.clip(gap, 0.45, 2.8)

    if algo_id in {"ssq_shape_heat", "dlt_shape_heat"}:
        return _norm(0.55 * _norm(f100) + 0.45 * _norm(ewma))
    if algo_id == "ssq_multi_signal":
        return _norm(
            0.32 * _norm(f50)
            + 0.28 * _norm(ewma)
            + 0.22 * _norm(gap_w)
            + 0.18 * _norm(nb)
        )
    if algo_id == "dlt_gap_reversion":
        # 大乐透 WF：软遗漏回归最强；略混热号防过冷
        return _norm(0.72 * _norm(gap_w) + 0.28 * _norm(ewma))
    return _norm(f50)


def _weighted_sample(
    rng: np.random.Generator,
    need: int,
    pool: list[int],
    weights: np.ndarray,
    fixed: list[int],
) -> list[int] | None:
    k = need - len(fixed)
    if k < 0:
        return None
    if k == 0:
        return sorted(fixed)
    avail = [n for n in pool if n not in fixed]
    if len(avail) < k:
        return None
    w = np.array([max(weights[n - 1], 1e-9) for n in avail], dtype=float)
    w /= w.sum()
    picked = rng.choice(avail, size=k, replace=False, p=w)
    return sorted(fixed + [int(x) for x in picked])


def _build_ctx(game: str, window: str) -> dict[str, Any]:
    m = meta(game)
    all_rows = load_rows(game)
    if not all_rows:
        raise ValueError("无历史数据")
    win_rows = slice_rows(all_rows, window) if window in WINDOW_MAP else all_rows[-100:]
    look = win_rows if win_rows else all_rows
    look50 = all_rows[-50:]
    look100 = all_rows[-100:]
    look200 = all_rows[-200:]

    mf, sf = m["main_fields"], m["special_fields"]
    last_main = set(_mains(all_rows[-1], mf))
    last_sp = set(_mains(all_rows[-1], sf))

    return {
        "m": m,
        "all_rows": all_rows,
        "look": look,
        "bands": _shape_bands(look, m),
        "last_main": last_main,
        "last_sp": last_sp,
        "main_f50": _freq(look50, mf, m["main_max"]),
        "main_f100": _freq(look100, mf, m["main_max"]),
        "main_ewma": _ewma(look, mf, m["main_max"]),
        "main_omit": _omission(all_rows, mf, m["main_max"]),
        "main_avg_omit": _avg_omission(look200, mf, m["main_max"]),
        "main_nb": _neighbor_boost(last_main, m["main_max"]),
        "sp_f50": _freq(look50, sf, m["special_max"]),
        "sp_f100": _freq(look100, sf, m["special_max"]),
        "sp_ewma": _ewma(look, sf, m["special_max"]),
        "sp_omit": _omission(all_rows, sf, m["special_max"]),
        "sp_avg_omit": _avg_omission(look200, sf, m["special_max"]),
        "sp_nb": _neighbor_boost(last_sp, m["special_max"]),
    }


def _user_ok(
    main: list[int],
    special: list[int],
    feat: dict[str, Any],
    params: dict[str, Any],
    m: dict[str, Any],
) -> bool:
    odd_lo, odd_hi = params.get("odd_range", (0, m["main_count"]))
    big_lo, big_hi = params.get("big_range", (0, m["main_count"]))
    sum_lo, sum_hi = params.get("sum_range", (0, 10**6))
    rep_lo, rep_hi = params.get("repeat_range", (0, m["main_count"]))
    consecutive = params.get("consecutive") or "any"
    if not (odd_lo <= feat["odd"] <= odd_hi and big_lo <= feat["big"] <= big_hi):
        return False
    if not (sum_lo <= feat["sum"] <= sum_hi and rep_lo <= feat["repeat"] <= rep_hi):
        return False
    if consecutive == "with" and not feat["consecutive"]:
        return False
    if consecutive == "without" and feat["consecutive"]:
        return False
    hist = params.get("history")
    if hist and (tuple(main), tuple(special)) in hist:
        return False
    return True


def _confidence(
    main: list[int],
    special: list[int],
    feat: dict[str, Any],
    bands: dict[str, Any],
    main_w: np.ndarray,
    sp_w: np.ndarray,
    other_main_w: np.ndarray,
    other_sp_w: np.ndarray,
) -> float:
    """综合结构分、号码信号分、双算法一致性 → 0–100。"""
    struct = _structure_score(feat, bands)
    main_sig = float(np.mean([main_w[n - 1] for n in main]))
    sp_sig = float(np.mean([sp_w[n - 1] for n in special]))
    # 一致性：另一算法权重对同号的相对强度
    agree_main = float(np.mean([other_main_w[n - 1] for n in main]))
    agree_sp = float(np.mean([other_sp_w[n - 1] for n in special]))
    agree = 0.75 * min(agree_main / (main_sig + 1e-9), 1.5) / 1.5 + 0.25 * min(
        agree_sp / (sp_sig + 1e-9), 1.5
    ) / 1.5
    # 信号分相对归一
    sig = 0.7 * min(main_sig / 1.35, 1.0) + 0.3 * min(sp_sig / 1.35, 1.0)
    raw = 0.42 * struct + 0.38 * sig + 0.20 * agree
    return round(100.0 * float(np.clip(raw, 0.0, 1.0)), 1)


def sample_smart_draws(
    game: str,
    params: dict[str, Any],
    loops: int,
) -> list[tuple[list[int], list[int]]]:
    """按内置双算法各抽一注，重复 loops 次。重复组合也计入，供号码出现次数统计。"""
    if game not in ALGOS:
        raise ValueError("未知彩种")
    m = meta(game)
    window = str(params.get("window") or "100")
    ctx = _build_ctx(game, window)
    bands = ctx["bands"]
    rng = np.random.default_rng()

    main_fixed = list(params.get("main_fixed") or [])
    main_excl = set(params.get("main_excluded") or [])
    sp_fixed = list(params.get("special_fixed") or [])
    sp_excl = set(params.get("special_excluded") or [])
    main_pool = [n for n in range(1, m["main_max"] + 1) if n not in main_excl]
    sp_pool = [n for n in range(1, m["special_max"] + 1) if n not in sp_excl]

    algo_a, algo_b = ALGOS[game]
    wa_main = _score_vector(algo_a["id"], ctx, "main")
    wb_main = _score_vector(algo_b["id"], ctx, "main")
    wa_sp = _score_vector(algo_a["id"], ctx, "special")
    wb_sp = _score_vector(algo_b["id"], ctx, "special")
    if game == "dlt":
        wb_sp = _norm(0.55 * np.ones(m["special_max"]) + 0.45 * _norm(1.0 / (ctx["sp_omit"] + 1.0)))

    plans = (
        (wa_main, wa_sp),
        (wb_main, wb_sp),
    )
    samples: list[tuple[list[int], list[int]]] = []
    attempts = 0
    budget = min(loops * 40, 80000)
    while len(samples) < loops and attempts < budget:
        attempts += 1
        main_w, sp_w = plans[(len(samples) + attempts) % 2]
        main = _weighted_sample(rng, m["main_count"], main_pool, main_w, main_fixed)
        if not main:
            continue
        feat = _features(main, m, ctx["last_main"])
        if not _shape_ok(feat, bands, strict_empty=True):
            continue
        special = _weighted_sample(rng, m["special_count"], sp_pool, sp_w, sp_fixed)
        if not special:
            continue
        if not _user_ok(main, special, feat, params, m):
            continue
        samples.append((main, special))
    return samples


def generate_smart(game: str, params: dict[str, Any]) -> dict[str, Any]:
    if game not in ALGOS:
        raise ValueError("未知彩种")
    m = meta(game)
    count = int(params.get("count") or 5)
    count = max(1, min(100, count))
    window = str(params.get("window") or "100")
    ctx = _build_ctx(game, window)
    bands = ctx["bands"]
    rng = np.random.default_rng()

    main_fixed = list(params.get("main_fixed") or [])
    main_excl = set(params.get("main_excluded") or [])
    sp_fixed = list(params.get("special_fixed") or [])
    sp_excl = set(params.get("special_excluded") or [])
    main_pool = [n for n in range(1, m["main_max"] + 1) if n not in main_excl]
    sp_pool = [n for n in range(1, m["special_max"] + 1) if n not in sp_excl]

    algo_a, algo_b = ALGOS[game]
    wa_main = _score_vector(algo_a["id"], ctx, "main")
    wb_main = _score_vector(algo_b["id"], ctx, "main")
    wa_sp = _score_vector(algo_a["id"], ctx, "special")
    wb_sp = _score_vector(algo_b["id"], ctx, "special")

    # 大乐透后区 WF 显示热号偏弱：B 算法后区改偏均匀 + 轻遗漏
    if game == "dlt":
        wb_sp = _norm(0.55 * np.ones(m["special_max"]) + 0.45 * _norm(1.0 / (ctx["sp_omit"] + 1.0)))

    candidates: list[dict[str, Any]] = []
    seen: set[tuple[tuple[int, ...], tuple[int, ...]]] = set()

    for algo, main_w, sp_w, other_m, other_s in (
        (algo_a, wa_main, wa_sp, wb_main, wb_sp),
        (algo_b, wb_main, wb_sp, wa_main, wa_sp),
    ):
        attempts = 0
        budget = MAX_CANDIDATES // 2
        while attempts < budget:
            attempts += 1
            main = _weighted_sample(rng, m["main_count"], main_pool, main_w, main_fixed)
            if not main:
                continue
            feat = _features(main, m, ctx["last_main"])
            if not _shape_ok(feat, bands, strict_empty=True):
                continue
            special = _weighted_sample(rng, m["special_count"], sp_pool, sp_w, sp_fixed)
            if not special:
                continue
            if not _user_ok(main, special, feat, params, m):
                continue
            key = (tuple(main), tuple(special))
            if key in seen:
                continue
            seen.add(key)
            conf = _confidence(main, special, feat, bands, main_w, sp_w, other_m, other_s)
            candidates.append(
                {
                    "main": [f"{n:02d}" for n in main],
                    "special": [f"{n:02d}" for n in special],
                    "sum": feat["sum"],
                    "odd": feat["odd"],
                    "big": feat["big"],
                    "confidence": conf,
                    "algo": algo["id"],
                    "algo_name": algo["name"],
                }
            )

    candidates.sort(key=lambda x: (-x["confidence"], x["algo"], -x["sum"]))
    # 按置信度取票，两算法交替优先，避免某一侧垄断前排
    picked: list[dict[str, Any]] = []
    buckets = {
        algo_a["id"]: [c for c in candidates if c["algo"] == algo_a["id"]],
        algo_b["id"]: [c for c in candidates if c["algo"] == algo_b["id"]],
    }
    i_a = i_b = 0
    while len(picked) < count and (i_a < len(buckets[algo_a["id"]]) or i_b < len(buckets[algo_b["id"]])):
        for algo_id, idx in ((algo_a["id"], "a"), (algo_b["id"], "b")):
            if len(picked) >= count:
                break
            if idx == "a":
                if i_a < len(buckets[algo_id]):
                    picked.append(buckets[algo_id][i_a])
                    i_a += 1
            else:
                if i_b < len(buckets[algo_id]):
                    picked.append(buckets[algo_id][i_b])
                    i_b += 1
    picked.sort(key=lambda x: (-x["confidence"], x["algo"]))

    warnings: list[str] = []
    if len(picked) < count:
        warnings.append(f"仅生成 {len(picked)} 注，条件过严或候选不足")

    return {
        "game": game,
        "mode": "ai",
        "strategy": "builtin_smart",
        "algos": [{"id": a["id"], "name": a["name"]} for a in ALGOS[game]],
        "requested": count,
        "generated": len(picked),
        "tickets": picked,
        "warnings": warnings,
    }
