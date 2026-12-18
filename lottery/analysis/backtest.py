"""Walk-forward backtests for simple number-selection heuristics."""

from __future__ import annotations

import random
from typing import Any, Callable

import numpy as np

from .game_meta import meta


StrategyFn = Callable[[list[dict[str, str]], dict], list[int]]


def _main_nums(row: dict[str, str], fields: list[str]) -> set[int]:
    return {int(row[f]) for f in fields}


def _freq_counts(history: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    counts = np.zeros(max_n, dtype=float)
    for row in history:
        for f in fields:
            counts[int(row[f]) - 1] += 1
    return counts


def _current_omission(history: list[dict[str, str]], fields: list[str], max_n: int) -> np.ndarray:
    last = np.full(max_n, -1, dtype=int)
    for idx, row in enumerate(history):
        for f in fields:
            last[int(row[f]) - 1] = idx
    total = len(history)
    omit = np.where(last >= 0, total - 1 - last, total)
    return omit.astype(float)


def strategy_hot(history: list[dict[str, str]], cfg: dict) -> list[int]:
    counts = _freq_counts(history[-cfg["lookback"] :], cfg["fields"], cfg["max_n"])
    order = np.argsort(-counts, kind="stable")
    return sorted((order[: cfg["pick"]] + 1).tolist())


def strategy_cold(history: list[dict[str, str]], cfg: dict) -> list[int]:
    counts = _freq_counts(history[-cfg["lookback"] :], cfg["fields"], cfg["max_n"])
    order = np.argsort(counts, kind="stable")
    return sorted((order[: cfg["pick"]] + 1).tolist())


def strategy_omission(history: list[dict[str, str]], cfg: dict) -> list[int]:
    omit = _current_omission(history, cfg["fields"], cfg["max_n"])
    order = np.argsort(-omit, kind="stable")
    return sorted((order[: cfg["pick"]] + 1).tolist())


def strategy_random(history: list[dict[str, str]], cfg: dict) -> list[int]:
    rng: random.Random = cfg["rng"]
    return sorted(rng.sample(range(1, cfg["max_n"] + 1), cfg["pick"]))


STRATEGIES: dict[str, StrategyFn] = {
    "hot": strategy_hot,
    "cold": strategy_cold,
    "omission": strategy_omission,
    "random": strategy_random,
}


def run_backtest(
    game: str,
    rows: list[dict[str, str]],
    *,
    warmup: int = 500,
    lookback: int = 100,
    seed: int = 42,
) -> dict[str, Any]:
    m = meta(game)
    fields = m["main_fields"]
    pick = m["main_count"]
    max_n = m["main_max"]
    if len(rows) <= warmup + 10:
        return {
            "ok": False,
            "message": f"历史期数不足（需 > {warmup + 10}，当前 {len(rows)}）",
            "warmup": warmup,
            "lookback": lookback,
        }

    cfg_base = {
        "fields": fields,
        "max_n": max_n,
        "pick": pick,
        "lookback": lookback,
    }

    results: dict[str, dict[str, Any]] = {}
    for name, fn in STRATEGIES.items():
        rng = random.Random(seed)
        hits: list[int] = []
        for i in range(warmup, len(rows)):
            history = rows[:i]
            cfg = {**cfg_base, "rng": rng}
            pick_nums = set(fn(history, cfg))
            actual = _main_nums(rows[i], fields)
            hits.append(len(pick_nums & actual))
        arr = np.array(hits, dtype=float)
        results[name] = {
            "periods": int(len(hits)),
            "avg_hit": round(float(arr.mean()), 4),
            "std_hit": round(float(arr.std()), 4),
            "hit_ge_3_rate": round(float((arr >= 3).mean()), 4),
            "hit_ge_4_rate": round(float((arr >= 4).mean()), 4),
        }

    random_avg = results["random"]["avg_hit"]
    comparison = []
    for name, stats in results.items():
        comparison.append(
            {
                "strategy": name,
                "label": {"hot": "热号", "cold": "冷号", "omission": "遗漏", "random": "随机"}[name],
                "avg_hit": stats["avg_hit"],
                "vs_random": round(stats["avg_hit"] - random_avg, 4),
                "hit_ge_3_rate": stats["hit_ge_3_rate"],
            }
        )
    comparison.sort(key=lambda x: -x["avg_hit"])

    return {
        "ok": True,
        "warmup": warmup,
        "lookback": lookback,
        "seed": seed,
        "pool": f"{m['main_label']} {pick}/{max_n}",
        "strategies": results,
        "comparison": comparison,
        "note": "多数启发式相对随机无稳定优势；结果仅供统计对照。",
    }
