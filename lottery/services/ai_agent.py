"""LangChain Agent：内置 skill + 分析工具 → AI 推荐号码。"""

from __future__ import annotations

import json
import re
from pathlib import Path
from typing import Any

from analysis.cache import get_module_analysis
from analysis.game_meta import meta
from analysis.modules_catalog import MODULES
from sources.storage import load_rows

ROOT = Path(__file__).resolve().parent.parent
SKILL_PATH = ROOT / "skills" / "lottery_pick_skill.md"

ANALYSIS_MODULES_FOR_AI = (
    "frequency",
    "omission",
    "shape",
    "consecutive",
    "special",
)


class AiPickError(ValueError):
    """AI 选号失败。"""


def _skill_text() -> str:
    if SKILL_PATH.exists():
        return SKILL_PATH.read_text(encoding="utf-8")
    return "你是彩票选号助手，请基于工具数据推荐号码，仅供娱乐。"


def _compact_module(payload: dict[str, Any]) -> dict[str, Any]:
    """压缩分析 payload，避免撑爆上下文。"""
    out: dict[str, Any] = {
        "module": payload.get("module"),
        "title": payload.get("module_title") or payload.get("title"),
        "window": payload.get("window"),
    }
    charts = payload.get("charts") or {}
    tables = payload.get("tables") or {}
    stats = payload.get("stats") or {}
    # 常见字段择要
    for key in ("hot", "cold", "top_current", "summary", "items"):
        if key in tables:
            val = tables[key]
            out[key] = val[:12] if isinstance(val, list) else val
        if key in stats:
            val = stats[key]
            out[key] = val[:12] if isinstance(val, list) else val
    if "hot" in charts or "labels" in charts:
        out["chart_keys"] = list(charts.keys())[:8]
    # 形态分布类
    for key, val in list(stats.items())[:10]:
        if key not in out:
            if isinstance(val, list):
                out[key] = val[:10]
            elif isinstance(val, (dict, str, int, float)):
                out[key] = val
    explain = payload.get("explain") or {}
    if explain.get("summary"):
        out["explain"] = explain.get("summary")
    return out


def _build_tools(game: str, window: str):
    from langchain_core.tools import tool

    m = meta(game)

    @tool
    def get_game_rules() -> str:
        """返回当前彩种规则与号池范围。"""
        return json.dumps(
            {
                "game": game,
                "name": m["name"],
                "main_label": m["main_label"],
                "special_label": m["special_label"],
                "main_count": m["main_count"],
                "special_count": m["special_count"],
                "main_max": m["main_max"],
                "special_max": m["special_max"],
            },
            ensure_ascii=False,
        )

    @tool
    def get_analysis_digest() -> str:
        """获取频率/遗漏/形态/连号重号/特别号等分析摘要（当前窗口）。"""
        digest = []
        for mid in ANALYSIS_MODULES_FOR_AI:
            try:
                payload = get_module_analysis(game, mid, window)
                digest.append(_compact_module(payload))
            except Exception as exc:  # noqa: BLE001
                digest.append({"module": mid, "error": str(exc)})
        return json.dumps({"window": window, "modules": digest}, ensure_ascii=False)

    @tool
    def get_module_detail(module_id: str) -> str:
        """按模块 id 拉取更细的分析结果。module_id 如 frequency/omission/shape/consecutive/special。"""
        allowed = {x["id"] for x in MODULES}
        if module_id not in allowed:
            return json.dumps({"error": f"未知模块，可选: {sorted(allowed)}"}, ensure_ascii=False)
        try:
            payload = get_module_analysis(game, module_id, window)
            return json.dumps(_compact_module(payload), ensure_ascii=False)
        except Exception as exc:  # noqa: BLE001
            return json.dumps({"error": str(exc)}, ensure_ascii=False)

    @tool
    def get_recent_draws(n: int = 10) -> str:
        """返回最近 n 期开奖号码。"""
        n = max(1, min(30, int(n or 10)))
        rows = load_rows(game)[-n:]
        items = []
        for row in rows:
            items.append(
                {
                    "issue": row["期号"],
                    "date": row["开奖日期"],
                    "main": [row[f] for f in m["main_fields"]],
                    "special": [row[f] for f in m["special_fields"]],
                }
            )
        return json.dumps(items, ensure_ascii=False)

    return [get_game_rules, get_analysis_digest, get_module_detail, get_recent_draws]


