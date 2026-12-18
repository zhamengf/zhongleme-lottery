package app.zhongjiangme.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import app.zhongjiangme.data.AnalysisResult
import app.zhongjiangme.data.ChartBlock
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.Meta
import app.zhongjiangme.data.TrendBlock
import app.zhongjiangme.data.TrendRow
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

@Composable
fun AnalysisScreen(api: LotteryApi, gameId: String, modifier: Modifier = Modifier) {
    var meta by remember { mutableStateOf(Meta.fallback()) }
    var module by remember { mutableStateOf("frequency") }
    var window by remember { mutableStateOf("100") }
    var loading by remember { mutableStateOf(false) }
    var error by remember { mutableStateOf("") }
    var data by remember { mutableStateOf<AnalysisResult?>(null) }
    var showHow by remember { mutableStateOf(false) }
    var zoomTrend by remember { mutableStateOf(false) }
    var zoomChart by remember { mutableStateOf<Int?>(null) }

    LaunchedEffect(gameId) {
        meta = withContext(Dispatchers.IO) { runCatching { api.meta() }.getOrElse { Meta.fallback() } }
        if (meta.modules.none { it.id == module }) module = meta.modules.first().id
    }

    LaunchedEffect(gameId, module, window) {
        loading = true
        error = ""
        zoomTrend = false
        zoomChart = null
        try {
            data = withContext(Dispatchers.IO) { api.analysis(gameId, module, window) }
        } catch (e: Exception) {
            data = null
            error = e.message ?: "分析失败"
        } finally {
            loading = false
        }
    }

    Column(
        modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        ChipRow(meta.modules.map { it.id to it.title }, module) { module = it }
        ChipRow(meta.windows.map { it.id to it.label }, window) { window = it }
        if (loading) CircularProgressIndicator(color = Primary)
        if (error.isNotBlank()) Note(error, true)
        data?.let { a ->
            Panel {
                Text(a.title.ifBlank { module }, fontWeight = FontWeight.SemiBold)
                Text("${a.windowLabel} · ${a.drawsUsed} 期", color = Muted, fontSize = 12.sp)
                if (a.summary.isNotBlank()) Text(a.summary, fontSize = 14.sp)
                if (a.caveat.isNotBlank()) Text(a.caveat, color = Muted, fontSize = 12.sp)
                if (a.how.isNotBlank()) {
                    androidx.compose.material3.TextButton(onClick = { showHow = !showHow }) {
                        Text(if (showHow) "收起读法" else "展开读法")
                    }
                    if (showHow) Text(a.how, fontSize = 14.sp)
                }
            }
            a.insights.forEach { line ->
                Text("· $line", fontSize = 14.sp)
            }
            a.trend?.let { trend ->
                Panel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(trend.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { zoomTrend = true }) { Text("全屏") }
                    }
                    TrendBoard(trend, fillWidth = false, Modifier.fillMaxWidth().height(360.dp))
                }
            }
            a.charts.forEachIndexed { index, chart ->
                Panel {
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                        Text(chart.title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                        TextButton(onClick = { zoomChart = index }) { Text("全屏") }
                    }
                    ChartBody(chart, lineHeight = 140.dp, barHeight = 140.dp)
                }
            }
            a.tables.forEach { table ->
                Panel {
                    Text(table.title, fontWeight = FontWeight.SemiBold)
                    if (table.columns.isNotEmpty()) {
                        Text(table.columns.joinToString("  ·  "), color = Muted, fontSize = 12.sp)
                    }
                    table.rows.forEach { row ->
                        Text(row.joinToString("    "), fontSize = 14.sp)
                    }
                }
            }
        }
    }

    val trend = data?.trend
    if (zoomTrend && trend != null) {
        FullChart(trend.title, onClose = { zoomTrend = false }) {
            TrendBoard(trend, fillWidth = true, Modifier.fillMaxSize())
        }
    }
    val chartIndex = zoomChart
    val chart = chartIndex?.let { data?.charts?.getOrNull(it) }
    if (chart != null) {
        FullChart(chart.title, onClose = { zoomChart = null }) {
            ChartBody(chart, lineHeight = 420.dp, barHeight = 420.dp)
        }
    }
}

private val LINE_COLORS = listOf(
    Color(0xFF255A41),
    Color(0xFF80C776),
    Color(0xFF73B78E),
    Color(0xFFEFB041),
    Color(0xFFEC5B56),
    Color(0xFF838280),
)

