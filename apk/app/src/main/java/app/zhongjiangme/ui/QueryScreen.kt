package app.zhongjiangme.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.DatePickerDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.data.ApiException
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.Meta
import app.zhongjiangme.data.PrizeResult
import app.zhongjiangme.data.QueryResult
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueryScreen(api: LotteryApi, gameId: String, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var meta by remember { mutableStateOf(Meta.fallback()) }
    var issue by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var showDate by remember { mutableStateOf(false) }
    var loading by remember { mutableStateOf(false) }
    var checking by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var noteBad by remember { mutableStateOf(false) }
    var result by remember { mutableStateOf<QueryResult?>(null) }
    var mainSel by remember { mutableStateOf(setOf<Int>()) }
    var spSel by remember { mutableStateOf(setOf<Int>()) }
    var prize by remember { mutableStateOf<PrizeResult?>(null) }
    val game = meta.game(gameId)
    val dateState = rememberDatePickerState()

    LaunchedEffect(gameId) {
        mainSel = emptySet()
        spSel = emptySet()
        prize = null
        issue = ""
        date = ""
        loading = true
        note = ""
        try {
            val loaded = withContext(Dispatchers.IO) {
                runCatching { api.meta() }.getOrElse { Meta.fallback() } to api.latest(gameId)
            }
            meta = loaded.first
            result = loaded.second
        } catch (e: Exception) {
            note = e.message ?: "加载失败"
            noteBad = true
        } finally {
            loading = false
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("本地 ${result?.total ?: "—"} 期 · 最新 ${result?.latestIssue ?: "—"}", color = Muted, fontSize = 13.sp)
        Panel {
            Text("查询", fontWeight = FontWeight.SemiBold)
            Text("开奖日 · ${game.drawLabel}", color = Muted, fontSize = 12.sp)
            OutlinedTextField(issue, { issue = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("期号") }, placeholder = { Text("如 2026142") })
            OutlinedTextField(
                date,
                { date = it },
                Modifier.fillMaxWidth(),
                singleLine = true,
                label = { Text("开奖日期") },
                placeholder = { Text("YYYY-MM-DD") },
                trailingIcon = { TextButton(onClick = { showDate = true }) { Text("选择") } },
            )
            PrimaryButton("查询", !loading, {
                scope.launch {
                    loading = true
                    note = ""
                    try {
                        result = withContext(Dispatchers.IO) { api.query(gameId, issue, date) }
                        noteBad = result?.status != "found"
                        note = result?.message.orEmpty()
                    } catch (e: Exception) {
                        note = e.message ?: "查询失败"
                        noteBad = true
                    } finally {
                        loading = false
                    }
                }
            }, Modifier.fillMaxWidth())
            if (loading) CircularProgressIndicator(Modifier.padding(top = 4.dp), color = Primary)
            Note(note, noteBad)
        }

        result?.let { q ->
            Panel {
                val label = when (q.status) {
                    "found" -> "已找到"
                    "not_drawn" -> "尚未开奖"
                    "not_found" -> "无记录"
                    else -> q.status
                }
                Text(label, color = if (q.status == "found") Primary else Danger, fontWeight = FontWeight.SemiBold)
                if (q.refreshed) Text("已更新数据", color = Muted, fontSize = 12.sp)
                Text(q.message)
                val d = q.detail
                if (q.status == "found" && d != null && d.main.isNotEmpty()) {
                    Text("第 ${d.issue} 期", fontWeight = FontWeight.SemiBold)
                    Text(d.date, color = Muted, fontSize = 13.sp)
                    Text(d.mainLabel.ifBlank { game.mainLabel }, color = Muted, fontSize = 12.sp)
                    Balls(d.main, emptyList())
                    Text(d.specialLabel.ifBlank { game.specialLabel }, color = Muted, fontSize = 12.sp)
                    Balls(emptyList(), d.special)
                } else if (d != null && (d.latestIssue.isNotBlank() || q.latestIssue.isNotBlank())) {
                    Text("本地最新 ${d.latestIssue.ifBlank { q.latestIssue }} / ${d.latestDate.ifBlank { q.latestDate }}", color = Muted, fontSize = 13.sp)
                }
            }
        }

        Panel {
            val ref = result?.detail?.issue?.takeIf { result?.status == "found" && it.isNotBlank() }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text("核奖", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                Text(if (ref != null) "对照第 $ref 期" else "对照最新开奖", color = Muted, fontSize = 12.sp)
            }
            Text("${game.mainLabel}  ${mainSel.size}/${game.mainCount}", color = Primary, fontSize = 13.sp)
            NumberGrid(game.mainMax, mainSel) { n ->
                mainSel = toggleLimited(mainSel, n, game.mainCount)
            }
            Text("${game.specialLabel}  ${spSel.size}/${game.specialCount}", color = Primary, fontSize = 13.sp)
            NumberGrid(game.specialMax, spSel) { n ->
                spSel = toggleLimited(spSel, n, game.specialCount)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                GhostButton("清空", true, {
                    mainSel = emptySet()
                    spSel = emptySet()
                    prize = null
                }, Modifier.weight(1f))
                PrimaryButton("查询是否中奖", !checking, {
                    if (mainSel.size != game.mainCount || spSel.size != game.specialCount) {
                        note = "请选满 ${game.mainLabel} ${game.mainCount} 个、${game.specialLabel} ${game.specialCount} 个"
                        noteBad = true
                    } else scope.launch {
                        checking = true
                        try {
                            prize = withContext(Dispatchers.IO) {
                                api.prize(gameId, mainSel.toList(), spSel.toList(), issue, date)
                            }
                            note = ""
                        } catch (e: Exception) {
                            prize = null
                            note = (e as? ApiException)?.message ?: e.message ?: "核奖失败"
                            noteBad = true
                        } finally {
                            checking = false
                        }
                    }
                }, Modifier.weight(1f))
            }
            prize?.let { p ->
                Text(p.name, fontWeight = FontWeight.SemiBold, color = if (p.band == "none") Muted else if (p.band == "big") Danger else Primary, fontSize = 18.sp)
                Text("命中 ${p.match} · ${p.prizeHint}", color = Muted, fontSize = 13.sp)
                Text("开奖 · 第 ${p.draw.issue} 期 · ${p.draw.date}", color = Muted, fontSize = 12.sp)
                Balls(p.draw.main, p.draw.special)
                Text("你的号码", color = Muted, fontSize = 12.sp)
                Balls(p.betMain, p.betSpecial, p.draw.main.toSet(), p.draw.special.toSet())
                Text(p.tip, fontSize = 14.sp)
            }
        }
    }

    if (showDate) {
        DatePickerDialog(
            onDismissRequest = { showDate = false },
            confirmButton = {
                TextButton(onClick = {
                    dateState.selectedDateMillis?.let { millis ->
                        val fmt = SimpleDateFormat("yyyy-MM-dd", Locale.CHINA)
                        fmt.timeZone = TimeZone.getTimeZone("UTC")
                        date = fmt.format(Date(millis))
                    }
                    showDate = false
                }) { Text("确定") }
            },
            dismissButton = { TextButton(onClick = { showDate = false }) { Text("取消") } },
        ) { DatePicker(dateState) }
    }
}

private fun toggleLimited(set: Set<Int>, n: Int, limit: Int): Set<Int> {
    return if (n in set) set - n else if (set.size < limit) set + n else set
}
