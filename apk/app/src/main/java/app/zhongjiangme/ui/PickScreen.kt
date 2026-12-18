package app.zhongjiangme.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.HelpOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.Meta
import app.zhongjiangme.data.Ticket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

private val MODE_LABEL = mapOf(
    "free" to "自由随机",
    "rules" to "分析规则",
    "ai" to "内置算法",
    "llm" to "AI选号",
)

@Composable
fun PickScreen(api: LotteryApi, gameId: String, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var meta by remember { mutableStateOf(Meta.fallback()) }
    var mode by remember { mutableStateOf("fixed") }
    var count by remember { mutableStateOf("5") }
    var loops by remember { mutableStateOf("") }
    var mainFixed by remember { mutableStateOf(setOf<Int>()) }
    var mainEx by remember { mutableStateOf(setOf<Int>()) }
    var spFixed by remember { mutableStateOf(setOf<Int>()) }
    var spEx by remember { mutableStateOf(setOf<Int>()) }
    var oddMin by remember { mutableStateOf("") }
    var oddMax by remember { mutableStateOf("") }
    var bigMin by remember { mutableStateOf("") }
    var bigMax by remember { mutableStateOf("") }
    var sumMin by remember { mutableStateOf("") }
    var sumMax by remember { mutableStateOf("") }
    var repMin by remember { mutableStateOf("") }
    var repMax by remember { mutableStateOf("") }
    var consecutive by remember { mutableStateOf("any") }
    var strategy by remember { mutableStateOf("random") }
    var window by remember { mutableStateOf("100") }
    var avoid by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    var noteBad by remember { mutableStateOf(false) }
    var stat by remember { mutableStateOf("") }
    var tickets by remember { mutableStateOf(listOf<Ticket>()) }
    var picked by remember { mutableStateOf(listOf<Ticket>()) }
    var help by remember { mutableStateOf(false) }
    val game = meta.game(gameId)

    LaunchedEffect(gameId) {
        mainFixed = emptySet(); mainEx = emptySet(); spFixed = emptySet(); spEx = emptySet()
        tickets = emptyList(); stat = ""; note = ""
        meta = withContext(Dispatchers.IO) { runCatching { api.meta() }.getOrElse { Meta.fallback() } }
    }

    fun payload(): JSONObject {
        val body = JSONObject()
            .put("count", count.toIntOrNull() ?: 5)
            .put("main_fixed", org.json.JSONArray(mainFixed.toList()))
            .put("main_excluded", org.json.JSONArray(mainEx.toList()))
            .put("special_fixed", org.json.JSONArray(spFixed.toList()))
            .put("special_excluded", org.json.JSONArray(spEx.toList()))
            .put("consecutive", consecutive)
            .put("strategy", strategy)
            .put("window", window)
            .put("avoid_history", avoid)
        loops.trim().toIntOrNull()?.takeIf { it > 0 }?.let { body.put("loops", it.coerceAtMost(5000)) }
        fun putNum(key: String, raw: String) {
            raw.trim().toIntOrNull()?.let { body.put(key, it) }
        }
        putNum("odd_min", oddMin); putNum("odd_max", oddMax)
        putNum("big_min", bigMin); putNum("big_max", bigMax)
        putNum("sum_min", sumMin); putNum("sum_max", sumMax)
        putNum("repeat_min", repMin); putNum("repeat_max", repMax)
        return body
    }

    fun run(kind: String) {
        if (busy.isNotBlank()) return
        scope.launch {
            busy = kind
            note = ""
            try {
                val body = payload()
                if (kind == "llm") body.remove("loops")
                val data = withContext(Dispatchers.IO) { api.pick(gameId, kind == "llm", body) }
                tickets = data.tickets
                val loopNote = data.loops?.takeIf { it > 0 }?.let { " · 循环 $it 次" }.orEmpty()
                stat = "${MODE_LABEL[kind]}$loopNote · ${data.generated}/${data.requested} 注"
                val warns = data.warnings.toMutableList()
                if (data.summary.isNotBlank()) warns += data.summary
                note = warns.joinToString("；")
                noteBad = data.warnings.isNotEmpty()
            } catch (e: Exception) {
                tickets = emptyList()
                stat = ""
                note = e.message ?: "选号失败"
                noteBad = true
            } finally {
                busy = ""
            }
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            OutlinedTextField(count, { count = it.filter { ch -> ch.isDigit() }.take(3) }, Modifier.weight(1f), singleLine = true, label = { Text("注数") })
            OutlinedTextField(
                loops,
                { loops = it.filter { ch -> ch.isDigit() }.take(4) },
                Modifier.weight(1f),
                singleLine = true,
                label = { Text("循环次数") },
                placeholder = { Text("不填") },
            )
            IconButton(onClick = { help = true }) {
                Icon(Icons.Filled.HelpOutline, contentDescription = "选号逻辑说明")
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("自由随机", busy.isBlank(), { run("free") }, Modifier.weight(1f))
            PrimaryButton("分析规则", busy.isBlank(), { run("rules") }, Modifier.weight(1f))
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("内置算法", busy.isBlank(), { run("ai") }, Modifier.weight(1f))
            PrimaryButton("AI 选号", busy.isBlank(), { run("llm") }, Modifier.weight(1f))
        }
        Note(if (busy.isNotBlank()) "正在${MODE_LABEL[busy]}…" else note, noteBad && busy.isBlank())

        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Segmented(listOf("fixed" to "固定", "excluded" to "排除"), mode) { mode = it }
                TextButton(onClick = {
                    mainFixed = emptySet(); mainEx = emptySet(); spFixed = emptySet(); spEx = emptySet()
                }) { Text("清空") }
            }
            ZoneHead(game.mainLabel, mainFixed.size, game.mainCount, mainEx.size)
            NumberGrid(game.mainMax, if (mode == "fixed") mainFixed else mainEx, if (mode == "fixed") mainEx else mainFixed) { n ->
                val pair = toggleZone(if (mode == "fixed") mainFixed else mainEx, if (mode == "fixed") mainEx else mainFixed, n, mode == "fixed", game.mainCount)
                if (mode == "fixed") { mainFixed = pair.first; mainEx = pair.second } else { mainEx = pair.first; mainFixed = pair.second }
            }
            ZoneHead(game.specialLabel, spFixed.size, game.specialCount, spEx.size)
            NumberGrid(game.specialMax, if (mode == "fixed") spFixed else spEx, if (mode == "fixed") spEx else spFixed) { n ->
                val pair = toggleZone(if (mode == "fixed") spFixed else spEx, if (mode == "fixed") spEx else spFixed, n, mode == "fixed", game.specialCount)
                if (mode == "fixed") { spFixed = pair.first; spEx = pair.second } else { spEx = pair.first; spFixed = pair.second }
            }
        }

        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("条件", fontWeight = FontWeight.SemiBold)
                TextButton(onClick = {
                    val band = game.balance
                    oddMin = band.oddMin.toString(); oddMax = band.oddMax.toString()
                    bigMin = band.bigMin.toString(); bigMax = band.bigMax.toString()
                    sumMin = band.sumMin.toString(); sumMax = band.sumMax.toString()
                    repMin = band.repMin.toString(); repMax = band.repMax.toString()
                }) { Text("均衡区间") }
            }
            RangeRow("奇数个数", oddMin, { oddMin = it }, oddMax) { oddMax = it }
            RangeRow("大号个数", bigMin, { bigMin = it }, bigMax) { bigMax = it }
            RangeRow("和值", sumMin, { sumMin = it }, sumMax) { sumMax = it }
            RangeRow("与上期重号", repMin, { repMin = it }, repMax) { repMax = it }
            Text("连号", color = Muted, fontSize = 12.sp)
            Segmented(listOf("any" to "不限", "with" to "含连号", "without" to "无连号"), consecutive) { consecutive = it }
            Text("偏好", color = Muted, fontSize = 12.sp)
            Segmented(listOf("random" to "随机", "hot" to "热号", "cold" to "冷号", "omission" to "遗漏"), strategy) { strategy = it }
            Text("偏好窗口", color = Muted, fontSize = 12.sp)
            ChipRow(meta.windows.map { it.id to it.label }, window) { window = it }
            Row(verticalAlignment = Alignment.CenterVertically) {
                Checkbox(avoid, { avoid = it })
                Text("排除历史已开出组合")
            }
        }

        Text("免责声明：选号结果仅供娱乐参考，不构成投注建议；彩票开奖具有随机性，请理性购彩、量力而行。", color = Muted, fontSize = 12.sp)

        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("本次结果", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                TextButton(onClick = {
                    val keys = picked.map { it.key }.toSet()
                    val extra = tickets.filter { it.key !in keys }
                    picked = picked + extra
                }, enabled = tickets.any { t -> picked.none { it.key == t.key } }) { Text("全部加入") }
            }
            if (stat.isNotBlank()) Text(stat, color = Muted, fontSize = 12.sp)
            if (tickets.isEmpty()) Text("暂无结果", color = Muted)
            tickets.forEach { t ->
                val inSel = picked.any { it.key == t.key }
                TicketBlock(t)
                TextButton(onClick = { if (!inSel) picked = picked + t.copy() }, enabled = !inSel) {
                    Text(if (inSel) "已选" else "加入")
                }
            }
        }

        Panel {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                Text("选中区 ${if (picked.isEmpty()) "" else "${picked.size} 注"}", fontWeight = FontWeight.SemiBold)
                Row {
                    TextButton(onClick = { picked = emptyList() }, enabled = picked.isNotEmpty()) { Text("清空") }
                    IconButton(onClick = {
                        val text = picked.joinToString("\n") { "${it.main.joinToString(" ")} + ${it.special.joinToString(" ")}" }
                        clipboard.setText(AnnotatedString(text))
                    }, enabled = picked.isNotEmpty()) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = "复制")
                    }
                }
            }
            if (picked.isEmpty()) Text("从本次结果加入", color = Muted)
            picked.forEach { t ->
                TicketBlock(t)
                TextButton(onClick = { picked = picked.filterNot { it.key == t.key } }) { Text("删除") }
            }
        }
    }

    if (help) {
        AlertDialog(
            onDismissRequest = { help = false },
            confirmButton = { TextButton(onClick = { help = false }) { Text("知道了") } },
            title = { Text("选号逻辑") },
            text = {
                Text(
                    "自由随机选号：按固定/排除与条件偏好加权随机；偏好为随机时即纯随机。\n\n" +
                        "分析规则选号：在偏好之上套用分析口径，收紧未填的奇偶、大小、和值、重号，并过滤空区与空路。\n\n" +
                        "内置算法选号：双色球用形态热号与多信号融合，大乐透用遗漏回归与形态热号。置信度不是中奖概率。\n\n" +
                        "AI 选号：需先在运维里配置大模型。系统携带分析数据生成推荐，仅供娱乐。\n\n" +
                        "循环次数：留空则前三种方式仍直接出号。填写后按该次数反复选号，每个号单独计出现次数，从高到低分成所填注数。AI 选号不使用循环次数。\n\n" +
                        "均衡区间：把奇数、大号、和值、重号收成大约覆盖八成组合的范围。填进去之后仍要自己点选号。",
                )
            },
        )
    }
}

