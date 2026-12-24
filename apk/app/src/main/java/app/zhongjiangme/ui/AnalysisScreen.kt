package app.zhongjiangme.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.outlined.AccountTree
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Category
import androidx.compose.material.icons.outlined.Circle
import androidx.compose.material.icons.outlined.FilterNone
import androidx.compose.material.icons.outlined.Functions
import androidx.compose.material.icons.outlined.GridView
import androidx.compose.material.icons.outlined.HourglassEmpty
import androidx.compose.material.icons.outlined.Hub
import androidx.compose.material.icons.outlined.LinearScale
import androidx.compose.material.icons.outlined.Place
import androidx.compose.material.icons.outlined.Repeat
import androidx.compose.material.icons.outlined.Replay
import androidx.compose.material.icons.outlined.Route
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.automirrored.outlined.ShowChart
import androidx.compose.material.icons.outlined.SkipNext
import androidx.compose.material.icons.outlined.SpaceBar
import androidx.compose.material.icons.outlined.Timeline
import androidx.compose.material.icons.automirrored.outlined.TrendingFlat
import androidx.compose.material.icons.outlined.Whatshot
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Fullscreen
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.zIndex
import androidx.compose.foundation.layout.requiredHeight
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.text.PlatformTextStyle
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.ui.window.DialogWindowProvider
import androidx.core.view.ViewCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import app.zhongjiangme.data.AnalysisResult
import app.zhongjiangme.data.ChartBlock
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.Meta
import app.zhongjiangme.data.OpsItem
import app.zhongjiangme.data.TableBlock
import app.zhongjiangme.data.TrendBlock
import app.zhongjiangme.data.TrendRow
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

private data class AnalysisPlace(val step: Int, val game: String? = null, val module: String? = null)

@Composable
fun AnalysisScreen(
    api: LotteryApi,
    gameId: String,
    onGame: (String) -> Unit,
    recent: List<OpsItem>,
    trendRequested: Boolean,
    onTrendHandled: () -> Unit,
    modifier: Modifier = Modifier,
    onLockPager: (Boolean) -> Unit = {},
) {
    var meta by remember { mutableStateOf(Meta.fallback()) }
    var metric by remember { mutableStateOf("frequency") }
    val overviewScroll = rememberScrollState()
    LaunchedEffect(trendRequested) {
        if (trendRequested) {
            metric = "sum"
            overviewScroll.scrollTo(0)
            onTrendHandled()
        }
    }
    var place by remember { mutableStateOf(AnalysisPlace(0)) }
    var forward by remember { mutableStateOf<AnalysisPlace?>(null) }
    LaunchedEffect(Unit) {
        meta = withContext(Dispatchers.IO) { runCatching { api.meta() }.getOrElse { Meta.fallback() } }
    }
    LaunchedEffect(place.step) { onLockPager(place.step > 0) }
    DisposableEffect(Unit) {
        onDispose { onLockPager(false) }
    }
    fun goBack() {
        if (place.step > 0) {
            forward = place
            place = AnalysisPlace(0, gameId)
        }
    }
    fun goForward() {
        val next = forward ?: return
        place = next
        forward = null
    }
    BackHandler(enabled = place.step > 0) { goBack() }
    AnimatedContent(
        targetState = place,
        modifier = modifier.fillMaxSize(),
        transitionSpec = {
            if (targetState.step > initialState.step) {
                slideInHorizontally { it / 4 } + fadeIn() togetherWith slideOutHorizontally { -it / 5 } + fadeOut()
            } else {
                slideInHorizontally { -it / 4 } + fadeIn() togetherWith slideOutHorizontally { it / 5 } + fadeOut()
            }
        },
        contentKey = { it.step },
        label = "analysis",
    ) { here ->
        when (here.step) {
            0 -> AnalysisHub(
                game = gameId,
                recent = recent,
                scroll = overviewScroll,
                metric = metric,
                onMetric = { metric = it },
                modules = meta.modules,
                onGame = onGame,
                onOpen = {
                    forward = null
                    place = AnalysisPlace(1, gameId, it)
                },
            )
            else -> AnalysisDetail(
                api = api,
                gameId = here.game ?: gameId,
                moduleId = here.module ?: meta.modules.first().id,
                gameName = if ((here.game ?: gameId) == "dlt") "大乐透" else "双色球",
                moduleTitle = meta.modules.firstOrNull { it.id == here.module }?.title ?: "分析",
                windows = meta.windows.map { it.id to it.label },
                onBack = { goBack() },
                onForward = { goForward() },
            )
        }
    }
}

