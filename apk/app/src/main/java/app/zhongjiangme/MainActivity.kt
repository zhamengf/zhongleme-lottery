package app.zhongjiangme

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.os.Bundle
import android.os.Environment
import android.provider.Settings
import androidx.activity.ComponentActivity
import androidx.activity.result.contract.ActivityResultContracts
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Casino
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.outlined.BarChart
import androidx.compose.material.icons.outlined.Casino
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material3.Icon
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.data.AppPrefs
import app.zhongjiangme.data.DurableStore
import app.zhongjiangme.data.HistorySettle
import app.zhongjiangme.data.HistoryStore
import app.zhongjiangme.data.LocalEngine
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.ui.AnalysisScreen
import app.zhongjiangme.ui.Canvas
import app.zhongjiangme.ui.Chrome
import app.zhongjiangme.ui.ChromeLine
import app.zhongjiangme.ui.Ink
import app.zhongjiangme.ui.LotteryTheme
import app.zhongjiangme.ui.LuckyOpen
import app.zhongjiangme.ui.MineScreen
import app.zhongjiangme.ui.Muted
import app.zhongjiangme.ui.PickScreen
import app.zhongjiangme.ui.QueryScreen
import app.zhongjiangme.ui.ScanScreen
import app.zhongjiangme.ui.PageBar
import app.zhongjiangme.ui.MountainHeader
import app.zhongjiangme.ui.Primary
import app.zhongjiangme.data.OpsPage
import androidx.compose.ui.graphics.Color
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.concurrent.thread

class MainActivity : ComponentActivity() {
    private val storagePermission = registerForActivityResult(
        ActivityResultContracts.RequestMultiplePermissions(),
    ) {
        recoverDurableData()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        requestDurableStorage()
        setContent {
            LotteryRoot()
        }
    }

    override fun onResume() {
        super.onResume()
        recoverDurableData()
    }

    override fun onPause() {
        super.onPause()
        thread(name = "vault-pause") { DurableStore.sync(this) }
    }

    private fun requestDurableStorage() {
        if (Build.VERSION.SDK_INT >= 30) {
            if (!Environment.isExternalStorageManager()) {
                val asked = getSharedPreferences("durable", MODE_PRIVATE)
                if (!asked.getBoolean("asked_all_files", false)) {
                    asked.edit().putBoolean("asked_all_files", true).apply()
                    val intent = Intent(
                        Settings.ACTION_MANAGE_APP_ALL_FILES_ACCESS_PERMISSION,
                        Uri.parse("package:$packageName"),
                    )
                    runCatching { startActivity(intent) }
                }
            }
            recoverDurableData()
            return
        }
        val needed = mutableListOf<String>()
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.READ_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            needed += Manifest.permission.READ_EXTERNAL_STORAGE
        }
        if (ContextCompat.checkSelfPermission(this, Manifest.permission.WRITE_EXTERNAL_STORAGE) != PackageManager.PERMISSION_GRANTED) {
            needed += Manifest.permission.WRITE_EXTERNAL_STORAGE
        }
        if (needed.isEmpty()) recoverDurableData() else storagePermission.launch(needed.toTypedArray())
    }

    private fun recoverDurableData() {
        thread(name = "vault-recover") {
            val restored = DurableStore.restoreIfNeeded(this)
            LocalEngine.start(this)
            if (restored) {
                LocalEngine.reloadLlm(this)
                DurableStore.sync(this)
                runOnUiThread { recreate() }
            }
        }
    }
}

private data class TabSpec(
    val label: String,
    val outlined: ImageVector,
    val filled: ImageVector,
)

@Composable
private fun LotteryRoot() {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context) }
    var paletteId by remember { mutableStateOf(prefs.palette.ifBlank { "pine" }) }
    LotteryTheme(paletteId) {
        LotteryApp(paletteId) {
            paletteId = it
            prefs.palette = it
        }
    }
}

