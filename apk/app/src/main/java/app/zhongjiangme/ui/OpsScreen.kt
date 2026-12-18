package app.zhongjiangme.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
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
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.data.GameInfo
import app.zhongjiangme.data.LlmConfig
import app.zhongjiangme.data.LotteryApi
import app.zhongjiangme.data.Meta
import app.zhongjiangme.data.OpsItem
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun OpsScreen(api: LotteryApi, gameId: String, modifier: Modifier = Modifier) {
    val scope = rememberCoroutineScope()
    var meta by remember { mutableStateOf(Meta.fallback()) }
    var q by remember { mutableStateOf("") }
    var page by remember { mutableStateOf(1) }
    var total by remember { mutableStateOf(0) }
    var items by remember { mutableStateOf(listOf<OpsItem>()) }
    var loading by remember { mutableStateOf(false) }
    var note by remember { mutableStateOf("") }
    var noteBad by remember { mutableStateOf(false) }
    var editor by remember { mutableStateOf<OpsItem?>(null) }
    var creating by remember { mutableStateOf(false) }
    var pendingDelete by remember { mutableStateOf<String?>(null) }
    var confirmSync by remember { mutableStateOf(false) }
    var llm by remember { mutableStateOf<LlmConfig?>(null) }
    val game = meta.game(gameId)
    val pages = if (total == 0) 0 else (total + 19) / 20

    suspend fun reload() {
        val data = withContext(Dispatchers.IO) { api.rows(gameId, q, page) }
        items = data.items
        total = data.total
        page = data.page
    }

    LaunchedEffect(gameId) {
        page = 1
        loading = true
        try {
            meta = withContext(Dispatchers.IO) { runCatching { api.meta() }.getOrElse { Meta.fallback() } }
            reload()
            llm = withContext(Dispatchers.IO) { api.llm() }
            note = ""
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
        Text("共 $total 期", color = Muted, fontSize = 13.sp)
        OutlinedTextField(q, { q = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("期号 / 日期") })
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PrimaryButton("查询", !loading, {
                page = 1
                scope.launch {
                    loading = true
                    try {
                        reload()
                        note = ""
                    } catch (e: Exception) {
                        note = e.message ?: "查询失败"
                        noteBad = true
                    }
                    loading = false
                }
            }, Modifier.weight(1f))
            PrimaryButton("新增", true, {
                creating = true
                editor = OpsItem("", "", emptyList(), emptyList())
            }, Modifier.weight(1f))
        }
        GhostButton("网络更新", !loading, { confirmSync = true }, Modifier.fillMaxWidth())
        Note(note, noteBad)
        if (loading) CircularProgressIndicator(color = Primary)

        items.forEach { item ->
            Panel {
                Text("第 ${item.issue} 期", fontWeight = FontWeight.SemiBold)
                Text(item.date, color = Muted, fontSize = 12.sp)
                Balls(item.main, item.special)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    GhostButton("改", true, { creating = false; editor = item }, Modifier.weight(1f))
                    GhostButton("删", true, { pendingDelete = item.issue }, Modifier.weight(1f))
                }
            }
        }
        if (!loading && items.isEmpty()) Text("无记录", color = Muted)
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically,
        ) {
            GhostButton("上一页", page > 1, {
                page -= 1
                scope.launch {
                    loading = true
                    try { reload() } catch (e: Exception) { note = e.message ?: ""; noteBad = true }
                    loading = false
                }
            })
            Text(if (pages == 0) "0/0" else "$page/$pages", color = Muted)
            GhostButton("下一页", page < pages, {
                page += 1
                scope.launch {
                    loading = true
                    try { reload() } catch (e: Exception) { note = e.message ?: ""; noteBad = true }
                    loading = false
                }
            })
        }

        llm?.let { cfg ->
            LlmCard(api, cfg) { next, msg, bad ->
                llm = next
                note = msg
                noteBad = bad
            }
        }
    }

    editor?.let { item ->
        EditorDialog(game, item, creating, onDismiss = { editor = null }) { issue, date, main, special ->
            scope.launch {
                try {
                    withContext(Dispatchers.IO) { api.upsert(gameId, issue, date, main, special) }
                    editor = null
                    note = "已保存"
                    noteBad = false
                    page = 1
                    reload()
                } catch (e: Exception) {
                    note = e.message ?: "保存失败"
                    noteBad = true
                }
            }
        }
    }

    pendingDelete?.let { issue ->
        AlertDialog(
            onDismissRequest = { pendingDelete = null },
            title = { Text("删除第 $issue 期") },
            text = { Text("删除后不可恢复。") },
            confirmButton = {
                TextButton(onClick = {
                    pendingDelete = null
                    scope.launch {
                        try {
                            withContext(Dispatchers.IO) { api.delete(gameId, issue) }
                            note = "已删除"
                            noteBad = false
                            reload()
                        } catch (e: Exception) {
                            note = e.message ?: "删除失败"
                            noteBad = true
                        }
                    }
                }) { Text("删除", color = Danger) }
            },
            dismissButton = { TextButton(onClick = { pendingDelete = null }) { Text("取消") } },
        )
    }

    if (confirmSync) {
        AlertDialog(
            onDismissRequest = { confirmSync = false },
            title = { Text("网络更新") },
            text = { Text("将拉取官网近期数据。同号记录会覆盖本地手工修改。") },
            confirmButton = {
                TextButton(onClick = {
                    confirmSync = false
                    scope.launch {
                        loading = true
                        note = "正在网络更新…"
                        noteBad = false
                        try {
                            val msg = withContext(Dispatchers.IO) { api.sync(gameId) }
                            page = 1
                            reload()
                            note = msg
                        } catch (e: Exception) {
                            note = e.message ?: "更新失败"
                            noteBad = true
                        } finally {
                            loading = false
                        }
                    }
                }) { Text("更新") }
            },
            dismissButton = { TextButton(onClick = { confirmSync = false }) { Text("取消") } },
        )
    }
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
    val current = cfg.providers.firstOrNull { it.id == provider }

    Panel {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text("大模型", fontWeight = FontWeight.SemiBold)
            Text(if (cfg.configured) "已配置" else "未配置", color = if (cfg.configured) Primary else Muted, fontSize = 13.sp)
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
            placeholder = {
                Text(if (current?.needKey == false) "Ollama 可留空" else cfg.apiKeyMasked.ifBlank { "保存后显示脱敏" })
            },
        )
        OutlinedTextField(model, { model = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("模型") })
        if (!current?.models.isNullOrEmpty()) {
            ChipRow(current!!.models.map { it to it }, model) { model = it }
        }
        OutlinedTextField(temp, { temp = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("Temperature") })
        if (!current?.hint.isNullOrBlank()) Text(current?.hint.orEmpty(), color = Muted, fontSize = 12.sp)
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
}

