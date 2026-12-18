#!/usr/bin/env bash
# 中奖么 · 内网启动脚本
set -euo pipefail
cd "$(dirname "$0")"

if [[ ! -x .venv/bin/python ]]; then
  echo "未找到 .venv，请先执行: python3 -m venv .venv && .venv/bin/pip install -r requirements.txt"
  exit 1
fi

export HOST="${HOST:-0.0.0.0}"
export PORT="${PORT:-5000}"
export FLASK_DEBUG="${FLASK_DEBUG:-0}"

echo "启动中奖么  http://${HOST}:${PORT}"
echo "本机访问    http://127.0.0.1:${PORT}"
echo "停止服务    Ctrl+C"
exec .venv/bin/python app.py
