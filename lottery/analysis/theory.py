"""组合概率：形态占全部主号组合的比例，以及奖级注数。"""

from __future__ import annotations

import math
from functools import lru_cache
from itertools import combinations


def ratio_probs(pool_a: int, pool_b: int, k: int) -> list[float]:
    total = math.comb(pool_a + pool_b, k)
    out = []
    for a in range(k + 1):
        ways = math.comb(pool_a, a) * math.comb(pool_b, k - a)
        out.append(ways / total if total else 0.0)
    return out


def repeat_probs(max_n: int, k: int) -> list[float]:
    """本期与某一期固定的 k 个号重合 r 个的概率。隔期重号相同。"""
    total = math.comb(max_n, k)
    return [
        math.comb(k, r) * math.comb(max_n - k, k - r) / total if total else 0.0
        for r in range(k + 1)
    ]


def span_probs(max_n: int, k: int) -> list[float]:
    total = math.comb(max_n, k)
    out = [0.0] * max_n
    for span in range(k - 1, max_n):
        ways = (max_n - span) * math.comb(span - 1, k - 2)
        out[span] = ways / total if total else 0.0
    return out


def bond_probs(max_n: int, k: int) -> list[float]:
    """连号组数 = 排序后相邻差为 1 的对数。"""
    total = math.comb(max_n, k)
    out = [0.0] * k
    for bonds in range(k):
        groups = k - bonds
        ways = math.comb(k - 1, bonds) * math.comb(max_n - k + 1, groups)
        out[bonds] = ways / total if total else 0.0
    return out


def sum_ways(max_n: int, k: int) -> list[int]:
    hi = k * max_n
    ways = [[0] * (hi + 1) for _ in range(k + 1)]
    ways[0][0] = 1
    for num in range(1, max_n + 1):
        for count in range(k, 0, -1):
            prev, cur = ways[count - 1], ways[count]
            for total in range(hi, num - 1, -1):
                cur[total] += prev[total - num]
    return ways[k]


def sum_mod_probs(max_n: int, k: int) -> list[float]:
    ways = sum_ways(max_n, k)
    total = sum(ways) or 1
    out = [0.0] * 10
    for value, count in enumerate(ways):
        out[value % 10] += count
    return [c / total for c in out]


def tail_sizes(max_n: int) -> list[int]:
    return [sum(1 for n in range(1, max_n + 1) if n % 10 == digit) for digit in range(10)]


def road_sizes(max_n: int) -> list[int]:
    return [sum(1 for n in range(1, max_n + 1) if n % 3 == road) for road in range(3)]


def composition_probs(sizes: list[int], k: int) -> list[tuple[str, float]]:
    total = math.comb(sum(sizes), k)
    found: list[tuple[str, float]] = []

    def walk(i: int, left: int, acc: list[int]) -> None:
        if i == len(sizes) - 1:
            if 0 <= left <= sizes[-1]:
                parts = acc + [left]
                ways = 1
                for size, count in zip(sizes, parts):
                    ways *= math.comb(size, count)
                found.append((":".join(str(x) for x in parts), ways / total if total else 0.0))
            return
        for count in range(min(left, sizes[i]) + 1):
            walk(i + 1, left - count, acc + [count])

    walk(0, k, [])
    found.sort(key=lambda item: (-item[1], item[0]))
    return found


def same_tail_probs(max_n: int, k: int) -> list[float]:
    """下标是同尾组数：有几个尾数在本期出现至少两次。"""
    dp = [[0] * (k + 1) for _ in range(k + 1)]
    dp[0][0] = 1
    for size in tail_sizes(max_n):
        nxt = [[0] * (k + 1) for _ in range(k + 1)]
        for chosen in range(k + 1):
            for groups in range(k + 1):
                base = dp[chosen][groups]
                if not base:
                    continue
                room = k - chosen
                for take in range(min(size, room) + 1):
                    nxt[chosen + take][groups + (1 if take >= 2 else 0)] += base * math.comb(size, take)
        dp = nxt
    total = sum(dp[k]) or 1
    return [dp[k][groups] / total for groups in range(k + 1)]


def order_means(max_n: int, k: int) -> list[float]:
    """第 r 位顺序统计量的期望。1..N 无放回时等于 r*(N+1)/(k+1)。"""
    return [r * (max_n + 1) / (k + 1) for r in range(1, k + 1)]


def gap_mean(max_n: int, k: int) -> float:
    return (max_n + 1) / (k + 1)