@Composable
private fun EditorDialog(
    game: GameInfo,
    item: OpsItem,
    creating: Boolean,
    onDismiss: () -> Unit,
    onSave: (String, String, String, String) -> Unit,
) {
    var issue by remember(item.issue) { mutableStateOf(item.issue) }
    var date by remember(item.date) { mutableStateOf(item.date) }
    var main by remember(item.issue) { mutableStateOf(item.main.joinToString(" ")) }
    var special by remember(item.issue) { mutableStateOf(item.special.joinToString(" ")) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(if (creating) "新增" else "编辑 ${item.issue}") },
        text = {
            Column(
                Modifier.heightIn(max = 420.dp).verticalScroll(rememberScrollState()),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                OutlinedTextField(issue, { issue = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("期号") }, readOnly = !creating)
                OutlinedTextField(date, { date = it }, Modifier.fillMaxWidth(), singleLine = true, label = { Text("开奖日期") }, placeholder = { Text("YYYY-MM-DD") })
                OutlinedTextField(main, { main = it }, Modifier.fillMaxWidth(), label = { Text("${game.mainLabel} ${game.mainCount} 个") })
                OutlinedTextField(special, { special = it }, Modifier.fillMaxWidth(), label = { Text("${game.specialLabel} ${game.specialCount} 个") })
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(issue.trim(), date.trim(), main.trim(), special.trim()) }) { Text("保存") }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text("取消") } },
    )
}

private fun trimTemp(v: Double): String {
    val s = v.toString()
    return if (s.endsWith(".0")) s.dropLast(2) else s
}
