"""China Welfare Lottery official SSQ history API."""

from __future__ import annotations

import time
from typing import Iterator

from .common import FetchError, http_get_json, normalize_issue, pad2, parse_draw_date

API_URL = "https://www.cwl.gov.cn/cwl_admin/front/cwlkj/search/kjxx/findDrawNotice"
HEADERS = {
    "Accept": "application/json, text/javascript, */*; q=0.01",
    "Referer": "https://www.cwl.gov.cn/ygkj/wqkjgg/ssq/",
    "X-Requested-With": "XMLHttpRequest",
}


def _parse_item(item: dict) -> dict[str, str]:
    reds = [pad2(x) for x in str(item["red"]).split(",") if x.strip()]
    if len(reds) != 6:
        raise ValueError(f"unexpected red balls: {item.get('red')!r}")
    row = {
        "期号": normalize_issue(item["code"]),
        "开奖日期": parse_draw_date(item["date"]),
        "蓝球": pad2(item["blue"]),
    }
    for i, n in enumerate(reds, start=1):
        row[f"红球{i}"] = n
    return row


def fetch_page(page_no: int, page_size: int = 100) -> tuple[list[dict[str, str]], int]:
    data = http_get_json(
        API_URL,
        headers=HEADERS,
        params={
            "name": "ssq",
            "issueCount": "",
            "issueStart": "",
            "issueEnd": "",
            "dayStart": "",
            "dayEnd": "",
            "pageNo": page_no,
            "pageSize": page_size,
            "week": "",
            "systemType": "PC",
        },
    )
    if not isinstance(data, dict):
        raise FetchError("cwl ssq: unexpected response type")
    if data.get("state") not in (0, "0", None) and not data.get("result"):
        raise FetchError(f"cwl ssq: bad state {data.get('state')} message={data.get('message')}")
    result = data.get("result") or []
    total = int(data.get("pageCount") or 0)
    rows = [_parse_item(item) for item in result]
    return rows, total


def fetch_all(*, page_size: int = 100, pause: float = 0.8) -> list[dict[str, str]]:
    """Fetch all pages available from the official API (typically from ~2013)."""
    page_no = 1
    all_rows: list[dict[str, str]] = []
    while True:
        rows, page_count = fetch_page(page_no, page_size=page_size)
        if not rows:
            break
        all_rows.extend(rows)
        if page_count and page_no >= page_count:
            break
        if not page_count and len(rows) < page_size:
            break
        page_no += 1
        time.sleep(pause)
    # de-dupe by issue keeping first seen (API is newest-first)
    by_issue: dict[str, dict[str, str]] = {}
    for row in all_rows:
        by_issue.setdefault(row["期号"], row)
    return [by_issue[k] for k in sorted(by_issue.keys())]


def fetch_since(after_issue: str | None, *, page_size: int = 100, pause: float = 0.8) -> list[dict[str, str]]:
    """Fetch draws newer than after_issue (exclusive). If after_issue is None, fetch all."""
    if after_issue is None:
        return fetch_all(page_size=page_size, pause=pause)

    threshold = normalize_issue(after_issue)
    collected: list[dict[str, str]] = []
    page_no = 1
    while True:
        rows, page_count = fetch_page(page_no, page_size=page_size)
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
        if page_count and page_no >= page_count:
            break
        if not page_count and len(rows) < page_size:
            break
        page_no += 1
        time.sleep(pause)

    by_issue = {r["期号"]: r for r in collected}
    return [by_issue[k] for k in sorted(by_issue.keys())]


def iter_pages(page_size: int = 100) -> Iterator[list[dict[str, str]]]:
    page_no = 1
    while True:
        rows, page_count = fetch_page(page_no, page_size=page_size)
        if not rows:
            return
        yield rows
        if page_count and page_no >= page_count:
            return
        if not page_count and len(rows) < page_size:
            return
        page_no += 1
        time.sleep(0.8)
