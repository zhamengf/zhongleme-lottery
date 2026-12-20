"""手机端入口。界面仍使用和网站相同的 JSON。"""

from __future__ import annotations

import json
from urllib.parse import parse_qs, unquote, urlparse


def init(data_dir: str, llm_json: str = "") -> None:
    from sources.storage import set_data_dir
    from services.llm_config import enable_runtime

    set_data_dir(data_dir)
    raw = {}
    if llm_json and llm_json.strip():
        try:
            loaded = json.loads(llm_json)
            if isinstance(loaded, dict):
                raw = loaded
        except json.JSONDecodeError:
            raw = {}
    enable_runtime(raw)


def export_llm() -> str:
    from services.llm_config import load_config

    return json.dumps(load_config(), ensure_ascii=False)


def restore_llm(llm_json: str = "") -> None:
    from services.llm_config import enable_runtime

    raw = {}
    if llm_json and llm_json.strip():
        try:
            loaded = json.loads(llm_json)
            if isinstance(loaded, dict):
                raw = loaded
        except json.JSONDecodeError:
            raw = {}
    enable_runtime(raw)


def dispatch(method: str, path: str, body_text: str) -> str:
    try:
        code, payload = _route((method or "GET").upper(), path or "/", body_text or "")
    except Exception as exc:  # noqa: BLE001
        code, payload = 500, {"error": str(exc)}
    return json.dumps({"code": code, "body": payload}, ensure_ascii=False)


def _loads(text: str) -> dict:
    if not text.strip():
        return {}
    raw = json.loads(text)
    if not isinstance(raw, dict):
        raise ValueError("请求体不是对象")
    return raw


def _route(method: str, path: str, body_text: str):
    parsed = urlparse(path)
    parts = [unquote(p) for p in parsed.path.split("/") if p]
    query = {key: values[-1] for key, values in parse_qs(parsed.query).items()}
    if not parts or parts[0] != "api":
        return 404, {"error": "未知接口"}
    try:
        body = _loads(body_text) if method != "GET" else {}
    except (json.JSONDecodeError, ValueError) as exc:
        return 400, {"error": str(exc)}
    return _api(method, parts[1:], query, body)


def _api(method: str, parts: list[str], query: dict, body: dict):
    if not parts:
        return 404, {"error": "未知接口"}
    head = parts[0]
    if head == "meta" and method == "GET" and len(parts) == 1:
        return 200, _meta()
    if head == "query" and method == "GET" and len(parts) == 3 and parts[2] == "index":
        return _issue_index(parts[1])
    if head == "query" and len(parts) == 2:
        return _query(method, parts[1], body)
    if head == "prize" and method == "POST" and len(parts) == 2:
        return _prize(parts[1], body)
    if head == "pick" and method == "POST" and len(parts) in (2, 3):
        return _pick(parts[1], llm=len(parts) == 3 and parts[2] == "llm", body=body)
    if head == "analysis" and method == "GET" and len(parts) == 2:
        return _analysis(parts[1], query)
    if head == "ops":
        return _ops(method, parts[1:], query, body)
    return 404, {"error": "未知接口"}


def _meta() -> dict:
    from analysis.game_meta import GAMES
    from analysis.modules_catalog import MODULES, WINDOWS
    from analysis.theory import balanced_bounds

    def balance(info: dict) -> dict:
        band = balanced_bounds(info["main_max"], info["main_count"], info["size_split"])
        return {key: [band[key][0], band[key][1]] for key in ("odd", "big", "sum", "repeat")}

    def game_public(key: str, info: dict) -> dict:
        return {
            "id": key,
            "name": info["name"],
            "main_label": info["main_label"],
            "special_label": info["special_label"],
            "main_max": info["main_max"],
            "special_max": info["special_max"],
            "main_count": info["main_count"],
            "special_count": info["special_count"],
            "draw_weekday_labels": info["draw_weekday_labels"],
            "draw_weekdays_js": info["draw_weekdays_js"],
            "balance": balance(info),
        }

    return {
        "games": {key: game_public(key, info) for key, info in GAMES.items()},
        "modules": [{"id": m["id"], "title": m["title"], "summary": m["summary"]} for m in MODULES],
        "windows": WINDOWS,
    }


