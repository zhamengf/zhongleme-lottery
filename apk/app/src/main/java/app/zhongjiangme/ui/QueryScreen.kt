package app.zhongjiangme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.filled.CalendarMonth
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.ConfirmationNumber
import androidx.compose.material.icons.automirrored.filled.ShowChart
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.data.IssuePoint
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.Meta
import app.zhongjiangme.data.OpsItem
import app.zhongjiangme.data.OpsPage
import app.zhongjiangme.data.PrizeResult
import app.zhongjiangme.data.nextDraw
import java.time.LocalDate
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@Composable
fun QueryScreen(
    api: LotteryApi,
    gameId: String,
    onGame: (String) -> Unit,
    recent: OpsPage?,
    error: String,
    onRetry: () -> Unit,
    historyRequested: Boolean,
    onHistoryHandled: () -> Unit,
    onRandom: () -> Unit,
    onTrend: () -> Unit,
) {
    val rows = recent?.items.orEmpty()
    val latest = rows.firstOrNull()
    var browsing by remember(gameId) { mutableStateOf(false) }
    var selected by remember(gameId) { mutableStateOf<IssuePoint?>(null) }
    var checking by remember(gameId) { mutableStateOf<String?>(null) }
    var search by remember(gameId) { mutableStateOf("") }
    fun browse() {
        search = ""
        browsing = true
    }
    LaunchedEffect(historyRequested) {
        if (historyRequested) {
            browse()
            onHistoryHandled()
        }
    }
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 18.dp)) {
        GameSwitch(gameId, onPick = onGame)
        Spacer(Modifier.height(12.dp))
        if (latest == null) {
            Panel {
                if (recent == null && error.isBlank()) {
                    LinearProgressIndicator(Modifier.fillMaxWidth(), color = Primary)
                    Text("正在加载本地开奖数据", color = Muted)
                } else {
                    Text(error.ifBlank { "暂无开奖数据" })
                    GhostButton("重新加载", onClick = onRetry)
                }
            }
        } else {
            DrawTicket(latest, true) { selected = IssuePoint(latest.issue, latest.date) }
        }
        Row(Modifier.fillMaxWidth().padding(vertical = 18.dp)) {
            Shortcut("按期查询", Icons.Filled.CalendarMonth, Color(0xFF0AA87A)) { browse() }
            Shortcut("手动核奖", Icons.Filled.ConfirmationNumber, Color(0xFFF99135), -9f) {
                if (latest != null) checking = latest.issue else browse()
            }
            Shortcut("随机选号", Icons.Filled.Casino, Color(0xFF438AEF), 9f, onRandom)
            Shortcut("号码走势", Icons.AutoMirrored.Filled.ShowChart, Color(0xFF9068DF), onClick = onTrend)
        }
        Panel {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("历史开奖", Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp)
                Row(Modifier.clickable { browse() }.padding(vertical = 5.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text("查看全部", color = Muted, fontSize = 13.sp)
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, null, Modifier.size(18.dp), tint = Muted)
                }
            }
            rows.drop(1).take(5).forEachIndexed { index, row ->
                if (index > 0) HorizontalDivider(color = Hairline)
                Record(row) { selected = IssuePoint(row.issue, row.date) }
            }
            if (recent != null) {
                TextButton(onClick = ::browse, modifier = Modifier.fillMaxWidth()) { Text("查看全部 ${recent.total} 期") }
            }
        }
        Spacer(Modifier.height(20.dp))
    }
    val issue = checking
    if (issue != null) {
        CheckTicket(api, gameId, issue) { checking = null }
    } else if (browsing || selected != null) {
        DrawBrowser(
            api, gameId, rows, selected, search, { search = it },
            onSelect = { selected = it },
            onCheck = { checking = it },
            onClose = { if (selected != null) selected = null else browsing = false },
        )
    }
}

@Composable
private fun RowScope.Shortcut(label: String, icon: ImageVector, tint: Color, angle: Float = 0f, onClick: () -> Unit) {
    Column(
        Modifier.weight(1f).clip(RoundedCornerShape(12.dp)).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Box(
            Modifier.size(31.dp).rotate(angle).background(
                Brush.verticalGradient(listOf(tint.copy(alpha = .62f), tint)), RoundedCornerShape(9.dp),
            ), contentAlignment = Alignment.Center,
        ) { Icon(icon, null, Modifier.size(22.dp), tint = Color.White) }
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.Medium)
    }
}

