package app.zhongjiangme.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.KeyboardArrowLeft
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Download
import androidx.compose.material.icons.outlined.Share
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.data.HistoryBet
import app.zhongjiangme.data.HistorySettle
import app.zhongjiangme.data.HistoryStore
import app.zhongjiangme.data.LlmConfig
import app.zhongjiangme.data.LlmShare
import app.zhongjiangme.data.LocalEngine
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.R
import app.zhongjiangme.data.Meta
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private enum class MinePage { Home, Buy, Win, BuyEdit, WinEdit, Settings, Llm, Colors, About, AboutIntro, AboutLegal }

@Composable
fun MineScreen(
    api: LotteryApi,
    dataEpoch: Int,
    paletteId: String,
    onPalette: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val context = LocalContext.current
    val store = remember { HistoryStore(context) }
    var page by remember { mutableStateOf(MinePage.Home) }
    var llm by remember { mutableStateOf<LlmConfig?>(null) }
    var note by remember { mutableStateOf("") }
    var noteBad by remember { mutableStateOf(false) }
    var buys by remember { mutableStateOf(emptyList<HistoryBet>()) }
    var wins by remember { mutableStateOf(emptyList<HistoryBet>()) }
    var pendingDelete by remember { mutableStateOf<HistoryBet?>(null) }
    var confirmClearBuy by remember { mutableStateOf(false) }

    fun reloadHistory() {
        val rows = store.all()
        buys = rows
        wins = rows.filter { it.won }
    }

    LaunchedEffect(page) {
        if (page == MinePage.Buy || page == MinePage.Win) reloadHistory()
    }
    LaunchedEffect(dataEpoch) {
        val rows = withContext(Dispatchers.IO) {
            runCatching { HistorySettle.run(api, store) }
            store.all()
        }
        buys = rows
        wins = rows.filter { it.won }
        llm = withContext(Dispatchers.IO) { runCatching { api.llm() }.getOrNull() }
    }

    BackHandler(enabled = page != MinePage.Home) {
        page = when (page) {
            MinePage.Llm, MinePage.Colors, MinePage.About -> MinePage.Settings
            MinePage.AboutIntro, MinePage.AboutLegal -> MinePage.About
            MinePage.BuyEdit -> MinePage.Buy
            MinePage.WinEdit -> MinePage.Win
            else -> MinePage.Home
        }
    }

    when (page) {
        MinePage.Home -> Column(
            modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            MineEntry("购买历史") {
                reloadHistory()
                page = MinePage.Buy
            }
            MineEntry("中奖历史") {
                reloadHistory()
                page = MinePage.Win
            }
            MineEntry("系统设置") { page = MinePage.Settings }
        }
        MinePage.Buy -> HistoryList(
            title = "购买历史",
            rows = buys,
            win = false,
            onBack = { page = MinePage.Home },
            onAdd = { page = MinePage.BuyEdit },
            onDelete = { pendingDelete = it },
            onClear = { confirmClearBuy = true },
            modifier = modifier,
        )
        MinePage.Win -> HistoryList(
            title = "中奖历史",
            rows = wins,
            win = true,
            onBack = { page = MinePage.Home },
            onAdd = { page = MinePage.WinEdit },
            onDelete = { pendingDelete = it },
            modifier = modifier,
        )
        MinePage.BuyEdit -> HistoryEditor(
            title = "录入购买",
            win = false,
            onBack = { page = MinePage.Buy },
            onSave = { bet ->
                store.add(listOf(bet))
                reloadHistory()
                page = MinePage.Buy
            },
            modifier = modifier,
        )
        MinePage.WinEdit -> HistoryEditor(
            title = "录入中奖",
            win = true,
            onBack = { page = MinePage.Win },
            onSave = { bet ->
                store.add(listOf(bet))
                reloadHistory()
                page = MinePage.Win
            },
            modifier = modifier,
        )
        MinePage.Settings -> Column(modifier.fillMaxSize()) {
            MineHead("系统设置") { page = MinePage.Home }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                MineEntry("大模型设置") { page = MinePage.Llm }
                MineEntry("颜色设置") { page = MinePage.Colors }
                MineEntry("关于中了么") { page = MinePage.About }
            }
        }
        MinePage.About -> AboutHome(
            onBack = { page = MinePage.Settings },
            onIntro = { page = MinePage.AboutIntro },
            onLegal = { page = MinePage.AboutLegal },
            modifier = modifier,
        )
        MinePage.AboutIntro -> AboutDoc(
            title = "功能介绍",
            body = ABOUT_INTRO,
            onBack = { page = MinePage.About },
            modifier = modifier,
        )
        MinePage.AboutLegal -> AboutDoc(
            title = "免责声明",
            body = ABOUT_LEGAL,
            onBack = { page = MinePage.About },
            modifier = modifier,
        )
        MinePage.Colors -> Column(modifier.fillMaxSize()) {
            MineHead("颜色设置") { page = MinePage.Settings }
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Palettes.forEach { item ->
                    Panel(modifier = Modifier.clickable { onPalette(item.id) }) {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.SpaceBetween,
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                                Box(Modifier.size(18.dp).clip(CircleShape).background(item.canvas).border(1.dp, item.hairline, CircleShape))
                                Box(Modifier.size(18.dp).clip(CircleShape).background(item.redBall))
                                Box(Modifier.size(18.dp).clip(CircleShape).background(item.blueBall))
                                Box(Modifier.size(18.dp).clip(CircleShape).background(item.fill).border(1.dp, item.hairline, CircleShape))
                                Box(Modifier.size(18.dp).clip(CircleShape).background(item.primary))
                                Text(item.label, fontWeight = FontWeight.Medium)
                            }
                            if (item.id == paletteId) Text("当前", color = Primary, fontSize = 13.sp)
                        }
                    }
                }
            }
        }
        MinePage.Llm -> Column(modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
            MineHead("大模型设置") { page = MinePage.Settings }
            Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Note(note, noteBad)
                llm?.let { cfg ->
                    LlmCard(api, cfg) { saved, message, bad ->
                        llm = saved
                        note = message
                        noteBad = bad
                    }
                }
            }
        }
    }

    pendingDelete?.let { row ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            confirmButton = {
                DialogAction("删除") {
                    store.remove(row.id)
                    reloadHistory()
                    pendingDelete = null
                }
            },
            dismissButton = { DialogAction("取消") { pendingDelete = null } },
            title = { Text("删除这条记录") },
        )
    }

    if (confirmClearBuy) {
        AlertDialog(
            onDismissRequest = { confirmClearBuy = false },
            confirmButton = {
                DialogAction("清空") {
                    store.replaceAll(emptyList())
                    reloadHistory()
                    confirmClearBuy = false
                }
            },
            dismissButton = { DialogAction("取消") { confirmClearBuy = false } },
            title = { Text("清空购买历史") },
        )
    }
}

