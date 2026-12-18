#!/usr/bin/env python3
"""Flask web UI for lottery query and analysis."""

from __future__ import annotations

import os
import random

from flask import Flask, flash, jsonify, redirect, render_template, request, url_for

from analysis.cache import get_module_analysis
from analysis.game_meta import GAMES
from analysis.modules_catalog import MODULE_MAP, MODULES, WINDOW_MAP, WINDOWS
from analysis.theory import balanced_bounds
from services.ai_agent import AiPickError, generate_ai_pick
from services.llm_config import load_config, public_config, save_config, test_connection
from services.ops import OpsError, delete_row, list_rows, sync_network, upsert_row
from services.picker import PickError, generate
from services.prize import check_prize
from services.query import latest_draw, query_draw
from slogans import LUCKY_SLOGANS
from sources.storage import latest_issue, load_rows

app = Flask(__name__)
app.secret_key = "lottery-local-dev-only"


@app.context_processor
def inject_globals():
    return {
        "games": GAMES,
        "modules": MODULES,
        "windows": WINDOWS,
        "lucky_slogan": random.choice(LUCKY_SLOGANS),
    }


@app.get("/")
def index():
    return redirect(url_for("query_page", game="ssq"))


def _game_public(key: str, info: dict) -> dict:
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
        "balance": _balance_public(info),
    }


def _balance_public(info: dict) -> dict:
    band = balanced_bounds(info["main_max"], info["main_count"], info["size_split"])
    return {key: [band[key][0], band[key][1]] for key in ("odd", "big", "sum", "repeat")}


@app.get("/api/meta")
def api_meta():
    return jsonify(
        {
            "games": {key: _game_public(key, info) for key, info in GAMES.items()},
            "modules": [{"id": m["id"], "title": m["title"], "summary": m["summary"]} for m in MODULES],
            "windows": WINDOWS,
        }
    )


def _query_payload(game: str, result) -> dict:
    rows = load_rows(game)
    payload = result.to_public()
    payload["total"] = len(rows)
    payload["latest_issue"] = latest_issue(game)
    payload["latest_date"] = rows[-1]["开奖日期"] if rows else None
    return payload


@app.get("/api/query/<game>")
def api_query_latest(game: str):
    if game not in GAMES:
        return jsonify({"error": "未知彩种"}), 404
    result = latest_draw(game)
    if result is None:
        return jsonify({"status": "not_found", "message": "暂无开奖数据", "game": game, "detail": None}), 404
    return jsonify(_query_payload(game, result))


@app.post("/api/query/<game>")
def api_query(game: str):
    if game not in GAMES:
        return jsonify({"error": "未知彩种"}), 404
    body = request.get_json(silent=True) or {}
    result = query_draw(
        game,
        issue=(body.get("issue") or None),
        draw_date=(body.get("draw_date") or None),
    )
    code = 200 if result.status in ("found", "not_drawn", "not_found") else 400
    return jsonify(_query_payload(game, result)), code


@app.route("/query/<game>", methods=["GET", "POST"])
def query_page(game: str):
    if game not in GAMES:
        return redirect(url_for("query_page", game="ssq"))

    form = {"issue": "", "draw_date": ""}
    result = None
    if request.method == "POST":
        form["issue"] = (request.form.get("issue") or "").strip()
        form["draw_date"] = (request.form.get("draw_date") or "").strip()
        result = query_draw(
            game,
            issue=form["issue"] or None,
            draw_date=form["draw_date"] or None,
        )
        if result.status == "error":
            flash(result.message, "error")
    else:
        result = latest_draw(game)

    rows = load_rows(game)
    return render_template(
        "query.html",
        game=game,
        form=form,
        result=result,
        latest_issue=latest_issue(game),
        latest_date=rows[-1]["开奖日期"] if rows else None,
        total=len(rows),
    )


@app.post("/api/prize/<game>")
def api_prize(game: str):
    if game not in GAMES:
        return jsonify({"ok": False, "error": "未知彩种"}), 404
    body = request.get_json(silent=True) or {}
    out = check_prize(
        game,
        main=body.get("main"),
        special=body.get("special"),
        issue=body.get("issue") or None,
        draw_date=body.get("draw_date") or None,
    )
    return jsonify(out), (200 if out.get("ok") else 400)


@app.get("/pick/<game>")
def pick_page(game: str):
    if game not in GAMES:
        return redirect(url_for("pick_page", game="ssq"))
    info = GAMES[game]
    odd, big, total, repeat = (
        balanced_bounds(info["main_max"], info["main_count"], info["size_split"])[key]
        for key in ("odd", "big", "sum", "repeat")
    )
    return render_template(
        "pick.html",
        game=game,
        latest_issue=latest_issue(game),
        total=len(load_rows(game)),
        band_odd=odd,
        band_big=big,
        band_sum=total,
        band_repeat=repeat,
    )