@lru_cache(maxsize=4)
def ac_probs(max_n: int, k: int) -> tuple[float, ...]:
    hi = math.comb(k, 2) - (k - 1)
    counts = [0] * (hi + 1)
    for comb in combinations(range(1, max_n + 1), k):
        diffs = 0
        seen: set[int] = set()
        for i in range(k):
            for j in range(i + 1, k):
                gap = comb[j] - comb[i]
                if gap not in seen:
                    seen.add(gap)
                    diffs += 1
        counts[diffs - (k - 1)] += 1
    total = sum(counts) or 1
    return tuple(c / total for c in counts)


def pair_rate(max_n: int, k: int) -> float:
    """某一对号码在一期里同时出现的概率。"""
    if max_n < 2:
        return 0.0
    return k * (k - 1) / (max_n * (max_n - 1))


def _cover(items: list[tuple[int, float]], mass: float = 0.8) -> tuple[int, int]:
    ranked = sorted((item for item in items if item[1] > 0), key=lambda item: -item[1])
    chosen: list[int] = []
    acc = 0.0
    for value, prob in ranked:
        chosen.append(value)
        acc += prob
        if acc >= mass:
            break
    return (min(chosen), max(chosen)) if chosen else (0, 0)


def balanced_bounds(max_n: int, k: int, size_split: int) -> dict[str, tuple[int, int]]:
    """覆盖约 80% 组合的奇数、大号、和值、重号、跨度区间。"""
    odd_pool = sum(1 for n in range(1, max_n + 1) if n % 2)
    big_pool = sum(1 for n in range(1, max_n + 1) if n >= size_split)
    odd = _cover(list(enumerate(ratio_probs(odd_pool, max_n - odd_pool, k))))
    big = _cover(list(enumerate(ratio_probs(big_pool, max_n - big_pool, k))))
    ways = sum_ways(max_n, k)
    total = sum(ways) or 1
    sums = _cover([(value, count / total) for value, count in enumerate(ways) if count])
    repeat = _cover(list(enumerate(repeat_probs(max_n, k))))
    span = _cover([(value, prob) for value, prob in enumerate(span_probs(max_n, k)) if prob])
    return {"odd": odd, "big": big, "sum": sums, "repeat": repeat, "span": span}


def prize_table(game: str) -> list[dict[str, str]]:
    """与 services.prize 的奖级归并一致。概率是一注命中该奖级的组合比例。"""
    if game == "ssq":
        denom = math.comb(33, 6) * 16

        def ways(red: int, blue: int) -> int:
            return math.comb(6, red) * math.comb(27, 6 - red) * (1 if blue else 15)

        groups = [
            ("一等奖", "6+1", [(6, 1)]),
            ("二等奖", "6+0", [(6, 0)]),
            ("三等奖", "5+1", [(5, 1)]),
            ("四等奖", "5+0 或 4+1", [(5, 0), (4, 1)]),
            ("五等奖", "4+0 或 3+1", [(4, 0), (3, 1)]),
            ("六等奖", "2+1、1+1 或 0+1", [(2, 1), (1, 1), (0, 1)]),
        ]
        rows = []
        for name, label, keys in groups:
            hit = sum(ways(a, b) for a, b in keys)
            rows.append(_prize_row(name, label, hit, denom))
        return rows

    denom = math.comb(35, 5) * math.comb(12, 2)

    def ways_dlt(front: int, back: int) -> int:
        return (
            math.comb(5, front)
            * math.comb(30, 5 - front)
            * math.comb(2, back)
            * math.comb(10, 2 - back)
        )

    groups = [
        ("一等奖", "5+2", [(5, 2)]),
        ("二等奖", "5+1", [(5, 1)]),
        ("三等奖", "5+0 或 4+2", [(5, 0), (4, 2)]),
        ("四等奖", "4+1", [(4, 1)]),
        ("五等奖", "4+0 或 3+2", [(4, 0), (3, 2)]),
        ("六等奖", "3+1 或 2+2", [(3, 1), (2, 2)]),
        ("七等奖", "3+0、2+1、1+2 或 0+2", [(3, 0), (2, 1), (1, 2), (0, 2)]),
    ]
    return [_prize_row(name, label, sum(ways_dlt(a, b) for a, b in keys), denom) for name, label, keys in groups]


def _prize_row(name: str, label: str, hit: int, denom: int) -> dict[str, str]:
    p = hit / denom
    one_in = round(denom / hit) if hit else 0
    return {"name": name, "match": label, "one_in": f"1/{one_in:,}", "prob": p}


def saliu_rows(prob: float) -> list[tuple[str, str]]:
    """萨柳公式：单注概率为 p 时，要买多少注才有给定把握至少中过一次。"""
    rows = []
    for label, certainty in (("50%", 0.5), ("90%", 0.9), ("99%", 0.99)):
        if not 0 < prob < 1:
            rows.append((label, "—"))
            continue
        tickets = math.ceil(math.log(1 - certainty) / math.log(1 - prob))
        rows.append((label, f"{tickets:,}"))
    return rows
