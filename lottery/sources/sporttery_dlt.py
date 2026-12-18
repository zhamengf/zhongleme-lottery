"""China Sports Lottery official DLT history API."""

from __future__ import annotations

import time

from .common import FetchError, http_get_json, normalize_issue, pad2, parse_draw_date

API_URL = "https://webapi.sporttery.cn/gateway/lottery/getHistoryPageListV1.qry"
HEADERS = {
    "Accept": "application/json, text/javascript, */*; q=0.01",
    "Referer": "https://www.lottery.gov.cn/",
}


def _parse_item(item: dict) -> dict[str, str]:
    nums = [x for x in str(item["lotteryDrawResult"]).split() if x.strip()]
    if len(nums) != 7:
        raise ValueError(f"unexpected dlt numbers: {item.get('lotteryDrawResult')!r}")
    row = {
        "期号": normalize_issue(item["lotteryDrawNum"]),
        "开奖日期": parse_draw_date(item["lotteryDrawTime"]),
    }
    for i, n in enumerate(nums[:5], start=1):
        row[f"前区{i}"] = pad2(n)
    for i, n in enumerate(nums[5:], start=1):
        row[f"后区{i}"] = pad2(n)
    return row


def fetch_page(page_no: int, page_size: int = 100) -> tuple[list[dict[str, str]], int, int]:
    data = http_get_json(
        API_URL,
        headers=HEADERS,
        params={
            "gameNo": "85",
            "provinceId": "0",
            "pageSize": page_size,
            "isVerify": "1",
            "pageNo": page_no,
        },
    )
    if not isinstance(data, dict):
        raise FetchError("sporttery dlt: unexpected response type")
    value = data.get("value") or {}
    items = value.get("list") or []
    pages = int(value.get("pages") or 0)
    total = int(value.get("total") or 0)
    rows = [_parse_item(item) for item in items]
    return rows, pages, total


def fetch_all(*, page_size: int = 100, pause: float = 0.8) -> list[dict[str, str]]:
    page_no = 1
    all_rows: list[dict[str, str]] = []
    while True:
        rows, pages, _total = fetch_page(page_no, page_size=page_size)
        if not rows:
            break
        all_rows.extend(rows)
        if pages and page_no >= pages:
            break
        if not pages and len(rows) < page_size:
            break
        page_no += 1
        time.sleep(pause)

    by_issue: dict[str, dict[str, str]] = {}
    for row in all_rows:
        by_issue.setdefault(row["期号"], row)
    return [by_issue[k] for k in sorted(by_issue.keys())]


def fetch_since(after_issue: str | None, *, page_size: int = 100, pause: float = 0.8) -> list[dict[str, str]]:
    if after_issue is None:
        return fetch_all(page_size=page_size, pause=pause)

    threshold = normalize_issue(after_issue)
    collected: list[dict[str, str]] = []
    page_no = 1
    while True:
        rows, pages, _total = fetch_page(page_no, page_size=page_size)
        if not rows:
            break
        stop = False
        for row in rows:
            if row["期号"] <= threshold:
                stop = True
                break
            collected.append(row)
        if stop:
            break
        if pages and page_no >= pages:
            break
        if not pages and len(rows) < page_size:
            break
        page_no += 1
        time.sleep(pause)

    by_issue = {r["期号"]: r for r in collected}
    return [by_issue[k] for k in sorted(by_issue.keys())]
