"""对照开奖号码核奖：双色球 / 大乐透奖级与兑奖提醒。"""

from __future__ import annotations

from dataclasses import dataclass
from typing import Any

from analysis.game_meta import meta
from services.query import QueryResult, _format_balls, _find_by_date, _find_by_issue, _parse_date, _parse_issue, latest_draw
from sources.storage import load_rows

# 奖级：tier 数字越小越大；band = big | mid | small | none
# 奖金文案为常见固定奖参考，浮动奖以官方公告为准


@dataclass
class PrizeHit:
    tier: int | None  # 1..n or None
    name: str
    match: str  # 如 5+1
    band: str  # big | mid | small | none
    prize_hint: str
    tip: str
    main_hit: int
    special_hit: int


def _ssq_prize(rm: int, bm: int) -> PrizeHit:
    key = (rm, bm)
    table = {
        (6, 1): (1, "一等奖", "浮动", "big"),
        (6, 0): (2, "二等奖", "浮动", "big"),
        (5, 1): (3, "三等奖", "固定约 3000 元", "mid"),
        (5, 0): (4, "四等奖", "固定 200 元", "small"),
        (4, 1): (4, "四等奖", "固定 200 元", "small"),
        (4, 0): (5, "五等奖", "固定 10 元", "small"),
        (3, 1): (5, "五等奖", "固定 10 元", "small"),
        (2, 1): (6, "六等奖", "固定 5 元", "small"),
        (1, 1): (6, "六等奖", "固定 5 元", "small"),
        (0, 1): (6, "六等奖", "固定 5 元", "small"),
    }
    if key in table:
        tier, name, prize, band = table[key]
        return PrizeHit(tier, name, f"{rm}+{bm}", band, prize, "", rm, bm)
    return PrizeHit(None, "未中奖", f"{rm}+{bm}", "none", "—", "", rm, bm)


def _dlt_prize(fm: int, bm: int) -> PrizeHit:
    """现行七奖级规则（前区+后区）。"""
    key = (fm, bm)
    table = {
        (5, 2): (1, "一等奖", "浮动（封顶规则以官方为准）", "big"),
        (5, 1): (2, "二等奖", "浮动（封顶规则以官方为准）", "big"),
        (5, 0): (3, "三等奖", "固定奖（常见 5000/6666 元档）", "mid"),
        (4, 2): (3, "三等奖", "固定奖（常见 5000/6666 元档）", "mid"),
        (4, 1): (4, "四等奖", "固定奖（常见 300/380 元档）", "small"),
        (4, 0): (5, "五等奖", "固定奖（常见 150/200 元档）", "small"),
        (3, 2): (5, "五等奖", "固定奖（常见 150/200 元档）", "small"),
        (3, 1): (6, "六等奖", "固定奖（常见 15/18 元档）", "small"),
        (2, 2): (6, "六等奖", "固定奖（常见 15/18 元档）", "small"),
        (3, 0): (7, "七等奖", "固定奖（常见 5/7 元档）", "small"),
        (2, 1): (7, "七等奖", "固定奖（常见 5/7 元档）", "small"),
        (1, 2): (7, "七等奖", "固定奖（常见 5/7 元档）", "small"),
        (0, 2): (7, "七等奖", "固定奖（常见 5/7 元档）", "small"),
    }
    if key in table:
        tier, name, prize, band = table[key]
        return PrizeHit(tier, name, f"{fm}+{bm}", band, prize, "", fm, bm)
    return PrizeHit(None, "未中奖", f"{fm}+{bm}", "none", "—", "", fm, bm)


def _tip(game: str, band: str, name: str) -> str:
    game_name = meta(game)["name"]
    if band == "none":
        return (
            f"这期没中也没关系，开奖本就是随机的。"
            f"留着期待下一期{game_name}，量力而行、开心就好。"
        )
    if band == "small":
        return (
            f"恭喜中了{name}！请尽快携带中奖彩票到任意同玩法彩票投注站兑奖；"
            f"兑奖期限一般为开奖之日起 60 个自然日，逾期视为弃奖。"
            f"保管好彩票，避免污损、折叠导致无法识别。"
        )
    if band == "mid":
        return (
            f"恭喜中了{name}！请在开奖之日起 60 日内兑奖。"
            f"金额较大时建议携带有效身份证件，到官方指定兑奖点或省市彩票中心办理；"
            f"具体门槛与地点以当地福彩/体彩公告为准。保管好彩票原件，勿拍照发到社交平台。"
        )
    # big
    return (
        f"恭喜！疑似中得{name}（浮动奖）。请务必："
        f"①立即妥善保管中奖彩票原件，勿折叠污损、勿公开晒票；"
        f"②自开奖之日起 60 个自然日内，持彩票与有效身份证件到省级（或官方指定）兑奖中心办理；"
        f"③大额奖金依法计税，以兑奖窗口说明为准；"
        f"④不要轻信代兑、中介或陌生来电。实际奖金与兑奖细则以{game_name}官方公告为准。"
    )


