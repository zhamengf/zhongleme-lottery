# 双色球 / 大乐透历史开奖数据抓取设计

日期：2026-12-11  
状态：待用户确认后进入实现计划

## 目标

一次性抓取双色球与大乐透全部可获得的历史开奖数据，分别存为 CSV；之后用官网接口做增量更新。

不包含：预测、UI、数据库、奖级/销售额等扩展字段。

## 数据产物

| 文件 | 彩种 |
|------|------|
| `data/ssq.csv` | 双色球 |
| `data/dlt.csv` | 大乐透 |

编码：`utf-8-sig`。记录按期号升序。

### 双色球字段

`期号,开奖日期,红球1,红球2,红球3,红球4,红球5,红球6,蓝球`

- 期号：官网 7 位字符串，如 `2026130`
- 开奖日期：`YYYY-MM-DD`
- 红球：1–33，共 6 个，互不重复
- 蓝球：1–16

### 大乐透字段

`期号,开奖日期,前区1,前区2,前区3,前区4,前区5,后区1,后区2`

- 期号：体彩接口若返回 5 位（如 `26130`），写入时统一补成 7 位（`2026130`）
- 开奖日期：`YYYY-MM-DD`
- 前区：1–35，共 5 个；后区：1–12，共 2 个

## 数据源策略

### Bootstrap（一次性，方案 C）

| 彩种 | 策略 |
|------|------|
| 大乐透 | 体彩官网分页拉全历史 |
| 双色球 | 500.com 拉全历史（含约 2003–2012）；官网可拿到的近期期用官网结果覆盖同号期 |

500.com 仅用于 bootstrap，日常增量不再依赖。

### Update（日常，方案 A）

| 彩种 | 接口 |
|------|------|
| 双色球 | 福彩网 `findDrawNotice`（`name=ssq`） |
| 大乐透 | 体彩网 `getHistoryPageListV1.qry`（`gameNo=85`） |

流程：读本地 CSV 最新期号 → 只拉更新期 → 按期号去重合并 → 升序写回。

说明：福彩官网改版后，双色球接口通常只保留约 2013 年起数据；更早期历史仅通过 bootstrap 的 500.com 补齐。之后增量只要官网有新期即可。

## 项目结构

```
彩票/
  fetch.py                 # 入口：bootstrap / update
  sources/
    cwl_ssq.py             # 福彩官网双色球
    sporttery_dlt.py       # 体彩官网大乐透
    chart500.py            # 500.com 历史页（仅 bootstrap）
  data/
    ssq.csv
    dlt.csv
  requirements.txt
  docs/superpowers/specs/
    2026-12-11-lottery-history-fetch-design.md
```

## 请求与可靠性

- 合理 `User-Agent` 与 `Referer`；不硬编码 cookie
- 分页请求间隔约 0.5–1 秒
- 单页失败：指数退避重试（最多 3–5 次）
- 仍失败：非零退出；先写临时文件再原子替换，避免损坏已有完整 CSV
- 官网 WAF / 空响应：打印明确错误，提示稍后重试 `update`

## 校验

写盘前校验：

- 期号唯一
- 号码个数与取值范围正确
- 日期可解析为 `YYYY-MM-DD`
- 增量合并时跳过已有期号

## 用法

```bash
pip install -r requirements.txt
python fetch.py bootstrap              # 一次性全量（方案 C）
python fetch.py update                 # 日常增量（方案 A）
python fetch.py update --game ssq      # 只更新双色球
python fetch.py update --game dlt      # 只更新大乐透
```

## 范围外

- 奖池、销售额、各奖级注数/奖金
- 预测、回测、可视化
- 定时任务 / 守护进程（可由用户自行 cron 调用 `update`）
