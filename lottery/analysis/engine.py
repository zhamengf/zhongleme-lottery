"""On-demand analysis engine: one module + one window -> chart/table payload."""

from __future__ import annotations

import math
from collections import Counter
from itertools import combinations
from typing import Any

import numpy as np

from .backtest import run_backtest
from .game_meta import meta
from .modules_catalog import MODULE_MAP, WINDOW_MAP
from . import theory


PRIMES = {2, 3, 5, 7, 11, 13, 17, 19, 23, 29, 31}


def slice_rows(rows: list[dict[str, str]], window_id: str) -> list[dict[str, str]]:
    w = WINDOW_MAP.get(window_id)
    if not w:
        raise ValueError(f"unknown window: {window_id}")
    n = w["n"]
    if n is None or n >= len(rows):
        return rows
    return rows[-n:]


def _ints(row: dict[str, str], fields: list[str]) -> list[int]:
    return [int(row[f]) for f in fields]


def _bar(labels: list[str], values: list[float | int], color: str = "#255A41") -> dict:
    return {
        "type": "bar",
        "labels": labels,
        "datasets": [{"label": "次数", "data": values, "backgroundColor": color}],
    }


def _line(labels: list[str], datasets: list[dict]) -> dict:
    return {"type": "line", "labels": labels, "datasets": datasets}


def run_module(game: str, module_id: str, window_id: str, rows: list[dict[str, str]]) -> dict[str, Any]:
    if module_id not in MODULE_MAP:
        raise ValueError(f"unknown module: {module_id}")
    if window_id not in WINDOW_MAP:
        raise ValueError(f"unknown window: {window_id}")

    catalog = MODULE_MAP[module_id]
    subset = slice_rows(rows, window_id)
    m = meta(game)
    handlers = {
        "frequency": _freq,
        "trend": _trend,
        "omission": _omission,
        "streak": _streak,
        "shape": _shape,
        "parity": _parity,
        "zone_trend": _zone_trend,
        "position": _position,
        "gaps": _gaps,
        "neighbor": _neighbor,
        "repeat": _repeat,
        "skip_repeat": _skip_repeat,
        "slant": _slant,
        "amplitude": _amplitude,
        "consecutive": _consecutive,
        "cooccur": _cooccur,
        "prime_ac": _prime_ac,
        "tail_road": _tail_road,
        "same_tail": _same_tail,
        "special": _special,
        "special_trend": _special_trend,
        "randomness": _randomness,
        "backtest": _backtest,
    }
    body = handlers[module_id](game, m, subset, rows, window_id)
    return {
        "game": game,
        "game_name": m["name"],
        "module": module_id,
        "module_title": catalog["title"],
        "window": window_id,
        "window_label": WINDOW_MAP[window_id]["label"],
        "draws_used": len(subset),
        "latest_issue": rows[-1]["期号"] if rows else None,
        "explain": {
            "summary": catalog["summary"],
            "why": catalog["why"],
            "how": catalog["how"],
            "read": catalog.get("read", ""),
            "tip": catalog.get("tip", ""),
            "caveat": catalog.get("caveat", ""),
        },
        **body,
    }


def _freq(game, m, subset, _all_rows, _window_id) -> dict[str, Any]:
    fields = m["main_fields"]
    max_n = m["main_max"]
    counts = Counter()
    for row in subset:
        counts.update(_ints(row, fields))
    labels = [f"{i:02d}" for i in range(1, max_n + 1)]
    values = [counts.get(i, 0) for i in range(1, max_n + 1)]
    items = [{"num": labels[i], "count": values[i]} for i in range(max_n)]
    hot = sorted(items, key=lambda x: (-x["count"], x["num"]))[:10]
    cold = sorted(items, key=lambda x: (x["count"], x["num"]))[:10]
    expected = (len(subset) * m["main_count"] / max_n) if subset else 0
    return {
        "charts": [
            {
                "id": "freq_bar",
                "title": f"{m['main_label']}出现次数",
                "chart": _bar(labels, values),
            }
        ],
        "tables": [
            {"title": "热号 Top10", "columns": ["号码", "次数"], "rows": [[x["num"], x["count"]] for x in hot]},
            {"title": "冷号 Top10", "columns": ["号码", "次数"], "rows": [[x["num"], x["count"]] for x in cold]},
        ],
        "insights": [
            f"样本 {len(subset)} 期，理论每号期望约 {expected:.1f} 次（按每期 {m['main_count']} 个主号计）。",
            f"最热 {hot[0]['num']}（{hot[0]['count']} 次），最冷 {cold[0]['num']}（{cold[0]['count']} 次）。" if hot else "",
        ],
    }


TREND_LIMIT = 200


def _trend(game, m, subset, all_rows, _window_id) -> dict[str, Any]:
    main_fields = m["main_fields"]
    sp_fields = m["special_fields"]
    main_max = m["main_max"]
    sp_max = m["special_max"]
    display = subset[-TREND_LIMIT:]
    show = {r["期号"] for r in display}
    main_last = {n: None for n in range(1, main_max + 1)}
    sp_last = {n: None for n in range(1, sp_max + 1)}
    rows_out: list[dict[str, Any]] = []
    sums: list[int] = []
    labels: list[str] = []

    for idx, row in enumerate(all_rows):
        mains = set(_ints(row, main_fields))
        specials = set(_ints(row, sp_fields))
        if row["期号"] in show:
            cells: list[dict[str, Any]] = []
            for n in range(1, main_max + 1):
                if n in mains:
                    cells.append({"h": 1, "t": f"{n:02d}"})
                else:
                    prev = main_last[n]
                    cells.append({"h": 0, "t": str(idx - prev if prev is not None else idx + 1)})
            for n in range(1, sp_max + 1):
                if n in specials:
                    cells.append({"h": 1, "t": f"{n:02d}"})
                else:
                    prev = sp_last[n]
                    cells.append({"h": 0, "t": str(idx - prev if prev is not None else idx + 1)})
            ordered = sorted(mains)
            sums.append(sum(ordered))
            labels.append(row["期号"])
            rows_out.append({"issue": row["期号"], "cells": cells})
        for n in mains:
            main_last[n] = idx
        for n in specials:
            sp_last[n] = idx

    title = f"{m['main_label']} / {m['special_label']}走势"
    if len(subset) > len(display):
        title += f" · 最近 {len(display)} 期"
    latest = rows_out[-1]["issue"] if rows_out else "—"
    return {
        "charts": [
            {
                "id": "trend_sum",
                "title": f"{m['main_label']}和值走势",
                "chart": _line(
                    [x[-3:] for x in labels],
                    [
                        {
                            "label": "和值",
                            "data": sums,
                            "borderColor": "#255A41",
                            "backgroundColor": "transparent",
                            "tension": 0.15,
                        }
                    ],
                ),
            }
        ],
        "trend": {
            "title": title,
            "groups": [
                {
                    "title": m["main_label"],
                    "kind": "main",
                    "columns": [f"{n:02d}" for n in range(1, main_max + 1)],
                },
                {
                    "title": m["special_label"],
                    "kind": "special",
                    "columns": [f"{n:02d}" for n in range(1, sp_max + 1)],
                },
            ],
            "rows": rows_out,
        },
        "tables": [],
        "insights": [
            f"图上 {len(rows_out)} 期，最新一期 {latest}。",
            "实心球为当期开出，格子中的数字为截至该期的遗漏。",
        ],
    }


