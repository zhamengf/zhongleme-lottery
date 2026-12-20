"""Lookup draws by issue/date; refresh from official APIs when missing."""

from __future__ import annotations

import re
from dataclasses import dataclass
from datetime import date, datetime
from typing import Any

from analysis.cache import invalidate
from analysis.game_meta import meta
from fetch import update_dlt, update_ssq
from sources.common import FetchError, normalize_issue
from sources.storage import load_rows


@dataclass
class QueryResult:
    status: str  # found | not_drawn | not_found | invalid | error
    message: str
    game: str
    row: dict[str, str] | None = None
    refreshed: bool = False
    detail: dict[str, Any] | None = None

    def to_public(self) -> dict[str, Any]:
        return {
            "status": self.status,
            "message": self.message,
            "game": self.game,
            "refreshed": self.refreshed,
            "detail": self.detail,
        }


def _format_balls(game: str, row: dict[str, str]) -> dict[str, Any]:
    m = meta(game)
    return {
        "issue": row["期号"],
        "date": row["开奖日期"],
        "main_label": m["main_label"],
        "special_label": m["special_label"],
        "main": [row[f] for f in m["main_fields"]],
        "special": [row[f] for f in m["special_fields"]],
    }


def _find_by_issue(rows: list[dict[str, str]], issue: str) -> dict[str, str] | None:
    target = normalize_issue(issue)
    for row in rows:
        if normalize_issue(row["期号"]) == target:
            return row
    return None


def _find_by_date(rows: list[dict[str, str]], day: str) -> dict[str, str] | None:
    for row in rows:
        if row["开奖日期"] == day:
            return row
    return None


def _parse_issue(raw: str) -> str | None:
    digits = re.sub(r"\D", "", (raw or "").strip())
    if not digits:
        return None
    if len(digits) in (5, 7):
        return normalize_issue(digits)
    return None


def _parse_date(raw: str) -> str | None:
    text = (raw or "").strip()
    if not re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
        return None
    try:
        datetime.strptime(text, "%Y-%m-%d")
    except ValueError:
        return None
    return text


def _refresh(game: str) -> tuple[bool, str | None]:
    try:
        if game == "ssq":
            n = update_ssq()
        else:
            n = update_dlt()
        if n > 0:
            invalidate(game)
        return True, None
    except FetchError as exc:
        return False, str(exc)
    except Exception as exc:  # noqa: BLE001
        return False, str(exc)


def _latest_info(rows: list[dict[str, str]]) -> tuple[str | None, str | None]:
    if not rows:
        return None, None
    latest = max(rows, key=lambda r: r["期号"])
    return latest["期号"], latest["开奖日期"]


def latest_draw(game: str) -> QueryResult | None:
    """Return the newest local draw without remote refresh."""
    if game not in ("ssq", "dlt"):
        return None
    rows = load_rows(game)
    if not rows:
        return None
    row = max(rows, key=lambda r: normalize_issue(r["期号"]))
    return QueryResult(
        "found",
        "最新开奖",
        game,
        row=row,
        detail=_format_balls(game, row),
    )


def query_draw(
    game: str,
    *,
    issue: str | None = None,
    draw_date: str | None = None,
) -> QueryResult:
    if game not in ("ssq", "dlt"):
        return QueryResult("invalid", "未知彩种", game)

    issue_q = _parse_issue(issue) if issue else None
    date_q = _parse_date(draw_date) if draw_date else None

    if not issue_q and not date_q:
        return QueryResult("invalid", "请输入期号或选择开奖日期", game)
    if issue and issue.strip() and not issue_q:
        return QueryResult("invalid", "期号格式无效，例如 2026142 或 26142", game)
    if draw_date and draw_date.strip() and not date_q:
        return QueryResult("invalid", "日期格式无效", game)

    m = meta(game)
    if date_q and not issue_q:
        weekday = datetime.strptime(date_q, "%Y-%m-%d").weekday()
        if weekday not in m["draw_weekdays"]:
            return QueryResult(
                "invalid",
                f"{date_q} 不是{m['name']}开奖日（{m['draw_weekday_labels']}）",
                game,
            )

    rows = load_rows(game)
    row = _find_by_issue(rows, issue_q) if issue_q else _find_by_date(rows, date_q)  # type: ignore[arg-type]
    if row:
        return QueryResult(
            "found",
            "查询成功",
            game,
            row=row,
            detail=_format_balls(game, row),
        )

    # Missing locally — try official incremental update
    ok, err = _refresh(game)
    refreshed = ok
    if ok:
        rows = load_rows(game)
        row = _find_by_issue(rows, issue_q) if issue_q else _find_by_date(rows, date_q)  # type: ignore[arg-type]
        if row:
            return QueryResult(
                "found",
                "已从官网更新并找到该期",
                game,
                row=row,
                refreshed=True,
                detail=_format_balls(game, row),
            )

    latest_issue, latest_date = _latest_info(rows)
    today = date.today().isoformat()
    m = meta(game)

    if date_q:
        if date_q > today:
            return QueryResult(
                "not_drawn",
                f"日期 {date_q} 尚未开奖",
                game,
                refreshed=refreshed,
                detail={"latest_issue": latest_issue, "latest_date": latest_date},
            )
        weekday = datetime.strptime(date_q, "%Y-%m-%d").weekday()
        if weekday not in m["draw_weekdays"]:
            if not ok:
                return QueryResult("error", f"本地无记录，尝试更新失败：{err}", game, refreshed=False)
            return QueryResult(
                "not_found",
                f"{date_q} 不是{m['name']}开奖日（更新后仍无记录）",
                game,
                refreshed=refreshed,
                detail={"latest_issue": latest_issue, "latest_date": latest_date},
            )
        if latest_date and date_q > latest_date:
            return QueryResult(
                "not_drawn",
                f"{date_q} 尚无开奖结果（本地最新开奖日 {latest_date}）",
                game,
                refreshed=refreshed,
                detail={"latest_issue": latest_issue, "latest_date": latest_date},
            )
        if not ok:
            return QueryResult("error", f"本地无记录，尝试更新失败：{err}", game, refreshed=False)
        return QueryResult(
            "not_found",
            f"未找到 {date_q} 的开奖记录",
            game,
            refreshed=refreshed,
            detail={"latest_issue": latest_issue, "latest_date": latest_date},
        )

    # issue query
    assert issue_q is not None
    if latest_issue and issue_q > latest_issue:
        return QueryResult(
            "not_drawn",
            f"期号 {issue_q} 尚未开奖（本地最新 {latest_issue}）",
            game,
            refreshed=refreshed,
            detail={"latest_issue": latest_issue, "latest_date": latest_date},
        )
    if not ok:
        return QueryResult("error", f"本地无记录，尝试更新失败：{err}", game, refreshed=False)
    return QueryResult(
        "not_found",
        f"未找到期号 {issue_q}",
        game,
        refreshed=refreshed,
        detail={"latest_issue": latest_issue, "latest_date": latest_date},
    )