@Composable
private fun FullChart(title: String, onClose: () -> Unit, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false),
    ) {
        Surface(Modifier.fillMaxSize(), color = Card) {
            Column(Modifier.fillMaxSize().padding(top = 8.dp)) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp),
                    horizontalArrangement = Arrangement.SpaceBetween,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
                    TextButton(onClick = onClose) { Text("关闭") }
                }
                Box(Modifier.weight(1f).fillMaxWidth()) { content() }
            }
        }
    }
}

@Composable
private fun ChartBody(chart: ChartBlock, lineHeight: Dp, barHeight: Dp) {
    when {
        chart.type == "line" -> LineChart(chart, lineHeight)
        chart.series.size > 1 -> GroupedBars(chart, barHeight)
        else -> chart.series.forEach { series ->
            if (series.label.isNotBlank()) Text(series.label, color = Muted, fontSize = 12.sp)
            MiniBars(chart.labels, series.values, barHeight)
        }
    }
}

@Composable
private fun GroupedBars(chart: ChartBlock, height: Dp) {
    val max = chart.series.flatMap { it.values }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val plot = (height - 36.dp).coerceAtLeast(48.dp)
    if (chart.series.any { it.label.isNotBlank() }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            chart.series.forEachIndexed { i, item ->
                Text(item.label, color = LINE_COLORS[i % LINE_COLORS.size], fontSize = 12.sp)
            }
        }
    }
    Row(
        Modifier.horizontalScroll(rememberScrollState()).height(height),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        chart.labels.forEachIndexed { index, label ->
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Row(horizontalArrangement = Arrangement.spacedBy(2.dp), verticalAlignment = Alignment.Bottom) {
                    chart.series.forEachIndexed { s, series ->
                        val v = series.values.getOrElse(index) { 0.0 }
                        Box(
                            Modifier
                                .width(8.dp)
                                .height((plot.value * (v / max).toFloat()).dp.coerceAtLeast(2.dp))
                                .background(LINE_COLORS[s % LINE_COLORS.size]),
                        )
                    }
                }
                Text(label, fontSize = 9.sp, color = Ink, textAlign = TextAlign.Center, maxLines = 1, modifier = Modifier.padding(top = 4.dp).width(36.dp))
            }
        }
    }
}

@Composable
private fun LineChart(chart: ChartBlock, height: Dp) {
    val series = chart.series.filter { it.values.size >= 2 }
    if (series.isEmpty()) {
        val only = chart.series.firstOrNull()
        if (only != null) MiniBars(chart.labels, only.values, height)
        return
    }
    if (series.any { it.label.isNotBlank() }) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            series.forEachIndexed { i, item ->
                Text(item.label, color = LINE_COLORS[i % LINE_COLORS.size], fontSize = 12.sp)
            }
        }
    }
    Canvas(Modifier.fillMaxWidth().height(height).padding(vertical = 8.dp)) {
        val all = series.flatMap { it.values }
        val min = all.min()
        val max = all.max().coerceAtLeast(min + 1e-6)
        series.forEachIndexed { s, item ->
            val step = size.width / (item.values.size - 1).coerceAtLeast(1)
            val pts = item.values.mapIndexed { i, v ->
                Offset(step * i, size.height - ((v - min) / (max - min) * size.height).toFloat())
            }
            val color = LINE_COLORS[s % LINE_COLORS.size]
            for (i in 1 until pts.size) {
                drawLine(color, pts[i - 1], pts[i], strokeWidth = 3f)
            }
        }
    }
    Text("${chart.labels.firstOrNull().orEmpty()} → ${chart.labels.lastOrNull().orEmpty()}", color = Muted, fontSize = 11.sp)
}

@Composable
private fun TrendBoard(trend: TrendBlock, fillWidth: Boolean, modifier: Modifier = Modifier) {
    if (!fillWidth) {
        TrendGrid(trend, 22.dp, modifier)
        return
    }
    BoxWithConstraints(modifier) {
        val cols = trend.groups.sumOf { it.columns.size }.coerceAtLeast(1)
        val issue = 72.dp
        val raw = (maxWidth - issue) / cols
        val cell = if (raw < 18.dp) 18.dp else raw
        TrendGrid(trend, cell, Modifier.fillMaxSize())
    }
}

