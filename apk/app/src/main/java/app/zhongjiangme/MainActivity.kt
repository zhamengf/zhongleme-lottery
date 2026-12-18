package app.zhongjiangme

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BarChart
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.NavigationBar
import androidx.compose.material3.NavigationBarItem
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import app.zhongjiangme.data.AppPrefs
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.ui.AnalysisScreen
import app.zhongjiangme.ui.LotteryTheme
import app.zhongjiangme.ui.OpsScreen
import app.zhongjiangme.ui.PickScreen
import app.zhongjiangme.ui.QueryScreen
import app.zhongjiangme.ui.ServerGate
import app.zhongjiangme.ui.TopBar

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            LotteryTheme {
                LotteryApp()
            }
        }
    }
}

@Composable
private fun LotteryApp() {
    val context = LocalContext.current
    val prefs = remember { AppPrefs(context) }
    var baseUrl by remember { mutableStateOf(prefs.baseUrl) }
    var gameId by remember { mutableStateOf(prefs.game.ifBlank { "ssq" }) }
    var tab by remember { mutableIntStateOf(0) }
    var showServer by remember { mutableStateOf(false) }
    val api = remember(baseUrl) { LotteryApi(baseUrl) }

    if (baseUrl.isBlank()) {
        ServerGate(initial = "", fullscreen = true) { url ->
            prefs.baseUrl = url
            baseUrl = url
        }
        return
    }

    val tabs = listOf("查询", "选号", "分析", "运维")
    val icons = listOf(
        Icons.Filled.Search,
        Icons.Filled.Edit,
        Icons.Filled.BarChart,
        Icons.Filled.Settings,
    )

    Scaffold(
        containerColor = app.zhongjiangme.ui.Canvas,
        topBar = {
            TopBar(
                gameId = gameId,
                onGame = {
                    gameId = it
                    prefs.game = it
                },
                onServer = { showServer = true },
            )
        },
        bottomBar = {
            NavigationBar(containerColor = app.zhongjiangme.ui.Card) {
                tabs.forEachIndexed { index, label ->
                    NavigationBarItem(
                        selected = tab == index,
                        onClick = { tab = index },
                        icon = { Icon(icons[index], contentDescription = label) },
                        label = { Text(label) },
                    )
                }
            }
        },
    ) { padding ->
        val mod = Modifier.padding(padding)
        when (tab) {
            0 -> QueryScreen(api, gameId, mod)
            1 -> PickScreen(api, gameId, mod)
            2 -> AnalysisScreen(api, gameId, mod)
            else -> OpsScreen(api, gameId, mod)
        }
    }

    if (showServer) {
        ServerGate(
            initial = baseUrl,
            fullscreen = false,
            onDismiss = { showServer = false },
        ) { url ->
            prefs.baseUrl = url
            baseUrl = url
            showServer = false
        }
    }
}
