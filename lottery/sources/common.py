"""Shared HTTP and parsing helpers."""

from __future__ import annotations

import re
import time
from typing import Any

import requests

DEFAULT_UA = (
    "Mozilla/5.0 (Macintosh; Intel Mac OS X 10_15_7) "
    "AppleWebKit/537.36 (KHTML, like Gecko) "
    "Chrome/131.0.0.0 Safari/537.36"
)


class FetchError(RuntimeError):
    """Raised when a remote source cannot be fetched after retries."""


def normalize_issue(code: str | int, *, width: int = 7) -> str:
    """Normalize draw issue codes to a fixed-width digit string."""
    digits = re.sub(r"\D", "", str(code).strip())
    if not digits:
        raise ValueError(f"invalid issue code: {code!r}")
    if len(digits) == 5 and width == 7:
        # Sporttery often returns YYNNN, e.g. 26130 -> 2026130
        return "20" + digits
    return digits.zfill(width) if len(digits) < width else digits


def parse_draw_date(raw: str) -> str:
    """Extract YYYY-MM-DD from strings like '2026-12-10(三)' or '2026-12-10'."""
    text = (raw or "").strip()
    match = re.search(r"(\d{4}-\d{2}-\d{2})", text)
    if not match:
        raise ValueError(f"invalid draw date: {raw!r}")
    return match.group(1)


def http_get_json(
    url: str,
    *,
    headers: dict[str, str] | None = None,
    params: dict[str, Any] | None = None,
    retries: int = 5,
    pause: float = 0.8,
) -> Any:
    """GET JSON with exponential backoff."""
    session_headers = {"User-Agent": DEFAULT_UA}
    if headers:
        session_headers.update(headers)

    last_error: Exception | None = None
    for attempt in range(retries):
        try:
            resp = requests.get(
                url,
                headers=session_headers,
                params=params,
                timeout=30,
            )
            if resp.status_code != 200 or not resp.text.strip():
                raise FetchError(
                    f"HTTP {resp.status_code} empty={not bool(resp.text.strip())} url={url}"
                )
            return resp.json()
        except Exception as exc:  # noqa: BLE001 - retry any transport/parse failure
            last_error = exc
            sleep_s = pause * (2**attempt)
            time.sleep(sleep_s)
    raise FetchError(f"failed after {retries} retries: {url}") from last_error


def http_get_text(
    url: str,
    *,
    headers: dict[str, str] | None = None,
    params: dict[str, Any] | None = None,
    encoding: str | None = None,
    retries: int = 5,
    pause: float = 0.8,
) -> str:
    """GET text with exponential backoff."""
    session_headers = {"User-Agent": DEFAULT_UA}
    if headers:
        session_headers.update(headers)

    last_error: Exception | None = None
    for attempt in range(retries):
        try:
            resp = requests.get(
                url,
                headers=session_headers,
                params=params,
                timeout=60,
            )
            if resp.status_code != 200 or not resp.text.strip():
                raise FetchError(
                    f"HTTP {resp.status_code} empty={not bool(resp.text.strip())} url={url}"
                )
            if encoding:
                resp.encoding = encoding
            return resp.text
        except Exception as exc:  # noqa: BLE001
            last_error = exc
            sleep_s = pause * (2**attempt)
            time.sleep(sleep_s)
    raise FetchError(f"failed after {retries} retries: {url}") from last_error


def pad2(n: str | int) -> str:
    return f"{int(n):02d}"
