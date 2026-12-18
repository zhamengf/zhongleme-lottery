"""本地开奖数据运维：增删改 + 官网同步（覆盖本地手工修改）。"""

from __future__ import annotations

from typing import Any

from analysis.cache import invalidate
from analysis.game_meta import meta
from sources import cwl_ssq, sporttery_dlt
from sources.common import FetchError, normalize_issue
from sources.storage import GAME_FIELDS, load_rows, merge_rows, save_rows, validate_row


class OpsError(ValueError):
    """Invalid ops parameters."""


def _row_view(game: str, row: dict[str, str]) -> dict[str, Any]:
    m = meta(game)
    return {
        "issue": row["期号"],
        "date": row["开奖日期"],
        "main": [row[f] for f in m["main_fields"]],
        "special": [row[f] for f in m["special_fields"]],
        "main_label": m["main_label"],
        "special_label": m["special_label"],
        "raw": {k: row[k] for k in GAME_FIELDS[game]},
    }


def list_rows(game: str, *, q: str = "", page: int = 1, size: int = 30) -> dict[str, Any]:
    if game not in ("ssq", "dlt"):
        raise OpsError("未知彩种")
    page = max(1, page)
    size = min(100, max(1, size))
    rows = load_rows(game)
    rows_sorted = sorted(rows, key=lambda r: r["期号"], reverse=True)
    qq = (q or "").strip()
    if qq:
        digits = "".join(ch for ch in qq if ch.isdigit())
        filtered = []
        for r in rows_sorted:
            if qq in r["期号"] or qq in r["开奖日期"]:
                filtered.append(r)
            elif digits and digits in r["期号"]:
                filtered.append(r)
        rows_sorted = filtered
    total = len(rows_sorted)
    start = (page - 1) * size
    chunk = rows_sorted[start : start + size]
    return {
        "game": game,
        "total": total,
        "page": page,
        "size": size,
        "items": [_row_view(game, r) for r in chunk],
    }


def upsert_row(game: str, payload: dict[str, Any]) -> dict[str, Any]:
    if game not in ("ssq", "dlt"):
        raise OpsError("未知彩种")
    m = meta(game)
    try:
        issue = normalize_issue(str(payload.get("issue") or payload.get("期号") or ""))
    except Exception as exc:
        raise OpsError("期号无效") from exc
    date = str(payload.get("date") or payload.get("开奖日期") or "").strip()
    if not date:
        raise OpsError("开奖日期不能为空")

    main = payload.get("main") or []
    special = payload.get("special") or []
    if isinstance(main, str):
        main = [x for x in main.replace("，", " ").replace(",", " ").split() if x]
    if isinstance(special, str):
        special = [x for x in special.replace("，", " ").replace(",", " ").split() if x]
    if len(main) != m["main_count"]:
        raise OpsError(f"{m['main_label']}需 {m['main_count']} 个号码")
    if len(special) != m["special_count"]:
        raise OpsError(f"{m['special_label']}需 {m['special_count']} 个号码")

    raw: dict[str, str] = {"期号": issue, "开奖日期": date}
    for i, n in enumerate(main, start=1):
        raw[m["main_fields"][i - 1]] = str(n).zfill(2)
    for i, n in enumerate(special, start=1):
        raw[m["special_fields"][i - 1]] = str(n).zfill(2)

    try:
        clean = validate_row(game, raw)
    except ValueError as exc:
        raise OpsError(str(exc)) from exc

    existing = load_rows(game)
    by_issue = {normalize_issue(r["期号"]): validate_row(game, r) for r in existing}
    created = clean["期号"] not in by_issue
    by_issue[clean["期号"]] = clean
    save_rows(game, list(by_issue.values()))
    invalidate(game)
    return {"ok": True, "created": created, "item": _row_view(game, clean)}


def delete_row(game: str, issue: str) -> dict[str, Any]:
    if game not in ("ssq", "dlt"):
        raise OpsError("未知彩种")
    try:
        target = normalize_issue(issue)
    except Exception as exc:
        raise OpsError("期号无效") from exc
    existing = load_rows(game)
    kept = [validate_row(game, r) for r in existing if normalize_issue(r["期号"]) != target]
    if len(kept) == len(existing):
        raise OpsError(f"未找到期号 {target}")
    save_rows(game, kept)
    invalidate(game)
    return {"ok": True, "deleted": target, "total": len(kept)}


def sync_network(game: str) -> dict[str, Any]:
    """拉取官网近期数据并合并：官网记录覆盖本地同号手工修改，并追加新期。"""
    if game not in ("ssq", "dlt"):
        raise OpsError("未知彩种")
    existing = load_rows(game)
    incoming: list[dict[str, str]] = []
    try:
        if game == "ssq":
            for page in (1, 2):
                rows, _total = cwl_ssq.fetch_page(page, page_size=100)
                incoming.extend(rows)
            after = max((r["期号"] for r in existing), default=None)
            newer = cwl_ssq.fetch_since(after)
            incoming.extend(newer)
        else:
            for page in (1, 2):
                rows, _pages, _total = sporttery_dlt.fetch_page(page, page_size=100)
                incoming.extend(rows)
            after = max((r["期号"] for r in existing), default=None)
            newer = sporttery_dlt.fetch_since(after)
            incoming.extend(newer)
    except FetchError as exc:
        raise OpsError(f"网络更新失败：{exc}") from exc
    except Exception as exc:  # noqa: BLE001
        raise OpsError(f"网络更新失败：{exc}") from exc

    if not incoming:
        return {
            "ok": True,
            "fetched": 0,
            "overwritten": 0,
            "added": 0,
            "total": len(existing),
            "message": "未拉到官网数据",
        }

    before = {normalize_issue(r["期号"]): validate_row(game, r) for r in existing}
    # 去重 incoming
    inc_map: dict[str, dict[str, str]] = {}
    for row in incoming:
        try:
            clean = validate_row(game, row)
        except ValueError:
            continue
        inc_map[clean["期号"]] = clean

    overwritten = 0
    added = 0
    for issue, row in inc_map.items():
        if issue in before:
            if before[issue] != row:
                overwritten += 1
        else:
            added += 1

    merged = merge_rows(game, existing, inc_map.values(), prefer_incoming=True)
    save_rows(game, merged)
    invalidate(game)
    return {
        "ok": True,
        "fetched": len(inc_map),
        "overwritten": overwritten,
        "added": added,
        "total": len(merged),
        "message": f"已同步官网 {len(inc_map)} 期：覆盖本地修改 {overwritten}，新增 {added}",
    }