@Composable
private fun AnalysisHub(
    game: String,
    recent: List<OpsItem>,
    scroll: androidx.compose.foundation.ScrollState,
    metric: String,
    onMetric: (String) -> Unit,
    modules: List<app.zhongjiangme.data.ModuleInfo>,
    onGame: (String) -> Unit,
    onOpen: (String) -> Unit,
) {
    Column(Modifier.fillMaxSize().padding(horizontal = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        GameSwitch(game, onPick = onGame)
        Column(
            Modifier.fillMaxWidth().verticalScroll(scroll).padding(bottom = 20.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            if (recent.isNotEmpty()) DrawOverview(game, recent, metric, onMetric)
            Text("全部分析", fontSize = 18.sp, fontWeight = FontWeight.Bold)
            modules.chunked(2).forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                    row.forEach { item ->
                        OutlinedCard(
                            onClick = { onOpen(item.id) },
                            modifier = Modifier.weight(1f).heightIn(min = 64.dp),
                            shape = RoundedCornerShape(16.dp),
                            colors = CardDefaults.outlinedCardColors(containerColor = Card),
                            border = BorderStroke(1.dp, Hairline),
                        ) {
                            Row(
                                Modifier.fillMaxWidth().heightIn(min = 64.dp).padding(horizontal = 12.dp, vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Icon(moduleIcon(item.id), contentDescription = null, tint = Primary, modifier = Modifier.size(22.dp))
                                Text(
                                    item.title,
                                    modifier = Modifier.weight(1f),
                                    fontWeight = FontWeight.Medium,
                                    color = Ink,
                                    fontSize = 14.sp,
                                )
                            }
                        }
                    }
                    if (row.size == 1) Box(Modifier.weight(1f))
                }
            }
        }
    }
}

@Composable
private fun DrawOverview(game: String, recent: List<OpsItem>, metric: String, onMetric: (String) -> Unit) {
    var period by remember { mutableStateOf(30) }
    var special by remember(game) { mutableStateOf(false) }
    val spec = remember(game) { Meta.fallback().game(game) }
    val max = if (special) spec.specialMax else spec.mainMax
    val label = if (special) spec.specialLabel else spec.mainLabel
    val rows = remember(period, recent) { recent.take(period) }
    val sum = metric == "sum"
    val gap = metric == "omission"
    val details = remember(rows, metric, special, max) {
        val groups = rows.map { (if (special) it.special else it.main).mapNotNull(String::toIntOrNull) }
        if (sum) rows.mapIndexed { index, row -> row.issue to groups[index].sum() }
        else (1..max).map { n ->
            val value = if (gap) {
                val missed = groups.indexOfFirst { n in it }
                if (missed == -1) groups.size else missed
            } else groups.count { n in it }
            "%02d".format(n) to value
        }
    }
    val bars = if (sum) details.take(10).asReversed() else details.sortedByDescending { it.second }.take(10)
    Panel {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            val title = when (metric) {
                "sum" -> "和值走势"
                "omission" -> "当前遗漏"
                else -> "出现次数"
            }
            Text(title, Modifier.weight(1f), fontWeight = FontWeight.Bold, fontSize = 18.sp)
            listOf(10, 30, 100).forEach { n ->
                Text("${n}期", Modifier.clip(CircleShape).background(if (period == n) Active else Card)
                    .clickable { period = n }.padding(8.dp), color = if (period == n) Primary else Muted, fontSize = 13.sp)
            }
        }
        Segmented(listOf("frequency" to "频率", "omission" to "遗漏", "sum" to "和值"),
            metric, Modifier.fillMaxWidth(), onMetric)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically) {
            val caption = when {
                sum -> "最近 ${bars.size} 期 · 期号末三位"
                gap -> "前 ${bars.size} 个号码 · 期"
                else -> "前 ${bars.size} 个号码 · 次"
            }
            Text(caption, color = Muted, fontSize = 12.sp)
            Text("$label ⇄ ${if (special) spec.mainLabel else spec.specialLabel}",
                Modifier.clickable { special = !special }.padding(vertical = 8.dp), color = Primary, fontSize = 13.sp)
        }
        MiniBars(bars.map { it.first.takeLast(3) }, bars.map { it.second.toDouble() },
            Modifier.height(166.dp), fit = true)
    }
    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label + if (sum) "和值统计" else "号码明细", fontWeight = FontWeight.Bold, fontSize = 17.sp)
            Text("近 ${rows.size} 期", color = Muted, fontSize = 13.sp)
        }
        if (sum) {
            val values = details.map { it.second }
            Text("最低 ${values.min()}    平均 ${"%.1f".format(values.average())}    最高 ${values.max()}", color = Primary)
            details.take(10).forEach { (issue, total) ->
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    Text("第 $issue 期", fontSize = 14.sp)
                    Text(total.toString(), fontWeight = FontWeight.Bold)
                }
            }
        } else {
            details.chunked(7).forEach { line ->
                Row(Modifier.fillMaxWidth()) {
                    line.forEach { (number, value) ->
                        Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally) {
                            Ball(number, if (special) BlueBall else RedBall, false)
                            val prefix = if (gap && value == rows.size) "≥" else ""
                            Text("$prefix$value" + if (gap) "期" else "次", color = Muted, fontSize = 11.sp)
                        }
                    }
                    if (line.size < 7) Box(Modifier.weight((7 - line.size).toFloat()))
                }
            }
        }
    }
}

