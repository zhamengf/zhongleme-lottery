"""Per-module disk cache keyed by game + module + window + csv mtime."""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

import sources.storage as storage
from sources.storage import csv_path, load_rows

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

def _analysis_dir() -> Path:
    return storage.DATA_DIR / "analysis"


def _module_cache_dir() -> Path:
    return _analysis_dir() / "modules"


def _csv_mtime(game: str) -> float:
    path = csv_path(game)
    return path.stat().st_mtime if path.exists() else 0.0


def cache_file(game: str, module: str, window: str) -> Path:
    return _module_cache_dir() / game / f"{module}__{window}.json"


def invalidate(game: str | None = None) -> None:
    module_dir = _module_cache_dir()
    module_dir.mkdir(parents=True, exist_ok=True)
    games = [game] if game else ["ssq", "dlt"]
    for g in games:
        d = module_dir / g
        if not d.exists():
            continue
        for p in d.glob("*.json"):
            p.unlink()
    # legacy whole-file caches
    for g in games:
        legacy = _analysis_dir() / f"{g}.json"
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