private fun dayLabel(date: String): String {
    val day = runCatching { LocalDate.parse(date).dayOfWeek.value }.getOrNull() ?: return date
    return "$date  周${"一二三四五六日"[day - 1]}"
}

@Composable
private fun Record(row: OpsItem, onClick: () -> Unit) {
    Column(Modifier.fillMaxWidth().clickable(onClick = onClick).padding(vertical = 5.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("第 ${row.issue} 期", Modifier.weight(1f), fontSize = 14.sp, fontWeight = FontWeight.Medium)
            Text(dayLabel(row.date), color = Muted, fontSize = 12.sp)
        }
        FitBalls(row.main, row.special)
    }
}

@Composable
private fun DrawTicket(row: OpsItem, latest: Boolean, onClick: (() -> Unit)? = null) {
    val bg = if (onClick == null) Card else Canvas
    val line = Hairline
    val main = row.main.mapNotNull { it.toIntOrNull() }
    val odd = main.count { it % 2 == 1 }
    val split = if (main.size == 6) 17 else 18
    val big = main.count { it >= split }
    val span = (main.maxOrNull() ?: 0) - (main.minOrNull() ?: 0)
    val stats = listOf("和值" to main.sum().toString(), "跨度" to span.toString(),
        "奇偶比" to "$odd : ${main.size - odd}", "大小比" to "$big : ${main.size - big}")
    Column(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).background(if (onClick == null) Soft else Card)
            .then(if (onClick != null) Modifier.clickable(onClick = onClick) else Modifier),
    ) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 20.dp), verticalArrangement = Arrangement.spacedBy(19.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text("第 ${row.issue} 期", fontSize = 16.sp, fontWeight = FontWeight.Bold)
                if (latest) Text("最新", Modifier.padding(start = 6.dp).background(Active, RoundedCornerShape(7.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp), color = Primary, fontSize = 11.sp)
                Spacer(Modifier.weight(1f))
                Text(dayLabel(row.date), fontSize = 12.sp, color = Muted)
            }
            StretchBalls(row.main, row.special)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).drawBehind {
            drawLine(line, Offset.Zero, Offset(size.width, 0f), 1.dp.toPx(),
                pathEffect = PathEffect.dashPathEffect(floatArrayOf(5.dp.toPx(), 4.dp.toPx())))
            drawCircle(bg, 8.dp.toPx(), Offset.Zero)
            drawCircle(bg, 8.dp.toPx(), Offset(size.width, 0f))
        })
        Row(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically) {
            stats.forEachIndexed { index, (label, value) ->
                if (index > 0) VerticalDivider(Modifier.height(26.dp), color = Hairline)
                Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                    Text(value, fontWeight = FontWeight.Bold, fontSize = 18.sp)
                    Text(label, color = Muted, fontSize = 12.sp)
                }
            }
        }
    }
}