@Composable
private fun MineEntry(title: String, onClick: () -> Unit) {
    Panel(modifier = Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(title, fontWeight = FontWeight.Medium)
            Text("›", color = Muted, fontSize = 22.sp)
        }
    }
}

@Composable
private fun MineHead(title: String, onBack: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        IconButton(onClick = onBack) {
            Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "返回", tint = Ink)
        }
        Text(title, fontWeight = FontWeight.Medium, fontSize = 18.sp)
    }
}

@Composable
private fun AboutHome(
    onBack: () -> Unit,
    onIntro: () -> Unit,
    onLegal: () -> Unit,
    modifier: Modifier,
) {
    val context = LocalContext.current
    val version = remember {
        runCatching {
            context.packageManager.getPackageInfo(context.packageName, 0).versionName
        }.getOrNull().orEmpty().ifBlank { "1.0.23" }
    }
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "返回", tint = Ink)
            }
        }
        Column(
            Modifier.fillMaxWidth().padding(top = 28.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Image(
                painter = painterResource(R.drawable.ic_launcher),
                contentDescription = "中了么",
                modifier = Modifier.size(72.dp).clip(RoundedCornerShape(16.dp)),
            )
            Spacer(Modifier.height(16.dp))
            Text("中了么", fontWeight = FontWeight.SemiBold, fontSize = 22.sp, color = Ink)
            Spacer(Modifier.height(6.dp))
            Text("版本 $version", color = Muted, fontSize = 14.sp)
        }
        Spacer(Modifier.height(36.dp))
        Column(Modifier.padding(horizontal = 16.dp)) {
            MineEntry("功能介绍", onIntro)
        }
        Spacer(Modifier.weight(1f))
        Text(
            "免责声明",
            color = Primary,
            fontSize = 13.sp,
            modifier = Modifier
                .align(Alignment.CenterHorizontally)
                .clickable(onClick = onLegal)
                .padding(bottom = 28.dp, top = 12.dp),
        )
    }
}

