package app.zhongjiangme.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Rule
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.StarBorder
import androidx.compose.material3.HorizontalDivider
import androidx.compose.runtime.rememberUpdatedState
import app.zhongjiangme.data.LlmConfig
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.outlined.AutoAwesome
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Memory
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material.icons.filled.Close
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.blur
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.tween
import android.widget.Toast
import app.zhongjiangme.data.GamePickPref
import app.zhongjiangme.data.HeldTicket
import app.zhongjiangme.data.HistoryBet
import app.zhongjiangme.data.HistoryStore
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.nextDraw
import app.zhongjiangme.data.Meta
import app.zhongjiangme.data.PickStore
import app.zhongjiangme.data.Ticket
import app.zhongjiangme.data.ticketFromNumbers
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import org.json.JSONObject

@Composable
fun PickScreen(
    api: LotteryApi,
    gameId: String,
    onGame: (String) -> Unit,
    modifier: Modifier = Modifier,
    randomRequested: Boolean = false,
    savedRequested: Boolean = false,
    onRequestHandled: () -> Unit = {},
    helpOpen: Boolean = false,
    onHelpClose: () -> Unit = {},
    onPrefsOpen: (Boolean) -> Unit = {},
    onShowOpen: (Boolean) -> Unit = {},
    onManualOpen: (Boolean) -> Unit = {},
) {
    val context = LocalContext.current
    val store = remember { PickStore(context) }
    val history = remember { HistoryStore(context) }
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    var meta by remember { mutableStateOf(Meta.fallback()) }
    var prefsOpen by remember { mutableStateOf(false) }
    var prefsTab by remember { mutableStateOf("") }
    var mode by remember { mutableStateOf("fixed") }
    var count by remember { mutableStateOf("5") }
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
    var tickets by remember(gameId) { mutableStateOf(listOf<Ticket>()) }
    var picked by remember { mutableStateOf(listOf<HeldTicket>()) }
    var area by remember { mutableStateOf("pick") }
    var showOpen by remember { mutableStateOf(false) }
    var confirmClear by remember { mutableStateOf(false) }
    var askClearAfterBuy by remember { mutableStateOf(false) }
    var buying by remember { mutableStateOf(false) }
    var holdMain by remember { mutableStateOf(setOf<Int>()) }
    var holdSpecial by remember { mutableStateOf(setOf<Int>()) }
    var holdTimes by remember { mutableStateOf("1") }
    var holdNote by remember { mutableStateOf("") }
    var holdHistoryOpen by remember { mutableStateOf(false) }
    var manualOpen by remember { mutableStateOf(false) }
    var manualGame by remember { mutableStateOf(gameId) }
    var manualMain by remember { mutableStateOf(setOf<Int>()) }
    var manualSpecial by remember { mutableStateOf(setOf<Int>()) }
    var manualTimes by remember { mutableStateOf("1") }
    var manualNote by remember { mutableStateOf("") }
    var manualHistoryOpen by remember { mutableStateOf(false) }
    var prefReady by remember(gameId) { mutableStateOf(false) }
    var lastKind by remember(gameId) { mutableStateOf("free") }
    var notice by remember(gameId) { mutableStateOf("") }
    var failed by remember(gameId) { mutableStateOf(false) }
    var settings by remember { mutableStateOf(false) }
    var model by remember { mutableStateOf<LlmConfig?>(null) }
    val currentGame by rememberUpdatedState(gameId)
    val resultScroll = rememberScrollState()
    var ballEpoch by remember { mutableIntStateOf(0) }
    var filter by remember(gameId) { mutableStateOf("prefs") }
    LaunchedEffect(area) { resultScroll.scrollTo(0) }
    val game = meta.game(gameId)
    val bigLine = if (gameId == "dlt") 18 else 17

    fun persist(next: List<HeldTicket>) {
        picked = next
        scope.launch(Dispatchers.IO) { store.saveAll(next) }
    }

    fun snapshotPref() = GamePickPref(
        count = count,
        mode = mode,
        mainFixed = mainFixed,
        mainEx = mainEx,
        spFixed = spFixed,
        spEx = spEx,
        oddMin = oddMin,
        oddMax = oddMax,
        bigMin = bigMin,
        bigMax = bigMax,
        sumMin = sumMin,
        sumMax = sumMax,
        repMin = repMin,
        repMax = repMax,
        consecutive = consecutive,
        strategy = strategy,
        window = window,
        avoid = avoid,
        holdTimes = holdTimes,
    )

    fun applyPref(pref: GamePickPref) {
        count = pref.count
        mode = pref.mode
        mainFixed = pref.mainFixed
        mainEx = pref.mainEx
        spFixed = pref.spFixed
        spEx = pref.spEx
        oddMin = pref.oddMin
        oddMax = pref.oddMax
        bigMin = pref.bigMin
        bigMax = pref.bigMax
        sumMin = pref.sumMin
        sumMax = pref.sumMax
        repMin = pref.repMin
        repMax = pref.repMax
        consecutive = pref.consecutive
        strategy = pref.strategy
        window = pref.window
        avoid = pref.avoid
        holdTimes = pref.holdTimes
    }

    fun upsert(ticket: Ticket, times: Int = 1, hold: Boolean = false) {
        val item = HeldTicket(ticket, times.coerceIn(1, 99), hold, gameId)
        val current = picked.firstOrNull { it.key == item.key }
        persist(
            if (current == null) {
                picked + item
            } else {
                picked.map {
                    if (it.key == item.key) it.copy(times = times.coerceIn(1, 99), hold = it.hold || hold) else it
                }
            },
        )
    }

    LaunchedEffect(Unit) {
        picked = store.loadAll()
        meta = withContext(Dispatchers.IO) { runCatching { api.meta() }.getOrElse { Meta.fallback() } }
    }
    LaunchedEffect(gameId) {
        applyPref(store.loadPref(gameId))
        prefReady = true
        tickets = emptyList()
        holdMain = emptySet(); holdSpecial = emptySet(); holdNote = ""
    }
    LaunchedEffect(
        gameId, prefReady, count, mode, mainFixed, mainEx, spFixed, spEx,
        oddMin, oddMax, bigMin, bigMax, sumMin, sumMax, repMin, repMax,
        consecutive, strategy, window, avoid, holdTimes,
    ) {
        if (!prefReady) return@LaunchedEffect
        kotlinx.coroutines.delay(220)
        val pref = snapshotPref()
        withContext(Dispatchers.IO) { store.savePref(gameId, pref) }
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
        if (busy.isNotBlank() || !prefReady) return
        val request = payload().put("mode", if (kind == "llm") "free" else kind)
        val limit = if (kind == "llm") 20 else 100
        request.put("count", request.getInt("count").coerceIn(1, limit))
        if (kind == "free") {
            when (filter) {
                "balanced" -> request.put("odd_min", game.mainCount / 2).put("odd_max", (game.mainCount + 1) / 2)
                "separate" -> request.put("consecutive", "without")
            }
        }
        busy = kind
        lastKind = kind
        failed = false
        notice = ""
        scope.launch {
            try {
                val data = withContext(Dispatchers.IO) { api.pick(gameId, kind == "llm", request) }
                if (currentGame != gameId) return@launch
                tickets = data.tickets
                ballEpoch++
                notice = (data.warnings + data.summary).filter { it.isNotBlank() }.joinToString("\n")
                area = "pick"
            } catch (e: kotlinx.coroutines.CancellationException) {
                throw e
            } catch (e: Exception) {
                if (currentGame == gameId) {
                    failed = true
                    notice = e.message ?: "选号失败，请重试"
                }
            } finally {
                busy = ""
            }
        }
    }

    LaunchedEffect(randomRequested, savedRequested, prefReady, busy) {
        if (!prefReady || busy.isNotBlank()) return@LaunchedEffect
        if (savedRequested || randomRequested) {
            area = if (savedRequested) "picked" else "pick"
            if (randomRequested) run("free")
            onRequestHandled()
        }
    }
    LaunchedEffect(lastKind, settings) {
        if (lastKind == "llm" && !settings) {
            model = withContext(Dispatchers.IO) { runCatching { api.llm() }.getOrNull() }
        }
    }
    if (settings) ModelSettings(api) { settings = false }

    fun addHold(main: List<Int>, special: List<Int>, times: Int) {
        if (main.size != game.mainCount || special.size != game.specialCount) {
            holdNote = "请选满${game.mainLabel}和${game.specialLabel}"
            return
        }
        upsert(ticketFromNumbers(main, special, bigLine), times, hold = true)
        holdMain = emptySet()
        holdSpecial = emptySet()
        holdNote = ""
        area = "picked"
    }

    fun addManual(main: List<Int>, special: List<Int>, times: Int) {
        val spec = meta.game(manualGame)
        if (main.size != spec.mainCount || special.size != spec.specialCount) {
            manualNote = "请选满${spec.mainLabel}和${spec.specialLabel}"
            return
        }
        val ticket = ticketFromNumbers(main, special, if (manualGame == "dlt") 18 else 17)
        val item = HeldTicket(ticket, times.coerceIn(1, 99), hold = false, game = manualGame)
        val current = picked.firstOrNull { it.key == item.key }
        persist(
            if (current == null) {
                picked + item
            } else {
                picked.map { if (it.key == item.key) it.copy(times = times.coerceIn(1, 99)) else it }
            },
        )
        manualMain = emptySet()
        manualSpecial = emptySet()
        manualNote = ""
        manualHistoryOpen = false
        manualOpen = false
        area = "picked"
    }

    BackHandler(enabled = prefsOpen || showOpen || manualOpen || area == "picked") {
        when {
            showOpen -> showOpen = false
            manualOpen -> manualOpen = false
            prefsTab.isNotBlank() -> prefsTab = ""
            prefsOpen -> prefsOpen = false
            else -> area = "pick"
        }
    }
    LaunchedEffect(prefsOpen) { onPrefsOpen(prefsOpen) }
    LaunchedEffect(showOpen) { onShowOpen(showOpen) }
    LaunchedEffect(manualOpen) { onManualOpen(manualOpen) }
    DisposableEffect(Unit) {
        onDispose {
            onPrefsOpen(false)
            onShowOpen(false)
            onManualOpen(false)
        }
    }

    if (manualOpen) {
        val spec = meta.game(manualGame)
        Column(modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = { manualOpen = false }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "返回", tint = Ink)
                }
                Text("手动输入", fontWeight = FontWeight.Medium, fontSize = 18.sp)
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = 4.dp,
                    bottom = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                GameSwitch(manualGame, onPick = { next ->
                    manualGame = next
                    manualMain = emptySet()
                    manualSpecial = emptySet()
                    manualNote = ""
                    manualHistoryOpen = false
                })
                Panel {
                    PrefHead("") {
                        manualTimes = "1"
                        manualMain = emptySet()
                        manualSpecial = emptySet()
                        manualNote = ""
                        manualHistoryOpen = false
                    }
                    OutlinedTextField(
                        manualTimes,
                        { manualTimes = it.filter { ch -> ch.isDigit() }.take(2).ifBlank { "1" } },
                        Modifier.fillMaxWidth(),
                        singleLine = true,
                        label = { Text("倍数") },
                    )
                    Text(spec.mainLabel, fontWeight = FontWeight.Medium)
                    NumberGrid(spec.mainMax, manualMain, tint = RedBall) { n ->
                        manualMain = togglePick(manualMain, n, spec.mainCount)
                    }
                    Text(spec.specialLabel, fontWeight = FontWeight.Medium)
                    NumberGrid(spec.specialMax, manualSpecial, tint = BlueBall) { n ->
                        manualSpecial = togglePick(manualSpecial, n, spec.specialCount)
                    }
                    if (manualNote.isNotBlank()) Text(manualNote, color = Danger, fontSize = 13.sp)
                    PrimaryButton("加入预选", true, {
                        addManual(manualMain.toList(), manualSpecial.toList(), manualTimes.toIntOrNull() ?: 1)
                    }, Modifier.fillMaxWidth())
                    GhostButton("从购买历史选择", true, { manualHistoryOpen = !manualHistoryOpen }, Modifier.fillMaxWidth())
                    if (manualHistoryOpen) {
                        val buys = history.purchases().filter { it.game == manualGame }
                        if (buys.isEmpty()) Text("暂无购买历史", color = Muted)
                        buys.take(20).forEach { bet ->
                            Row(
                                Modifier.fillMaxWidth().clickable {
                                    addManual(
                                        bet.main.mapNotNull { it.toIntOrNull() },
                                        bet.special.mapNotNull { it.toIntOrNull() },
                                        manualTimes.toIntOrNull() ?: 1,
                                    )
                                },
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Column(Modifier.weight(1f)) {
                                    FitBalls(bet.main, bet.special, maxSize = 26.dp)
                                    Text("第 ${bet.issue.ifBlank { "—" }} 期", color = Muted, fontSize = 12.sp)
                                }
                                Text("添加", color = Primary, fontSize = 13.sp)
                            }
                        }
                    }
                }
            }
        }
        return
    }

    if (prefsOpen) {
        val tabs = listOf(
            "count" to "注数",
            "hold" to "守号设置",
            "zone" to "固定与排除",
            "cond" to "条件设置",
            "link" to "连号设置",
            "hot" to "冷热遗漏偏好设置",
            "avoid" to "排除历史已开组合",
        )
        Column(modifier.fillMaxSize().statusBarsPadding()) {
            Row(
                Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = {
                    if (prefsTab.isNotBlank()) prefsTab = "" else prefsOpen = false
                }) {
                    Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "返回", tint = Ink)
                }
                Text(
                    if (prefsTab.isBlank()) {
                        if (gameId == "dlt") "大乐透选号偏好" else "双色球选号偏好"
                    } else {
                        tabs.first { it.first == prefsTab }.second
                    },
                    fontWeight = FontWeight.Medium,
                    fontSize = 18.sp,
                )
            }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(
                    start = 16.dp,
                    end = 16.dp,
                    top = if (prefsTab == "zone" || prefsTab == "hold") 4.dp else 16.dp,
                    bottom = 16.dp,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                if (prefsTab.isBlank()) {
                    tabs.forEach { (id, label) ->
                        Panel(modifier = Modifier.clickable { prefsTab = id }) {
                            Row(
                                Modifier.fillMaxWidth(),
                                horizontalArrangement = Arrangement.SpaceBetween,
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(label, fontWeight = FontWeight.Medium, fontSize = 16.sp)
                                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, contentDescription = null, tint = Muted)
                            }
                        }
                    }
                } else when (prefsTab) {
                    "count" -> Panel {
                        PrefHead("注数") { count = "5" }
                        OutlinedTextField(
                            count.ifBlank { "5" },
                            { count = it.filter { ch -> ch.isDigit() }.take(3).ifBlank { "5" } },
                            Modifier.fillMaxWidth(),
                            singleLine = true,
                        )
                    }
                    "hold" -> Panel {
                        PrefHead("") {
                            holdTimes = "1"
                            holdMain = emptySet()
                            holdSpecial = emptySet()
                            holdNote = ""
                            holdHistoryOpen = false
                        }
                        picked.filter { it.hold && it.game == gameId }.forEach { row ->
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                FitBalls(row.ticket.main, row.ticket.special, Modifier.weight(1f), maxSize = 28.dp)
                                Text("${row.times}倍", fontSize = 14.sp, fontWeight = FontWeight.Medium, modifier = Modifier.padding(horizontal = 8.dp))
                                IconButton(onClick = { persist(picked.filterNot { it.key == row.key }) }) {
                                    Icon(Icons.Outlined.Delete, contentDescription = "删除", tint = Danger)
                                }
                            }
                        }
                        OutlinedTextField(
                            holdTimes,
                            { holdTimes = it.filter { ch -> ch.isDigit() }.take(2).ifBlank { "1" } },
                            Modifier.fillMaxWidth(),
                            singleLine = true,
                            label = { Text("倍数") },
                        )
                        Text(game.mainLabel, fontWeight = FontWeight.Medium)
                        NumberGrid(game.mainMax, holdMain) { n ->
                            holdMain = togglePick(holdMain, n, game.mainCount)
                        }
                        Text(game.specialLabel, fontWeight = FontWeight.Medium)
                        NumberGrid(game.specialMax, holdSpecial) { n ->
                            holdSpecial = togglePick(holdSpecial, n, game.specialCount)
                        }
                        if (holdNote.isNotBlank()) Text(holdNote, color = Danger, fontSize = 13.sp)
                        PrimaryButton("加入守号", true, {
                            addHold(holdMain.toList(), holdSpecial.toList(), holdTimes.toIntOrNull() ?: 1)
                        }, Modifier.fillMaxWidth())
                        GhostButton("从购买历史选择", true, { holdHistoryOpen = !holdHistoryOpen }, Modifier.fillMaxWidth())
                        if (holdHistoryOpen) {
                            val buys = history.purchases().filter { it.game == gameId }
                            if (buys.isEmpty()) Text("暂无购买历史", color = Muted)
                            buys.take(20).forEach { bet ->
                                Row(
                                    Modifier.fillMaxWidth().clickable {
                                        addHold(
                                            bet.main.mapNotNull { it.toIntOrNull() },
                                            bet.special.mapNotNull { it.toIntOrNull() },
                                            holdTimes.toIntOrNull() ?: 1,
                                        )
                                    },
                                    verticalAlignment = Alignment.CenterVertically,
                                ) {
                                    Column(Modifier.weight(1f)) {
                                        FitBalls(bet.main, bet.special, maxSize = 26.dp)
                                        Text("第 ${bet.issue.ifBlank { "—" }} 期", color = Muted, fontSize = 12.sp)
                                    }
                                    Text("添加", color = Primary, fontSize = 13.sp)
                                }
                            }
                        }
                    }
                    "zone" -> Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 16.dp)) {
                        PrefHead("") {
                            mainFixed = emptySet(); mainEx = emptySet(); spFixed = emptySet(); spEx = emptySet()
                        }
                        Segmented(listOf("fixed" to "固定", "excluded" to "排除"), mode, Modifier.fillMaxWidth()) { mode = it }
                        ZoneHead(game.mainLabel, mainFixed.size, game.mainCount, mainEx.size)
                        NumberGrid(
                            game.mainMax,
                            if (mode == "fixed") mainFixed else mainEx,
                            if (mode == "fixed") mainEx else mainFixed,
                            fontSize = 16.sp,
                        ) { n ->
                            val pair = toggleZone(if (mode == "fixed") mainFixed else mainEx, if (mode == "fixed") mainEx else mainFixed, n, mode == "fixed", game.mainCount)
                            if (mode == "fixed") { mainFixed = pair.first; mainEx = pair.second } else { mainEx = pair.first; mainFixed = pair.second }
                        }
                        ZoneHead(game.specialLabel, spFixed.size, game.specialCount, spEx.size)
                        NumberGrid(
                            game.specialMax,
                            if (mode == "fixed") spFixed else spEx,
                            if (mode == "fixed") spEx else spFixed,
                            fontSize = 16.sp,
                        ) { n ->
                            val pair = toggleZone(if (mode == "fixed") spFixed else spEx, if (mode == "fixed") spEx else spFixed, n, mode == "fixed", game.specialCount)
                            if (mode == "fixed") { spFixed = pair.first; spEx = pair.second } else { spEx = pair.first; spFixed = pair.second }
                        }
                    }
                    "cond" -> Panel {
                        PrefHead("条件设置") {
                            oddMin = ""; oddMax = ""
                            bigMin = ""; bigMax = ""
                            sumMin = ""; sumMax = ""
                            repMin = ""; repMax = ""
                        }
                        TextButton(
                            onClick = {
                                val band = game.balance
                                oddMin = band.oddMin.toString(); oddMax = band.oddMax.toString()
                                bigMin = band.bigMin.toString(); bigMax = band.bigMax.toString()
                                sumMin = band.sumMin.toString(); sumMax = band.sumMax.toString()
                                repMin = band.repMin.toString(); repMax = band.repMax.toString()
                            },
                            modifier = Modifier.fillMaxWidth(),
                        ) { Text("均衡区间") }
                        RangeRow("奇数个数", oddMin, { oddMin = it }, oddMax) { oddMax = it }
                        RangeRow("大号个数", bigMin, { bigMin = it }, bigMax) { bigMax = it }
                        RangeRow("和值", sumMin, { sumMin = it }, sumMax) { sumMax = it }
                        RangeRow("与上期重号", repMin, { repMin = it }, repMax) { repMax = it }
                    }
                    "link" -> Panel {
                        PrefHead("连号设置") { consecutive = "any" }
                        PrefChoices(listOf("any" to "不限", "with" to "含连号", "without" to "无连号"), consecutive) { consecutive = it }
                    }
                    "hot" -> Panel {
                        PrefHead("冷热遗漏偏好设置") {
                            strategy = "random"
                            window = "100"
                        }
                        PrefChoices(listOf("random" to "随机", "hot" to "热号", "cold" to "冷号", "omission" to "遗漏"), strategy) { strategy = it }
                        Text("偏好窗口", color = Muted, fontSize = 12.sp)
                        ChipRow(meta.windows.map { it.id to it.label }, window) { window = it }
                    }
                    else -> Panel {
                        PrefHead("排除历史已开组合") { avoid = false }
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Checkbox(avoid, { avoid = it })
                            Text("排除历史已开出组合", modifier = Modifier.weight(1f))
                        }
                    }
                }
            }
        }
        return
    }

    Box(modifier.fillMaxSize()) {
    Column(
        Modifier.fillMaxSize().padding(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp).then(if (showOpen) Modifier.blur(28.dp) else Modifier),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (area == "pick") {
            GameSwitch(gameId, onPick = { next ->
                if (busy.isBlank() && prefReady) {
                    val pref = snapshotPref()
                    scope.launch(Dispatchers.IO) { store.savePref(gameId, pref) }
                    onGame(next)
                }
            })
        }
        Column(
            Modifier.weight(1f).fillMaxWidth().verticalScroll(resultScroll),
            verticalArrangement = Arrangement.spacedBy(14.dp),
        ) {
        if (area == "pick") {
            val enabled = busy.isBlank() && prefReady
            val limit = if (lastKind == "llm") 20 else 100
            val amount = (count.toIntOrNull() ?: 5).coerceIn(1, limit)
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("选号方式", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TextButton(enabled = enabled, onClick = {
                        manualGame = gameId
                        manualOpen = true
                    }) { Text("手动输入") }
                    TextButton(onClick = { area = "picked" }) { Text("预选区 ${picked.size}") }
                }
                PickMethodGrid(busy = busy, lastKind = lastKind, enabled = enabled) { kind ->
                    if (kind != lastKind) {
                        tickets = emptyList()
                        notice = ""
                        lastKind = kind
                    }
                }
                if (lastKind == "free") {
                    Segmented(
                        listOf("prefs" to "按偏好", "balanced" to "奇偶均衡", "separate" to "排除连号"),
                        filter, Modifier.fillMaxWidth(),
                    ) {
                        if (enabled) filter = it
                    }
                }
                if (lastKind == "llm") {
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(14.dp)).background(Active)
                            .clickable(enabled = enabled) { settings = true }.padding(14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Icon(Icons.Outlined.AutoAwesome, null, tint = Primary)
                        Column(Modifier.weight(1f)) {
                            val cfg = model
                            val label = cfg?.providers?.firstOrNull { it.id == cfg.provider }?.label
                            Text("AI 设置 · ${label ?: "大模型"}", color = Primary, fontWeight = FontWeight.SemiBold)
                            Text(if (cfg?.configured == true) "${cfg.model} · 温度 ${cfg.temperature}" else "点击配置模型",
                                color = Muted, fontSize = 12.sp)
                        }
                        Icon(Icons.AutoMirrored.Outlined.KeyboardArrowRight, "AI 设置", tint = Primary)
                    }
                }
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("生成注数", fontSize = 14.sp)
                    IconButton(onClick = { count = (amount - 1).toString() }, enabled = enabled && amount > 1) {
                        Text("−", fontSize = 19.sp)
                    }
                    Text("$amount 注", fontSize = 14.sp)
                    IconButton(onClick = { count = (amount + 1).toString() }, enabled = enabled && amount < limit) {
                        Text("+", fontSize = 19.sp)
                    }
                    TextButton(modifier = Modifier.weight(1f), enabled = enabled, onClick = {
                        prefsTab = ""
                        prefsOpen = true
                    }) { Text("选号偏好", fontSize = 13.sp) }
                }
                val action = when {
                    busy.isNotBlank() -> "选号中…"
                    lastKind == "llm" && model?.configured != true -> "配置 AI 模型"
                    lastKind == "llm" -> "生成 AI 号码"
                    tickets.isEmpty() -> "生成号码"
                    else -> "换一组"
                }
                PrimaryButton(action, enabled, {
                    if (lastKind == "llm" && model?.configured != true) settings = true
                    else run(lastKind)
                }, Modifier.fillMaxWidth())
                Note(notice, failed)
            }
            Panel {
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Text("选号结果", Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                    TextButton(
                        onClick = {
                            val keys = picked.map { it.key }.toSet()
                            persist(picked + tickets.filter { HeldTicket(it, game = gameId).key !in keys }.map { HeldTicket(it, game = gameId) })
                        },
                        enabled = tickets.any { t -> picked.none { it.key == HeldTicket(t, game = gameId).key } },
                    ) { Text("全部预选") }
                }
                if (tickets.isEmpty()) Text("暂无结果", color = Muted)
                tickets.forEach { t ->
                    val inSel = picked.any { it.key == HeldTicket(t, game = gameId).key }
                    TicketPickRow(t, inSel, ballEpoch) {
                        val key = HeldTicket(t, game = gameId).key
                        persist(if (inSel) picked.filterNot { it.key == key } else picked + HeldTicket(t, game = gameId))
                    }
                }
            }
            Text("免责声明：选号结果仅供娱乐参考，不构成投注建议；彩票开奖具有随机性，请理性购彩、量力而行。", color = Muted, fontSize = 12.sp)
        } else {
            TextButton(onClick = { area = "pick" }) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, null)
                Text("返回选号")
            }
            val pickCount = picked.size
            val noteCount = picked.sumOf { it.times }
            val extraCount = picked.count { it.game == "dlt" && it.extra }
            val amount = picked.sumOf { row ->
                val unit = if (row.game == "dlt" && row.extra) 3 else 2
                row.times * unit
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                PickStat("预选个数", "$pickCount")
                PickStat("注数", "$noteCount")
                PickStat("追加数", "$extraCount")
                PickStat("总金额", "${amount}元")
            }
            Panel(padding = PaddingValues(start = 16.dp, end = 16.dp, top = 8.dp, bottom = 12.dp)) {
                Row(
                    Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
                    horizontalArrangement = Arrangement.End,
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    TextButton(onClick = { confirmClear = true }, enabled = picked.isNotEmpty()) {
                        Icon(Icons.Outlined.Delete, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("清空")
                    }
                    TextButton(onClick = { showOpen = true }, enabled = picked.isNotEmpty()) {
                        Icon(Icons.Outlined.Visibility, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("展示")
                    }
                    TextButton(
                        onClick = {
                            clipboard.setText(
                                AnnotatedString(
                                    picked.joinToString("\n") {
                                        val name = if (it.game == "dlt") "大乐透" else "双色球"
                                        "$name  ${it.ticket.main.joinToString(" ")} + ${it.ticket.special.joinToString(" ")}  ${it.times}倍${if (it.game == "dlt" && it.extra) " 追加" else ""}"
                                    },
                                ),
                            )
                        },
                        enabled = picked.isNotEmpty(),
                    ) {
                        Icon(Icons.Filled.ContentCopy, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("复制")
                    }
                    TextButton(onClick = {
                        manualGame = gameId
                        manualMain = emptySet()
                        manualSpecial = emptySet()
                        manualTimes = "1"
                        manualNote = ""
                        manualHistoryOpen = false
                        manualOpen = true
                    }) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                        Text("手动输入")
                    }
                }
                if (picked.isEmpty()) Text("暂无预选", color = Muted)
                listOf("ssq" to "双色球", "dlt" to "大乐透").forEach { (id, name) ->
                    val rows = picked.filter { it.game == id }
                    if (rows.isNotEmpty()) {
                        Text(name, fontWeight = FontWeight.Medium, color = Primary, fontSize = 13.sp)
                        rows.forEach { row ->
                            HeldRow(
                                row = row,
                                onTimes = { times -> persist(picked.map { if (it.key == row.key) it.copy(times = times) else it }) },
                                onExtra = { extra -> persist(picked.map { if (it.key == row.key) it.copy(extra = extra) else it }) },
                                onDelete = { persist(picked.filterNot { it.key == row.key }) },
                            )
                        }
                    }
                }
            }
        }
        }
    }
    if (showOpen) {
        val pickCount = picked.size
        val noteCount = picked.sumOf { it.times }
        val extraCount = picked.count { it.game == "dlt" && it.extra }
        val amount = picked.sumOf { row ->
            val unit = if (row.game == "dlt" && row.extra) 3 else 2
            row.times * unit
        }
        Box(
            Modifier
                .fillMaxSize()
                .background(if (LocalPalette.current.dark) Color.Black.copy(alpha = 0.45f) else Color.White.copy(alpha = 0.38f))
                .clickable(enabled = true, onClick = {})
                .statusBarsPadding()
                .navigationBarsPadding()
                .padding(top = 4.dp, bottom = 12.dp),
            contentAlignment = Alignment.TopCenter,
        ) {
            Column(
                Modifier.fillMaxWidth(0.88f).fillMaxHeight(),
                verticalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                    PickStat("预选个数", "$pickCount")
                    PickStat("注数", "$noteCount")
                    PickStat("追加数", "$extraCount")
                    PickStat("总金额", "${amount}元")
                }
            Column(
                Modifier
                    .weight(1f)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(28.dp))
                    .background(Card)
                    .padding(horizontal = 16.dp, vertical = 12.dp),
            ) {
                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                    IconButton(onClick = { showOpen = false }) {
                        Icon(Icons.Filled.Close, contentDescription = "关闭", tint = Ink)
                    }
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState()),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    listOf("ssq" to "双色球", "dlt" to "大乐透").forEach { (id, name) ->
                        val rows = picked.filter { it.game == id }
                        if (rows.isNotEmpty()) {
                            Text(name, fontWeight = FontWeight.SemiBold, fontSize = 18.sp)
                            rows.forEach { row ->
                                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                    FitBalls(row.ticket.main, row.ticket.special, Modifier.weight(1f), maxSize = 44.dp)
                                    Text(
                                        showTimes(row),
                                        fontSize = 15.sp,
                                        fontWeight = FontWeight.SemiBold,
                                        textAlign = TextAlign.End,
                                        modifier = Modifier.width(84.dp).padding(start = 8.dp),
                                    )
                                }
                            }
                        }
                    }
                }
                PrimaryButton(
                    "已购买",
                    !buying && picked.isNotEmpty(),
                    {
                        if (buying) return@PrimaryButton
                        scope.launch {
                            buying = true
                            try {
                                val latest = withContext(Dispatchers.IO) {
                                    mapOf(
                                        "ssq" to runCatching { api.latest("ssq") }.getOrNull(),
                                        "dlt" to runCatching { api.latest("dlt") }.getOrNull(),
                                    )
                                }
                                val now = System.currentTimeMillis()
                                val items = picked.mapIndexed { index, row ->
                                    val draw = latest[row.game]
                                    val next = nextDraw(row.game, draw?.latestIssue.orEmpty(), draw?.latestDate.orEmpty())
                                    HistoryBet(
                                        id = "$now-$index",
                                        time = now,
                                        game = row.game,
                                        gameName = if (row.game == "dlt") "大乐透" else "双色球",
                                        issue = next?.issue.orEmpty(),
                                        date = next?.date.orEmpty(),
                                        main = row.ticket.main,
                                        special = row.ticket.special,
                                        prizeName = "",
                                        match = "",
                                        prizeHint = "",
                                        band = "",
                                        extra = row.game == "dlt" && row.extra,
                                    )
                                }
                                withContext(Dispatchers.IO) { history.add(items) }
                                showOpen = false
                                askClearAfterBuy = true
                            } catch (e: Exception) {
                                Toast.makeText(context, e.message ?: "写入失败", Toast.LENGTH_SHORT).show()
                            } finally {
                                buying = false
                            }
                        }
                    },
                    Modifier.fillMaxWidth().padding(top = 12.dp),
                    height = 48.dp,
                )
            }
            }
        }
    }
    }

    if (helpOpen) {
        AlertDialog(
            onDismissRequest = onHelpClose,
            confirmButton = { DialogAction("知道了", onClick = onHelpClose) },
            title = { Text("选号逻辑") },
            text = {
                Text(
                    "自由随机选号：按固定/排除与条件偏好加权随机；偏好为随机时即纯随机。\n\n" +
                        "分析规则选号：在偏好之上套用分析口径，收紧未填的奇偶、大小、和值、重号，并过滤空区与空路。\n\n" +
                        "内置算法选号：双色球用形态热号与多信号融合，大乐透用遗漏回归与形态热号。置信度不是中奖概率。\n\n" +
                        "AI 选号需要先在「AI 设置」中配置模型。生成时，应用会将分析摘要和选号条件发给所选服务商。\n\n" +
                        "均衡区间：把奇数、大号、和值、重号收成大约覆盖八成组合的范围。填进去之后仍要自己点选号。",
                )
            },
        )
    }
    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            confirmButton = {
                DialogAction("清空") {
                    persist(emptyList())
                    confirmClear = false
                }
            },
            dismissButton = { DialogAction("取消") { confirmClear = false } },
            title = { Text("清空预选区") },
        )
    }
    if (askClearAfterBuy) {
        AlertDialog(
            onDismissRequest = { askClearAfterBuy = false },
            confirmButton = {
                DialogAction("清空") {
                    persist(emptyList())
                    askClearAfterBuy = false
                }
            },
            dismissButton = { DialogAction("取消") { askClearAfterBuy = false } },
            title = { Text("已加入购买历史") },
            text = { Text("是否清空预选区") },
        )
    }
}