private fun moduleIcon(id: String): ImageVector = when (id) {
    "frequency" -> Icons.Outlined.Whatshot
    "trend" -> Icons.AutoMirrored.Outlined.ShowChart
    "omission" -> Icons.Outlined.HourglassEmpty
    "streak" -> Icons.Outlined.Repeat
    "shape" -> Icons.Outlined.Category
    "parity" -> Icons.Outlined.BarChart
    "zone_trend" -> Icons.Outlined.GridView
    "position" -> Icons.Outlined.Place
    "gaps" -> Icons.Outlined.SpaceBar
    "neighbor" -> Icons.Outlined.Hub
    "repeat" -> Icons.Outlined.Replay
    "skip_repeat" -> Icons.Outlined.SkipNext
    "slant" -> Icons.AutoMirrored.Outlined.TrendingFlat
    "amplitude" -> Icons.Outlined.Timeline
    "consecutive" -> Icons.Outlined.LinearScale
    "cooccur" -> Icons.Outlined.AccountTree
    "prime_ac" -> Icons.Outlined.Functions
    "tail_road" -> Icons.Outlined.Route
    "same_tail" -> Icons.Outlined.FilterNone
    "special" -> Icons.Outlined.Circle
    "special_trend" -> Icons.AutoMirrored.Outlined.ShowChart
    "randomness" -> Icons.Outlined.Casino
    "backtest" -> Icons.Outlined.Science
    else -> Icons.Outlined.BarChart
}

@Composable
private fun AnalysisDetail(
    api: LotteryApi,
    gameId: String,
    moduleId: String,
    gameName: String,
    moduleTitle: String,
    windows: List<Pair<String, String>>,
    onBack: () -> Unit,
    onForward: () -> Unit,
) {
    var drag by remember { mutableFloatStateOf(0f) }
    val backAction = rememberUpdatedState(onBack)
    val forwardAction = rememberUpdatedState(onForward)
    var window by remember { mutableStateOf(windows.firstOrNull { it.first == "100" }?.first ?: windows.firstOrNull()?.first ?: "100") }
    var loading by remember { mutableStateOf(true) }
    var error by remember { mutableStateOf("") }
    var data by remember { mutableStateOf<AnalysisResult?>(null) }
    var shown by remember { mutableStateOf<AnalysisResult?>(null) }
    var zoomTrend by remember { mutableStateOf(false) }
    var zoomChart by remember { mutableStateOf<Int?>(null) }
    var heldModule by remember { mutableStateOf(moduleId) }

    LaunchedEffect(gameId, moduleId, window) {
        loading = true
        error = ""
        if (heldModule != moduleId) {
            data = null
            shown = null
            zoomTrend = false
            zoomChart = null
            heldModule = moduleId
        }
        try {
            data = withContext(Dispatchers.IO) { api.analysis(gameId, moduleId, window) }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            error = e.message ?: "分析失败"
        } finally {
            loading = false
        }
    }
    LaunchedEffect(data) {
        val block = data
        if (block == null) {
            shown = null
            return@LaunchedEffect
        }
        withFrameNanos { }
        shown = block
    }

    Column(Modifier.fillMaxSize()) {
        Box(
            Modifier.pointerInput(Unit) {
                detectHorizontalDragGestures(
                    onDragEnd = {
                        when {
                            drag > 80f -> backAction.value()
                            drag < -80f -> forwardAction.value()
                        }
                        drag = 0f
                    },
                    onHorizontalDrag = { _, amount -> drag += amount },
                )
            },
        ) {
            PageHead(gameName, moduleTitle, onBack)
        }
        LazyColumn(
            Modifier.fillMaxSize().padding(horizontal = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            item {
                Segmented(windows, window, Modifier.fillMaxWidth()) { window = it }
            }
            item {
                Box(Modifier.fillMaxWidth().height(2.dp)) {
                    if (loading) LinearProgressIndicator(Modifier.fillMaxWidth(), color = Primary, trackColor = Active)
                }
            }
            if (error.isNotBlank()) {
                item { Note(error, true) }
            }
            val block = shown
            if (block == null && loading) {
                item {
                    Box(Modifier.fillMaxWidth().height(240.dp), contentAlignment = Alignment.Center) {
                        CircularProgressIndicator(color = Primary)
                    }
                }
            }
            if (block != null) {
                if (block.summary.isNotBlank()) {
                    item { Text(block.summary, color = Muted, fontSize = 13.sp) }
                }
                block.trend?.let { trend ->
                    item {
                        Panel {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                                Text(trend.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                                IconButton(onClick = { zoomTrend = true }) {
                                    Icon(Icons.Outlined.Fullscreen, contentDescription = "全屏", tint = Primary)
                                }
                            }
                            TrendBoard(trend, fillWidth = true, Modifier.fillMaxWidth().height(360.dp))
                        }
                    }
                }
                itemsIndexed(block.charts) { index, chart ->
                    Panel {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
                            Text(chart.title, fontWeight = FontWeight.Medium, modifier = Modifier.weight(1f))
                            IconButton(onClick = { zoomChart = index }) {
                                Icon(Icons.Outlined.Fullscreen, contentDescription = "全屏", tint = Primary)
                            }
                        }
                        ChartBody(chart, Modifier.fillMaxWidth().height(180.dp), fit = false)
                    }
                }
                itemsIndexed(mergeTables(block.tables)) { _, table ->
                    Panel {
                        Text(table.title, fontWeight = FontWeight.Medium)
                        AnalysisTable(table)
                    }
                }
                if (block.caveat.isNotBlank()) {
                    item { Text(block.caveat, color = Muted, fontSize = 12.sp, modifier = Modifier.padding(bottom = 16.dp)) }
                } else {
                    item { Box(Modifier.height(16.dp)) }
                }
            }
        }
    }

    val trend = shown?.trend
    if (zoomTrend && trend != null) {
        FullChart(onClose = { zoomTrend = false }) {
            TrendBoard(trend, fillWidth = true, modifier = Modifier.fillMaxSize(), fit = true)
        }
    }
    val chart = zoomChart?.let { shown?.charts?.getOrNull(it) }
    if (chart != null) {
        val freqCount = moduleId == "frequency"
        FullChart(onClose = { zoomChart = null }, spread = freqCount) {
            if (freqCount) {
                FreqCountFull(chart, Modifier.fillMaxSize())
            } else {
                ChartBody(chart, Modifier.fillMaxSize(), fit = true)
            }
        }
    }
}