@Composable
private fun AboutDoc(title: String, body: String, onBack: () -> Unit, modifier: Modifier) {
    Column(modifier.fillMaxSize()) {
        MineHead(title, onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
        ) {
            Text(body, color = Ink, fontSize = 15.sp, lineHeight = 24.sp)
        }
    }
}

private const val ABOUT_INTRO =
    "中了么是本地运行的双色球、大乐透工具。底部可切换查询、选号、分析、我的。查询、选号、分析页顶部可切换彩种。\n\n" +
        "一、查询\n" +
        "1. 打开「查询」，先选双色球或大乐透。\n" +
        "2. 上方显示最新开奖。下方滚轮可滑动期号，点「查询」查看该期。未开奖的期会显示未开奖。\n" +
        "3. 右上角「+」进入扫一扫。对准彩票拍照后，会按票面期号核奖，并写入购买历史。\n\n" +
        "二、选号\n" +
        "1. 打开「选号」，在选号区选择双色球或大乐透。\n" +
        "2. 点「自由随机」「分析规则」「内置算法」或「AI选号」生成号码。AI 选号需先在系统设置里配置大模型。\n" +
        "3. 点「选号偏好」可设置注数、守号、固定与排除、条件、连号、冷热遗漏、是否排除历史已开组合。\n" +
        "4. 结果出来后，可单注加入预选，或点「全部预选」。\n" +
        "5. 切到预选区，可改倍数、大乐透追加、删除、清空、复制。点「手动输入」可自选双色球或大乐透号码加入预选。点「展示」可放大查看，确认后点「已购买」，会记入下一期购买历史。\n" +
        "6. 右上角「?」可查看各选号方式的说明。\n\n" +
        "三、分析\n" +
        "1. 打开「分析」，选择彩种后点分析项目。\n" +
        "2. 进入后可切换近 50 / 100 / 200 / 500 期或全部。\n" +
        "3. 图表和走势图可点全屏查看。向右滑动返回分析列表；刚返回后，向左滑动可回到刚才的分析。\n\n" +
        "四、扫一扫核奖\n" +
        "查询页右上角进入扫一扫，允许相机后拍照。识别成功后显示奖级，记录会进入购买历史；若已中奖，也会进入中奖历史。\n\n" +
        "五、我的\n" +
        "1. 购买历史、中奖历史可查看统计。右上角「+」可手工录入，记录可删除。购买历史可清空。\n" +
        "2. 开奖后，未开奖的购买记录会自动核奖。\n" +
        "3. 系统设置里可配置大模型、切换颜色、查看关于中了么。\n" +
        "4. 大模型设置：选择提供商，填写 Base URL、API Key、模型和 Temperature，保存后可测试连接。Ollama 请填电脑的局域网地址，不要填 127.0.0.1。\n" +
        "5. 分享配置：点大模型设置卡片右上角分享图标，校验通过后会弹出链接，点「复制」发给对方。对方点导入图标，贴上链接后确定即可。配置有问题不会覆盖当前设置。\n" +
        "6. 颜色设置里可选青松、晴蓝、暮橙、桃粉、紫藤、夜色。\n\n" +
        "六、数据\n" +
        "开奖数据保存在本机。启动后如能联网，会尝试同步官网近期开奖。购买历史、预选和大模型设置在卸载重装后仍可恢复。首次使用如系统询问文件访问权限，请允许，以便备份这些数据。\n\n" +
        "分析结果、算法选号和 AI 选号只描述历史样本或按规则生成号码，不能提高中奖概率。"