@Composable
private fun PickMethodGrid(
    busy: String,
    lastKind: String,
    enabled: Boolean,
    onPick: (String) -> Unit,
) {
    val items = listOf(
        Triple("free", "自由随机", Icons.Outlined.Casino),
        Triple("rules", "分析规则", Icons.AutoMirrored.Outlined.Rule),
        Triple("ai", "内置算法", Icons.Outlined.Memory),
        Triple("llm", "AI 选号", Icons.Outlined.AutoAwesome),
    )
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        items.chunked(2).forEach { row ->
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                row.forEach { (id, label, icon) ->
                    PickMethodTile(
                        label = label,
                        icon = icon,
                        active = busy == id || (busy.isBlank() && lastKind == id),
                        enabled = enabled,
                        modifier = Modifier.weight(1f),
                        onClick = { onPick(id) },
                    )
                }
            }
        }
    }
}

@Composable
private fun PickMethodTile(
    label: String,
    icon: ImageVector,
    active: Boolean,
    enabled: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit,
) {
    Row(
        modifier
            .height(52.dp)
            .clip(RoundedCornerShape(12.dp))
            .background(if (active) Active else Soft)
            .border(1.dp, if (active) Primary else Hairline, RoundedCornerShape(12.dp))
            .clickable(enabled = enabled, onClick = onClick)
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(icon, contentDescription = null, tint = if (active) Primary else Ink, modifier = Modifier.size(20.dp))
        Text(
            label,
            color = if (active) Primary else Ink,
            fontSize = 14.sp,
            fontWeight = if (active) FontWeight.SemiBold else FontWeight.Medium,
            maxLines = 1,
        )
    }
}