@Composable
private fun TrendGrid(trend: TrendBlock, cell: Dp, modifier: Modifier = Modifier) {
    val hScroll = rememberScrollState()
    val vScroll = rememberScrollState()
    val issueW = 72.dp
    Row(modifier) {
        Column(Modifier.width(issueW).fillMaxHeight()) {
            Box(
                Modifier.height(cell * 2).fillMaxWidth().background(Soft),
                contentAlignment = Alignment.CenterStart,
            ) {
                Text("期号", color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.padding(start = 6.dp))
            }
            Column(Modifier.weight(1f).verticalScroll(vScroll)) {
                trend.rows.forEach { row ->
                    Box(
                        Modifier.height(cell).fillMaxWidth().background(Card),
                        contentAlignment = Alignment.CenterStart,
                    ) {
                        Text(row.issue, fontSize = 10.sp, color = Ink, maxLines = 1, modifier = Modifier.padding(start = 4.dp))
                    }
                }
            }
        }
        Column(Modifier.weight(1f).fillMaxHeight().horizontalScroll(hScroll)) {
            Row(Modifier.height(cell).background(Soft)) {
                trend.groups.forEach { group ->
                    Box(Modifier.width(cell * group.columns.size).height(cell), contentAlignment = Alignment.Center) {
                        Text(group.title, color = Muted, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    }
                }
            }
            Row(Modifier.height(cell).background(Soft)) {
                trend.groups.forEach { group ->
                    group.columns.forEach { label ->
                        Box(Modifier.size(cell).background(Soft), contentAlignment = Alignment.Center) {
                            Text(label, color = Muted, fontSize = 9.sp, textAlign = TextAlign.Center)
                        }
                    }
                }
            }
            Box(Modifier.weight(1f).verticalScroll(vScroll)) {
                Box {
                    Column {
                        trend.rows.forEach { row ->
                            Row {
                                row.cells.forEachIndexed { index, item ->
                                    TrendDot(item.hit, item.text, kindAt(trend, index), cell)
                                }
                            }
                        }
                    }
                    TrendLines(trend, cell, Modifier.matchParentSize())
                }
            }
        }
    }
}

@Composable
private fun TrendDot(hit: Boolean, text: String, kind: String, cell: Dp) {
    val font = if (cell < 24.dp) 8.sp else 11.sp
    Box(Modifier.size(cell).background(Card), contentAlignment = Alignment.Center) {
        if (hit) {
            Box(
                Modifier.size(cell * 0.78f).clip(CircleShape).background(if (kind == "special") Primary else Danger),
                contentAlignment = Alignment.Center,
            ) {
                Text(text, color = OnPrimary, fontSize = font, fontWeight = FontWeight.Bold)
            }
        } else {
            Text(text, color = Color(0xFFB0B0AE), fontSize = font)
        }
    }
}

@Composable
private fun TrendLines(trend: TrendBlock, cell: Dp, modifier: Modifier = Modifier) {
    val cellPx = with(LocalDensity.current) { cell.toPx() }
    Canvas(modifier) {
        fun center(index: Int, row: Int) = Offset(index * cellPx + cellPx / 2f, row * cellPx + cellPx / 2f)
        for (kind in listOf("main", "special")) {
            val color = if (kind == "special") Primary else Danger
            val ranks = trend.rows.map { hitIndexes(trend, it, kind) }
            for (i in 0 until ranks.size - 1) {
                val n = minOf(ranks[i].size, ranks[i + 1].size)
                for (k in 0 until n) {
                    val a = center(ranks[i][k], i)
                    val b = center(ranks[i + 1][k], i + 1)
                    val seg = trimLine(a, b, cellPx * 0.42f) ?: continue
                    drawLine(color.copy(alpha = 0.8f), seg.first, seg.second, strokeWidth = 2.2f)
                }
            }
        }
    }
}

private fun kindAt(trend: TrendBlock, index: Int): String {
    var cursor = 0
    for (group in trend.groups) {
        if (index < cursor + group.columns.size) return group.kind
        cursor += group.columns.size
    }
    return "main"
}

private fun hitIndexes(trend: TrendBlock, row: TrendRow, kind: String): List<Int> {
    val out = ArrayList<Int>()
    row.cells.forEachIndexed { index, cell ->
        if (cell.hit && kindAt(trend, index) == kind) out += index
    }
    return out
}

private fun trimLine(a: Offset, b: Offset, pad: Float): Pair<Offset, Offset>? {
    val delta = b - a
    val len = delta.getDistance()
    if (len <= pad * 2f + 0.5f) return null
    val ux = delta.x / len
    val uy = delta.y / len
    return Offset(a.x + ux * pad, a.y + uy * pad) to Offset(b.x - ux * pad, b.y - uy * pad)
}
