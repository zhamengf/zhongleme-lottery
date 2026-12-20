package app.zhongjiangme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListLayoutInfo
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.TransformOrigin
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.data.IssuePoint
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.QueryResult
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.time.DayOfWeek
import java.time.LocalDate
import kotlin.math.absoluteValue
import kotlin.math.sin

@Composable
fun QueryScreen(
    api: LotteryApi,
    gameId: String,
    onGame: (String) -> Unit,
    dataEpoch: Int,
    modifier: Modifier = Modifier,
) {
    val scope = rememberCoroutineScope()
    var issues by remember { mutableStateOf<List<IssuePoint>>(emptyList()) }
    var note by remember { mutableStateOf("") }
    var noteBad by remember { mutableStateOf(false) }
    var shown by remember { mutableStateOf<QueryResult?>(null) }
    var queried by remember { mutableStateOf<IssuePoint?>(null) }
    var latestIssue by remember { mutableStateOf("") }
    var querying by remember { mutableStateOf(false) }

    LaunchedEffect(gameId, dataEpoch) {
        note = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                val index = try {
                    api.issues(gameId)
                } catch (e: CancellationException) {
                    throw e
                } catch (_: Exception) {
                    emptyList()
                }
                val latest = api.latest(gameId)
                index to latest
            }
            val history = loaded.first
            issues = withUpcoming(gameId, history)
            latestIssue = history.firstOrNull()?.issue.orEmpty()
            queried = history.firstOrNull()
            shown = loaded.second
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            note = e.message ?: "加载失败"
            noteBad = true
        }
    }

    Column(
        modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        val total = shown?.total
        val latest = shown?.latestIssue?.ifBlank { "—" } ?: "—"
        Text(
            "共 ${total ?: "—"} 期，最新期号：$latest",
            color = Warning,
            fontSize = 12.sp,
        )
        val q = shown
        Panel(Modifier.fillMaxWidth().height(196.dp)) {
            val d = q?.detail
            if (q != null && q.status == "found" && d != null && d.main.isNotEmpty()) {
                Column(
                    Modifier.fillMaxWidth().height(164.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                ) {
                    Row(
                        Modifier.fillMaxWidth(),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Text("第 ${d.issue} 期", fontWeight = FontWeight.Medium, fontSize = 18.sp)
                        Text(d.date, fontWeight = FontWeight.Medium, fontSize = 18.sp)
                    }
                    StretchBalls(d.main, d.special)
                }
            } else if (q?.status == "not_drawn") {
                Column(
                    Modifier.fillMaxWidth().height(164.dp),
                    verticalArrangement = Arrangement.SpaceEvenly,
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text("第 ${queried?.issue ?: "—"} 期", fontWeight = FontWeight.Medium, fontSize = 18.sp)
                        Text(queried?.date.orEmpty(), fontWeight = FontWeight.Medium, fontSize = 18.sp)
                    }
                    Text("未开奖", fontWeight = FontWeight.Medium, fontSize = 22.sp, color = Ink)
                }
            } else {
                Box(Modifier.fillMaxWidth().height(164.dp), contentAlignment = Alignment.Center) {
                    Text(q?.message?.ifBlank { "无记录" } ?: "", color = if (q?.status == "found") Ink else Danger)
                }
            }
        }

        GameSwitch(gameId, onPick = onGame)

        IssueWheel(
            issues = issues,
            anchorIssue = latestIssue,
            resetKey = "$gameId-$dataEpoch-$latestIssue",
            modifier = Modifier.weight(1f).fillMaxWidth(),
            onQuery = { picked ->
                if (querying) return@IssueWheel
                scope.launch {
                    querying = true
                    note = ""
                    queried = picked
                    try {
                        val next = withContext(Dispatchers.IO) { api.query(gameId, picked.issue, "") }
                        shown = next
                        noteBad = next.status != "found" && next.status != "not_drawn"
                        note = if (next.status == "found" || next.status == "not_drawn") "" else next.message
                    } catch (e: CancellationException) {
                        throw e
                    } catch (e: Exception) {
                        note = e.message ?: "查询失败"
                        noteBad = true
                    } finally {
                        querying = false
                    }
                }
            },
        )
        Note(note, noteBad)
    }
}