@Composable
private fun ZoneHead(label: String, fixed: Int, need: Int, excluded: Int) {
    val parts = buildList {
        if (fixed > 0) add("固定 $fixed/$need")
        if (excluded > 0) add("排除 $excluded")
    }
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, fontWeight = FontWeight.SemiBold)
        Text(parts.joinToString(" · "), color = Primary, fontSize = 12.sp)
    }
}

@Composable
private fun RangeRow(label: String, min: String, onMin: (String) -> Unit, max: String, onMax: (String) -> Unit) {
    Text(label, color = Muted, fontSize = 12.sp)
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(min, onMin, Modifier.weight(1f), singleLine = true, placeholder = { Text("不限") })
        OutlinedTextField(max, onMax, Modifier.weight(1f), singleLine = true, placeholder = { Text("不限") })
    }
}

@Composable
private fun TicketBlock(t: Ticket) {
    Balls(t.main, t.special)
    val extra = buildList {
        add("和 ${t.sum} · 奇 ${t.odd} · 大 ${t.big}")
        if (t.algoName.isNotBlank()) add(t.algoName)
        if (t.confidence != null) add("%.1f".format(t.confidence))
        if (t.reason.isNotBlank()) add(t.reason)
    }
    Text(extra.joinToString(" · "), color = Muted, fontSize = 12.sp)
}

private fun toggleZone(active: Set<Int>, other: Set<Int>, n: Int, limiting: Boolean, limit: Int): Pair<Set<Int>, Set<Int>> {
    if (n in active) return active - n to other
    if (limiting && active.size >= limit) return active to other
    return (active + n) to (other - n)
}