@Composable
private fun DrawBrowser(
    api: LotteryApi, gameId: String, recent: List<OpsItem>, selected: IssuePoint?,
    search: String, onSearch: (String) -> Unit, onSelect: (IssuePoint) -> Unit,
    onCheck: (String) -> Unit, onClose: () -> Unit,
) {
    var index by remember { mutableStateOf<List<IssuePoint>>(emptyList()) }
    var error by remember { mutableStateOf("") }
    val cached = remember(recent) { recent.associateBy { it.issue } }
    LaunchedEffect(gameId, recent) {
        val response = withContext(Dispatchers.IO) { runCatching { api.issues(gameId) } }
        response.onSuccess { history ->
            val next = mutableListOf<IssuePoint>()
            var point = history.firstOrNull()
            repeat(10) {
                val last = point ?: return@repeat
                val upcoming = nextDraw(gameId, last.issue, last.date) ?: return@repeat
                point = IssuePoint(upcoming.issue, upcoming.date).also { next.add(it) }
            }
            index = next.asReversed() + history
        }.onFailure { error = it.message ?: "期号加载失败" }
    }
    val gameName = if (gameId == "ssq") "双色球" else "大乐透"
    LotterySheet("$gameName · " + if (selected == null) "开奖查询" else "开奖详情", onClose) {
        Note(error, true)
        if (selected == null) {
            OutlinedTextField(search, onSearch, Modifier.fillMaxWidth(), singleLine = true,
                label = { Text("期号或开奖日期") }, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number))
            val matches = remember(search, index) {
                val term = search.filter(Char::isDigit)
                index.filter { term in it.issue || term in it.date.replace("-", "") }
            }
            val anchor = matches.indexOfFirst { it.issue == recent.firstOrNull()?.issue }.coerceAtLeast(0)
            key(search, index) {
                val list = androidx.compose.foundation.lazy.rememberLazyListState(if (search.isBlank()) anchor else 0)
                LazyColumn(Modifier.fillMaxWidth().heightIn(max = 470.dp), state = list) {
                    if (matches.isEmpty()) item { Text("暂无匹配记录", color = Muted) }
                    items(matches, key = { it.issue }) { point ->
                        val row = cached[point.issue]
                        if (row != null) Record(row) { onSelect(point) }
                        else Row(Modifier.fillMaxWidth().clickable { onSelect(point) }.padding(vertical = 15.dp)) {
                            Text("第 ${point.issue} 期", Modifier.weight(1f))
                            Text(dayLabel(point.date), color = Muted, fontSize = 13.sp)
                        }
                        HorizontalDivider(color = Hairline)
                    }
                }
            }
        } else {
            var row by remember(selected) { mutableStateOf(cached[selected.issue]) }
            var note by remember(selected) { mutableStateOf("") }
            LaunchedEffect(selected) {
                if (row == null) {
                    val result = withContext(Dispatchers.IO) { runCatching { api.query(gameId, selected.issue, "") } }
                    result.onSuccess { q ->
                        val d = q.detail
                        if (q.status == "found" && d != null) row = OpsItem(d.issue, d.date, d.main, d.special)
                        else note = if (q.status == "not_drawn") "未开奖" else q.message.ifBlank { "暂无记录" }
                    }.onFailure { note = it.message ?: "查询失败" }
                }
            }
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(14.dp)) {
                val draw = row
                if (draw != null) DrawTicket(draw, draw.issue == recent.firstOrNull()?.issue)
                else Text("第 ${selected.issue} 期  ${selected.date}  ${note.ifBlank { "查询中…" }}")
                val i = index.indexOfFirst { it.issue == selected.issue }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("上期", i >= 0 && i < index.lastIndex, { onSelect(index[i+1]) }, Modifier.weight(1f))
                    PrimaryButton("核对本期", draw != null, { onCheck(selected.issue) }, Modifier.weight(1.3f), compact = true)
                    GhostButton("下期", i > 0, { onSelect(index[i-1]) }, Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun CheckTicket(api: LotteryApi, gameId: String, issue: String, onClose: () -> Unit) {
    val game = remember(gameId) { Meta.fallback().game(gameId) }
    var main by remember { mutableStateOf(setOf<Int>()) }
    var special by remember { mutableStateOf(setOf<Int>()) }
    var result by remember { mutableStateOf<PrizeResult?>(null) }
    var error by remember { mutableStateOf("") }
    var busy by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    fun clear() {
        main = emptySet()
        special = emptySet()
        result = null
        error = ""
    }
    LotterySheet("${game.name} · 第 $issue 期", onClose) {
        Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            val hit = result
            if (hit == null) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text("${game.mainLabel}  ${main.size}/${game.mainCount}", Modifier.weight(1f))
                    TextButton(onClick = ::clear, enabled = !busy) { Text("重新选择") }
                }
                NumberGrid(game.mainMax, main, tint = RedBall) {
                    if (!busy) main = togglePick(main, it, game.mainCount)
                }
                Text("${game.specialLabel}  ${special.size}/${game.specialCount}")
                NumberGrid(game.specialMax, special, tint = BlueBall) {
                    if (!busy) special = if (game.specialCount == 1 && it !in special) setOf(it)
                        else togglePick(special, it, game.specialCount)
                }
                Note(error, true)
                PrimaryButton(if (busy) "核奖中…" else "立即核奖",
                    !busy && main.size == game.mainCount && special.size == game.specialCount, {
                        busy = true
                        scope.launch {
                            val response = withContext(Dispatchers.IO) {
                                runCatching { api.prize(gameId, main.sorted(), special.sorted(), issue, "") }
                            }
                            response.onSuccess { result = it }.onFailure { error = it.message ?: "核奖失败" }
                            busy = false
                        }
                    }, Modifier.fillMaxWidth())
            } else {
                Text("${hit.name} · 命中 ${hit.match}", color = Primary, fontSize = 21.sp, fontWeight = FontWeight.Bold)
                Text("开奖号码", color = Muted)
                StretchBalls(hit.draw.main, hit.draw.special)
                Text("票面号码", color = Muted)
                FitBalls(hit.betMain, hit.betSpecial)
                Text(hit.tip, fontSize = 14.sp)
                PrimaryButton("再核一注", onClick = ::clear, modifier = Modifier.fillMaxWidth())
            }
        }
    }
}
