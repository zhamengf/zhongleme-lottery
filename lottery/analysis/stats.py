"""Descriptive statistics for SSQ / DLT history."""

from __future__ import annotations

import math
from collections import Counter
from itertools import combinations
from typing import Any

import numpy as np

from .game_meta import meta


def _ints(row: dict[str, str], fields: list[str]) -> list[int]:
    return [int(row[f]) for f in fields]


def _window_rows(rows: list[dict[str, str]], n: int | None) -> list[dict[str, str]]:
    if n is None or n >= len(rows):
        return rows
    return rows[-n:]


def frequency_block(
    rows: list[dict[str, str]],
    fields: list[str],
    max_n: int,
    windows: list[int | None],
) -> dict[str, Any]:
    out: dict[str, Any] = {}
    for w in windows:
        key = "all" if w is None else f"last_{w}"
        subset = _window_rows(rows, w)
        counts = Counter()
        for row in subset:
            counts.update(_ints(row, fields))
        total_draws = len(subset)
        items = []
        for num in range(1, max_n + 1):
            c = counts.get(num, 0)
            items.append(
                {
                    "num": f"{num:02d}",
                    "count": c,
                    "freq": round(c / total_draws, 4) if total_draws else 0.0,
                }
            )
        items_sorted = sorted(items, key=lambda x: (-x["count"], x["num"]))
        hot = items_sorted[:5]
        cold = sorted(items, key=lambda x: (x["count"], x["num"]))[:5]
        out[key] = {
            "draws": total_draws,
            "counts": items,
            "hot": hot,
            "cold": cold,
        }
    return out


def omission_block(
    rows: list[dict[str, str]],
    fields: list[str],
    max_n: int,
) -> dict[str, Any]:
    last_seen = {n: None for n in range(1, max_n + 1)}
    gaps: dict[int, list[int]] = {n: [] for n in range(1, max_n + 1)}
    prev_idx = {n: None for n in range(1, max_n + 1)}

    for idx, row in enumerate(rows):
        hit = set(_ints(row, fields))
        for n in range(1, max_n + 1):
            if n in hit:
                if prev_idx[n] is not None:
                    gaps[n].append(idx - prev_idx[n] - 1)
                prev_idx[n] = idx
                last_seen[n] = idx

    total = len(rows)
    items = []
    for n in range(1, max_n + 1):
        cur = total - 1 - last_seen[n] if last_seen[n] is not None else total
        g = gaps[n]
        items.append(
            {
                "num": f"{n:02d}",
                "current": int(cur),
                "avg": round(float(np.mean(g)), 2) if g else None,
                "max": int(max(g)) if g else None,
            }
        )
    return {
        "items": items,
        "top_current": sorted(items, key=lambda x: -x["current"])[:10],
    }


def shape_block(
    rows: list[dict[str, str]],
    fields: list[str],
    size_split: int,
    zones: list[tuple[int, int]],
) -> dict[str, Any]:
    sums: list[int] = []
    spans: list[int] = []
    odd_even: Counter[str] = Counter()
    big_small: Counter[str] = Counter()
    zone_pat: Counter[str] = Counter()
    consec = 0
    repeat = 0

    prev: set[int] | None = None
    for row in rows:
        nums = sorted(_ints(row, fields))
        s = set(nums)
        sums.append(sum(nums))
        spans.append(nums[-1] - nums[0])
        odd = sum(1 for n in nums if n % 2)
        even = len(nums) - odd
        odd_even[f"{odd}:{even}"] += 1
        big = sum(1 for n in nums if n >= size_split)
        small = len(nums) - big
        big_small[f"{big}:{small}"] += 1
        zcounts = []
        for a, b in zones:
            zcounts.append(sum(1 for n in nums if a <= n <= b))
        zone_pat[":".join(str(x) for x in zcounts)] += 1
        if any(b - a == 1 for a, b in zip(nums, nums[1:])):
            consec += 1
        if prev is not None and s & prev:
            repeat += 1
        prev = s

    n = len(rows) or 1
    return {
        "sum": {
            "mean": round(float(np.mean(sums)), 2) if sums else None,
            "min": int(min(sums)) if sums else None,
            "max": int(max(sums)) if sums else None,
            "hist": _hist(sums, bins=12),
        },
        "span": {
            "mean": round(float(np.mean(spans)), 2) if spans else None,
            "min": int(min(spans)) if spans else None,
            "max": int(max(spans)) if spans else None,
            "hist": _hist(spans, bins=10),
        },
        "odd_even": _counter_pct(odd_even, n),
        "big_small": _counter_pct(big_small, n),
        "zones": _counter_pct(zone_pat, n),
        "consecutive_rate": round(consec / n, 4),
        "repeat_prev_rate": round(repeat / max(n - 1, 1), 4),
    }