def _omission(game, m, subset, all_rows, _window_id) -> dict[str, Any]:
    # omission should use full history for last-seen, but report focus on numbers; use all_rows for accuracy
    fields = m["main_fields"]
    max_n = m["main_max"]
    rows = all_rows  # current omission relative to full local history end
    last_seen = {n: None for n in range(1, max_n + 1)}
    gaps: dict[int, list[int]] = {n: [] for n in range(1, max_n + 1)}
    prev = {n: None for n in range(1, max_n + 1)}
    for idx, row in enumerate(rows):
        hit = set(_ints(row, fields))
        for n in range(1, max_n + 1):
            if n in hit:
                if prev[n] is not None:
                    gaps[n].append(idx - prev[n] - 1)
                prev[n] = idx
                last_seen[n] = idx
    total = len(rows)
    items = []
    for n in range(1, max_n + 1):
        cur = total - 1 - last_seen[n] if last_seen[n] is not None else total
        g = gaps[n]
        # window-specific: also count omission only using subset end alignment — keep global current
        items.append(
            {
                "num": f"{n:02d}",
                "current": int(cur),
                "avg": round(float(np.mean(g)), 2) if g else None,
                "max": int(max(g)) if g else None,
            }
        )
    # recent omission trend for top5 current within window draws: track last 30 of subset
    top = sorted(items, key=lambda x: -x["current"])[:8]
    trend_labels = [r["期号"][-3:] for r in subset[-30:]]
    datasets = []
    colors = ["#255A41", "#80C776", "#EFB041", "#EC5B56", "#838280", "#73B78E", "#1f4e8c", "#b45309"]
    start_idx = len(all_rows) - len(subset)
    for i, it in enumerate(top[:5]):
        n = int(it["num"])
        last_hit = None
        for idx in range(start_idx):
            if n in _ints(all_rows[idx], fields):
                last_hit = idx
        series = []
        for irow, row in enumerate(subset):
            abs_idx = start_idx + irow
            if n in _ints(row, fields):
                last_hit = abs_idx
                series.append(0)
            else:
                series.append(abs_idx - last_hit if last_hit is not None else abs_idx + 1)
        datasets.append(
            {
                "label": it["num"],
                "data": series[-30:],
                "borderColor": colors[i % len(colors)],
                "backgroundColor": "transparent",
                "tension": 0.2,
            }
        )
    return {
        "charts": [
            {
                "id": "omit_bar",
                "title": "当前遗漏",
                "chart": _bar([x["num"] for x in items], [x["current"] for x in items], "#73B78E"),
            },
            {
                "id": "omit_trend",
                "title": "高遗漏号码近 30 期遗漏走势（多维）",
                "chart": _line(trend_labels, datasets),
            },
        ],
        "tables": [
            {
                "title": "遗漏明细 Top15",
                "columns": ["号码", "当前", "平均", "最大"],
                "rows": [
                    [x["num"], x["current"], x["avg"] if x["avg"] is not None else "—", x["max"] if x["max"] is not None else "—"]
                    for x in sorted(items, key=lambda z: -z["current"])[:15]
                ],
            }
        ],
        "insights": [
            "当前遗漏基于本地全部历史计算；走势图按所选窗口内序列绘制。",
            f"当前最高遗漏号码：{top[0]['num']}（{top[0]['current']} 期）。" if top else "",
        ],
    }


def _pool_split(max_n: int, pred) -> tuple[int, int]:
    yes = sum(1 for n in range(1, max_n + 1) if pred(n))
    return yes, max_n - yes


def _ratio_rows(pool_a: int, pool_b: int, k: int, observed: Counter) -> list[tuple[str, float, int]]:
    total = math.comb(pool_a + pool_b, k)
    rows = []
    for a in range(k + 1):
        b = k - a
        ways = math.comb(pool_a, a) * math.comb(pool_b, b)
        label = f"{a}:{b}"
        rows.append((label, (ways / total) if total else 0.0, observed.get(label, 0)))
    return rows


def _zone_rows(zones: list[tuple[int, int]], k: int, observed: Counter) -> list[tuple[str, float, int]]:
    sizes = [b - a + 1 for a, b in zones]
    total = math.comb(sum(sizes), k)
    found: list[tuple[str, float, int]] = []

    def walk(i: int, left: int, acc: list[int]) -> None:
        if i == len(sizes) - 1:
            if 0 <= left <= sizes[-1]:
                parts = acc + [left]
                ways = 1
                for size, count in zip(sizes, parts):
                    ways *= math.comb(size, count)
                label = ":".join(str(x) for x in parts)
                found.append((label, (ways / total) if total else 0.0, observed.get(label, 0)))
            return
        for count in range(min(left, sizes[i]) + 1):
            walk(i + 1, left - count, acc + [count])

    walk(0, k, [])
    return found


def _sum_ways(max_n: int, k: int) -> list[int]:
    return theory.sum_ways(max_n, k)


def _dist_compare(counts: list[int], probs: list[float]) -> dict:
    total = sum(counts)
    labels = [str(i) for i in range(len(probs))]
    actual = [_pct(c / total) if total else 0.0 for c in counts]
    while len(actual) < len(probs):
        actual.append(0.0)
    return _compare_chart(labels, actual[: len(probs)], [_pct(p) for p in probs])


def _pct(part: float) -> float:
    return round(part * 100, 2)


def _compare_chart(
    labels: list[str],
    actual: list[float],
    theory: list[float],
    actual_label: str = "历史占比",
    theory_label: str = "理论概率",
) -> dict:
    return {
        "type": "bar",
        "labels": labels,
        "datasets": [
            {"label": actual_label, "data": actual, "backgroundColor": "#255A41"},
            {"label": theory_label, "data": theory, "backgroundColor": "#80C776"},
        ],
    }


