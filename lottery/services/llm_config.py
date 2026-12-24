"""大模型配置：支持 DeepSeek / 千问 / Ollama（及自定义 OpenAI 兼容）。"""

from __future__ import annotations

import json
from pathlib import Path
from typing import Any

import sources.storage as storage


def _config_path() -> Path:
    return storage.DATA_DIR / "llm_config.json"

# 官方兼容端点预设（均可走 LangChain ChatOpenAI）
PROVIDERS: dict[str, dict[str, Any]] = {
    "deepseek": {
        "label": "DeepSeek",
        "base_url": "https://api.deepseek.com/v1",
        "models": ["deepseek-chat", "deepseek-reasoner"],
        "default_model": "deepseek-chat",
        "need_key": True,
        "hint": "控制台复制 API Key；Base URL 用 https://api.deepseek.com/v1",
    },
    "qwen": {
        "label": "通义千问",
        "base_url": "https://dashscope.aliyuncs.com/compatible-mode/v1",
        "models": ["qwen-plus", "qwen-turbo", "qwen-max", "qwen-long"],
        "default_model": "qwen-plus",
        "need_key": True,
        "hint": "阿里云百炼 / DashScope API Key；兼容模式 endpoint 如上",
    },
    "ollama": {
        "label": "Ollama（本地）",
        "base_url": "http://127.0.0.1:11434/v1",
        "models": ["qwen2.5", "llama3.2", "deepseek-r1", "mistral"],
        "default_model": "qwen2.5",
        "need_key": False,
        "hint": "填写运行 Ollama 的地址。手机上填电脑局域网 IP，例如 http://192.168.1.8:11434/v1；Key 可留空",
    },
    "custom": {
        "label": "自定义 OpenAI 兼容",
        "base_url": "https://api.openai.com/v1",
        "models": [],
        "default_model": "gpt-4o-mini",
        "need_key": True,
        "hint": "任意 OpenAI 兼容网关，自行填写 URL / 模型 / Key",
    },
}

DEFAULTS: dict[str, Any] = {
    "provider": "deepseek",
    "base_url": PROVIDERS["deepseek"]["base_url"],
    "api_key": "",
    "model": PROVIDERS["deepseek"]["default_model"],
    "temperature": 0.4,
}

_RUNTIME: dict[str, Any] | None = None
_USE_RUNTIME = False


def enable_runtime(raw: dict[str, Any] | None = None) -> None:
    """手机端把配置留在内存，避免明文落盘。网站不调用。"""
    global _RUNTIME, _USE_RUNTIME
    _USE_RUNTIME = True
    cfg = dict(DEFAULTS)
    if isinstance(raw, dict):
        for k in DEFAULTS:
            if k in raw:
                cfg[k] = raw[k]
    if cfg.get("provider") not in PROVIDERS:
        cfg["provider"] = detect_provider(str(cfg.get("base_url") or ""))
    _RUNTIME = cfg


def list_providers() -> list[dict[str, Any]]:
    out = []
    for pid, info in PROVIDERS.items():
        out.append(
            {
                "id": pid,
                "label": info["label"],
                "base_url": info["base_url"],
                "models": info["models"],
                "default_model": info["default_model"],
                "need_key": info["need_key"],
                "hint": info["hint"],
            }
        )
    return out


def load_config() -> dict[str, Any]:
    if _USE_RUNTIME:
        cfg = dict(DEFAULTS)
        if isinstance(_RUNTIME, dict):
            for k in DEFAULTS:
                if k in _RUNTIME:
                    cfg[k] = _RUNTIME[k]
        if cfg.get("provider") not in PROVIDERS:
            cfg["provider"] = detect_provider(str(cfg.get("base_url") or ""))
        return cfg
    cfg = dict(DEFAULTS)
    path = _config_path()
    if path.exists():
        try:
            with path.open("r", encoding="utf-8") as f:
                raw = json.load(f)
            if isinstance(raw, dict):
                for k in DEFAULTS:
                    if k in raw:
                        cfg[k] = raw[k]
        except (OSError, json.JSONDecodeError):
            pass
    # 推断旧配置的 provider
    if cfg.get("provider") not in PROVIDERS:
        cfg["provider"] = detect_provider(str(cfg.get("base_url") or ""))
    return cfg


def detect_provider(base_url: str) -> str:
    u = (base_url or "").lower()
    if "deepseek.com" in u:
        return "deepseek"
    if "dashscope.aliyuncs.com" in u or "compatible-mode" in u:
        return "qwen"
    if "11434" in u or "ollama" in u:
        return "ollama"
    return "custom"


def _clean_key(raw: str) -> str:
    key = (raw or "").strip().strip('"').strip("'")
    if key.lower().startswith("bearer "):
        key = key[7:].strip()
    return key