private const val ABOUT_LEGAL =
    "本软件是个人学习与本地统计工具，不是投注建议、收益承诺或彩票销售渠道。\n\n" +
        "1. 双色球、大乐透开奖由法定彩票机构组织，接近独立随机试验。历史频率、遗漏、形态、回测、内置算法和任何大模型输出，都不能可靠预测下一期号码，也不能提高中奖概率或期望收益。「遗漏越久越容易出」一类说法属于赌徒谬误。\n\n" +
        "2. 作者及贡献者不参与售彩、代购、合买或兑奖，不保证数据完整、奖级判断正确或服务持续可用。因使用、无法使用或依据本软件做出的任何决定所造成的损失，由使用者自行承担。\n\n" +
        "3. 使用者应遵守所在地法律法规，并确认自己符合当地购彩年龄要求。请理性购彩，量力而行。\n\n" +
        "4. 本软件与中国福利彩票发行管理中心、中国体育彩票、各地彩票机构及其运营方没有隶属、授权或合作关系。开奖数据来自上述机构对公众提供的信息，版权和商标归权利人所有；接口调整后，同步功能可能失效。\n\n" +
        "5. 大模型由使用者自行配置。调用第三方模型时，分析摘要和选号条件会发往该服务。请自行阅读对应服务的条款，并保管 API Key。\n\n" +
        "6. 软件按「现状」提供，不含适销性、特定用途适用性或不侵权的担保。"

@Composable
private fun HistoryList(
    title: String,
    rows: List<HistoryBet>,
    win: Boolean,
    onBack: () -> Unit,
    onAdd: () -> Unit,
    onDelete: (HistoryBet) -> Unit,
    modifier: Modifier,
    onClear: (() -> Unit)? = null,
) {
    Column(modifier.fillMaxSize()) {
        Row(
            Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Outlined.KeyboardArrowLeft, contentDescription = "返回", tint = Ink)
            }
            Text(title, fontWeight = FontWeight.Medium, fontSize = 18.sp, modifier = Modifier.weight(1f))
            if (onClear != null) {
                TextButton(onClick = onClear, enabled = rows.isNotEmpty()) {
                    Text("清空", color = if (rows.isNotEmpty()) Danger else Muted)
                }
            }
            IconButton(onClick = onAdd) {
                Icon(Icons.Filled.Add, contentDescription = "录入", tint = Ink)
            }
        }
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            HistoryStats(rows, win)
            if (rows.isEmpty()) Text("暂无记录", color = Muted)
            rows.forEach { row ->
                Panel {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                                Text("${row.gameName}  第 ${row.issue.ifBlank { "—" }} 期", fontWeight = FontWeight.Medium)
                                Text(row.date, color = Muted, fontSize = 13.sp)
                            }
                            Balls(row.main, row.special)
                            if (row.game == "dlt" && row.extra) Text("追加", color = Primary, fontSize = 13.sp)
                            val drawState = if (row.band.isBlank()) "未开奖" else "已开奖"
                            val prizeState = when {
                                row.won -> listOf("已中奖", row.match, row.prizeName, row.prizeHint).filter { it.isNotBlank() }.joinToString("  ")
                                row.band == "none" || row.prizeName.isNotBlank() -> "未中奖"
                                else -> "待核奖"
                            }
                            Text("$drawState  ·  $prizeState", color = if (row.won) Primary else Muted, fontSize = 13.sp)
                        }
                        IconButton(onClick = { onDelete(row) }) {
                            Icon(Icons.Outlined.Delete, contentDescription = "删除", tint = Danger)
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun HistoryEditor(
    title: String,
    win: Boolean,
    onBack: () -> Unit,
    onSave: (HistoryBet) -> Unit,
    modifier: Modifier,
) {
    val meta = remember { Meta.fallback() }
    var gameId by remember { mutableStateOf("ssq") }
    var issue by remember { mutableStateOf("") }
    var date by remember { mutableStateOf("") }
    var main by remember { mutableStateOf(setOf<Int>()) }
    var special by remember { mutableStateOf(setOf<Int>()) }
    var extra by remember { mutableStateOf(false) }
    var match by remember { mutableStateOf("") }
    var prizeName by remember { mutableStateOf("") }
    var prizeHint by remember { mutableStateOf("") }
    var note by remember { mutableStateOf("") }
    val game = meta.game(gameId)

    Column(modifier.fillMaxSize()) {
        MineHead(title, onBack)
        Column(
            Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            GameSwitch(gameId, onPick = {
                gameId = it
                main = emptySet()
                special = emptySet()
                extra = false
                note = ""
            })
            OutlinedTextField(issue, { issue = it.filter { ch -> ch.isDigit() }.take(8) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("期号") })
            OutlinedTextField(date, { date = it.take(10) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("开奖日期") })
            Text(game.mainLabel, fontWeight = FontWeight.Medium)
            NumberGrid(game.mainMax, main) { n -> main = toggleHist(main, n, game.mainCount) }
            Text(game.specialLabel, fontWeight = FontWeight.Medium)
            NumberGrid(game.specialMax, special) { n -> special = toggleHist(special, n, game.specialCount) }
            if (gameId == "dlt") {
                Row(
                    Modifier
                        .clip(RoundedCornerShape(10.dp))
                        .background(if (extra) Active else Card)
                        .border(1.dp, if (extra) Primary else Hairline, RoundedCornerShape(10.dp))
                        .clickable { extra = !extra }
                        .padding(horizontal = 12.dp, vertical = 8.dp),
                ) {
                    Text("追加", color = if (extra) Primary else Muted, fontWeight = FontWeight.Medium)
                }
            }
            if (win) {
                OutlinedTextField(match, { match = it.take(12) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("中奖情况") })
                OutlinedTextField(prizeName, { prizeName = it.take(12) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("奖级") })
                OutlinedTextField(prizeHint, { prizeHint = it.take(20) }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("奖金") })
            }
            if (note.isNotBlank()) Text(note, color = Danger, fontSize = 13.sp)
            PrimaryButton("保存", true, {
                if (main.size != game.mainCount || special.size != game.specialCount) {
                    note = "请选满${game.mainLabel}和${game.specialLabel}"
                    return@PrimaryButton
                }
                if (win && prizeName.isBlank()) {
                    note = "请填写奖级"
                    return@PrimaryButton
                }
                val now = System.currentTimeMillis()
                onSave(
                    HistoryBet(
                        id = "manual-$now",
                        time = now,
                        game = gameId,
                        gameName = game.name,
                        issue = issue.trim(),
                        date = date.trim(),
                        main = main.sorted().map { "%02d".format(it) },
                        special = special.sorted().map { "%02d".format(it) },
                        prizeName = if (win) prizeName.trim() else "",
                        match = if (win) match.trim() else "",
                        prizeHint = if (win) prizeHint.trim() else "",
                        band = if (win) "small" else "",
                        extra = gameId == "dlt" && extra,
                    ),
                )
            }, Modifier.fillMaxWidth())
        }
    }
}

