"""CSV read/write/merge and validation for SSQ / DLT."""

from __future__ import annotations

import csv
import os
import tempfile
from pathlib import Path
from typing import Iterable

from .common import normalize_issue, parse_draw_date

ROOT = Path(__file__).resolve().parent.parent
DATA_DIR = ROOT / "data"

SSQ_FIELDS = [
    "期号",
    "开奖日期",
    "红球1",
    "红球2",
    "红球3",
    "红球4",
    "红球5",
    "红球6",
    "蓝球",
]

DLT_FIELDS = [
    "期号",
    "开奖日期",
    "前区1",
    "前区2",
    "前区3",
    "前区4",
    "前区5",
    "后区1",
    "后区2",
]

GAME_FIELDS = {"ssq": SSQ_FIELDS, "dlt": DLT_FIELDS}
GAME_PATHS = {"ssq": DATA_DIR / "ssq.csv", "dlt": DATA_DIR / "dlt.csv"}
_ROWS_CACHE: dict[str, tuple[float, list[dict[str, str]]]] = {}


def set_data_dir(path: str | os.PathLike[str]) -> None:
    """把开奖 CSV、分析缓存和大模型配置指到可写目录。网站不调用，保持默认 data/。"""
    global DATA_DIR, GAME_PATHS
    DATA_DIR = Path(path)
    DATA_DIR.mkdir(parents=True, exist_ok=True)
    GAME_PATHS = {"ssq": DATA_DIR / "ssq.csv", "dlt": DATA_DIR / "dlt.csv"}
    _ROWS_CACHE.clear()


def csv_path(game: str) -> Path:
    if game not in GAME_PATHS:
        raise ValueError(f"unknown game: {game}")
    return GAME_PATHS[game]


def load_rows(game: str) -> list[dict[str, str]]:
    path = csv_path(game)
    if not path.exists():
        _ROWS_CACHE.pop(game, None)
        return []
    mtime = path.stat().st_mtime
    hit = _ROWS_CACHE.get(game)
    if hit and hit[0] == mtime:
        return list(hit[1])
    with path.open("r", encoding="utf-8-sig", newline="") as f:
        rows = list(csv.DictReader(f))
    _ROWS_CACHE[game] = (mtime, rows)
    return list(rows)


def latest_issue(game: str) -> str | None:
    rows = load_rows(game)
    if not rows:
        return None
    return max(normalize_issue(r["期号"]) for r in rows)


def validate_ssq(row: dict[str, str]) -> dict[str, str]:
    issue = normalize_issue(row["期号"])
    date = parse_draw_date(row["开奖日期"])
    reds = [int(row[f"红球{i}"]) for i in range(1, 7)]
    blue = int(row["蓝球"])
    if len(set(reds)) != 6:
        raise ValueError(f"ssq {issue}: duplicate reds {reds}")
    if any(n < 1 or n > 33 for n in reds):
        raise ValueError(f"ssq {issue}: red out of range {reds}")
    if blue < 1 or blue > 16:
        raise ValueError(f"ssq {issue}: blue out of range {blue}")
    out = {"期号": issue, "开奖日期": date, "蓝球": f"{blue:02d}"}
    for i, n in enumerate(reds, start=1):
        out[f"红球{i}"] = f"{n:02d}"
    return out


def validate_dlt(row: dict[str, str]) -> dict[str, str]:
    issue = normalize_issue(row["期号"])
    date = parse_draw_date(row["开奖日期"])
    front = [int(row[f"前区{i}"]) for i in range(1, 6)]
    back = [int(row[f"后区{i}"]) for i in range(1, 3)]
    if len(set(front)) != 5:
        raise ValueError(f"dlt {issue}: duplicate front {front}")
    if len(set(back)) != 2:
        raise ValueError(f"dlt {issue}: duplicate back {back}")
    if any(n < 1 or n > 35 for n in front):
        raise ValueError(f"dlt {issue}: front out of range {front}")
    if any(n < 1 or n > 12 for n in back):
        raise ValueError(f"dlt {issue}: back out of range {back}")
    out = {"期号": issue, "开奖日期": date}
    for i, n in enumerate(front, start=1):
        out[f"前区{i}"] = f"{n:02d}"
    for i, n in enumerate(back, start=1):
        out[f"后区{i}"] = f"{n:02d}"
    return out


def validate_row(game: str, row: dict[str, str]) -> dict[str, str]:
    if game == "ssq":
        return validate_ssq(row)
    if game == "dlt":
        return validate_dlt(row)
    raise ValueError(f"unknown game: {game}")


def merge_rows(
    game: str,
    existing: Iterable[dict[str, str]],
    incoming: Iterable[dict[str, str]],
    *,
    prefer_incoming: bool = True,
) -> list[dict[str, str]]:
    """Merge by issue. When prefer_incoming, overlapping issues take incoming values."""
    by_issue: dict[str, dict[str, str]] = {}
    for row in existing:
        clean = validate_row(game, row)
        by_issue[clean["期号"]] = clean
    for row in incoming:
        clean = validate_row(game, row)
        if prefer_incoming or clean["期号"] not in by_issue:
            by_issue[clean["期号"]] = clean
    return [by_issue[k] for k in sorted(by_issue.keys())]


def save_rows(game: str, rows: list[dict[str, str]]) -> Path:
    fields = GAME_FIELDS[game]
    path = csv_path(game)
    path.parent.mkdir(parents=True, exist_ok=True)

    cleaned = [validate_row(game, r) for r in rows]
    issues = [r["期号"] for r in cleaned]
    if len(issues) != len(set(issues)):
        raise ValueError(f"{game}: duplicate issues before write")
    cleaned.sort(key=lambda r: r["期号"])

    fd, tmp_name = tempfile.mkstemp(prefix=f".{game}_", suffix=".csv", dir=path.parent)
    try:
        with os.fdopen(fd, "w", encoding="utf-8-sig", newline="") as f:
            writer = csv.DictWriter(f, fieldnames=fields)
            writer.writeheader()
            writer.writerows(cleaned)
        os.replace(tmp_name, path)
    except Exception:
        try:
            os.unlink(tmp_name)
        except OSError:
            pass
        raise
    _ROWS_CACHE.pop(game, None)
    return path