def _normalize_base_url(url: str, provider: str | None = None) -> str:
    u = (url or "").strip().rstrip("/")
    host = u.lower()
    if host in {"https://api.deepseek.com", "http://api.deepseek.com"}:
        return u + "/v1"
    if host in {"http://127.0.0.1:11434", "http://localhost:11434"}:
        return u + "/v1"
    # 千问兼容模式缺 /v1 时补全
    if "dashscope.aliyuncs.com/compatible-mode" in host and not host.endswith("/v1"):
        return u + "/v1"
    if provider == "ollama" and u and not u.endswith("/v1"):
        return u + "/v1"
    return u


def save_config(payload: dict[str, Any]) -> dict[str, Any]:
    cfg = load_config()
    previous_endpoint = (cfg["provider"], _normalize_base_url(cfg.get("base_url") or "", cfg["provider"]))

    if "provider" in payload and payload.get("provider") in PROVIDERS:
        cfg["provider"] = payload["provider"]
        preset = PROVIDERS[cfg["provider"]]
        # 切换提供商时若未显式带 URL/模型，套用预设
        if "base_url" not in payload or not str(payload.get("base_url") or "").strip():
            cfg["base_url"] = preset["base_url"]
        if "model" not in payload or not str(payload.get("model") or "").strip():
            cfg["model"] = preset["default_model"]

    if "base_url" in payload and str(payload.get("base_url") or "").strip():
        cfg["base_url"] = str(payload.get("base_url") or "").strip()
    if "model" in payload and str(payload.get("model") or "").strip():
        cfg["model"] = str(payload.get("model") or "").strip()
    if "temperature" in payload and payload.get("temperature") not in (None, ""):
        try:
            t = float(payload["temperature"])
        except (TypeError, ValueError) as exc:
            raise ValueError("temperature 需为数字") from exc
        cfg["temperature"] = max(0.0, min(2.0, t))

    if cfg.get("provider") not in PROVIDERS:
        cfg["provider"] = detect_provider(cfg.get("base_url") or "")

    cfg["base_url"] = _normalize_base_url(cfg.get("base_url") or "", cfg["provider"])
    # 留空只复用同一提供商、同一接口的密钥。
    key = _clean_key(str(payload.get("api_key") or ""))
    if key and "*" not in key:
        cfg["api_key"] = key
    elif (cfg["provider"], cfg["base_url"]) != previous_endpoint:
        if PROVIDERS[cfg["provider"]]["need_key"]:
            raise ValueError("更换提供商或接口地址后，请填写对应的 API Key")
        cfg["api_key"] = ""
    if not cfg["base_url"]:
        raise ValueError("请填写 Base URL")
    if not cfg["model"]:
        raise ValueError("请填写模型名")

    if _USE_RUNTIME:
        global _RUNTIME
        _RUNTIME = dict(cfg)
        return public_config(cfg)
    storage.DATA_DIR.mkdir(parents=True, exist_ok=True)
    with _config_path().open("w", encoding="utf-8") as f:
        json.dump(cfg, f, ensure_ascii=False, indent=2)
    return public_config(cfg)


def public_config(cfg: dict[str, Any] | None = None) -> dict[str, Any]:
    cfg = cfg or load_config()
    provider = cfg.get("provider") if cfg.get("provider") in PROVIDERS else detect_provider(cfg.get("base_url") or "")
    need_key = PROVIDERS[provider]["need_key"]
    key = cfg.get("api_key") or ""
    masked = ""
    if key:
        masked = key[:4] + "*" * max(0, len(key) - 8) + key[-4:] if len(key) > 8 else "****"
    configured = bool(cfg.get("base_url") and cfg.get("model") and (key or not need_key))
    return {
        "provider": provider,
        "base_url": cfg.get("base_url") or "",
        "model": cfg.get("model") or "",
        "temperature": cfg.get("temperature", 0.4),
        "api_key_masked": masked,
        "configured": configured,
        "need_key": need_key,
        "providers": list_providers(),
    }


def require_config() -> dict[str, Any]:
    cfg = load_config()
    provider = cfg.get("provider") if cfg.get("provider") in PROVIDERS else detect_provider(cfg.get("base_url") or "")
    cfg["provider"] = provider
    cfg["base_url"] = _normalize_base_url(cfg.get("base_url") or "", provider)
    cfg["api_key"] = _clean_key(cfg.get("api_key") or "")
    if cfg.get("temperature") in (None, ""):
        cfg["temperature"] = DEFAULTS["temperature"]

    if not cfg.get("base_url"):
        raise ValueError("未配置 Base URL，请先在运维页填写大模型信息")
    if not cfg.get("model"):
        raise ValueError("未配置模型名，请先在运维页填写大模型信息")

    need_key = PROVIDERS[provider]["need_key"]
    if need_key and not cfg.get("api_key"):
        raise ValueError(f"{PROVIDERS[provider]['label']} 需要 API Key，请在运维页填写")
    # Ollama 兼容接口常要求非空 api_key 字段
    if not cfg.get("api_key"):
        cfg["api_key"] = "ollama"
    return cfg


