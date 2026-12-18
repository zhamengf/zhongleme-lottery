"""Per-module disk cache keyed by game + module + window + csv mtime."""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

from sources.storage import DATA_DIR, csv_path, load_rows

from .engine import run_module
from .modules_catalog import MODULE_MAP, WINDOW_MAP


def _fresh_explain(module: str) -> dict:
    catalog = MODULE_MAP[module]
    return {
        "summary": catalog["summary"],
        "why": catalog["why"],
        "how": catalog["how"],
        "read": catalog.get("read", ""),
        "tip": catalog.get("tip", ""),
        "caveat": catalog.get("caveat", ""),
    }

ANALYSIS_DIR = DATA_DIR / "analysis"
MODULE_CACHE_DIR = ANALYSIS_DIR / "modules"


def _csv_mtime(game: str) -> float:
    path = csv_path(game)
    return path.stat().st_mtime if path.exists() else 0.0


def cache_file(game: str, module: str, window: str) -> Path:
    return MODULE_CACHE_DIR / game / f"{module}__{window}.json"


def invalidate(game: str | None = None) -> None:
    MODULE_CACHE_DIR.mkdir(parents=True, exist_ok=True)
    games = [game] if game else ["ssq", "dlt"]
    for g in games:
        d = MODULE_CACHE_DIR / g
        if not d.exists():
            continue
        for p in d.glob("*.json"):
            p.unlink()
    # legacy whole-file caches
    for g in games:
        legacy = ANALYSIS_DIR / f"{g}.json"
        if legacy.exists():
            legacy.unlink()


def get_module_analysis(
    game: str,
    module: str,
    window: str,
    *,
    force: bool = False,
) -> dict[str, Any]:
    if module not in MODULE_MAP:
        raise ValueError(f"unknown module: {module}")
    if window not in WINDOW_MAP:
        raise ValueError(f"unknown window: {window}")

    mtime = _csv_mtime(game)
    path = cache_file(game, module, window)
    if not force and path.exists():
        with path.open("r", encoding="utf-8") as f:
            cached = json.load(f)
        if float(cached.get("source_mtime", -1)) == mtime:
            payload = cached["payload"]
            payload["explain"] = _fresh_explain(module)
            payload["module_title"] = MODULE_MAP[module]["title"]
            return payload

    rows = load_rows(game)
    payload = run_module(game, module, window, rows)
    path.parent.mkdir(parents=True, exist_ok=True)
    tmp = path.with_suffix(".tmp")
    with tmp.open("w", encoding="utf-8") as f:
        json.dump({"source_mtime": mtime, "payload": payload}, f, ensure_ascii=False)
    tmp.replace(path)
    return payload
