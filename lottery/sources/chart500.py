"""500.com history chart pages — used only for SSQ bootstrap full history."""

from __future__ import annotations

import re

from bs4 import BeautifulSoup

from .common import FetchError, http_get_text, normalize_issue, pad2, parse_draw_date

SSQ_HISTORY = "https://datachart.500.com/ssq/history/history.shtml"
SSQ_RANGE = "https://datachart.500.com/ssq/history/newinc/history.php"
DLT_HISTORY = "https://datachart.500.com/dlt/history/history.shtml"
DLT_RANGE = "https://datachart.500.com/dlt/history/newinc/history.php"

HEADERS = {
    "Referer": "https://datachart.500.com/",
    "Accept": "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8",
}


def _latest_end(history_url: str) -> str:
    html = http_get_text(history_url, headers=HEADERS, encoding="gb2312")
    soup = BeautifulSoup(html, "lxml")
    end_input = soup.find("input", id="end")
    if end_input and end_input.get("value"):
        return str(end_input["value"]).strip()
    # fallback: search start/end select options
    match = re.search(r'id="end"[^>]*value="(\d+)"', html)
    if match:
        return match.group(1)
    raise FetchError(f"cannot find latest issue on {history_url}")


def _parse_ssq_rows(html: str) -> list[dict[str, str]]:
    soup = BeautifulSoup(html, "lxml")
    tbody = soup.find("tbody", id="tdata")
    if tbody is None:
        raise FetchError("500.com ssq: tbody#tdata not found")
    rows: list[dict[str, str]] = []
    for tr in tbody.find_all("tr"):
        tds = tr.find_all("td")
        if len(tds) < 8:
            continue
        issue_raw = tds[0].get_text(strip=True)
        if not issue_raw or not re.search(r"\d", issue_raw):
            continue
        # Some pages put date later; find YYYY-MM-DD among cells
        date_raw = ""
        for td in tds:
            text = td.get_text(strip=True)
            if re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
                date_raw = text
                break
        if not date_raw:
            # common layout: issue, r1..r6, blue, ..., date
            if len(tds) > 15:
                date_raw = tds[15].get_text(strip=True)
            else:
                continue
        reds = [pad2(tds[i].get_text(strip=True)) for i in range(1, 7)]
        blue = pad2(tds[7].get_text(strip=True))
        row = {
            "期号": normalize_issue(issue_raw),
            "开奖日期": parse_draw_date(date_raw),
            "蓝球": blue,
        }
        for i, n in enumerate(reds, start=1):
            row[f"红球{i}"] = n
        rows.append(row)
    return rows


def _parse_dlt_rows(html: str) -> list[dict[str, str]]:
    soup = BeautifulSoup(html, "lxml")
    tbody = soup.find("tbody", id="tdata")
    if tbody is None:
        raise FetchError("500.com dlt: tbody#tdata not found")
    rows: list[dict[str, str]] = []
    for tr in tbody.find_all("tr"):
        tds = tr.find_all("td")
        if len(tds) < 8:
            continue
        issue_raw = tds[0].get_text(strip=True)
        if not issue_raw or not re.search(r"\d", issue_raw):
            continue
        date_raw = ""
        for td in tds:
            text = td.get_text(strip=True)
            if re.fullmatch(r"\d{4}-\d{2}-\d{2}", text):
                date_raw = text
                break
        if not date_raw:
            continue
        front = [pad2(tds[i].get_text(strip=True)) for i in range(1, 6)]
        back = [pad2(tds[i].get_text(strip=True)) for i in range(6, 8)]
        row = {
            "期号": normalize_issue(issue_raw),
            "开奖日期": parse_draw_date(date_raw),
        }
        for i, n in enumerate(front, start=1):
            row[f"前区{i}"] = n
        for i, n in enumerate(back, start=1):
            row[f"后区{i}"] = n
        rows.append(row)
    return rows


def fetch_ssq_all(start: str = "03001") -> list[dict[str, str]]:
    end = _latest_end(SSQ_HISTORY)
    url = f"{SSQ_RANGE}?start={start}&end={end}"
    html = http_get_text(url, headers=HEADERS, encoding="gb2312")
    rows = _parse_ssq_rows(html)
    if not rows:
        raise FetchError("500.com ssq: no rows parsed")
    by_issue = {r["期号"]: r for r in rows}
    return [by_issue[k] for k in sorted(by_issue.keys())]


def fetch_dlt_all(start: str = "07001") -> list[dict[str, str]]:
    end = _latest_end(DLT_HISTORY)
    url = f"{DLT_RANGE}?start={start}&end={end}"
    html = http_get_text(url, headers=HEADERS, encoding="gb2312")
    rows = _parse_dlt_rows(html)
    if not rows:
        raise FetchError("500.com dlt: no rows parsed")
    by_issue = {r["期号"]: r for r in rows}
    return [by_issue[k] for k in sorted(by_issue.keys())]