def build_chat_model(*, temperature: float | None = None, max_tokens: int | None = None, timeout: int = 120):
    """构造 ChatOpenAI（DeepSeek / 千问兼容模式 / Ollama 均适用）。"""
    try:
        from langchain_openai import ChatOpenAI
    except ImportError as exc:
        raise ValueError("未安装 langchain-openai") from exc

    cfg = require_config()
    kwargs: dict[str, Any] = {
        "api_key": cfg["api_key"],
        "base_url": cfg["base_url"],
        "model": cfg["model"],
        "temperature": float(cfg["temperature"]) if temperature is None else temperature,
        "timeout": timeout,
    }
    if max_tokens is not None:
        kwargs["max_tokens"] = max_tokens
    return ChatOpenAI(**kwargs), cfg


def complete_chat(
    prompt: str,
    *,
    timeout: int = 120,
    max_tokens: int | None = None,
    temperature: float | None = None,
) -> tuple[str, dict[str, Any]]:
    """OpenAI 兼容 chat/completions。手机端没有 LangChain 时走这里。"""
    import requests

    cfg = require_config()
    url = str(cfg["base_url"]).rstrip("/") + "/chat/completions"
    payload: dict[str, Any] = {
        "model": cfg["model"],
        "temperature": float(cfg["temperature"]) if temperature is None else temperature,
        "messages": [{"role": "user", "content": prompt}],
    }
    if max_tokens is not None:
        payload["max_tokens"] = max_tokens
    try:
        resp = requests.post(
            url,
            json=payload,
            headers={
                "Authorization": f"Bearer {cfg['api_key']}",
                "Content-Type": "application/json",
            },
            timeout=timeout,
        )
    except requests.RequestException as exc:
        raise ValueError(f"连接失败：无法连接服务。{exc}") from exc
    if resp.status_code >= 400:
        err = resp.text[:300]
        if resp.status_code == 401:
            raise ValueError(f"大模型鉴权失败（401）：API Key 无效或与提供商不匹配。 详情：{err}")
        raise ValueError(f"大模型调用失败 HTTP {resp.status_code}：{err}")
    try:
        content = resp.json()["choices"][0]["message"]["content"]
    except Exception as exc:
        raise ValueError(f"大模型返回无法解析：{exc}") from exc
    if isinstance(content, list):
        content = "".join(
            (part.get("text") or "") if isinstance(part, dict) else str(part) for part in content
        )
    return str(content), cfg


def test_connection() -> dict[str, Any]:
    """用当前配置发一条极短请求，验证 Key / URL / 模型是否可用。"""
    try:
        import langchain_openai  # noqa: F401
    except ImportError:
        text, cfg = complete_chat("回复ok两个字母即可", temperature=0, max_tokens=16, timeout=45)
        return {
            "ok": True,
            "message": "连接成功",
            "provider": cfg.get("provider"),
            "base_url": cfg["base_url"],
            "model": cfg["model"],
            "sample": text[:80],
        }
    try:
        llm, cfg = build_chat_model(temperature=0, max_tokens=16, timeout=45)
        msg = llm.invoke("回复ok两个字母即可")
        text = getattr(msg, "content", "") or ""
        if isinstance(text, list):
            text = "".join(
                (p.get("text") or "") if isinstance(p, dict) else str(p) for p in text
            )
        return {
            "ok": True,
            "message": "连接成功",
            "provider": cfg.get("provider"),
            "base_url": cfg["base_url"],
            "model": cfg["model"],
            "sample": str(text)[:80],
        }
    except ValueError:
        raise
    except Exception as exc:  # noqa: BLE001
        err = str(exc)
        hint = ""
        if "401" in err or "invalid" in err.lower() or "Authentication" in err:
            hint = (
                "：请核对 API Key 是否完整有效；"
                "DeepSeek→https://api.deepseek.com/v1；"
                "千问→DashScope 兼容模式 URL；"
                "Ollama→确认本机 11434 已启动且已 pull 模型。"
            )
        if "Connection" in err or "connect" in err.lower() or "11434" in err:
            hint = "：无法连接服务，若用 Ollama 请先执行 ollama serve。"
        raise ValueError(f"连接失败{hint} {err}") from exc