def _query_payload(game: str, result) -> dict:
    from sources.storage import latest_issue, load_rows

    rows = load_rows(game)
    payload = result.to_public()
    payload["total"] = len(rows)
    payload["latest_issue"] = latest_issue(game)
    payload["latest_date"] = rows[-1]["开奖日期"] if rows else None
    return payload


def _issue_index(game: str):
    from analysis.game_meta import GAMES
    from sources.storage import load_rows

    if game not in GAMES:
        return 404, {"error": "未知彩种"}
    rows = sorted(load_rows(game), key=lambda row: row["期号"], reverse=True)
    return 200, {"items": [{"issue": row["期号"], "date": row["开奖日期"]} for row in rows]}


def _query(method: str, game: str, body: dict):
    from analysis.game_meta import GAMES
    from services.query import latest_draw, query_draw

    if game not in GAMES:
        return 404, {"error": "未知彩种"}
    if method == "GET":
        result = latest_draw(game)
        if result is None:
            return 404, {"status": "not_found", "message": "暂无开奖数据", "game": game, "detail": None}
        return 200, _query_payload(game, result)
    if method != "POST":
        return 404, {"error": "未知接口"}
    result = query_draw(game, issue=body.get("issue") or None, draw_date=body.get("draw_date") or None)
    code = 200 if result.status in ("found", "not_drawn", "not_found") else 400
    return code, _query_payload(game, result)


def _prize(game: str, body: dict):
    from analysis.game_meta import GAMES
    from services.prize import check_prize

    if game not in GAMES:
        return 404, {"ok": False, "error": "未知彩种"}
    out = check_prize(
        game,
        main=body.get("main"),
        special=body.get("special"),
        issue=body.get("issue") or None,
        draw_date=body.get("draw_date") or None,
    )
    return (200 if out.get("ok") else 400), out


def _pick(game: str, *, llm: bool, body: dict):
    from analysis.game_meta import GAMES
    from services.ai_agent import AiPickError, generate_ai_pick
    from services.picker import PickError, generate

    if game not in GAMES:
        return 404, {"error": "unknown game"}
    try:
        if llm:
            return 200, generate_ai_pick(game, body)
        return 200, generate(game, body)
    except (PickError, AiPickError, ValueError) as exc:
        return 400, {"error": str(exc)}


def _analysis(game: str, query: dict):
    from analysis.cache import get_module_analysis
    from analysis.game_meta import GAMES
    from analysis.modules_catalog import MODULES, MODULE_MAP, WINDOW_MAP

    if game not in GAMES:
        return 404, {"error": "unknown game"}
    module = query.get("module") or ""
    window = query.get("window") or "100"
    if module not in MODULE_MAP:
        return 400, {"error": "unknown module", "modules": [item["id"] for item in MODULES]}
    if window not in WINDOW_MAP:
        return 400, {"error": "unknown window"}
    try:
        return 200, get_module_analysis(game, module, window, force=query.get("force") == "1")
    except Exception as exc:  # noqa: BLE001
        return 500, {"error": str(exc)}


def _ops(method: str, parts: list[str], query: dict, body: dict):
    from services.llm_config import load_config, public_config, save_config, test_connection
    from services.ops import OpsError, delete_row, list_rows, sync_network, upsert_row

    if parts == ["llm"] and method == "GET":
        return 200, public_config(load_config())
    if parts == ["llm"] and method == "POST":
        try:
            return 200, save_config(body)
        except ValueError as exc:
            return 400, {"error": str(exc)}
    if parts == ["llm", "test"] and method == "POST":
        try:
            return 200, test_connection()
        except ValueError as exc:
            return 400, {"ok": False, "error": str(exc)}
    if len(parts) < 2:
        return 404, {"error": "未知接口"}
    game = parts[0]
    from analysis.game_meta import GAMES

    if game not in GAMES:
        return 404, {"error": "未知彩种"}
    try:
        if parts[1:] == ["rows"] and method == "GET":
            return 200, list_rows(
                game,
                q=query.get("q") or "",
                page=int(query.get("page") or 1),
                size=int(query.get("size") or 30),
            )
        if parts[1:] == ["upsert"] and method == "POST":
            return 200, upsert_row(game, body)
        if len(parts) == 3 and parts[1] == "row" and method == "DELETE":
            return 200, delete_row(game, parts[2])
        if parts[1:] == ["sync"] and method == "POST":
            return 200, sync_network(game)
    except OpsError as exc:
        return 400, {"error": str(exc)}
    return 404, {"error": "未知接口"}
