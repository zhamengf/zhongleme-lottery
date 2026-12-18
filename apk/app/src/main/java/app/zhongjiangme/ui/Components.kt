package app.zhongjiangme.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun TopBar(gameId: String, onGame: (String) -> Unit, onServer: () -> Unit) {
    TopAppBar(
        colors = TopAppBarDefaults.topAppBarColors(containerColor = Canvas),
        title = {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text("中了么", fontWeight = FontWeight.SemiBold)
                Segmented(
                    options = listOf("ssq" to "双色球", "dlt" to "大乐透"),
                    value = gameId,
                    onPick = onGame,
                )
            }
        },
        actions = {
            IconButton(onClick = onServer) {
                Icon(Icons.Filled.Settings, contentDescription = "服务地址")
            }
        },
    )
}

@Composable
fun ServerGate(initial: String, fullscreen: Boolean, onDismiss: (() -> Unit)? = null, onSave: (String) -> Unit) {
    if (fullscreen) {
        Box(
            Modifier.fillMaxSize().background(Canvas).padding(24.dp),
            contentAlignment = Alignment.Center,
        ) {
            ServerForm(initial, onDismiss, onSave)
        }
    } else {
        Dialog(onDismissRequest = { onDismiss?.invoke() }) {
            Surface(shape = RoundedCornerShape(16.dp), color = Card) {
                Box(Modifier.padding(20.dp)) {
                    ServerForm(initial, onDismiss, onSave)
                }
            }
        }
    }
}

@Composable
private fun ServerForm(initial: String, onDismiss: (() -> Unit)?, onSave: (String) -> Unit) {
    var url by remember { mutableStateOf(initial) }
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text("中了么", style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.SemiBold)
        Text("服务地址", fontWeight = FontWeight.Medium)
        Text("电脑先在 lottery 目录启动服务，手机填写同一局域网地址", color = Muted, fontSize = 13.sp)
        OutlinedTextField(
            value = url,
            onValueChange = { url = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = { Text("http://192.168.1.10:5000") },
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (onDismiss != null) {
                TextButton(onClick = onDismiss) { Text("取消") }
            }
            Button(
                onClick = {
                    val v = url.trim().trimEnd('/')
                    if (v.isNotBlank()) onSave(v)
                },
                colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = OnPrimary),
            ) { Text("连接") }
        }
    }
}

@Composable
fun Segmented(options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    Row(
        Modifier
            .clip(RoundedCornerShape(999.dp))
            .background(Soft)
            .padding(3.dp),
    ) {
        options.forEach { (id, label) ->
            val on = id == value
            Text(
                label,
                modifier = Modifier
                    .clip(RoundedCornerShape(999.dp))
                    .background(if (on) Card else Color.Transparent)
                    .clickable { onPick(id) }
                    .padding(horizontal = 12.dp, vertical = 6.dp),
                color = if (on) Primary else Muted,
                fontSize = 13.sp,
                fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal,
            )
        }
    }
}

@Composable
fun Panel(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Card,
        border = androidx.compose.foundation.BorderStroke(1.dp, Hairline),
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun Balls(
    main: List<String>,
    special: List<String>,
    hitMain: Set<String> = emptySet(),
    hitSpecial: Set<String> = emptySet(),
) {
    Row(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically) {
        main.forEach { Ball(it, Danger, it in hitMain) }
        if (main.isNotEmpty() && special.isNotEmpty()) {
            Box(Modifier.size(4.dp).clip(CircleShape).background(Hairline))
        }
        special.forEach { Ball(it, Primary, it in hitSpecial) }
    }
}

@Composable
fun Ball(text: String, color: Color, hit: Boolean) {
    Box(
        Modifier
            .size(32.dp)
            .then(if (hit) Modifier.border(2.dp, Color(0xFF80C776), CircleShape) else Modifier)
            .padding(if (hit) 2.dp else 0.dp)
            .clip(CircleShape)
            .background(color),
        contentAlignment = Alignment.Center,
    ) {
        Text(text.toIntOrNull()?.let { "%02d".format(it) } ?: text, color = OnPrimary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NumberGrid(max: Int, selected: Set<Int>, excluded: Set<Int> = emptySet(), onToggle: (Int) -> Unit) {
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        for (n in 1..max) {
            val on = n in selected
            val off = n in excluded
            val bg = when {
                on -> Primary
                off -> Soft
                else -> Card
            }
            val fg = when {
                on -> OnPrimary
                off -> Muted
                else -> Ink
            }
            Box(
                Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(bg)
                    .border(1.dp, if (on) Primary else Hairline, CircleShape)
                    .clickable { onToggle(n) },
                contentAlignment = Alignment.Center,
            ) {
                Text("%02d".format(n), color = fg, fontWeight = FontWeight.Medium, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun ChipRow(options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    Row(
        Modifier.horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (id, label) ->
            FilterChip(selected = id == value, onClick = { onPick(id) }, label = { Text(label) })
        }
    }
}

@Composable
fun PrimaryButton(text: String, enabled: Boolean = true, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = Primary, contentColor = OnPrimary),
    ) { Text(text) }
}

@Composable
fun GhostButton(text: String, enabled: Boolean = true, onClick: () -> Unit, modifier: Modifier = Modifier) {
    OutlinedButton(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(44.dp),
        shape = RoundedCornerShape(12.dp),
    ) { Text(text, color = Ink) }
}

@Composable
fun Note(text: String, danger: Boolean = false) {
    if (text.isBlank()) return
    Text(text, color = if (danger) Danger else Primary, fontSize = 13.sp)
}

@Composable
fun MiniBars(labels: List<String>, values: List<Double>, height: Dp = 140.dp) {
    val max = (values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    val plot = (height - 48.dp).coerceAtLeast(48.dp)
    Row(
        Modifier.horizontalScroll(rememberScrollState()).height(height),
        horizontalArrangement = Arrangement.spacedBy(6.dp),
        verticalAlignment = Alignment.Bottom,
    ) {
        labels.forEachIndexed { i, label ->
            val v = values.getOrElse(i) { 0.0 }
            Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.Bottom) {
                Text(trim(v), fontSize = 10.sp, color = Muted)
                Box(
                    Modifier
                        .padding(top = 2.dp)
                        .width(22.dp)
                        .height((plot.value * (v / max).toFloat()).dp.coerceAtLeast(2.dp))
                        .clip(RoundedCornerShape(4.dp))
                        .background(Primary),
                )
                Text(label, fontSize = 10.sp, color = Ink, textAlign = TextAlign.Center, modifier = Modifier.padding(top = 4.dp).width(28.dp))
            }
        }
    }
}

private fun trim(v: Double): String {
    val i = v.toInt()
    return if (v == i.toDouble()) i.toString() else "%.1f".format(v)
}
