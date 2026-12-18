#!/usr/bin/env python3
"""Fetch SSQ / DLT historical draw data into CSV files."""

from __future__ import annotations

import argparse
import sys

from sources import chart500, cwl_ssq, sporttery_dlt
from sources.common import FetchError
from sources.storage import load_rows, merge_rows, save_rows


def bootstrap_ssq() -> int:
    print("bootstrap ssq: fetching full history from 500.com ...")
    base = chart500.fetch_ssq_all()
    print(f"  500.com rows: {len(base)}")
    print("bootstrap ssq: overlaying official CWL data ...")
    try:
        official = cwl_ssq.fetch_all()
        print(f"  cwl rows: {len(official)}")
        merged = merge_rows("ssq", base, official, prefer_incoming=True)
    except FetchError as exc:
        print(f"  warning: CWL overlay failed ({exc}); keeping 500.com only")
        merged = merge_rows("ssq", [], base, prefer_incoming=True)
    path = save_rows("ssq", merged)
    print(f"  wrote {len(merged)} rows -> {path}")
    return len(merged)


def bootstrap_dlt() -> int:
    print("bootstrap dlt: fetching full history from Sporttery ...")
    try:
        rows = sporttery_dlt.fetch_all()
        print(f"  sporttery rows: {len(rows)}")
    except FetchError as exc:
        print(f"  sporttery failed ({exc}); falling back to 500.com")
        rows = chart500.fetch_dlt_all()
        print(f"  500.com rows: {len(rows)}")
    path = save_rows("dlt", rows)
    print(f"  wrote {len(rows)} rows -> {path}")
    return len(rows)


def update_ssq() -> int:
    existing = load_rows("ssq")
    after = max((r["期号"] for r in existing), default=None)
    print(f"update ssq: local latest={after or '(empty)'}")
    incoming = cwl_ssq.fetch_since(after)
    if not incoming:
        print("  no new draws")
        return 0
    merged = merge_rows("ssq", existing, incoming, prefer_incoming=True)
    path = save_rows("ssq", merged)
    print(f"  added {len(incoming)} -> total {len(merged)} -> {path}")
    return len(incoming)


def update_dlt() -> int:
    existing = load_rows("dlt")
    after = max((r["期号"] for r in existing), default=None)
    print(f"update dlt: local latest={after or '(empty)'}")
    incoming = sporttery_dlt.fetch_since(after)
    if not incoming:
        print("  no new draws")
        return 0
    merged = merge_rows("dlt", existing, incoming, prefer_incoming=True)
    path = save_rows("dlt", merged)
    print(f"  added {len(incoming)} -> total {len(merged)} -> {path}")
    return len(incoming)


def cmd_bootstrap(game: str | None) -> None:
    targets = [game] if game else ["ssq", "dlt"]
    for g in targets:
        if g == "ssq":
            bootstrap_ssq()
        elif g == "dlt":
            bootstrap_dlt()
        else:
            raise SystemExit(f"unknown game: {g}")


def cmd_update(game: str | None) -> None:
    targets = [game] if game else ["ssq", "dlt"]
    for g in targets:
        if g == "ssq":
            update_ssq()
        elif g == "dlt":
            update_dlt()
        else:
            raise SystemExit(f"unknown game: {g}")


def main(argv: list[str] | None = None) -> int:
    parser = argparse.ArgumentParser(description="双色球 / 大乐透历史开奖数据抓取")
    parser.add_argument(
        "command",
        choices=["bootstrap", "update"],
        help="bootstrap=一次性全量; update=官网增量",
    )
    parser.add_argument(
        "--game",
        choices=["ssq", "dlt"],
        default=None,
        help="只处理一种彩种；默认两种都处理",
    )
    args = parser.parse_args(argv)

    try:
        if args.command == "bootstrap":
            cmd_bootstrap(args.game)
        else:
            cmd_update(args.game)
    except FetchError as exc:
        print(f"error: {exc}", file=sys.stderr)
        print("提示: 官网可能触发 WAF，请稍后重试 update。", file=sys.stderr)
        return 1
    except Exception as exc:  # noqa: BLE001
        print(f"error: {exc}", file=sys.stderr)
        return 1
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