@Composable
private fun PrefHead(title: String, onReset: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
        if (title.isNotBlank()) {
            Text(title, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
        } else {
            Box(Modifier.weight(1f))
        }
        TextButton(onClick = onReset) { Text("重置") }
    }
}

@Composable
private fun PrefChoices(options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        options.forEach { (id, label) ->
            val on = id == value
            Box(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(if (on) Active else Card)
                    .border(1.dp, if (on) Primary else Hairline, RoundedCornerShape(12.dp))
                    .clickable { onPick(id) }
                    .padding(horizontal = 14.dp, vertical = 12.dp),
            ) {
                Text(label, color = if (on) Primary else Ink, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium)
            }
        }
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
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedTextField(min, onMin, Modifier.weight(1f), singleLine = true, placeholder = { Text("不限") })
        OutlinedTextField(max, onMax, Modifier.weight(1f), singleLine = true, placeholder = { Text("不限") })
    }
}

@Composable
private fun TicketPickRow(t: Ticket, selected: Boolean, refreshKey: Int, onToggle: () -> Unit) {
    val pulse = remember { Animatable(1f) }
    LaunchedEffect(refreshKey, t.key) {
        pulse.snapTo(0.82f)
        pulse.animateTo(1f, tween(240))
    }
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            FitBalls(
                t.main,
                t.special,
                Modifier.weight(1f).padding(end = 8.dp).graphicsLayer {
                    val s = pulse.value
                    scaleX = s
                    scaleY = s
                    alpha = (0.35f + 0.65f * ((s - 0.82f) / 0.18f)).coerceIn(0.35f, 1f)
                },
                maxSize = 34.dp,
            )
            CheckMark(selected, onToggle)
        }
        val extra = buildList {
            add("和 ${t.sum} · 奇 ${t.odd} · 大 ${t.big}")
            if (t.algoName.isNotBlank()) add(t.algoName)
            if (t.confidence != null) add("%.1f".format(t.confidence))
            if (t.reason.isNotBlank()) add(t.reason)
        }
        Text(extra.joinToString(" · "), color = Muted, fontSize = 12.sp)
        HorizontalDivider(color = Hairline)
    }
}