def _parse_nums(raw: str | list[Any] | None, count: int, hi: int, label: str) -> list[int]:
    if raw is None:
        raise ValueError(f"请填写{label}")
    if isinstance(raw, str):
        parts = [p for p in raw.replace("，", ",").replace(" ", ",").split(",") if p.strip()]
        if len(parts) == 1 and len(parts[0]) >= count * 2 and parts[0].isdigit():
            # 紧凑串如 010203040506
            s = parts[0]
            if len(s) == count * 2:
                parts = [s[i : i + 2] for i in range(0, len(s), 2)]
        nums = []
        for p in parts:
            try:
                nums.append(int(p))
            except ValueError as exc:
                raise ValueError(f"{label}含非法号码") from exc
    else:
        nums = []
        for x in raw:
            try:
                nums.append(int(x))
            except (TypeError, ValueError) as exc:
                raise ValueError(f"{label}含非法号码") from exc
    if len(nums) != count:
        raise ValueError(f"{label}需选择 {count} 个号码")
    if len(set(nums)) != len(nums):
        raise ValueError(f"{label}不能重复")
    for n in nums:
        if n < 1 or n > hi:
            raise ValueError(f"{label}号码需在 01–{hi:02d}")
    return sorted(nums)


def check_prize(
    game: str,
    *,
    main: str | list[Any] | None,
    special: str | list[Any] | None,
    issue: str | None = None,
    draw_date: str | None = None,
) -> dict[str, Any]:
    if game not in ("ssq", "dlt"):
        return {"ok": False, "error": "未知彩种"}

    m = meta(game)
    try:
        user_main = _parse_nums(main, m["main_count"], m["main_max"], m["main_label"])
        user_sp = _parse_nums(special, m["special_count"], m["special_max"], m["special_label"])
    except ValueError as exc:
        return {"ok": False, "error": str(exc)}

    issue_q = _parse_issue(issue) if issue else None
    date_q = _parse_date(draw_date) if draw_date else None
    if issue and issue.strip() and not issue_q:
        return {"ok": False, "error": "期号格式无效"}
    if draw_date and draw_date.strip() and not date_q:
        return {"ok": False, "error": "日期格式无效"}

    rows = load_rows(game)
    row = None
    if issue_q:
        row = _find_by_issue(rows, issue_q)
    elif date_q:
        row = _find_by_date(rows, date_q)
    else:
        latest = latest_draw(game)
        row = latest.row if latest and latest.status == "found" else None

    if not row:
        return {"ok": False, "error": "未找到对应开奖记录，请先按期号或日期查询开奖"}

    draw = _format_balls(game, row)
    draw_main = {int(x) for x in draw["main"]}
    draw_sp = {int(x) for x in draw["special"]}
    rm = len(set(user_main) & draw_main)
    bm = len(set(user_sp) & draw_sp)

    hit = _ssq_prize(rm, bm) if game == "ssq" else _dlt_prize(rm, bm)
    hit.tip = _tip(game, hit.band, hit.name)

    return {
        "ok": True,
        "game": game,
        "draw": draw,
        "bet": {
            "main": [f"{n:02d}" for n in user_main],
            "special": [f"{n:02d}" for n in user_sp],
            "main_label": m["main_label"],
            "special_label": m["special_label"],
        },
        "main_hit": hit.main_hit,
        "special_hit": hit.special_hit,
        "match": hit.match,
        "tier": hit.tier,
        "name": hit.name,
        "band": hit.band,
        "prize_hint": hit.prize_hint,
        "tip": hit.tip,
        "won": hit.band != "none",
    }
