package app.zhongjiangme.data

import android.content.Context

class AppPrefs(context: Context) {
    private val app = context.applicationContext
    private val sp = app.getSharedPreferences("lottery", Context.MODE_PRIVATE)

    var game: String
        get() = sp.getString("game", "ssq") ?: "ssq"
        set(value) {
            sp.edit().putString("game", value).apply()
            DurableStore.syncAsync(app)
        }

    var palette: String
        get() = sp.getString("palette", "pine") ?: "pine"
        set(value) {
            sp.edit().putString("palette", value).apply()
            DurableStore.syncAsync(app)
        }
}

data class Balance(
    val oddMin: Int,
    val oddMax: Int,
    val bigMin: Int,
    val bigMax: Int,
    val sumMin: Int,
    val sumMax: Int,
    val repMin: Int,
    val repMax: Int,
)

data class GameInfo(
    val id: String,
    val name: String,
    val mainLabel: String,
    val specialLabel: String,
    val mainMax: Int,
    val specialMax: Int,
    val mainCount: Int,
    val specialCount: Int,
    val drawLabel: String,
    val drawDaysJs: Set<Int>,
    val balance: Balance,
)

data class ModuleInfo(val id: String, val title: String, val summary: String)
data class WindowInfo(val id: String, val label: String)

data class Meta(
    val games: List<GameInfo>,
    val modules: List<ModuleInfo>,
    val windows: List<WindowInfo>,
) {
    fun game(id: String) = games.firstOrNull { it.id == id } ?: games.first()

    companion object {
        fun fallback() = Meta(
            games = listOf(
                GameInfo("ssq", "双色球", "红球", "蓝球", 33, 16, 6, 1, "周二、周四、周日", setOf(0, 2, 4), Balance(2, 4, 2, 4, 74, 129, 0, 2)),
                GameInfo("dlt", "大乐透", "前区", "后区", 35, 12, 5, 2, "周一、周三、周六", setOf(1, 3, 6), Balance(2, 4, 2, 4, 62, 117, 0, 1)),
            ),
            modules = listOf(
                ModuleInfo("frequency", "频率与冷热", ""),
                ModuleInfo("trend", "走势图", ""),
                ModuleInfo("omission", "遗漏分析", ""),
                ModuleInfo("streak", "连出", ""),
                ModuleInfo("shape", "形态结构", ""),
                ModuleInfo("parity", "奇偶与大小", ""),
                ModuleInfo("zone_trend", "三区走势", ""),
                ModuleInfo("position", "位置分布", ""),
                ModuleInfo("gaps", "间距", ""),
                ModuleInfo("neighbor", "邻号", ""),
                ModuleInfo("repeat", "重号个数", ""),
                ModuleInfo("skip_repeat", "隔期重号", ""),
                ModuleInfo("slant", "斜连号", ""),
                ModuleInfo("amplitude", "振幅与和尾", ""),
                ModuleInfo("consecutive", "连号与重号", ""),
                ModuleInfo("cooccur", "号码共现", ""),
                ModuleInfo("prime_ac", "质合与 AC 值", ""),
                ModuleInfo("tail_road", "尾数与 012 路", ""),
                ModuleInfo("same_tail", "同尾", ""),
                ModuleInfo("special", "蓝球/后区专项", ""),
                ModuleInfo("special_trend", "特别号走势", ""),
                ModuleInfo("randomness", "随机性检验", ""),
                ModuleInfo("backtest", "策略回测", ""),
            ),
            windows = listOf(
                WindowInfo("50", "近 50 期"),
                WindowInfo("100", "近 100 期"),
                WindowInfo("200", "近 200 期"),
                WindowInfo("500", "近 500 期"),
                WindowInfo("all", "全部"),
            ),
        )
    }
}

data class IssuePoint(val issue: String, val date: String)

data class DrawDetail(
    val issue: String = "",
    val date: String = "",
    val mainLabel: String = "",
    val specialLabel: String = "",
    val main: List<String> = emptyList(),
    val special: List<String> = emptyList(),
    val latestIssue: String = "",
    val latestDate: String = "",
)

data class QueryResult(
    val status: String,
    val message: String,
    val refreshed: Boolean,
    val detail: DrawDetail?,
    val total: Int,
    val latestIssue: String,
    val latestDate: String,
)

data class Ticket(
    val main: List<String>,
    val special: List<String>,
    val sum: Int,
    val odd: Int,
    val big: Int,
    val confidence: Double?,
    val algoName: String,
    val reason: String,
) {
    val key: String get() = main.joinToString("-") + "|" + special.joinToString("-")
}

data class PickResult(
    val tickets: List<Ticket>,
    val generated: Int,
    val requested: Int,
    val warnings: List<String>,
    val summary: String,
    val loops: Int? = null,
)

data class PrizeResult(
    val name: String,
    val match: String,
    val prizeHint: String,
    val band: String,
    val tip: String,
    val draw: DrawDetail,
    val betMain: List<String>,
    val betSpecial: List<String>,
)

data class OpsItem(
    val issue: String,
    val date: String,
    val main: List<String>,
    val special: List<String>,
)

data class OpsPage(val total: Int, val page: Int, val size: Int, val items: List<OpsItem>)

data class LlmProvider(
    val id: String,
    val label: String,
    val baseUrl: String,
    val models: List<String>,
    val defaultModel: String,
    val needKey: Boolean,
    val hint: String,
)

data class LlmConfig(
    val provider: String,
    val baseUrl: String,
    val model: String,
    val temperature: Double,
    val apiKeyMasked: String,
    val configured: Boolean,
    val providers: List<LlmProvider>,
)

data class TableBlock(val title: String, val columns: List<String>, val rows: List<List<String>>)
data class Series(val label: String, val values: List<Double>)
data class ChartBlock(val title: String, val type: String, val labels: List<String>, val series: List<Series>)

data class TrendCell(val hit: Boolean, val text: String)
data class TrendGroup(val title: String, val kind: String, val columns: List<String>)
data class TrendRow(val issue: String, val cells: List<TrendCell>)
data class TrendBlock(val title: String, val groups: List<TrendGroup>, val rows: List<TrendRow>)

data class AnalysisResult(
    val title: String,
    val windowLabel: String,
    val drawsUsed: Int,
    val insights: List<String>,
    val summary: String,
    val caveat: String,
    val how: String,
    val tables: List<TableBlock>,
    val charts: List<ChartBlock>,
    val trend: TrendBlock? = null,
)

class ApiException(message: String) : Exception(message)