def _extract_json(text: str) -> dict[str, Any]:
    text = (text or "").strip()
    if not text:
        raise AiPickError("模型未返回内容")
    try:
        return json.loads(text)
    except json.JSONDecodeError:
        pass
    fence = re.search(r"```(?:json)?\s*([\s\S]*?)```", text)
    if fence:
        try:
            return json.loads(fence.group(1).strip())
        except json.JSONDecodeError:
            pass
    start, end = text.find("{"), text.rfind("}")
    if start >= 0 and end > start:
        try:
            return json.loads(text[start : end + 1])
        except json.JSONDecodeError:
            pass
    raise AiPickError("无法解析模型输出为 JSON")


def _norm_nums(raw: Any, count: int, hi: int, label: str) -> list[int]:
    if not isinstance(raw, list):
        raise AiPickError(f"{label}格式无效")
    nums: list[int] = []
    for x in raw:
        try:
            n = int(str(x).strip())
        except (TypeError, ValueError) as exc:
            raise AiPickError(f"{label}含非法号码") from exc
        if n < 1 or n > hi:
            raise AiPickError(f"{label}超出范围 1-{hi}")
        nums.append(n)
    if len(nums) != count or len(set(nums)) != count:
        raise AiPickError(f"{label}需 {count} 个不重复号码")
    return sorted(nums)


def _validate_tickets(game: str, tickets_raw: Any, count: int) -> list[dict[str, Any]]:
    m = meta(game)
    if not isinstance(tickets_raw, list) or not tickets_raw:
        raise AiPickError("未得到有效 tickets")
    out: list[dict[str, Any]] = []
    for t in tickets_raw[:count]:
        if not isinstance(t, dict):
            continue
        main = _norm_nums(t.get("main"), m["main_count"], m["main_max"], m["main_label"])
        special = _norm_nums(t.get("special"), m["special_count"], m["special_max"], m["special_label"])
        odd = sum(1 for n in main if n % 2)
        big = sum(1 for n in main if n >= m["size_split"])
        out.append(
            {
                "main": [f"{n:02d}" for n in main],
                "special": [f"{n:02d}" for n in special],
                "sum": sum(main),
                "odd": odd,
                "big": big,
                "algo": "llm",
                "algo_name": "AI选号",
                "reason": str(t.get("reason") or "")[:120],
            }
        )
    if not out:
        raise AiPickError("模型号码未通过校验")
    return out


def _pick_args(game: str, params: dict[str, Any]) -> tuple[int, str, dict[str, Any]]:
    count = int(params.get("count") or 5)
    count = max(1, min(20, count))
    window = str(params.get("window") or "100")
    user_prefs = {
        "count": count,
        "window": window,
        "main_fixed": params.get("main_fixed") or [],
        "main_excluded": params.get("main_excluded") or [],
        "special_fixed": params.get("special_fixed") or [],
        "special_excluded": params.get("special_excluded") or [],
        "odd_min": params.get("odd_min"),
        "odd_max": params.get("odd_max"),
        "big_min": params.get("big_min"),
        "big_max": params.get("big_max"),
        "sum_min": params.get("sum_min"),
        "sum_max": params.get("sum_max"),
        "repeat_min": params.get("repeat_min"),
        "repeat_max": params.get("repeat_max"),
        "consecutive": params.get("consecutive") or "any",
        "strategy": params.get("strategy") or "random",
        "avoid_history": bool(params.get("avoid_history")),
    }
    return count, window, user_prefs