@Composable
private fun PageHead(gameName: String, moduleTitle: String, onBack: () -> Unit) {
    Box(Modifier.fillMaxWidth().padding(horizontal = 4.dp)) {
        IconButton(onClick = onBack, modifier = Modifier.align(Alignment.CenterStart)) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "返回", tint = Ink)
        }
        Row(
            Modifier.align(Alignment.Center),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(gameName, fontWeight = FontWeight.Medium, fontSize = 18.sp)
            Box(Modifier.size(6.dp).clip(CircleShape).background(Ink))
            Text(moduleTitle, fontWeight = FontWeight.Medium, fontSize = 18.sp)
        }
    }
}

private fun mergeTables(tables: List<TableBlock>): List<TableBlock> {
    if (tables.isEmpty()) return tables
    val out = mutableListOf<TableBlock>()
    var index = 0
    while (index < tables.size) {
        val head = tables[index]
        val group = mutableListOf(head)
        var next = index + 1
        while (
            next < tables.size &&
            tables[next].columns == head.columns &&
            head.columns.isNotEmpty() &&
            head.rows.size <= 15 &&
            tables[next].rows.size <= 15
        ) {
            group += tables[next]
            next++
        }
        if (group.size >= 2) {
            out += TableBlock(
                title = group.joinToString(" / ") { it.title },
                columns = listOf("类别") + head.columns,
                rows = group.flatMap { table -> table.rows.map { row -> listOf(table.title) + row } },
            )
            index = next
        } else {
            out += head
            index++
        }
    }
    return out
}


@Composable
private fun AnalysisTable(table: TableBlock) {
    val cols = table.columns.ifEmpty { table.rows.firstOrNull()?.indices?.map { "" }.orEmpty() }
    if (cols.isEmpty()) return
    if (table.columns.isNotEmpty()) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            table.columns.forEach { col ->
                Text(
                    col,
                    modifier = Modifier.weight(1f),
                    color = Muted,
                    fontSize = 12.sp,
                    textAlign = TextAlign.Center,
                )
            }
        }
    }
    table.rows.forEach { row ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            cols.indices.forEach { index ->
                Text(
                    row.getOrElse(index) { "" },
                    modifier = Modifier.weight(1f),
                    fontSize = 14.sp,
                    textAlign = TextAlign.Center,
                    color = Ink,
                )
            }
        }
    }
}