@Composable
private fun LotteryApp(paletteId: String, onPalette: (String) -> Unit) {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context) }
    var gameId by remember { mutableStateOf(prefs.game.ifBlank { "ssq" }) }
    var splash by rememberSaveable { mutableStateOf(true) }
    var scanning by remember { mutableStateOf(false) }
    var dataEpoch by remember { mutableIntStateOf(0) }
    var lockPager by remember { mutableStateOf(false) }
    var pickHelp by remember { mutableStateOf(false) }
    var pickPrefs by remember { mutableStateOf(false) }
    var pickShow by remember { mutableStateOf(false) }
    var pickManual by remember { mutableStateOf(false) }
    var historyRequested by remember { mutableStateOf(false) }
    var randomRequested by remember { mutableStateOf(false) }
    var savedRequested by remember { mutableStateOf(false) }
    var trendRequested by remember { mutableStateOf(false) }
    var recent by remember(gameId) { mutableStateOf<OpsPage?>(null) }
    var loadError by remember(gameId) { mutableStateOf("") }
    val api = remember { LotteryApi() }
    val pager = rememberPagerState(pageCount = { 4 })
    val scope = rememberCoroutineScope()
    val tabs = listOf(
        TabSpec("查询", Icons.Outlined.Search, Icons.Filled.Search),
        TabSpec("选号", Icons.Outlined.Casino, Icons.Filled.Casino),
        TabSpec("分析", Icons.Outlined.BarChart, Icons.Filled.BarChart),
        TabSpec("我的", Icons.Outlined.Person, Icons.Filled.Person),
    )
    val onGame: (String) -> Unit = {
        gameId = it
        prefs.game = it
    }

    LaunchedEffect(gameId, dataEpoch) {
        loadError = ""
        val result = withContext(Dispatchers.IO) { runCatching { api.rows(gameId, "", 1, 100) } }
        result.onSuccess { recent = it }.onFailure { loadError = it.message ?: "加载失败" }
    }

    LaunchedEffect(Unit) {
        withContext(Dispatchers.IO) {
            runCatching { api.sync("ssq") }
            runCatching { api.sync("dlt") }
            runCatching { HistorySettle.run(api, HistoryStore(context)) }
        }
        dataEpoch++
    }

    Box(Modifier.fillMaxSize().background(Canvas)) {
        if (!pickManual && !pickPrefs && !pickShow) MountainHeader()
        Scaffold(
            containerColor = Color.Transparent,
            contentColor = Ink,
            topBar = {
                if (!((pickPrefs || pickShow || pickManual) && pager.currentPage == 1)) {
                    when (pager.currentPage) {
                        0 -> PageBar("中了么", onScan = { scanning = true })
                        1 -> PageBar("选号", onHelp = { pickHelp = true })
                        2 -> PageBar("分析")
                        else -> PageBar("我的")
                    }
                }
            },
            bottomBar = {
                if (!(pickShow && pager.currentPage == 1)) {
                Column(
                    Modifier
                        .fillMaxWidth()
                        .background(Chrome)
                        .navigationBarsPadding(),
                ) {
                    Box(Modifier.fillMaxWidth().height(1.dp).background(ChromeLine))
                    if ((pickPrefs || pickManual) && pager.currentPage == 1) {
                        Box(
                            Modifier.fillMaxWidth().height(48.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            Text(if (pickManual) "手动输入" else "选号偏好设置", color = Ink, fontSize = 14.sp)
                        }
                    } else {
                        Row(
                            Modifier
                                .fillMaxWidth()
                                .padding(horizontal = 4.dp, vertical = 7.dp),
                            horizontalArrangement = Arrangement.SpaceEvenly,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            tabs.forEachIndexed { index, tab ->
                                val selected = pager.currentPage == index
                                Column(
                                    Modifier
                                        .weight(1f)
                                        .clickable(
                                            interactionSource = remember { MutableInteractionSource() },
                                            indication = null,
                                        ) { scope.launch { pager.animateScrollToPage(index) } },
                                    horizontalAlignment = Alignment.CenterHorizontally,
                                    verticalArrangement = Arrangement.spacedBy(3.dp),
                                ) {
                                    Icon(
                                        if (selected) tab.filled else tab.outlined,
                                        contentDescription = tab.label,
                                        tint = if (selected) Primary else Muted,
                                    )
                                    Text(
                                        tab.label,
                                        color = if (selected) Primary else Muted,
                                        fontSize = 12.sp,
                                    )
                                }
                            }
                        }
                    }
                }
                }
            },
        ) { padding ->
            HorizontalPager(
                state = pager,
                userScrollEnabled = !(lockPager && pager.currentPage == 2) && !pickPrefs && !pickShow && !pickManual,
                modifier = Modifier
                    .padding(padding)
                    .fillMaxSize(),
            ) { page ->
                when (page) {
                    0 -> QueryScreen(
                        api, gameId, onGame, recent, loadError,
                        onRetry = { dataEpoch++ },
                        historyRequested = historyRequested,
                        onHistoryHandled = { historyRequested = false },
                        onRandom = {
                            randomRequested = true
                            scope.launch { pager.animateScrollToPage(1) }
                        },
                        onTrend = {
                            trendRequested = true
                            scope.launch { pager.scrollToPage(2) }
                        },
                    )
                    1 -> PickScreen(
                        api,
                        gameId,
                        onGame,
                        Modifier.fillMaxSize(),
                        randomRequested = randomRequested,
                        savedRequested = savedRequested,
                        onRequestHandled = { randomRequested = false; savedRequested = false },
                        helpOpen = pickHelp,
                        onHelpClose = { pickHelp = false },
                        onPrefsOpen = { pickPrefs = it },
                        onShowOpen = { pickShow = it },
                        onManualOpen = { pickManual = it },
                    )
                    2 -> AnalysisScreen(
                        api, gameId, onGame, recent?.items.orEmpty(),
                        trendRequested = trendRequested,
                        onTrendHandled = { trendRequested = false },
                        onLockPager = { lockPager = it },
                    )
                    else -> MineScreen(
                        api, dataEpoch, paletteId, onPalette,
                        onBrowse = { game ->
                            onGame(game)
                            historyRequested = true
                            scope.launch { pager.scrollToPage(0) }
                        },
                        onSaved = {
                            savedRequested = true
                            scope.launch { pager.scrollToPage(1) }
                        },
                    )
                }
            }
        }
        if (splash) LuckyOpen { splash = false }
        if (scanning) ScanScreen(api) {
            scanning = false
            dataEpoch++
        }
    }
}