@app.post("/api/pick/<game>")
def api_pick(game: str):
    if game not in GAMES:
        return jsonify({"error": "unknown game"}), 404
    try:
        return jsonify(generate(game, request.get_json(silent=True) or {}))
    except PickError as exc:
        return jsonify({"error": str(exc)}), 400


@app.post("/api/pick/<game>/llm")
def api_pick_llm(game: str):
    if game not in GAMES:
        return jsonify({"error": "unknown game"}), 404
    try:
        return jsonify(generate_ai_pick(game, request.get_json(silent=True) or {}))
    except (AiPickError, ValueError) as exc:
        return jsonify({"error": str(exc)}), 400


@app.get("/analysis/<game>")
def analysis_page(game: str):
    if game not in GAMES:
        return redirect(url_for("analysis_page", game="ssq"))
    module = request.args.get("module") or MODULES[0]["id"]
    window = request.args.get("window") or "100"
    if module not in MODULE_MAP:
        module = MODULES[0]["id"]
    if window not in WINDOW_MAP:
        window = "100"
    rows = load_rows(game)
    return render_template(
        "analysis.html",
        game=game,
        module=module,
        window=window,
        latest_issue=latest_issue(game),
        total=len(rows),
    )


@app.get("/api/analysis/<game>")
def api_analysis(game: str):
    if game not in GAMES:
        return jsonify({"error": "unknown game"}), 404
    module = request.args.get("module") or ""
    window = request.args.get("window") or "100"
    force = request.args.get("force") == "1"
    if module not in MODULE_MAP:
        return jsonify({"error": "unknown module", "modules": [m["id"] for m in MODULES]}), 400
    if window not in WINDOW_MAP:
        return jsonify({"error": "unknown window"}), 400
    try:
        payload = get_module_analysis(game, module, window, force=force)
        return jsonify(payload)
    except Exception as exc:  # noqa: BLE001
        return jsonify({"error": str(exc)}), 500


@app.get("/ops/<game>")
def ops_page(game: str):
    if game not in GAMES:
        return redirect(url_for("ops_page", game="ssq"))
    return render_template(
        "ops.html",
        game=game,
        latest_issue=latest_issue(game),
        total=len(load_rows(game)),
    )


@app.get("/api/ops/<game>/rows")
def api_ops_rows(game: str):
    if game not in GAMES:
        return jsonify({"error": "未知彩种"}), 404
    try:
        return jsonify(
            list_rows(
                game,
                q=request.args.get("q") or "",
                page=int(request.args.get("page") or 1),
                size=int(request.args.get("size") or 30),
            )
        )
    except OpsError as exc:
        return jsonify({"error": str(exc)}), 400


@app.post("/api/ops/<game>/upsert")
def api_ops_upsert(game: str):
    if game not in GAMES:
        return jsonify({"error": "未知彩种"}), 404
    try:
        return jsonify(upsert_row(game, request.get_json(silent=True) or {}))
    except OpsError as exc:
        return jsonify({"error": str(exc)}), 400


@app.delete("/api/ops/<game>/row/<issue>")
def api_ops_delete(game: str, issue: str):
    if game not in GAMES:
        return jsonify({"error": "未知彩种"}), 404
    try:
        return jsonify(delete_row(game, issue))
    except OpsError as exc:
        return jsonify({"error": str(exc)}), 400


@app.post("/api/ops/<game>/sync")
def api_ops_sync(game: str):
    if game not in GAMES:
        return jsonify({"error": "未知彩种"}), 404
    try:
        return jsonify(sync_network(game))
    except OpsError as exc:
        return jsonify({"error": str(exc)}), 400


@app.get("/api/ops/llm")
def api_ops_llm_get():
    return jsonify(public_config(load_config()))


@app.post("/api/ops/llm")
def api_ops_llm_save():
    try:
        return jsonify(save_config(request.get_json(silent=True) or {}))
    except ValueError as exc:
        return jsonify({"error": str(exc)}), 400


@app.post("/api/ops/llm/test")
def api_ops_llm_test():
    try:
        return jsonify(test_connection())
    except ValueError as exc:
        return jsonify({"ok": False, "error": str(exc)}), 400


def main():
    host = os.environ.get("HOST", "0.0.0.0")
    port = int(os.environ.get("PORT", "5000"))
    debug = os.environ.get("FLASK_DEBUG", "0") == "1"
    app.run(host=host, port=port, debug=debug)


if __name__ == "__main__":
    main()