@Composable
private fun FullChart(onClose: () -> Unit, spread: Boolean = false, content: @Composable () -> Unit) {
    Dialog(
        onDismissRequest = onClose,
        properties = DialogProperties(usePlatformDefaultWidth = false, decorFitsSystemWindows = false),
    ) {
        val view = LocalView.current
        DisposableEffect(view) {
            val window = (view.parent as? DialogWindowProvider)?.window
            if (window != null) {
                WindowCompat.setDecorFitsSystemWindows(window, false)
            }
            onDispose { }
        }
        val insets = rememberPhoneSafeInsets()
        Surface(Modifier.fillMaxSize(), color = Canvas) {
            Box(
                Modifier
                    .fillMaxSize()
                    .padding(insets)
                    .padding(bottom = 20.dp),
            ) {
                BoxWithConstraints(
                    Modifier
                        .fillMaxSize()
                        .padding(if (spread) 8.dp else 12.dp),
                ) {
                    Box(
                        Modifier
                            .align(Alignment.Center)
                            .requiredWidth(maxHeight)
                            .requiredHeight(maxWidth)
                            .graphicsLayer { rotationZ = 90f },
                    ) {
                        content()
                    }
                }
                IconButton(
                    onClick = onClose,
                    modifier = Modifier
                        .align(Alignment.BottomEnd)
                        .padding(4.dp)
                        .zIndex(1f)
                        .size(44.dp)
                        .clip(CircleShape)
                        .background(Card),
                ) {
                    Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Ink)
                }
            }
        }
    }
}

@Composable
private fun rememberPhoneSafeInsets(): PaddingValues {
    val context = LocalContext.current
    val density = LocalDensity.current
    return remember(context, density) {
        val decor = context.findActivity()?.window?.decorView
        val bars = decor?.let { ViewCompat.getRootWindowInsets(it) }?.getInsets(
            WindowInsetsCompat.Type.systemBars() or WindowInsetsCompat.Type.displayCutout(),
        )
        with(density) {
            val bottom = (bars?.bottom ?: 0).toDp()
            PaddingValues(
                start = (bars?.left ?: 0).toDp(),
                top = (bars?.top ?: 0).toDp(),
                end = (bars?.right ?: 0).toDp(),
                bottom = if (bottom > 0.dp) bottom else 48.dp,
            )
        }
    }
}

private tailrec fun Context.findActivity(): Activity? = when (this) {
    is Activity -> this
    is ContextWrapper -> baseContext.findActivity()
    else -> null
}