private fun showTimes(row: HeldTicket): String {
    return if (row.game == "dlt" && row.extra) "1.5 x ${row.times}倍" else "1x${row.times}倍"
}

@Composable
private fun PickStat(label: String, value: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp)
        Text(label, color = Muted, fontSize = 12.sp)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun HeldRow(row: HeldTicket, onTimes: (Int) -> Unit, onExtra: (Boolean) -> Unit, onDelete: () -> Unit) {
    Column(
        Modifier.fillMaxWidth(),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        StretchBalls(row.ticket.main, row.ticket.special)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            if (row.hold) {
                Box(Modifier.height(36.dp), contentAlignment = Alignment.Center) {
                    Text("守号", color = Primary, fontSize = 12.sp, fontWeight = FontWeight.Medium)
                }
            }
            TimesBox(row.times, onTimes)
            if (row.game == "dlt") {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (row.extra) Active else Card)
                        .border(1.dp, if (row.extra) Primary else Hairline, RoundedCornerShape(10.dp))
                        .clickable { onExtra(!row.extra) }
                        .padding(horizontal = 10.dp, vertical = 6.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(4.dp),
                ) {
                    Icon(Icons.Filled.Add, contentDescription = null, tint = if (row.extra) Primary else Muted, modifier = Modifier.size(16.dp))
                    Text("追加", color = if (row.extra) Primary else Muted, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                }
            }
            Row(
                Modifier
                    .clip(RoundedCornerShape(10.dp))
                    .clickable(onClick = onDelete)
                    .padding(horizontal = 8.dp, vertical = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Icon(Icons.Outlined.Delete, contentDescription = null, tint = Danger, modifier = Modifier.size(16.dp))
                Text("删除", color = Danger, fontSize = 14.sp, fontWeight = FontWeight.Medium)
            }
        }
    }
}