private fun toggleHist(active: Set<Int>, n: Int, limit: Int): Set<Int> {
    if (n in active) return active - n
    if (active.size >= limit) return active
    return active + n
}

@Composable
private fun HistoryStats(rows: List<HistoryBet>, win: Boolean) {
    val ssq = rows.count { it.game == "ssq" }
    val dlt = rows.count { it.game == "dlt" }
    Panel {
        if (win) {
            val money = rows.fold(0) { acc, row -> acc + parsePrize(row.prizeHint) }
            Row(Modifier.fillMaxWidth()) {
                HistStat("中奖注数", "${rows.size}", Modifier.weight(1f))
                HistStat("双色球", "$ssq", Modifier.weight(1f))
                HistStat("大乐透", "$dlt", Modifier.weight(1f))
                HistStat("奖金", "${money}元", Modifier.weight(1f))
            }
            val grades = rows.groupingBy { it.prizeName.ifBlank { "未分级" } }.eachCount()
                .toList()
                .sortedByDescending { it.second }
            if (grades.isNotEmpty()) {
                grades.forEach { (name, count) ->
                    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(name, color = Ink, fontSize = 14.sp)
                        Text("${count}注", color = Primary, fontSize = 14.sp, fontWeight = FontWeight.Medium)
                    }
                }
            }
        } else {
            val amount = rows.fold(0) { acc, row -> acc + if (row.game == "dlt" && row.extra) 3 else 2 }
            val hit = rows.count { it.won }
            Row(Modifier.fillMaxWidth()) {
                HistStat("注数", "${rows.size}", Modifier.weight(1f))
                HistStat("双色球", "$ssq", Modifier.weight(1f))
                HistStat("大乐透", "$dlt", Modifier.weight(1f))
                HistStat("花费", "${amount}元", Modifier.weight(1f))
            }
            Row(Modifier.fillMaxWidth()) {
                HistStat("已中奖", "$hit", Modifier.weight(1f))
                HistStat("未中奖", "${rows.count { it.prizeName.isNotBlank() && !it.won }}", Modifier.weight(1f))
                HistStat("未开奖", "${rows.count { it.band.isBlank() }}", Modifier.weight(1f))
                HistStat("追加", "${rows.count { it.game == "dlt" && it.extra }}", Modifier.weight(1f))
            }
        }
    }
}

