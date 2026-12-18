"""Per-game field layout and analysis parameters."""

from __future__ import annotations

GAMES = {
    "ssq": {
        "name": "双色球",
        "main_fields": [f"红球{i}" for i in range(1, 7)],
        "special_fields": ["蓝球"],
        "main_label": "红球",
        "special_label": "蓝球",
        "main_max": 33,
        "special_max": 16,
        "main_count": 6,
        "special_count": 1,
        "size_split": 17,
        "zones": [(1, 11), (12, 22), (23, 33)],
        "draw_weekdays": {1, 3, 6},  # Tue/Thu/Sun (Mon=0)
        "draw_weekday_labels": "周二、周四、周日",
        # JS Date#getDay(): Sun=0 … Sat=6
        "draw_weekdays_js": [0, 2, 4],
    },
    "dlt": {
        "name": "大乐透",
        "main_fields": [f"前区{i}" for i in range(1, 6)],
        "special_fields": ["后区1", "后区2"],
        "main_label": "前区",
        "special_label": "后区",
        "main_max": 35,
        "special_max": 12,
        "main_count": 5,
        "special_count": 2,
        "size_split": 18,
        "zones": [(1, 12), (13, 24), (25, 35)],
        "draw_weekdays": {0, 2, 5},  # Mon/Wed/Sat
        "draw_weekday_labels": "周一、周三、周六",
        "draw_weekdays_js": [1, 3, 6],
    },
}


def meta(game: str) -> dict:
    if game not in GAMES:
        raise ValueError(f"unknown game: {game}")
    return GAMES[game]