@Composable
private fun TimesBox(times: Int, onTimes: (Int) -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        TextButton(
            onClick = { onTimes((times - 1).coerceAtLeast(1)) },
            enabled = times > 1,
            modifier = Modifier.height(36.dp),
        ) {
            Text("−", fontSize = 18.sp)
        }
        Text("${times}倍", fontSize = 15.sp, fontWeight = FontWeight.SemiBold)
        TextButton(
            onClick = { onTimes((times + 1).coerceAtMost(99)) },
            enabled = times < 99,
            modifier = Modifier.height(36.dp),
        ) {
            Text("+", fontSize = 18.sp)
        }
    }
}

@Composable
private fun CheckMark(selected: Boolean, onToggle: () -> Unit) {
    Box(
        Modifier
            .size(32.dp)
            .clip(CircleShape)
            .background(if (selected) Active else Card)
            .border(1.2.dp, if (selected) Primary else Hairline, CircleShape)
            .clickable(onClick = onToggle),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            if (selected) Icons.Filled.Star else Icons.Outlined.StarBorder,
            contentDescription = if (selected) "取消预选" else "预选",
            tint = if (selected) Primary else Muted,
            modifier = Modifier.size(18.dp),
        )
    }
}

internal fun togglePick(active: Set<Int>, n: Int, limit: Int): Set<Int> {
    if (n in active) return active - n
    if (active.size >= limit) return active
    return active + n
}

private fun toggleZone(active: Set<Int>, other: Set<Int>, n: Int, limiting: Boolean, limit: Int): Pair<Set<Int>, Set<Int>> {
    if (n in active) return active - n to other
    if (limiting && active.size >= limit) return active to other
    return (active + n) to (other - n)
}
