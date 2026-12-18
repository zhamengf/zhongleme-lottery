# Lottery History Fetch Implementation Plan

> **For agentic workers:** Execute inline in this session. Skip git commits unless the user asks.

**Goal:** Bootstrap full SSQ/DLT history into separate CSVs, then support official-API incremental updates.

**Architecture:** CLI `fetch.py` with `bootstrap`/`update`; thin source modules for CWL, Sporttery, and 500.com; shared CSV IO + validation.

**Tech Stack:** Python 3.10+, `requests`, stdlib `csv`/`argparse`

## Global Constraints

- CSV `utf-8-sig`; fields per design spec only
- DLT issue codes normalized to 7 digits
- 500.com only in bootstrap; update uses official APIs
- Atomic CSV write; retry with backoff; no hard-coded cookies

---

### Task 1: Shared helpers + CSV storage

**Files:** Create `sources/__init__.py`, `sources/common.py`, `sources/storage.py`, `requirements.txt`

- [x] Implement HTTP get with retries, issue normalize, date parse, CSV read/write/merge, validators
- [x] Wire into sources and CLI

### Task 2: Data sources

**Files:** Create `sources/cwl_ssq.py`, `sources/sporttery_dlt.py`, `sources/chart500.py`

- [x] Paginate official APIs; parse 500.com history tables for SSQ (and DLT if needed for bootstrap parity)

### Task 3: CLI + bootstrap run

**Files:** Create `fetch.py`

- [x] `bootstrap` / `update [--game ssq|dlt]`
- [x] Run bootstrap and verify row counts / sample rows