def _generate_http(game: str, count: int, window: str, user_prefs: dict[str, Any]) -> dict[str, Any]:
    """没有 LangChain 时，把规则和分析摘要一次交给 OpenAI 兼容接口。"""
    from services.llm_config import complete_chat

    m = meta(game)
    digest: dict[str, Any] = {}
    for module in ANALYSIS_MODULES_FOR_AI:
        try:
            digest[module] = _compact_module(get_module_analysis(game, module, window))
        except Exception as exc:  # noqa: BLE001
            digest[module] = {"error": str(exc)}
    rules = {
        "game": game,
        "name": m["name"],
        "main_label": m["main_label"],
        "special_label": m["special_label"],
        "main_count": m["main_count"],
        "special_count": m["special_count"],
        "main_max": m["main_max"],
        "special_max": m["special_max"],
    }
    prompt = (
        _skill_text()
        + "\n\n规则："
        + json.dumps(rules, ensure_ascii=False)
        + "\n分析摘要："
        + json.dumps(digest, ensure_ascii=False)
        + f"\n请为{m['name']}生成 {count} 注。用户约束："
        + json.dumps(user_prefs, ensure_ascii=False)
        + '\n只输出 JSON：{"summary":"...","tickets":[{"main":[1],"special":[1],"reason":"..."}]}'
        + "号码用整数，区内不重复，不要输出其它文字。"
    )
    try:
        text, cfg = complete_chat(prompt, timeout=120)
    except ValueError as exc:
        raise AiPickError(str(exc)) from exc
    data = _extract_json(text)
    tickets = _validate_tickets(game, data.get("tickets"), count)
    warnings: list[str] = []
    if len(tickets) < count:
        warnings.append(f"模型仅给出 {len(tickets)} 注有效号码")
    return {
        "game": game,
        "mode": "llm",
        "strategy": "http",
        "requested": count,
        "generated": len(tickets),
        "tickets": tickets,
        "warnings": warnings,
        "summary": str(data.get("summary") or "")[:300],
        "model": cfg["model"],
        "provider": cfg.get("provider"),
    }


def generate_ai_pick(game: str, params: dict[str, Any]) -> dict[str, Any]:
    if game not in ("ssq", "dlt"):
        raise AiPickError("未知彩种")

    count, window, user_prefs = _pick_args(game, params)
    try:
        from langchain_core.messages import HumanMessage
        from langgraph.prebuilt import create_react_agent
    except ImportError:
        return _generate_http(game, count, window, user_prefs)

    from services.llm_config import build_chat_model

    try:
        llm, cfg = build_chat_model(timeout=120)
    except ValueError as exc:
        raise AiPickError(str(exc)) from exc

    m = meta(game)
    tools = _build_tools(game, window)
    agent = create_react_agent(llm, tools, prompt=_skill_text())

    prompt = (
        f"请为彩种 {m['name']}（{game}）生成 {count} 注推荐号码。\n"
        f"用户偏好与约束 JSON：{json.dumps(user_prefs, ensure_ascii=False)}\n"
        "请先调用 get_game_rules 与 get_analysis_digest，必要时再调用其他工具，"
        "最后只输出规定的 JSON 结果。"
    )

    try:
        result = agent.invoke({"messages": [HumanMessage(content=prompt)]})
    except Exception as exc:  # noqa: BLE001
        err = str(exc)
        if "401" in err or "Authentication" in err or "invalid" in err.lower():
            raise AiPickError(
                "大模型鉴权失败（401）：API Key 无效或与提供商不匹配。"
                "请在运维页选择 DeepSeek / 千问 / Ollama，重新粘贴 Key 并「测试连接」。"
                f" 详情：{err}"
            ) from exc
        raise AiPickError(f"大模型调用失败：{exc}") from exc

    messages = result.get("messages") or []
    final_text = ""
    for msg in reversed(messages):
        content = getattr(msg, "content", None)
        if isinstance(content, str) and content.strip():
            final_text = content
            break
        if isinstance(content, list):
            parts = [p.get("text", "") for p in content if isinstance(p, dict)]
            joined = "".join(parts).strip()
            if joined:
                final_text = joined
                break

    data = _extract_json(final_text)
    tickets = _validate_tickets(game, data.get("tickets"), count)
    warnings: list[str] = []
    if len(tickets) < count:
        warnings.append(f"模型仅给出 {len(tickets)} 注有效号码")

    return {
        "game": game,
        "mode": "llm",
        "strategy": "langchain_agent",
        "requested": count,
        "generated": len(tickets),
        "tickets": tickets,
        "warnings": warnings,
        "summary": str(data.get("summary") or "")[:300],
        "model": cfg["model"],
        "provider": cfg.get("provider"),
    }