@Composable
private fun FreqCountFull(chart: ChartBlock, modifier: Modifier = Modifier) {
    val values = chart.series.firstOrNull()?.values.orEmpty()
    val labels = chart.labels
    val max = (values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    val barColor = Primary
    BoxWithConstraints(modifier.fillMaxSize()) {
        val n = labels.size.coerceAtLeast(1)
        val sidePad = 10.dp
        val minSlot = 18.dp
        val fitSlot = (maxWidth - sidePad * 2) / n
        val fill = fitSlot >= minSlot
        val slot = if (fill) fitSlot else minSlot
        val valueH = if (slot < 18.dp) 16.dp else 20.dp
        val labelH = if (slot < 18.dp) 16.dp else 22.dp
        val axisH = 1.dp
        val plot = (maxHeight - valueH - labelH - axisH - 8.dp).coerceAtLeast(64.dp)
        val barW = (slot * 0.68f).coerceIn(8.dp, 40.dp)
        val valueFont = if (slot < 18.dp) 9.sp else 12.sp
        val labelFont = if (slot < 18.dp) 10.sp else 13.sp
        val hScroll = rememberScrollState()
        Column(
            Modifier
                .fillMaxSize()
                .padding(horizontal = sidePad, vertical = 4.dp),
        ) {
            Row(
                if (fill) Modifier.fillMaxWidth().weight(1f) else Modifier.horizontalScroll(hScroll).fillMaxWidth().weight(1f),
                horizontalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.spacedBy(4.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                labels.forEachIndexed { i, _ ->
                    val v = values.getOrElse(i) { 0.0 }
                    Column(
                        if (fill) Modifier.weight(1f).fillMaxHeight() else Modifier.width(slot).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        Text(trimCount(v), fontSize = valueFont, color = Muted, maxLines = 1)
                        Box(
                            Modifier
                                .padding(top = 2.dp)
                                .width(barW)
                                .height((plot.value * (v / max).toFloat()).dp.coerceAtLeast(3.dp))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(barColor),
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(axisH).background(Hairline))
            Row(
                if (fill) Modifier.fillMaxWidth() else Modifier.horizontalScroll(hScroll).fillMaxWidth(),
                horizontalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.spacedBy(4.dp),
            ) {
                labels.forEach { label ->
                    Text(
                        label,
                        fontSize = labelFont,
                        color = Ink,
                        fontWeight = FontWeight.Medium,
                        textAlign = TextAlign.Center,
                        maxLines = 1,
                        modifier = if (fill) Modifier.weight(1f) else Modifier.width(slot),
                    )
                }
            }
        }
    }
}

private fun trimCount(v: Double): String {
    val i = v.toInt()
    return if (v == i.toDouble()) i.toString() else "%.1f".format(v)
}

@Composable
private fun ChartBody(chart: ChartBlock, modifier: Modifier = Modifier, fit: Boolean = false) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val h = if (maxHeight.value.isFinite() && maxHeight > 0.dp && maxHeight < 10000.dp) maxHeight else 180.dp
        Column(Modifier.fillMaxWidth().height(h)) {
            when {
                chart.type == "line" -> LineChart(chart, Modifier.fillMaxSize(), fit)
                chart.series.size > 1 -> GroupedBars(chart, Modifier.fillMaxSize(), fit)
                else -> chart.series.forEach { series ->
                    if (series.label.isNotBlank()) Text(series.label, color = Muted, fontSize = 12.sp)
                    MiniBars(chart.labels, series.values, Modifier.weight(1f).fillMaxWidth(), fit)
                }
            }
        }
    }
}

@Composable
private fun GroupedBars(chart: ChartBlock, modifier: Modifier = Modifier, fit: Boolean = false) {
    val max = chart.series.flatMap { it.values }.maxOrNull()?.coerceAtLeast(1.0) ?: 1.0
    val colors = ChartColors
    Column(modifier.fillMaxSize()) {
        if (chart.series.any { it.label.isNotBlank() }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                chart.series.forEachIndexed { i, item ->
                    Text(item.label, color = colors[i % colors.size], fontSize = 12.sp)
                }
            }
        }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val labelH = if (fit) 16.dp else 20.dp
            val axisH = 1.dp
            val plot = (maxHeight - labelH - axisH).coerceAtLeast(48.dp)
            val n = chart.labels.size.coerceAtLeast(1)
            val slot = maxWidth / n
            val fill = chart.labels.isNotEmpty() && slot >= 18.dp
            val barW = if (fill) {
                ((slot - 4.dp) / chart.series.size.coerceAtLeast(1)).coerceIn(2.dp, if (fit) 18.dp else 10.dp)
            } else {
                8.dp
            }
            val labelW = if (fill) slot else 36.dp
            val font = if (slot < 16.dp) 7.sp else 9.sp
            val hScroll = rememberScrollState()
            Column(Modifier.fillMaxSize()) {
                Row(
                    if (fill) Modifier.fillMaxWidth().weight(1f) else Modifier.horizontalScroll(hScroll).fillMaxWidth().weight(1f),
                    horizontalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.spacedBy(6.dp),
                    verticalAlignment = Alignment.Bottom,
                ) {
                    chart.labels.forEachIndexed { index, _ ->
                        Column(
                            if (fill) Modifier.weight(1f).fillMaxHeight() else Modifier.width(labelW).fillMaxHeight(),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.Bottom,
                        ) {
                            Row(horizontalArrangement = Arrangement.spacedBy(1.dp), verticalAlignment = Alignment.Bottom) {
                                chart.series.forEachIndexed { s, series ->
                                    val v = series.values.getOrElse(index) { 0.0 }
                                    Box(
                                        Modifier
                                            .width(barW)
                                            .height((plot.value * (v / max).toFloat()).dp.coerceAtLeast(2.dp))
                                            .background(colors[s % colors.size]),
                                    )
                                }
                            }
                        }
                    }
                }
                Box(Modifier.fillMaxWidth().height(axisH).background(Hairline))
                Row(
                    if (fill) Modifier.fillMaxWidth() else Modifier.horizontalScroll(hScroll).fillMaxWidth(),
                    horizontalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.spacedBy(6.dp),
                ) {
                    chart.labels.forEach { label ->
                        Text(
                            label,
                            fontSize = font,
                            color = Ink,
                            textAlign = TextAlign.Center,
                            maxLines = 1,
                            modifier = if (fill) Modifier.weight(1f) else Modifier.width(labelW),
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun LineChart(chart: ChartBlock, modifier: Modifier = Modifier, fit: Boolean = false) {
    val series = chart.series.filter { it.values.size >= 2 }
    if (series.isEmpty()) {
        val only = chart.series.firstOrNull()
        if (only != null) {
            MiniBars(chart.labels, only.values, modifier.fillMaxSize(), fit)
        }
        return
    }
    val colors = ChartColors
    Column(modifier.fillMaxSize()) {
        if (series.any { it.label.isNotBlank() }) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                series.forEachIndexed { i, item ->
                    Text(item.label, color = colors[i % colors.size], fontSize = 12.sp)
                }
            }
        }
        val axis = Hairline
        val points = series.maxOf { it.values.size }
        BoxWithConstraints(Modifier.fillMaxWidth().weight(1f)) {
            val minStep = 8.dp
            val need = minStep * (points - 1).coerceAtLeast(1)
            val chartW = if (need > maxWidth) need else maxWidth
            val hScroll = rememberScrollState()
            Row(
                if (chartW > maxWidth) Modifier.horizontalScroll(hScroll).fillMaxSize() else Modifier.fillMaxSize(),
            ) {
                Canvas(Modifier.width(chartW).fillMaxHeight()) {
                    val all = series.flatMap { it.values }
                    val min = all.min()
                    val max = all.max().coerceAtLeast(min + 1e-6)
                    val topInset = 4f
                    val bottom = (size.height - 1f).coerceAtLeast(topInset + 1f)
                    val plotH = (bottom - topInset).coerceAtLeast(1f)
                    drawLine(axis, Offset(0f, bottom), Offset(size.width, bottom), strokeWidth = 2f)
                    series.forEachIndexed { s, item ->
                        val step = size.width / (item.values.size - 1).coerceAtLeast(1)
                        val pts = item.values.mapIndexed { i, v ->
                            Offset(step * i, topInset + plotH - ((v - min) / (max - min) * plotH).toFloat())
                        }
                        val color = colors[s % colors.size]
                        for (i in 1 until pts.size) {
                            drawLine(color, pts[i - 1], pts[i], strokeWidth = if (fit) 4f else 3f)
                        }
                    }
                }
            }
        }
        Text("${chart.labels.firstOrNull().orEmpty()} → ${chart.labels.lastOrNull().orEmpty()}", color = Muted, fontSize = 11.sp)
    }
}

@Composable
private fun TrendBoard(trend: TrendBlock, fillWidth: Boolean, modifier: Modifier = Modifier, fit: Boolean = false) {
    BoxWithConstraints(modifier.fillMaxSize()) {
        val cols = trend.groups.sumOf { it.columns.size }.coerceAtLeast(1)
        if (fit) {
            val issue = (maxWidth * 0.09f).coerceIn(44.dp, 68.dp)
            val minCell = 18.dp
            val rawW = (maxWidth - issue) / cols
            val cellW = if (rawW < minCell) minCell else rawW
            val rawH = maxHeight / (trend.rows.size + 2).coerceAtLeast(3)
            val cellH = if (rawH < minCell) minCell else rawH
            val needScroll = rawW < minCell || rawH < minCell
            TrendGrid(trend, cellW, cellH, issue, scroll = needScroll, Modifier.fillMaxSize())
        } else {
            val issue = 72.dp
            val cell = if (fillWidth) {
                val raw = (maxWidth - issue) / cols
                if (raw < 18.dp) 18.dp else raw
            } else {
                22.dp
            }
            TrendGrid(trend, cell, cell, issue, scroll = true, Modifier.fillMaxSize())
        }
    }
}

@Composable
private fun TrendGrid(
    trend: TrendBlock,
    cellW: Dp,
    cellH: Dp,
    issueW: Dp,
    scroll: Boolean,
    modifier: Modifier = Modifier,
) {
    val hScroll = rememberScrollState()
    val listState = rememberLazyListState()
    val cols = trend.groups.sumOf { it.columns.size }.coerceAtLeast(1)
    val gridW = cellW * cols
    val headFont = if (cellH < 16.dp) 8.sp else 11.sp
    val labelFont = if (cellW < 14.dp) 7.sp else 9.sp
    val issueFont = if (cellH < 14.dp) 7.sp else 10.sp
    Row(modifier) {
        Column(Modifier.width(issueW).fillMaxHeight()) {
            Box(
                Modifier.height(cellH * 2).fillMaxWidth().background(Soft),
                contentAlignment = Alignment.Center,
            ) {
                Text("期号", color = Muted, fontSize = headFont, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
            }
            if (scroll) {
                LazyColumn(Modifier.weight(1f), state = listState) {
                    itemsIndexed(trend.rows) { _, row ->
                        Box(
                            Modifier.height(cellH).fillMaxWidth().background(Card),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(row.issue, fontSize = issueFont, color = Ink, maxLines = 1, textAlign = TextAlign.Center)
                        }
                    }
                }
                } else {
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        trend.rows.forEach { row ->
                            Box(
                                Modifier.weight(1f).fillMaxWidth().background(Card),
                                contentAlignment = Alignment.Center,
                            ) {
                                Text(row.issue, fontSize = issueFont, color = Ink, maxLines = 1, textAlign = TextAlign.Center)
                            }
                        }
                    }
                }
        }
        val body = Modifier.weight(1f).fillMaxHeight().then(if (scroll) Modifier.horizontalScroll(hScroll) else Modifier)
        Column(body) {
            Column(Modifier.width(if (scroll) gridW else cellW * cols).fillMaxHeight()) {
                Row(Modifier.height(cellH).background(Soft)) {
                    trend.groups.forEach { group ->
                        Box(Modifier.width(cellW * group.columns.size).height(cellH), contentAlignment = Alignment.Center) {
                            Text(group.title, color = Muted, fontSize = headFont, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center, maxLines = 1)
                        }
                    }
                }
                Row(Modifier.height(cellH).background(Soft)) {
                    trend.groups.forEach { group ->
                        group.columns.forEach { label ->
                            Box(Modifier.width(cellW).height(cellH).background(Soft), contentAlignment = Alignment.Center) {
                                Text(label, color = Muted, fontSize = labelFont, textAlign = TextAlign.Center, maxLines = 1)
                            }
                        }
                    }
                }
                if (scroll) {
                    LazyColumn(Modifier.weight(1f).fillMaxWidth(), state = listState) {
                        itemsIndexed(trend.rows) { index, row ->
                            TrendFitRow(trend, row, index, cellW, cellH)
                        }
                    }
                } else {
                    Column(Modifier.weight(1f).fillMaxWidth()) {
                        trend.rows.forEachIndexed { index, row ->
                            TrendFitRow(trend, row, index, cellW, cellH, Modifier.weight(1f).fillMaxWidth())
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun TrendFitRow(
    trend: TrendBlock,
    row: TrendRow,
    index: Int,
    cellW: Dp,
    cellH: Dp,
    modifier: Modifier = Modifier.height(cellH),
) {
    Box(modifier) {
        TrendRowLinks(trend, index, Modifier.matchParentSize())
        Row(Modifier.fillMaxSize()) {
            row.cells.forEachIndexed { cellIndex, item ->
                TrendDot(item.hit, item.text, kindAt(trend, cellIndex), Modifier.weight(1f).fillMaxHeight())
            }
        }
    }
}

@Composable
private fun TrendDot(
    hit: Boolean,
    text: String,
    kind: String,
    modifier: Modifier = Modifier,
) {
    BoxWithConstraints(modifier.background(Card), contentAlignment = Alignment.Center) {
        val side = if (maxWidth < maxHeight) maxWidth else maxHeight
        val ball = side * 0.86f
        val font = (ball.value * 0.46f).sp
        if (hit) {
            Box(
                Modifier.size(ball).background(if (kind == "special") BlueBall else RedBall, CircleShape),
                contentAlignment = Alignment.Center,
            ) {
                TrendNum(text, OnPrimary, font, bold = true)
            }
        } else if (side >= 10.dp) {
            TrendNum(text, Miss, font)
        }
    }
}

@Composable
private fun TrendNum(text: String, color: Color, font: TextUnit, bold: Boolean = false) {
    Text(
        text,
        color = color,
        fontSize = font,
        fontWeight = if (bold) FontWeight.Bold else FontWeight.Medium,
        maxLines = 1,
        softWrap = false,
        overflow = TextOverflow.Visible,
        textAlign = TextAlign.Center,
        style = TextStyle(
            lineHeight = font,
            platformStyle = PlatformTextStyle(includeFontPadding = false),
        ),
    )
}

@Composable
private fun TrendRowLinks(trend: TrendBlock, rowIndex: Int, modifier: Modifier = Modifier) {
    val cols = currentCells(trend)
    val mainColor = RedBall
    val specialColor = BlueBall
    val current = trend.rows[rowIndex]
    val prev = trend.rows.getOrNull(rowIndex - 1)
    val next = trend.rows.getOrNull(rowIndex + 1)
    Canvas(modifier) {
        val cellWPx = size.width / cols
        val cellHPx = size.height
        val pad = minOf(cellWPx, cellHPx) * 0.43f
        fun center(index: Int, row: Int) = Offset(index * cellWPx + cellWPx / 2f, row * cellHPx + cellHPx / 2f)
        fun connect(fromRow: TrendRow, toRow: TrendRow, fromSlot: Int, toSlot: Int) {
            for (kind in listOf("main", "special")) {
                val color = if (kind == "special") specialColor else mainColor
                val from = hitIndexes(trend, fromRow, kind)
                val to = hitIndexes(trend, toRow, kind)
                val n = minOf(from.size, to.size)
                for (k in 0 until n) {
                    val a = center(from[k], fromSlot)
                    val b = center(to[k], toSlot)
                    val trimmed = trimLine(a, b, pad) ?: continue
                    val vis = clipSeg(trimmed.first, trimmed.second, size.width, size.height) ?: continue
                    drawLine(color.copy(alpha = 0.8f), vis.first, vis.second, strokeWidth = 2.2f)
                }
            }
        }
        if (prev != null) connect(prev, current, -1, 0)
        if (next != null) connect(current, next, 0, 1)
    }
}

private fun currentCells(trend: TrendBlock): Int =
    trend.groups.sumOf { it.columns.size }.coerceAtLeast(1)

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

private fun clipSeg(a: Offset, b: Offset, w: Float, h: Float): Pair<Offset, Offset>? {
    var t0 = 0f
    var t1 = 1f
    val dx = b.x - a.x
    val dy = b.y - a.y
    fun clip(p: Float, q: Float): Boolean {
        if (p == 0f) return q >= 0f
        val r = q / p
        if (p < 0f) {
            if (r > t1) return false
            if (r > t0) t0 = r
        } else {
            if (r < t0) return false
            if (r < t1) t1 = r
        }
        return true
    }
    if (!clip(-dx, a.x) || !clip(dx, w - a.x) || !clip(-dy, a.y) || !clip(dy, h - a.y) || t0 > t1) return null
    return Offset(a.x + t0 * dx, a.y + t0 * dy) to Offset(a.x + t1 * dx, a.y + t1 * dy)
}