def _hist(values: list[int], bins: int) -> list[dict[str, Any]]:
    if not values:
        return []
    counts, edges = np.histogram(values, bins=bins)
    out = []
    for i, c in enumerate(counts):
        out.append(
            {
                "from": int(edges[i]),
                "to": int(edges[i + 1]),
                "label": f"{int(edges[i])}-{int(edges[i + 1])}",
                "count": int(c),
            }
        )
    return out


def _counter_pct(counter: Counter[str], n: int) -> list[dict[str, Any]]:
    items = [{"pattern": k, "count": v, "pct": round(v / n, 4)} for k, v in counter.items()]
    return sorted(items, key=lambda x: -x["count"])[:12]


def cooccur_block(
    rows: list[dict[str, str]],
    fields: list[str],
    top_n: int = 15,
) -> list[dict[str, Any]]:
    pairs: Counter[tuple[int, int]] = Counter()
    for row in rows:
        nums = sorted(_ints(row, fields))
        for a, b in combinations(nums, 2):
            pairs[(a, b)] += 1
    return [
        {"pair": f"{a:02d}-{b:02d}", "count": c}
        for (a, b), c in pairs.most_common(top_n)
    ]


def chi_square_uniform(
    rows: list[dict[str, str]],
    fields: list[str],
    max_n: int,
) -> dict[str, Any]:
    counts = np.zeros(max_n, dtype=float)
    for row in rows:
        for n in _ints(row, fields):
            counts[n - 1] += 1
    expected = counts.sum() / max_n if max_n else 0
    if expected <= 0:
        return {"stat": None, "df": max_n - 1, "note": "insufficient data"}
    stat = float(np.sum((counts - expected) ** 2 / expected))
    # rough p-value via survival of chi2; avoid scipy dependency
    df = max_n - 1
    # Wilson-Hilferty approximation for chi-square CDF
    p = _chi2_sf(stat, df)
    return {
        "stat": round(stat, 3),
        "df": df,
        "p_approx": round(p, 4),
        "expected_per_num": round(float(expected), 2),
        "note": "p 较小通常表示偏离均匀；彩票长期仍应接近均匀，勿过度解读",
    }


def _chi2_sf(x: float, df: int) -> float:
    """Approximate upper-tail probability for chi-square."""
    if df <= 0:
        return 1.0
    # Wilson–Hilferty: ((x/df)^(1/3) - (1 - 2/(9df))) / sqrt(2/(9df)) ~ N(0,1)
    z = ((x / df) ** (1 / 3) - (1 - 2 / (9 * df))) / math.sqrt(2 / (9 * df))
    return float(0.5 * (1.0 - math.erf(z / math.sqrt(2.0))))


def compute_stats(game: str, rows: list[dict[str, str]]) -> dict[str, Any]:
    m = meta(game)
    windows: list[int | None] = [None, 30, 50, 100]
    main = frequency_block(rows, m["main_fields"], m["main_max"], windows)
    special = frequency_block(rows, m["special_fields"], m["special_max"], windows)
    return {
        "game": game,
        "name": m["name"],
        "draws": len(rows),
        "latest_issue": rows[-1]["期号"] if rows else None,
        "latest_date": rows[-1]["开奖日期"] if rows else None,
        "main": {
            "label": m["main_label"],
            "frequency": main,
            "omission": omission_block(rows, m["main_fields"], m["main_max"]),
            "shape": shape_block(rows, m["main_fields"], m["size_split"], m["zones"]),
            "cooccur": cooccur_block(rows, m["main_fields"]),
            "chi_square": chi_square_uniform(rows, m["main_fields"], m["main_max"]),
        },
        "special": {
            "label": m["special_label"],
            "frequency": special,
            "omission": omission_block(rows, m["special_fields"], m["special_max"]),
            "chi_square": chi_square_uniform(rows, m["special_fields"], m["special_max"]),
        },
    }