@Composable
private fun IssueWheel(
    issues: List<IssuePoint>,
    anchorIssue: String,
    resetKey: String,
    modifier: Modifier = Modifier,
    onQuery: (IssuePoint) -> Unit,
) {
    val listState = rememberLazyListState()
    val fling = rememberSnapFlingBehavior(lazyListState = listState)
    val selected by remember {
        derivedStateOf {
            val info = listState.layoutInfo
            val center = (info.viewportStartOffset + info.viewportEndOffset) / 2
            info.visibleItemsInfo.minByOrNull { item ->
                ((item.offset + item.size / 2) - center).absoluteValue
            }?.index ?: 0
        }
    }
    LaunchedEffect(resetKey, issues.size) {
        if (issues.isEmpty()) return@LaunchedEffect
        val anchor = issues.indexOfFirst { it.issue == anchorIssue }.coerceAtLeast(0)
        listState.scrollToItem(anchor)
    }

    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Column(
            Modifier
                .weight(1f)
                .fillMaxWidth()
                .clip(RoundedCornerShape(16.dp))
                .background(Card)
                .padding(horizontal = 16.dp, vertical = 10.dp),
        ) {
            Row(Modifier.fillMaxWidth().padding(bottom = 6.dp)) {
                Text("期号", Modifier.weight(1f), color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
                Text("开奖日期", Modifier.weight(1f), color = Muted, fontSize = 14.sp, textAlign = TextAlign.Center)
            }
            if (issues.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("暂无期号", color = Muted)
                }
            } else {
                BoxWithConstraints(Modifier.fillMaxSize()) {
                    val itemH = maxHeight / 7
                    val pad = ((maxHeight - itemH) / 2).coerceAtLeast(0.dp)
                    val itemPx = with(LocalDensity.current) { itemH.toPx() }
                    Box(Modifier.fillMaxSize()) {
                        Box(
                            Modifier
                                .align(Alignment.Center)
                                .fillMaxWidth()
                                .height(itemH)
                                .clip(RoundedCornerShape(10.dp))
                                .background(Wheel),
                        )
                        LazyColumn(
                            state = listState,
                            flingBehavior = fling,
                            modifier = Modifier.fillMaxSize(),
                            contentPadding = PaddingValues(vertical = pad),
                        ) {
                            itemsIndexed(issues, key = { _, item -> item.issue }) { index, item ->
                                Row(
                                    Modifier
                                        .fillMaxWidth()
                                        .height(itemH)
                                        .graphicsLayer {
                                            val live = wheelOffset(listState.layoutInfo, index, selected)
                                            val liveFocus = wheelFocus(live.absoluteValue)
                                            val angle = live * 0.34f
                                            val radius = itemPx * 3.15f
                                            translationY = sin(angle) * radius - live * itemPx
                                            rotationX = -Math.toDegrees(angle.toDouble()).toFloat() * 0.55f
                                            cameraDistance = 18f * density
                                            alpha = 0.28f + 0.72f * liveFocus
                                            transformOrigin = TransformOrigin.Center
                                        },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Text(
                                        item.issue,
                                        Modifier
                                            .weight(1f)
                                            .graphicsLayer {
                                                val liveFocus = wheelFocus(wheelOffset(listState.layoutInfo, index, selected).absoluteValue)
                                                val scale = 0.40f + 0.60f * liveFocus
                                                scaleX = scale
                                                scaleY = scale
                                                transformOrigin = TransformOrigin.Center
                                            },
                                        color = Ink,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                    )
                                    Text(
                                        item.date,
                                        Modifier
                                            .weight(1f)
                                            .graphicsLayer {
                                                val liveFocus = wheelFocus(wheelOffset(listState.layoutInfo, index, selected).absoluteValue)
                                                val scale = 0.40f + 0.60f * liveFocus
                                                scaleX = scale
                                                scaleY = scale
                                                transformOrigin = TransformOrigin.Center
                                            },
                                        color = Ink,
                                        fontSize = 26.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.Center,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
        PrimaryButton(
            "查询",
            issues.isNotEmpty(),
            {
                val picked = issues.getOrNull(selected.coerceIn(0, (issues.size - 1).coerceAtLeast(0)))
                if (picked != null) onQuery(picked)
            },
            Modifier.fillMaxWidth(),
            height = 54.dp,
            fontSize = 17.sp,
            container = Fill,
        )
    }
}

private fun wheelOffset(
    info: LazyListLayoutInfo,
    index: Int,
    selected: Int,
): Float {
    val mid = (info.viewportStartOffset + info.viewportEndOffset) / 2f
    val slot = info.visibleItemsInfo.firstOrNull { it.index == index }
    return if (slot != null && slot.size > 0) {
        ((slot.offset + slot.size / 2f) - mid) / slot.size
    } else {
        (index - selected).toFloat()
    }
}

private fun wheelFocus(distance: Float): Float {
    return (1f - distance / 3f).coerceIn(0f, 1f)
}

private fun withUpcoming(gameId: String, history: List<IssuePoint>): List<IssuePoint> {
    val latest = history.firstOrNull() ?: return history
    val days = if (gameId == "dlt") {
        setOf(DayOfWeek.MONDAY, DayOfWeek.WEDNESDAY, DayOfWeek.SATURDAY)
    } else {
        setOf(DayOfWeek.TUESDAY, DayOfWeek.THURSDAY, DayOfWeek.SUNDAY)
    }
    val future = mutableListOf<IssuePoint>()
    var issue = latest.issue
    var day = runCatching { LocalDate.parse(latest.date) }.getOrNull() ?: return history
    repeat(10) {
        day = nextDrawDay(day, days)
        issue = nextIssue(issue, day)
        future += IssuePoint(issue, day.toString())
    }
    return future.asReversed() + history
}

private fun nextDrawDay(from: LocalDate, days: Set<DayOfWeek>): LocalDate {
    var day = from.plusDays(1)
    while (day.dayOfWeek !in days) day = day.plusDays(1)
    return day
}

private fun nextIssue(issue: String, drawDay: LocalDate): String {
    val year = issue.take(4).toIntOrNull() ?: drawDay.year
    val seq = issue.drop(4).toIntOrNull() ?: 0
    val width = (issue.length - 4).coerceAtLeast(3)
    return if (drawDay.year > year) {
        "${drawDay.year}${"1".padStart(width, '0')}"
    } else {
        "$year${(seq + 1).toString().padStart(width, '0')}"
    }
}