def _shape(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    size_split = m["size_split"]
    zones = m["zones"]
    k = m["main_count"]
    max_n = m["main_max"]
    sums, spans = [], []
    odd_even, big_small, zone_pat = Counter(), Counter(), Counter()
    for row in subset:
        nums = sorted(_ints(row, fields))
        sums.append(sum(nums))
        spans.append(nums[-1] - nums[0])
        odd = sum(1 for n in nums if n % 2)
        odd_even[f"{odd}:{k - odd}"] += 1
        big = sum(1 for n in nums if n >= size_split)
        big_small[f"{big}:{k - big}"] += 1
        z = [sum(1 for n in nums if a <= n <= b) for a, b in zones]
        zone_pat[":".join(map(str, z))] += 1

    n_draws = len(subset) or 1
    odd_pool, even_pool = _pool_split(max_n, lambda n: n % 2 == 1)
    big_pool, small_pool = _pool_split(max_n, lambda n: n >= size_split)
    oe_rows = _ratio_rows(odd_pool, even_pool, k, odd_even)
    bs_rows = _ratio_rows(big_pool, small_pool, k, big_small)
    zone_rows = _zone_rows(zones, k, zone_pat)
    zone_rows.sort(key=lambda item: (-item[1], item[0]))
    zone_show = [item for item in zone_rows if item[1] >= 0.01 or item[2] > 0][:18]

    lo = k * (k + 1) // 2
    hi = k * (2 * max_n - k + 1) // 2
    ways = _sum_ways(max_n, k)
    total_ways = sum(ways) or 1
    bins = 10
    n_points = hi - lo + 1
    sum_actual = [0] * bins
    sum_theory = [0.0] * bins
    sum_lo = [hi] * bins
    sum_hi = [lo] * bins
    for s, count in enumerate(ways):
        if not count or s < lo or s > hi:
            continue
        idx = min(bins - 1, (s - lo) * bins // n_points)
        sum_theory[idx] += count / total_ways
        sum_lo[idx] = min(sum_lo[idx], s)
        sum_hi[idx] = max(sum_hi[idx], s)
    for s in sums:
        idx = min(bins - 1, max(0, (s - lo) * bins // n_points))
        sum_actual[idx] += 1
    sum_labels = [f"{sum_lo[i]}-{sum_hi[i]}" if sum_lo[i] <= sum_hi[i] else "—" for i in range(bins)]

    span_probs = theory.span_probs(max_n, k)
    span_counts = Counter(spans)
    span_lo = next(i for i, p in enumerate(span_probs) if p)
    span_labels = [str(i) for i in range(span_lo, max_n)]
    span_actual = [_pct(span_counts.get(i, 0) / n_draws) if subset else 0.0 for i in range(span_lo, max_n)]
    span_theory = [_pct(span_probs[i]) for i in range(span_lo, max_n)]
    span_peak = max(range(span_lo, max_n), key=lambda i: span_probs[i])

    def actual_pct(count: int) -> float:
        return _pct(count / n_draws) if subset else 0.0

    best_oe = max(oe_rows, key=lambda item: item[1])
    best_bs = max(bs_rows, key=lambda item: item[1])
    best_zone = zone_rows[0] if zone_rows else ("—", 0.0, 0)
    peak_i = max(range(bins), key=lambda i: sum_theory[i])
    return {
        "charts": [
            {
                "id": "sum_hist",
                "title": "和值组合概率",
                "chart": _compare_chart(
                    sum_labels,
                    [actual_pct(c) for c in sum_actual],
                    [_pct(p) for p in sum_theory],
                ),
            },
            {"id": "span_hist", "title": "跨度组合概率", "chart": _compare_chart(span_labels, span_actual, span_theory)},
            {
                "id": "odd_even",
                "title": "奇偶组合概率",
                "chart": _compare_chart(
                    [label for label, _, _ in oe_rows],
                    [actual_pct(count) for _, _, count in oe_rows],
                    [_pct(p) for _, p, _ in oe_rows],
                ),
            },
            {
                "id": "big_small",
                "title": "大小组合概率",
                "chart": _compare_chart(
                    [label for label, _, _ in bs_rows],
                    [actual_pct(count) for _, _, count in bs_rows],
                    [_pct(p) for _, p, _ in bs_rows],
                ),
            },
            {
                "id": "zones",
                "title": "三区组合概率",
                "chart": _compare_chart(
                    [label for label, _, _ in zone_show],
                    [actual_pct(count) for _, _, count in zone_show],
                    [_pct(p) for _, p, _ in zone_show],
                ),
            },
        ],
        "tables": [
            {
                "title": "大小比",
                "columns": ["模式", "次数", "历史占比", "理论概率"],
                "rows": [
                    [label, count, f"{actual_pct(count):.2f}%", f"{_pct(p):.2f}%"]
                    for label, p, count in bs_rows
                ],
            },
            {
                "title": "摘要",
                "columns": ["指标", "值"],
                "rows": [
                    ["和值均值", round(float(np.mean(sums)), 2) if sums else "—"],
                    ["跨度均值", round(float(np.mean(spans)), 2) if spans else "—"],
                    ["大小分界", size_split],
                    ["理论最高奇偶比", f"{best_oe[0]} · {_pct(best_oe[1]):.2f}%"],
                    ["理论最高大小比", f"{best_bs[0]} · {_pct(best_bs[1]):.2f}%"],
                    ["理论最高三区比", f"{best_zone[0]} · {_pct(best_zone[1]):.2f}%"],
                    ["理论和值高峰", f"{sum_labels[peak_i]} · {_pct(sum_theory[peak_i]):.2f}%"],
                ],
            },
        ],
        "insights": [
            f"奇偶比 {best_oe[0]} 占全部主号组合 {_pct(best_oe[1]):.2f}%，本窗口历史占比 {actual_pct(best_oe[2]):.2f}%。",
            f"大小比 {best_bs[0]} 占 {_pct(best_bs[1]):.2f}%，三区比 {best_zone[0]} 占 {_pct(best_zone[1]):.2f}%。",
            f"和值理论高峰在 {sum_labels[peak_i]}，占全部组合 {_pct(sum_theory[peak_i]):.2f}%。",
            f"跨度理论高峰是 {span_peak}，占 {_pct(span_probs[span_peak]):.2f}%。",
        ],
    }


_POS_COLORS = ["#255A41", "#80C776", "#73B78E", "#EFB041", "#EC5B56", "#838280"]


def _position(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    k = m["main_count"]
    cols: list[list[int]] = [[] for _ in range(k)]
    for row in subset:
        nums = sorted(_ints(row, fields))
        for i, n in enumerate(nums):
            cols[i].append(n)
    tail = subset[-40:]
    datasets = []
    for i in range(k):
        datasets.append(
            {
                "label": f"第{i + 1}位",
                "data": cols[i][-40:],
                "borderColor": _POS_COLORS[i % len(_POS_COLORS)],
                "backgroundColor": "transparent",
                "tension": 0.15,
            }
        )
    means = [round(float(np.mean(c)), 2) if c else 0 for c in cols]
    theory_means = [round(v, 2) for v in theory.order_means(m["main_max"], k)]
    return {
        "charts": [
            {
                "id": "pos_line",
                "title": f"{m['main_label']}定位走势",
                "chart": _line([r["期号"][-3:] for r in tail], datasets),
            },
            {
                "id": "pos_mean",
                "title": "各位均值",
                "chart": _compare_chart(
                    [f"第{i + 1}位" for i in range(k)],
                    means,
                    theory_means,
                    "历史均值",
                    "理论均值",
                ),
            },
        ],
        "tables": [
            {
                "title": "定位摘要",
                "columns": ["位置", "最小", "历史均值", "理论均值", "最大"],
                "rows": [
                    [f"第{i + 1}位", min(c) if c else "—", means[i], theory_means[i], max(c) if c else "—"]
                    for i, c in enumerate(cols)
                ],
            }
        ],
        "insights": [
            f"样本 {len(subset)} 期。第 1 位是当期最小号，第 {k} 位是当期最大号。",
            "理论均值是 1 到号池最大号里无放回抽取时，该位置的期望，等于 位次×(最大号+1)÷(个数+1)。",
        ],
    }


def _gaps(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    k = m["main_count"]
    slots: list[Counter] = [Counter() for _ in range(k - 1)]
    all_gaps: Counter = Counter()
    for row in subset:
        nums = sorted(_ints(row, fields))
        for i, (a, b) in enumerate(zip(nums, nums[1:])):
            diff = b - a
            slots[i][diff] += 1
            all_gaps[diff] += 1
    means = []
    common = []
    for slot in slots:
        total = sum(slot.values())
        means.append(round(sum(d * c for d, c in slot.items()) / total, 2) if total else 0)
        common.append(slot.most_common(1)[0][0] if slot else "—")
    hi = max(all_gaps) if all_gaps else 1
    gap_labels = [str(i) for i in range(1, hi + 1)]
    theory_gap = round(theory.gap_mean(m["main_max"], k), 2)
    return {
        "charts": [
            {
                "id": "gap_mean",
                "title": "各位间距均值",
                "chart": _compare_chart(
                    [f"位距{i + 1}" for i in range(k - 1)],
                    means,
                    [theory_gap] * (k - 1),
                    "历史均值",
                    "理论均值",
                ),
            },
            {
                "id": "gap_hist",
                "title": "间距出现次数",
                "chart": _bar(gap_labels, [all_gaps.get(i, 0) for i in range(1, hi + 1)], "#80C776"),
            },
        ],
        "tables": [
            {
                "title": "分段间距",
                "columns": ["位置", "历史均值", "理论均值", "最常见"],
                "rows": [[f"第{i + 1}与{i + 2}位", means[i], theory_gap, common[i]] for i in range(k - 1)],
            }
        ],
        "insights": [
            "间距 1 就是连号。位距 1 是最小的两个号之差，往后依次是相邻位置之差。",
            f"各段间距的理论均值都是 {theory_gap}，等于 (最大号+1)÷(个数+1)。",
        ],
    }


def _neighbor(game, m, subset, all_rows, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    start = len(all_rows) - len(subset)
    prev = set(_ints(all_rows[start - 1], fields)) if start > 0 else None
    series: list[int] = []
    for row in subset:
        nums = set(_ints(row, fields))
        if prev is None:
            series.append(0)
        else:
            series.append(sum(1 for n in nums if n not in prev and (n - 1 in prev or n + 1 in prev)))
        prev = nums
    dist = Counter(series)
    hi = max(dist) if dist else 0
    labels = [str(i) for i in range(hi + 1)]
    tail_n = 40
    return {
        "charts": [
            {
                "id": "nb_line",
                "title": "每期邻号个数",
                "chart": _line(
                    [r["期号"][-3:] for r in subset[-tail_n:]],
                    [
                        {
                            "label": "邻号个数",
                            "data": series[-tail_n:],
                            "borderColor": "#255A41",
                            "backgroundColor": "transparent",
                            "tension": 0.15,
                        }
                    ],
                ),
            },
            {
                "id": "nb_dist",
                "title": "邻号个数分布",
                "chart": _bar(labels, [dist.get(i, 0) for i in range(hi + 1)], "#73B78E"),
            },
        ],
        "tables": [
            {
                "title": "占比",
                "columns": ["邻号个数", "期数"],
                "rows": [[i, dist.get(i, 0)] for i in range(hi + 1)],
            }
        ],
        "insights": [
            f"平均每期 {float(np.mean(series)):.2f} 个邻号。" if series else "",
            "邻号指本期号码贴着上期（±1），且本身不是上期重号。",
        ],
    }


def _amplitude(game, m, subset, all_rows, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    start = len(all_rows) - len(subset)

    def row_sum(row: dict[str, str]) -> int:
        return sum(_ints(row, fields))

    prev = row_sum(all_rows[start - 1]) if start > 0 else None
    amps: list[int] = []
    amp_issues: list[str] = []
    tails: Counter = Counter()
    for row in subset:
        total = row_sum(row)
        tails[total % 10] += 1
        if prev is not None:
            amps.append(abs(total - prev))
            amp_issues.append(row["期号"])
        prev = total
    if amps:
        counts, edges = np.histogram(amps, bins=10)
        bin_labels = [f"{int(edges[i])}-{int(edges[i + 1])}" for i in range(len(counts))]
        bin_values = [int(x) for x in counts]
    else:
        bin_labels, bin_values = [], []
    tail_n = 40
    return {
        "charts": [
            {
                "id": "amp_line",
                "title": "和值振幅",
                "chart": _line(
                    [x[-3:] for x in amp_issues[-tail_n:]],
                    [
                        {
                            "label": "振幅",
                            "data": amps[-tail_n:],
                            "borderColor": "#255A41",
                            "backgroundColor": "transparent",
                            "tension": 0.15,
                        }
                    ],
                ),
            },
            {
                "id": "amp_hist",
                "title": "振幅分布",
                "chart": _bar(bin_labels, bin_values, "#EFB041"),
            },
            {
                "id": "sum_tail",
                "title": "和尾组合概率",
                "chart": _dist_compare(
                    [tails.get(i, 0) for i in range(10)],
                    theory.sum_mod_probs(m["main_max"], m["main_count"]),
                ),
            },
        ],
        "tables": [
            {
                "title": "摘要",
                "columns": ["指标", "值"],
                "rows": [
                    ["振幅均值", round(float(np.mean(amps)), 2) if amps else "—"],
                    ["振幅最大", max(amps) if amps else "—"],
                    ["最常见和尾", tails.most_common(1)[0][0] if tails else "—"],
                ],
            }
        ],
        "insights": [
            "振幅是相邻两期主号和值之差的绝对值。和尾是和值的个位，理论概率由全部组合的和值分布推出。",
        ],
    }


def _run_lengths(rows: list[dict[str, str]], fields: list[str], max_n: int) -> tuple[dict[int, int], dict[int, int]]:
    run = {n: 0 for n in range(1, max_n + 1)}
    longest = {n: 0 for n in range(1, max_n + 1)}
    for row in rows:
        hit = set(_ints(row, fields))
        for n in range(1, max_n + 1):
            if n in hit:
                run[n] += 1
                if run[n] > longest[n]:
                    longest[n] = run[n]
            else:
                run[n] = 0
    return run, longest


def _streak(game, m, subset, all_rows, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    max_n = m["main_max"]
    current, _ = _run_lengths(all_rows, fields, max_n)
    _, longest = _run_lengths(subset, fields, max_n)
    labels = [f"{n:02d}" for n in range(1, max_n + 1)]
    cur_vals = [current[n] for n in range(1, max_n + 1)]
    max_vals = [longest[n] for n in range(1, max_n + 1)]
    hot = sorted(range(1, max_n + 1), key=lambda n: (-current[n], n))
    keeping = [n for n in hot if current[n] >= 2]
    shown = ", ".join(f"{n:02d}×{current[n]}" for n in keeping[:8]) or "无"
    return {
        "charts": [
            {"id": "streak_now", "title": "当前连出", "chart": _bar(labels, cur_vals)},
            {"id": "streak_max", "title": "窗口内最长连出", "chart": _bar(labels, max_vals, "#EC5B56")},
        ],
        "tables": [
            {
                "title": "当前连出 Top10",
                "columns": ["号码", "当前", "窗口最长"],
                "rows": [[f"{n:02d}", current[n], longest[n]] for n in hot[:10]],
            }
        ],
        "insights": [
            f"当前连出达到 2 期及以上：{shown}。",
            "当前连出按全部历史算到最新一期；最长连出只统计所选窗口。",
        ],
    }


def _repeat(game, m, subset, all_rows, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    start = len(all_rows) - len(subset)
    prev = set(_ints(all_rows[start - 1], fields)) if start > 0 else None
    series: list[int] = []
    issues: list[str] = []
    hits: Counter = Counter()
    for row in subset:
        nums = set(_ints(row, fields))
        if prev is not None:
            inter = nums & prev
            series.append(len(inter))
            issues.append(row["期号"])
            hits.update(inter)
        prev = nums
    hi = max(series) if series else 0
    dist = Counter(series)
    top = hits.most_common(10)
    tail_n = 40
    return {
        "charts": [
            {
                "id": "repeat_line",
                "title": "每期重号个数",
                "chart": _line(
                    [x[-3:] for x in issues[-tail_n:]],
                    [
                        {
                            "label": "重号个数",
                            "data": series[-tail_n:],
                            "borderColor": "#255A41",
                            "backgroundColor": "transparent",
                            "tension": 0.15,
                        }
                    ],
                ),
            },
            {
                "id": "repeat_dist",
                "title": "重号个数组合概率",
                "chart": _dist_compare(
                    [dist.get(i, 0) for i in range(m["main_count"] + 1)],
                    theory.repeat_probs(m["main_max"], m["main_count"]),
                ),
            },
        ],
        "tables": [
            {
                "title": "最常成为重号",
                "columns": ["号码", "次数"],
                "rows": [[f"{n:02d}", c] for n, c in top],
            }
        ],
        "insights": [
            f"平均每期 {float(np.mean(series)):.2f} 个重号。" if series else "",
            f"均匀抽取时期望重号个数是 {m['main_count'] ** 2 / m['main_max']:.2f}。理论概率与上一期开出哪几个号无关。",
            "重号个数是本期与上一期主号相同的个数。",
        ],
    }


def _slant(game, m, subset, all_rows, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    sets = [set(_ints(row, fields)) for row in all_rows]
    start = len(all_rows) - len(subset)
    series: list[int] = []
    issues: list[str] = []
    for i in range(start, len(all_rows)):
        if i < 2:
            continue
        base = sets[i - 2]
        nums = sets[i]
        series.append(sum(1 for n in nums if n not in base and (n - 1 in base or n + 1 in base)))
        issues.append(all_rows[i]["期号"])
    hi = max(series) if series else 0
    dist = Counter(series)
    tail_n = 40
    return {
        "charts": [
            {
                "id": "slant_line",
                "title": "每期斜连个数",
                "chart": _line(
                    [x[-3:] for x in issues[-tail_n:]],
                    [
                        {
                            "label": "斜连个数",
                            "data": series[-tail_n:],
                            "borderColor": "#255A41",
                            "backgroundColor": "transparent",
                            "tension": 0.15,
                        }
                    ],
                ),
            },
            {
                "id": "slant_dist",
                "title": "斜连个数分布",
                "chart": _bar([str(i) for i in range(hi + 1)], [dist.get(i, 0) for i in range(hi + 1)], "#EFB041"),
            },
        ],
        "tables": [
            {
                "title": "占比",
                "columns": ["斜连个数", "期数"],
                "rows": [[i, dist.get(i, 0)] for i in range(hi + 1)],
            }
        ],
        "insights": [
            f"平均每期 {float(np.mean(series)):.2f} 个斜连号。" if series else "",
            "斜连号贴着上上期的开奖号（±1），且本身不是上上期那个号。",
        ],
    }


def _same_tail(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    groups: list[int] = []
    issues: list[str] = []
    pair_tails: Counter = Counter()
    for row in subset:
        tails = Counter(n % 10 for n in _ints(row, fields))
        groups.append(sum(1 for c in tails.values() if c >= 2))
        issues.append(row["期号"])
        for tail, count in tails.items():
            if count >= 2:
                pair_tails[tail] += 1
    dist = Counter(groups)
    tail_theory = theory.same_tail_probs(m["main_max"], m["main_count"])
    tail_n = 40
    return {
        "charts": [
            {
                "id": "tail_line",
                "title": "每期同尾组数",
                "chart": _line(
                    [x[-3:] for x in issues[-tail_n:]],
                    [
                        {
                            "label": "同尾组数",
                            "data": groups[-tail_n:],
                            "borderColor": "#255A41",
                            "backgroundColor": "transparent",
                            "tension": 0.15,
                        }
                    ],
                ),
            },
            {
                "id": "tail_pair",
                "title": "各尾成对次数",
                "chart": _bar([str(i) for i in range(10)], [pair_tails.get(i, 0) for i in range(10)], "#80C776"),
            },
            {
                "id": "tail_groups",
                "title": "同尾组数组合概率",
                "chart": _dist_compare([dist.get(i, 0) for i in range(len(tail_theory))], tail_theory),
            },
        ],
        "tables": [
            {
                "title": "同尾组数",
                "columns": ["组数", "期数", "历史占比", "理论概率"],
                "rows": [
                    [
                        i,
                        dist.get(i, 0),
                        f"{_pct(dist.get(i, 0) / len(subset)):.2f}%" if subset else "0.00%",
                        f"{_pct(p):.2f}%",
                    ]
                    for i, p in enumerate(tail_theory)
                ],
            }
        ],
        "insights": [
            f"平均每期 {float(np.mean(groups)):.2f} 组同尾。" if groups else "",
            f"一组同尾都没有的组合占 {_pct(tail_theory[0]):.2f}%。",
            "同一期里某个个位至少出现两次，计为一组同尾。",
        ],
    }


def _recent_line(issues: list[str], series: list[dict], title: str, chart_id: str) -> dict:
    tail = 40
    return {
        "id": chart_id,
        "title": title,
        "chart": _line([x[-3:] for x in issues[-tail:]], [{**ds, "data": ds["data"][-tail:]} for ds in series]),
    }


def _parity(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    split = m["size_split"]
    odds: list[int] = []
    bigs: list[int] = []
    issues: list[str] = []
    for row in subset:
        nums = _ints(row, fields)
        odds.append(sum(1 for n in nums if n % 2))
        bigs.append(sum(1 for n in nums if n >= split))
        issues.append(row["期号"])
    line = lambda data, label, color: {
        "label": label,
        "data": data,
        "borderColor": color,
        "backgroundColor": "transparent",
        "tension": 0.15,
    }
    return {
        "charts": [
            _recent_line(issues, [line(odds, "奇数个数", "#255A41")], "奇数个数", "odd_line"),
            _recent_line(issues, [line(bigs, "大号个数", "#EFB041")], "大号个数", "big_line"),
        ],
        "tables": [
            {
                "title": "摘要",
                "columns": ["指标", "值"],
                "rows": [
                    ["奇数均值", round(float(np.mean(odds)), 2) if odds else "—"],
                    ["大号均值", round(float(np.mean(bigs)), 2) if bigs else "—"],
                    ["大小分界", split],
                ],
            }
        ],
        "insights": [
            f"大于等于 {split} 算大号。图上是最近 40 期，均值按整个窗口计算。",
        ],
    }


def _zone_trend(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    zones = m["zones"]
    names = ["一区", "二区", "三区"]
    colors = ["#255A41", "#80C776", "#EFB041"]
    series = [[] for _ in zones]
    issues: list[str] = []
    for row in subset:
        nums = _ints(row, fields)
        issues.append(row["期号"])
        for i, (lo, hi) in enumerate(zones):
            series[i].append(sum(1 for n in nums if lo <= n <= hi))
    datasets = [
        {
            "label": names[i],
            "data": series[i],
            "borderColor": colors[i],
            "backgroundColor": "transparent",
            "tension": 0.15,
        }
        for i in range(len(zones))
    ]
    return {
        "charts": [
            _recent_line(issues, datasets, "三区个数", "zone_line"),
            {
                "id": "zone_mean",
                "title": "各区均值",
                "chart": _bar(
                    names[: len(zones)],
                    [round(float(np.mean(s)), 2) if s else 0 for s in series],
                    "#73B78E",
                ),
            },
        ],
        "tables": [
            {
                "title": "区段",
                "columns": ["区", "号码", "均值"],
                "rows": [
                    [names[i], f"{lo:02d}-{hi:02d}", round(float(np.mean(series[i])), 2) if series[i] else "—"]
                    for i, (lo, hi) in enumerate(zones)
                ],
            }
        ],
        "insights": ["三区个数加起来等于当期主号个数。图上保留最近 40 期。"],
    }


def _skip_repeat(game, m, subset, all_rows, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    sets = [set(_ints(row, fields)) for row in all_rows]
    start = len(all_rows) - len(subset)
    series: list[int] = []
    issues: list[str] = []
    hits: Counter = Counter()
    for i in range(start, len(all_rows)):
        if i < 2:
            continue
        inter = sets[i] & sets[i - 2]
        series.append(len(inter))
        issues.append(all_rows[i]["期号"])
        hits.update(inter)
    hi = max(series) if series else 0
    dist = Counter(series)
    return {
        "charts": [
            _recent_line(
                issues,
                [
                    {
                        "label": "隔期重号",
                        "data": series,
                        "borderColor": "#255A41",
                        "backgroundColor": "transparent",
                        "tension": 0.15,
                    }
                ],
                "每期隔期重号个数",
                "skip_line",
            ),
            {
                "id": "skip_dist",
                "title": "隔期重号组合概率",
                "chart": _dist_compare(
                    [dist.get(i, 0) for i in range(m["main_count"] + 1)],
                    theory.repeat_probs(m["main_max"], m["main_count"]),
                ),
            },
        ],
        "tables": [
            {
                "title": "最常隔期再出",
                "columns": ["号码", "次数"],
                "rows": [[f"{n:02d}", c] for n, c in hits.most_common(10)],
            }
        ],
        "insights": [
            f"平均每期 {float(np.mean(series)):.2f} 个隔期重号。" if series else "",
            "隔期重号是本期与上上期相同的主号，不是邻号。和上期重号用的是同一个超几何分布。",
        ],
    }


def _special_trend(game, m, subset, all_rows, _w) -> dict[str, Any]:
    fields = m["special_fields"]
    k = m["special_count"]
    names = [m["special_label"]] if k == 1 else ["较小", "较大"]
    colors = ["#255A41", "#80C776"]
    cols: list[list[int]] = [[] for _ in range(k)]
    issues: list[str] = []
    start = len(all_rows) - len(subset)
    prev = set(_ints(all_rows[start - 1], fields)) if start > 0 else None
    repeats: list[int] = []
    repeat_issues: list[str] = []
    for row in subset:
        nums = sorted(_ints(row, fields))
        issues.append(row["期号"])
        for i, n in enumerate(nums):
            cols[i].append(n)
        cur = set(nums)
        if prev is not None:
            repeats.append(len(cur & prev))
            repeat_issues.append(row["期号"])
        prev = cur
    hi = max(repeats) if repeats else 0
    dist = Counter(repeats)
    datasets = [
        {
            "label": names[i],
            "data": cols[i],
            "borderColor": colors[i % len(colors)],
            "backgroundColor": "transparent",
            "tension": 0.15,
        }
        for i in range(k)
    ]
    return {
        "charts": [
            _recent_line(issues, datasets, f"{m['special_label']}号码", "sp_path"),
            {
                "id": "sp_repeat_dist",
                "title": f"{m['special_label']}重号个数",
                "chart": _bar([str(i) for i in range(hi + 1)], [dist.get(i, 0) for i in range(hi + 1)], "#EFB041"),
            },
        ],
        "tables": [
            {
                "title": "摘要",
                "columns": ["指标", "值"],
                "rows": [
                    ["平均重号个数", round(float(np.mean(repeats)), 2) if repeats else "—"],
                    ["有重号的期数", sum(1 for x in repeats if x)],
                    ["计入期数", len(repeats)],
                ],
            }
        ],
        "insights": [
            "后区按从小到大分成较小、较大。" if k > 1 else f"{m['special_label']}每期一个号。",
            "重号个数是本期特别号与上一期相同的个数。",
        ],
    }


def _consecutive(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    consec_flags, repeat_flags, consec_count = [], [], []
    prev = None
    for row in subset:
        nums = sorted(_ints(row, fields))
        cset = set(nums)
        pairs = sum(1 for a, b in zip(nums, nums[1:]) if b - a == 1)
        consec_count.append(pairs)
        consec_flags.append(1 if pairs else 0)
        repeat_flags.append(1 if prev and (cset & prev) else 0)
        prev = cset
    labels = [r["期号"][-3:] for r in subset[-40:]]
    bond = theory.bond_probs(m["main_max"], m["main_count"])
    bond_counts = [consec_count.count(i) for i in range(m["main_count"])]
    return {
        "charts": [
            {
                "id": "consec_line",
                "title": "近窗连号组数 / 是否重号（多维）",
                "chart": _line(
                    labels,
                    [
                        {
                            "label": "连号组数",
                            "data": consec_count[-40:],
                            "borderColor": "#255A41",
                            "tension": 0.2,
                        },
                        {
                            "label": "有重号",
                            "data": repeat_flags[-40:],
                            "borderColor": "#EC5B56",
                            "tension": 0.2,
                        },
                    ],
                ),
            },
            {
                "id": "bond_dist",
                "title": "连号组数组合概率",
                "chart": _dist_compare(bond_counts, bond),
            },
        ],
        "tables": [
            {
                "title": "占比",
                "columns": ["指标", "值"],
                "rows": [
                    ["含连号期占比", round(sum(consec_flags) / max(len(consec_flags), 1), 4)],
                    ["与上期重号占比", round(sum(repeat_flags) / max(len(repeat_flags), 1), 4)],
                    ["平均连号组数", round(float(np.mean(consec_count)), 3) if consec_count else "—"],
                    ["理论含连号", f"{_pct(1 - bond[0]):.2f}%"],
                ],
            }
        ],
        "insights": [
            "连号组数=相邻号码对的数量；重号=与上一期主号交集非空。",
            f"均匀抽取时，一组连号都没有的组合占 {_pct(bond[0]):.2f}%。",
        ],
    }


def _cooccur(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    pairs: Counter[tuple[int, int]] = Counter()
    for row in subset:
        nums = sorted(_ints(row, fields))
        for a, b in combinations(nums, 2):
            pairs[(a, b)] += 1
    top = pairs.most_common(20)
    expect = round(len(subset) * theory.pair_rate(m["main_max"], m["main_count"]), 2)
    return {
        "charts": [
            {
                "id": "pair_bar",
                "title": "高频号码对",
                "chart": _bar([f"{a:02d}-{b:02d}" for (a, b), _ in top], [c for _, c in top], "#255A41"),
            }
        ],
        "tables": [
            {
                "title": "Top20 共现",
                "columns": ["号码对", "次数", "理论次数"],
                "rows": [[f"{a:02d}-{b:02d}", c, expect] for (a, b), c in top],
            }
        ],
        "insights": [
            f"共统计 {sum(pairs.values())} 个号码对出现事件。任意一对的理论次数都是 {expect}，高出很多仍可能是样本波动。",
        ],
    }


def _ac_value(nums: list[int]) -> int:
    diffs = {abs(a - b) for a, b in combinations(nums, 2)}
    return len(diffs) - (len(nums) - 1)


def _prime_ac(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    k = m["main_count"]
    max_n = m["main_max"]
    pq, acs = Counter(), Counter()
    for row in subset:
        nums = _ints(row, fields)
        p = sum(1 for n in nums if n in PRIMES)
        pq[f"{p}:{k - p}"] += 1
        acs[_ac_value(sorted(nums))] += 1
    prime_pool = sum(1 for n in range(1, max_n + 1) if n in PRIMES)
    prime_rows = _ratio_rows(prime_pool, max_n - prime_pool, k, pq)
    ac_prob = theory.ac_probs(max_n, k)
    n_draws = len(subset) or 1
    return {
        "charts": [
            {
                "id": "prime",
                "title": "质合组合概率",
                "chart": _compare_chart(
                    [label for label, _, _ in prime_rows],
                    [_pct(count / n_draws) if subset else 0.0 for _, _, count in prime_rows],
                    [_pct(p) for _, p, _ in prime_rows],
                ),
            },
            {
                "id": "ac",
                "title": "AC 值组合概率",
                "chart": _dist_compare([acs.get(i, 0) for i in range(len(ac_prob))], ac_prob),
            },
        ],
        "tables": [
            {
                "title": "质合比",
                "columns": ["质:合", "次数", "历史占比", "理论概率"],
                "rows": [
                    [label, count, f"{_pct(count / n_draws) if subset else 0:.2f}%", f"{_pct(p):.2f}%"]
                    for label, p, count in prime_rows
                ],
            },
            {
                "title": "AC 值",
                "columns": ["AC", "次数", "历史占比", "理论概率"],
                "rows": [
                    [
                        i,
                        acs.get(i, 0),
                        f"{_pct(acs.get(i, 0) / n_draws) if subset else 0:.2f}%",
                        f"{_pct(p):.2f}%",
                    ]
                    for i, p in enumerate(ac_prob)
                ],
            },
        ],
        "insights": [
            f"号池里有 {prime_pool} 个质数。AC 值是不同正差值的个数减去 {k - 1}，理论分布按全部组合数清点。",
        ],
    }


def _tail_road(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["main_fields"]
    max_n = m["main_max"]
    k = m["main_count"]
    tails, roads = Counter(), Counter()
    road_pat: Counter = Counter()
    for row in subset:
        nums = _ints(row, fields)
        bucket = [0, 0, 0]
        for n in nums:
            tails[n % 10] += 1
            roads[n % 3] += 1
            bucket[n % 3] += 1
        road_pat[":".join(map(str, bucket))] += 1
    draws = len(subset)
    tail_pool = theory.tail_sizes(max_n)
    road_pool = theory.road_sizes(max_n)
    tail_expect = [round(draws * k * size / max_n, 2) for size in tail_pool]
    road_expect = [round(draws * k * size / max_n, 2) for size in road_pool]
    patterns = [item for item in theory.composition_probs(road_pool, k) if item[1] >= 0.01 or road_pat.get(item[0])]
    patterns = patterns[:18]
    n_draws = draws or 1
    return {
        "charts": [
            {
                "id": "tails",
                "title": "尾数次数",
                "chart": _compare_chart(
                    [str(i) for i in range(10)],
                    [tails.get(i, 0) for i in range(10)],
                    tail_expect,
                    "历史次数",
                    "理论次数",
                ),
            },
            {
                "id": "roads",
                "title": "012 路次数",
                "chart": _compare_chart(
                    ["0路", "1路", "2路"],
                    [roads.get(i, 0) for i in range(3)],
                    road_expect,
                    "历史次数",
                    "理论次数",
                ),
            },
            {
                "id": "road_pat",
                "title": "012 路比组合概率",
                "chart": _compare_chart(
                    [label for label, _ in patterns],
                    [_pct(road_pat.get(label, 0) / n_draws) if subset else 0.0 for label, _ in patterns],
                    [_pct(p) for _, p in patterns],
                ),
            },
        ],
        "tables": [
            {
                "title": "尾数",
                "columns": ["尾数", "号池个数", "历史次数", "理论次数"],
                "rows": [[i, tail_pool[i], tails.get(i, 0), tail_expect[i]] for i in range(10)],
            },
            {
                "title": "012路",
                "columns": ["路", "号池个数", "历史次数", "理论次数"],
                "rows": [[f"{i}路", road_pool[i], roads.get(i, 0), road_expect[i]] for i in range(3)],
            },
        ],
        "insights": [
            "012 路 = 号码对 3 取模。路比 2:2:2 表示三路各有这么多个号。尾数理论次数按号池里该尾有几个号来摊。",
        ],
    }


def _special(game, m, subset, _all, _w) -> dict[str, Any]:
    fields = m["special_fields"]
    max_n = m["special_max"]
    counts = Counter()
    for row in subset:
        counts.update(_ints(row, fields))
    labels = [f"{i:02d}" for i in range(1, max_n + 1)]
    values = [counts.get(i, 0) for i in range(1, max_n + 1)]
    expect = round(len(subset) * m["special_count"] / max_n, 2) if max_n else 0
    # omission for special using subset end / all rows
    last_seen = {n: None for n in range(1, max_n + 1)}
    for idx, row in enumerate(_all):
        for n in _ints(row, fields):
            last_seen[n] = idx
    total = len(_all)
    omit = [
        {"num": f"{n:02d}", "current": (total - 1 - last_seen[n]) if last_seen[n] is not None else total}
        for n in range(1, max_n + 1)
    ]
    omit_sorted = sorted(omit, key=lambda x: -x["current"])
    return {
        "charts": [
            {
                "id": "sp_freq",
                "title": f"{m['special_label']}频率",
                "chart": _compare_chart(labels, values, [expect] * max_n, "历史次数", "理论次数"),
            },
            {
                "id": "sp_omit",
                "title": f"{m['special_label']}当前遗漏",
                "chart": _bar([x["num"] for x in omit], [x["current"] for x in omit], "#EFB041"),
            },
        ],
        "tables": [
            {
                "title": "遗漏 Top10",
                "columns": ["号码", "当前遗漏"],
                "rows": [[x["num"], x["current"]] for x in omit_sorted[:10]],
            }
        ],
        "insights": [
            f"{m['special_label']}单独统计。每个号的理论次数是 期数×每期个数÷号池，这里是 {expect}。",
        ],
    }


def _chi2(rows, fields, max_n) -> dict[str, Any]:
    counts = np.zeros(max_n, dtype=float)
    for row in rows:
        for n in _ints(row, fields):
            counts[n - 1] += 1
    expected = counts.sum() / max_n if max_n else 0
    if expected <= 0:
        return {"stat": None, "df": max_n - 1, "p_approx": None}
    stat = float(np.sum((counts - expected) ** 2 / expected))
    df = max_n - 1
    z = ((stat / df) ** (1 / 3) - (1 - 2 / (9 * df))) / math.sqrt(2 / (9 * df))
    p = float(0.5 * (1.0 - math.erf(z / math.sqrt(2.0))))
    return {
        "stat": round(stat, 3),
        "df": df,
        "p_approx": round(p, 4),
        "expected": round(float(expected), 2),
        "counts": counts.tolist(),
    }


def _randomness(game, m, subset, _all, _w) -> dict[str, Any]:
    main = _chi2(subset, m["main_fields"], m["main_max"])
    special = _chi2(subset, m["special_fields"], m["special_max"])
    labels = [f"{i:02d}" for i in range(1, m["main_max"] + 1)]
    expected = [main["expected"]] * m["main_max"] if main.get("expected") else []
    prizes = theory.prize_table(game)
    jackpot = prizes[0]["prob"] if prizes else 0.0
    return {
        "charts": [
            {
                "id": "chi_counts",
                "title": f"{m['main_label']}实际次数 vs 均匀期望",
                "chart": {
                    "type": "bar",
                    "labels": labels,
                    "datasets": [
                        {
                            "label": "实际",
                            "data": [int(x) for x in (main.get("counts") or [])],
                            "backgroundColor": "#255A41",
                        },
                        {
                            "label": "期望",
                            "data": expected,
                            "backgroundColor": "#DAF0E7",
                        },
                    ],
                },
            }
        ],
        "tables": [
            {
                "title": "检验结果",
                "columns": ["区域", "χ²", "df", "p≈", "期望次数"],
                "rows": [
                    [m["main_label"], main.get("stat"), main.get("df"), main.get("p_approx"), main.get("expected")],
                    [m["special_label"], special.get("stat"), special.get("df"), special.get("p_approx"), special.get("expected")],
                ],
            },
            {
                "title": "奖级组合概率",
                "columns": ["奖级", "中法", "大约"],
                "rows": [[row["name"], row["match"], row["one_in"]] for row in prizes],
            },
            {
                "title": "一等奖至少中过一次",
                "columns": ["把握", "所需注数"],
                "rows": theory.saliu_rows(jackpot),
            },
        ],
        "insights": [
            "p 值较小表示该窗口内频率偏离均匀；随机序列的有限样本也会出现偏离。",
            f"一等奖约 {prizes[0]['one_in']}。把握是萨柳公式：单注概率不变时，买这么多注，至少中过一次的机会达到该比例。",
        ],
    }


def _backtest(game, m, subset, all_rows, window_id) -> dict[str, Any]:
    # Backtest needs long history; use all_rows but note window for lookback context
    # For "window" on backtest: use subset as evaluation universe if large enough, else all
    data_rows = subset if len(subset) > 600 else all_rows
    warmup = 500 if len(data_rows) > 600 else max(100, len(data_rows) // 3)
    result = run_backtest(game, data_rows, warmup=warmup, lookback=100)
    if not result.get("ok"):
        return {
            "charts": [],
            "tables": [{"title": "回测", "columns": ["说明"], "rows": [[result.get("message", "失败")]]}],
            "insights": [result.get("message", "")],
        }
    comp = result["comparison"]
    return {
        "charts": [
            {
                "id": "bt_avg",
                "title": "策略平均命中球数",
                "chart": _bar([x["label"] for x in comp], [x["avg_hit"] for x in comp], "#255A41"),
            },
            {
                "id": "bt_vs",
                "title": "相对随机差值",
                "chart": _bar(
                    [x["label"] for x in comp],
                    [x["vs_random"] for x in comp],
                    "#80C776",
                ),
            },
        ],
        "tables": [
            {
                "title": "对照表",
                "columns": ["策略", "平均命中", "相对随机", "≥3 命中率"],
                "rows": [[x["label"], x["avg_hit"], x["vs_random"], x["hit_ge_3_rate"]] for x in comp],
            }
        ],
        "insights": [
            f"热身 {result['warmup']} 期，回测池 {result['pool']}。",
            result.get("note", ""),
            "若热号/冷号/遗漏与随机接近，说明这些主流启发式没有稳定优势。",
        ],
    }