@Composable
private fun HistStat(label: String, value: String, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxWidth(), horizontalAlignment = Alignment.CenterHorizontally) {
        Text(value, color = Ink, fontWeight = FontWeight.SemiBold, fontSize = 16.sp, textAlign = TextAlign.Center)
        Text(label, color = Muted, fontSize = 12.sp, textAlign = TextAlign.Center)
    }
}

private fun parsePrize(hint: String): Int {
    if (hint.contains('/') || hint.contains("常见") || hint.contains("浮动")) return 0
    return Regex("""(\d+)""").find(hint.replace(",", "").replace("，", ""))?.groupValues?.get(1)?.toIntOrNull() ?: 0
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun LlmCard(api: LotteryApi, cfg: LlmConfig, onDone: (LlmConfig, String, Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    var provider by remember(cfg.provider) { mutableStateOf(cfg.provider) }
    var base by remember(cfg.baseUrl) { mutableStateOf(cfg.baseUrl) }
    var model by remember(cfg.model) { mutableStateOf(cfg.model) }
    var temp by remember(cfg.temperature) { mutableStateOf(trimTemp(cfg.temperature)) }
    var key by remember(cfg.apiKeyMasked) { mutableStateOf("") }
    var open by remember { mutableStateOf(false) }
    var busy by remember { mutableStateOf(false) }
    var importText by remember { mutableStateOf("") }
    var importOpen by remember { mutableStateOf(false) }
    var shareText by remember { mutableStateOf("") }
    val current = cfg.providers.firstOrNull { it.id == provider }
    val clipboard = LocalClipboardManager.current

    Panel {
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(if (cfg.configured) "已配置" else "未配置", color = if (cfg.configured) Primary else Muted, fontSize = 13.sp)
            Row(verticalAlignment = Alignment.CenterVertically) {
                IconButton(
                    onClick = {
                        if (busy) return@IconButton
                        importText = ""
                        importOpen = true
                    },
                    enabled = !busy,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.Outlined.Download, contentDescription = "导入", tint = Primary)
                }
                IconButton(
                    onClick = {
                        if (busy) return@IconButton
                        scope.launch {
                            busy = true
                            try {
                                val saved = withContext(Dispatchers.IO) {
                                    api.saveLlm(provider, base.trim(), model.trim(), temp.trim(), key.trim())
                                    api.testLlm()
                                    api.llm()
                                }
                                if (!saved.configured) throw IllegalStateException("当前没有可用的配置")
                                val packed = withContext(Dispatchers.IO) { LlmShare.pack(LocalEngine.exportLlmJson()) }
                                key = ""
                                shareText = packed.text
                                onDone(saved, "", false)
                            } catch (e: Exception) {
                                onDone(cfg, e.message?.ifBlank { null } ?: "当前没有可用的配置", true)
                            } finally {
                                busy = false
                            }
                        }
                    },
                    enabled = !busy,
                    modifier = Modifier.size(36.dp),
                ) {
                    Icon(Icons.Outlined.Share, contentDescription = "分享", tint = Primary)
                }
            }
        }
        ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }) {
            OutlinedTextField(
                value = current?.label ?: provider,
                onValueChange = {},
                readOnly = true,
                label = { Text("提供商") },
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(open) },
                modifier = Modifier.menuAnchor().fillMaxWidth(),
            )
            ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                cfg.providers.forEach { p ->
                    DropdownMenuItem(
                        text = { Text(p.label) },
                        onClick = {
                            provider = p.id
                            base = p.baseUrl
                            model = p.defaultModel
                            open = false
                        },
                    )
                }
            }
        }
        OutlinedTextField(base, { base = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Base URL") })
        OutlinedTextField(
            key,
            { key = it },
            Modifier.fillMaxWidth(),
            singleLine = true,
            label = { Text("API Key") },
            visualTransformation = PasswordVisualTransformation(),
            placeholder = { Text(if (current?.needKey == false) "Ollama 可留空" else cfg.apiKeyMasked.ifBlank { "保存后显示脱敏" }) },
        )
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("模型") })
        if (!current?.models.isNullOrEmpty()) {
            ChipRow(current!!.models.map { it to it }, model) { model = it }
        }
        OutlinedTextField(temp, { temp = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Temperature") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("保存", !busy, {
                scope.launch {
                    busy = true
                    try {
                        val saved = withContext(Dispatchers.IO) { api.saveLlm(provider, base.trim(), model.trim(), temp.trim(), key.trim()) }
                        key = ""
                        onDone(saved, "大模型配置已保存", false)
                    } catch (e: Exception) {
                        onDone(cfg, e.message ?: "保存失败", true)
                    } finally {
                        busy = false
                    }
                }
            }, Modifier.weight(1f))
            GhostButton("测试连接", !busy, {
                scope.launch {
                    busy = true
                    try {
                        val saved = withContext(Dispatchers.IO) {
                            api.saveLlm(provider, base.trim(), model.trim(), temp.trim(), key.trim())
                            api.testLlm() to api.llm()
                        }
                        key = ""
                        onDone(saved.second, saved.first, false)
                    } catch (e: Exception) {
                        onDone(cfg, e.message ?: "连接失败", true)
                    } finally {
                        busy = false
                    }
                }
            }, Modifier.weight(1f))
        }
    }

    if (importOpen) {
        AlertDialog(
            onDismissRequest = { if (!busy) importOpen = false },
            title = { Text("导入") },
            text = {
                OutlinedTextField(
                    importText,
                    { importText = it },
                    Modifier.fillMaxWidth(),
                    label = { Text("分享链接") },
                )
            },
            confirmButton = {
                DialogAction("确定", enabled = !busy && importText.isNotBlank()) {
                    if (busy) return@DialogAction
                    scope.launch {
                        busy = true
                        try {
                            val saved = withContext(Dispatchers.IO) {
                                val snapshot = LocalEngine.exportLlmJson()
                                try {
                                    val shared = LlmShare.unpack(importText, "")
                                    api.saveLlm(
                                        shared.optString("provider"),
                                        shared.optString("base_url"),
                                        shared.optString("model"),
                                        shared.opt("temperature")?.toString() ?: "0.4",
                                        shared.optString("api_key"),
                                    )
                                    api.testLlm()
                                    api.llm()
                                } catch (e: Exception) {
                                    LocalEngine.restoreLlm(snapshot)
                                    throw e
                                }
                            }
                            key = ""
                            importText = ""
                            importOpen = false
                            onDone(saved, "已导入分享配置", false)
                        } catch (e: Exception) {
                            val currentCfg = withContext(Dispatchers.IO) { api.llm() }
                            importOpen = false
                            onDone(currentCfg, e.message ?: "无法导入该链接", true)
                        } finally {
                            busy = false
                        }
                    }
                }
            },
            dismissButton = { DialogAction("取消") { if (!busy) importOpen = false } },
        )
    }

    if (shareText.isNotBlank()) {
        AlertDialog(
            onDismissRequest = { shareText = "" },
            title = { Text("分享链接") },
            text = { Text(shareText) },
            confirmButton = {
                DialogAction("复制") {
                    clipboard.setText(AnnotatedString(shareText))
                    shareText = ""
                }
            },
            dismissButton = { DialogAction("关闭") { shareText = "" } },
        )
    }
}

private fun trimTemp(v: Double): String {
    val s = v.toString()
    return if (s.endsWith(".0")) s.dropLast(2) else s
}
