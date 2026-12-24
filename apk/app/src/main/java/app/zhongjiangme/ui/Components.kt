package app.zhongjiangme.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedCard
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import app.zhongjiangme.R

@Composable
fun MountainHeader() {
    val bg = Canvas
    Box(Modifier.fillMaxWidth().height(224.dp)) {
        Image(
            painterResource(R.drawable.pine_mountains), contentDescription = null,
            modifier = Modifier.fillMaxSize(), contentScale = ContentScale.Crop,
            alignment = Alignment.CenterEnd, alpha = if (LocalPalette.current.dark) 0.26f else 1f,
        )
        Box(Modifier.fillMaxSize().background(Brush.horizontalGradient(
            listOf(bg.copy(alpha = .76f), bg.copy(alpha = .65f), Color.Transparent),
        )))
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(
            0f to Color.Transparent, .55f to Color.Transparent, 1f to bg,
        )))
    }
}

@Composable
fun PageBar(title: String, onScan: (() -> Unit)? = null, onHelp: (() -> Unit)? = null) {
    val brand = onScan != null
    Row(
        Modifier.fillMaxWidth().statusBarsPadding().height(62.dp).padding(horizontal = 20.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(
            title, color = lerp(Primary, Ink, .48f), fontWeight = FontWeight.ExtraBold,
            fontSize = if (brand) 33.sp else 27.sp,
            fontFamily = if (brand) FontFamily.Serif else FontFamily.Default,
            fontStyle = if (brand) FontStyle.Italic else FontStyle.Normal,
        )
        if (brand) {
            Spacer(Modifier.width(7.dp))
            Text("吉", Modifier.rotate(7f).background(Color(0xFFEB5C43), RoundedCornerShape(4.dp))
                .padding(horizontal = 3.dp), color = Color.White, fontSize = 12.sp, lineHeight = 18.sp)
        }
        Spacer(Modifier.weight(1f))
        val action = onScan ?: onHelp
        if (action != null) {
            Row(
                Modifier.clip(CircleShape).background(Card.copy(alpha = .87f)).clickable(onClick = action)
                    .padding(horizontal = 14.dp, vertical = 9.dp),
                horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.CenterVertically,
            ) {
                Icon(if (brand) Icons.Filled.QrCodeScanner else Icons.AutoMirrored.Outlined.HelpOutline,
                    null, Modifier.size(20.dp), tint = Ink)
                Text(if (brand) "扫一扫" else "说明", fontSize = 14.sp, color = Ink)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun LotterySheet(title: String, onClose: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    ModalBottomSheet(
        onDismissRequest = onClose,
        sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        containerColor = Card, contentColor = Ink,
    ) {
        Column(Modifier.fillMaxWidth().imePadding().padding(horizontal = 18.dp).padding(bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(title, Modifier.weight(1f), fontSize = 18.sp, fontWeight = FontWeight.Bold)
                IconButton(onClick = onClose) { Icon(Icons.Filled.Close, "关闭", tint = Muted) }
            }
            content()
        }
    }
}

@Composable
fun GameSwitch(value: String, modifier: Modifier = Modifier, onPick: (String) -> Unit) {
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(26.dp)) {
        listOf("ssq" to "双色球", "dlt" to "大乐透").forEach { (id, label) ->
            val selected = id == value
            Column(
                Modifier.selectable(selected, onClick = { if (!selected) onPick(id) }),
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Row(Modifier.height(43.dp), verticalAlignment = Alignment.CenterVertically,
                    horizontalArrangement = Arrangement.spacedBy(5.dp)) {
                    val red = RedBall
                    val blue = BlueBall
                    Canvas(Modifier.size(24.dp)) {
                        if (id == "dlt") drawDltMark() else {
                            val d = size.minDimension
                            drawCircle(red, d * .32f, Offset(d * .34f, d * .5f))
                            drawCircle(blue.copy(alpha = .88f), d * .32f, Offset(d * .66f, d * .5f))
                        }
                    }
                    Text(label, fontSize = if (selected) 20.sp else 17.sp,
                        fontWeight = if (selected) FontWeight.Bold else FontWeight.Medium,
                        color = if (selected) lerp(Primary, Ink, .4f) else Ink.copy(alpha = .76f))
                }
                Box(Modifier.size(28.dp, 4.dp).background(if (selected) Primary else Color.Transparent, CircleShape))
            }
        }
    }
}

private val DltBladePaths: List<Pair<Color, Path>> by lazy {
    listOf(
        Color(0xFF1FA34A) to "M46 54 C40 62, 28 78, 22 90 C34 94, 48 86, 54 70 C56 62, 52 56, 46 54 Z",
        Color(0xFF1E78C8) to "M54 50 C66 48, 84 52, 94 62 C90 74, 74 78, 60 68 C54 62, 52 54, 54 50 Z",
        Color(0xFFE10613) to "M46 48 C34 50, 14 42, 8 28 C18 16, 38 18, 50 34 C52 40, 50 46, 46 48 Z",
        Color(0xFFF0B400) to "M54 44 C64 32, 80 22, 92 28 C94 40, 82 52, 66 52 C58 52, 54 48, 54 44 Z",
        Color(0xFFE10613) to "M50 40 C46 30, 48 16, 58 10 C66 16, 64 30, 56 40 C54 42, 51 42, 50 40 Z",
    ).map { (color, d) -> color to PathParser().parsePathString(d).toPath() }
}

private fun DrawScope.drawDltMark() {
    val side = size.minDimension
    val unit = side / 100f
    val dx = (size.width - side) / 2f
    val dy = (size.height - side) / 2f
    translate(dx, dy) {
        scale(unit, unit, pivot = Offset.Zero) {
            DltBladePaths.forEach { (color, path) ->
                drawPath(path, color)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun Segmented(
    options: List<Pair<String, String>>,
    value: String,
    modifier: Modifier = Modifier,
    onPick: (String) -> Unit,
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        options.forEachIndexed { index, (id, label) ->
            SegmentedButton(
                selected = id == value,
                onClick = { onPick(id) },
                shape = SegmentedButtonDefaults.itemShape(index, options.size),
                colors = SegmentedButtonDefaults.colors(
                    activeContainerColor = Active,
                    activeContentColor = Primary,
                    inactiveContainerColor = Card,
                    inactiveContentColor = Muted,
                ),
                icon = {},
            ) {
                Text(label, maxLines = 1, fontSize = 13.sp)
            }
        }
    }
}

@Composable
fun Panel(
    modifier: Modifier = Modifier,
    padding: PaddingValues = PaddingValues(16.dp),
    content: @Composable ColumnScope.() -> Unit,
) {
    OutlinedCard(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(20.dp),
        colors = CardDefaults.outlinedCardColors(containerColor = Card),
        border = androidx.compose.foundation.BorderStroke(0.dp, Color.Transparent),
    ) {
        Column(Modifier.padding(padding), verticalArrangement = Arrangement.spacedBy(10.dp), content = content)
    }
}

@Composable
fun Balls(
    main: List<String>,
    special: List<String>,
    hitMain: Set<String> = emptySet(),
    hitSpecial: Set<String> = emptySet(),
    size: Dp = 32.dp,
) {
    val gap = (size.value * 0.18f).dp
    Row(horizontalArrangement = Arrangement.spacedBy(gap), verticalAlignment = Alignment.CenterVertically) {
        main.forEach { Ball(it, RedBall, it in hitMain, size) }
        if (main.isNotEmpty() && special.isNotEmpty()) {
            Box(Modifier.size((size.value * 0.12f).dp).clip(CircleShape).background(Hairline))
        }
        special.forEach { Ball(it, BlueBall, it in hitSpecial, size) }
    }
}

@Composable
fun FitBalls(
    main: List<String>,
    special: List<String>,
    modifier: Modifier = Modifier,
    maxSize: Dp = 36.dp,
    minSize: Dp = 22.dp,
) {
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val n = (main.size + special.size).coerceAtLeast(1)
        val size = (maxWidth / (n * 1.16f)).coerceIn(minSize, maxSize)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            main.forEach { Ball(it, RedBall, false, size) }
            special.forEach { Ball(it, BlueBall, false, size) }
        }
    }
}

@Composable
fun StretchBalls(main: List<String>, special: List<String>) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val count = (main.size + special.size).coerceAtLeast(1)
        val gap = 6.dp
        val size = ((maxWidth - gap * (count - 1)) / count).coerceIn(20.dp, 48.dp)
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            main.forEach { Ball3D(it, RedBall, size) }
            special.forEach { Ball3D(it, BlueBall, size) }
        }
    }
}

@Composable
private fun Ball3D(text: String, color: Color, size: Dp) {
    val label = text.toIntOrNull()?.let { "%02d".format(it) } ?: text
    val light = Color(
        red = color.red + (1f - color.red) * 0.32f,
        green = color.green + (1f - color.green) * 0.32f,
        blue = color.blue + (1f - color.blue) * 0.32f,
    )
    val dark = Color(color.red * 0.9f, color.green * 0.9f, color.blue * 0.9f)
    Box(Modifier.size(size), contentAlignment = Alignment.Center) {
        Canvas(Modifier.fillMaxSize()) {
            val r = this.size.minDimension / 2f
            val cx = this.size.width / 2f
            val cy = this.size.height / 2f
            drawOval(
                color = Color.Black.copy(alpha = 0.10f),
                topLeft = Offset(cx - r * 0.62f, cy + r * 0.70f),
                size = Size(r * 1.24f, r * 0.22f),
            )
            drawCircle(
                brush = Brush.radialGradient(
                    colors = listOf(light, color, dark),
                    center = Offset(cx - r * 0.22f, cy - r * 0.76f),
                    radius = r * 1.25f,
                ),
                radius = r * 0.99f,
                center = Offset(cx, cy - r * 0.02f),
            )
        }
        Text(
            label,
            color = Card,
            fontSize = (size.value * 0.46f).sp,
            fontWeight = FontWeight.Bold,
        )
    }
}

@Composable
fun Ball(text: String, color: Color, hit: Boolean, size: Dp = 32.dp) {
    Box(
        Modifier
            .size(size)
            .then(if (hit) Modifier.border(3.dp, Warning, CircleShape) else Modifier)
            .padding(if (hit) 3.dp else 0.dp)
            .clip(CircleShape)
            .background(if (hit) color else lerp(Card, color, if (LocalPalette.current.dark) .22f else .11f)),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            text.toIntOrNull()?.let { "%02d".format(it) } ?: text,
            color = if (hit) Card else color,
            fontSize = (size.value * 0.46f).sp,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun NumberGrid(
    max: Int,
    selected: Set<Int>,
    excluded: Set<Int> = emptySet(),
    fontSize: androidx.compose.ui.unit.TextUnit = 13.sp,
    tint: Color? = null,
    onToggle: (Int) -> Unit,
) {
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val gap = 6.dp
        val cols = 7
        val ball = ((maxWidth - gap * (cols - 1)) / cols).coerceIn(22.dp, 44.dp)
        FlowRow(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(gap),
            verticalArrangement = Arrangement.spacedBy(gap),
        ) {
            for (n in 1..max) {
                val on = n in selected
                val off = n in excluded
                val bg = when {
                    on -> tint ?: Fill
                    off -> Soft
                    tint != null -> lerp(Card, tint, .12f)
                    else -> Card
                }
                val fg = when {
                    on -> if (tint == null) OnFill else Card
                    off -> Muted
                    tint != null -> tint
                    else -> Ink
                }
                Box(
                    Modifier
                        .size(ball)
                        .clip(CircleShape)
                        .background(bg)
                        .border(1.dp, if (tint != null) Color.Transparent else if (on) Primary else Hairline, CircleShape)
                        .clickable { onToggle(n) },
                    contentAlignment = Alignment.Center,
                ) {
                    Text("%02d".format(n), color = fg, fontWeight = FontWeight.Medium, fontSize = fontSize)
                }
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
fun ChipRow(options: List<Pair<String, String>>, value: String, onPick: (String) -> Unit) {
    FlowRow(
        Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        options.forEach { (id, label) ->
            FilterChip(selected = id == value, onClick = { onPick(id) }, label = { Text(label) })
        }
    }
}

@Composable
fun PrimaryButton(
    text: String,
    enabled: Boolean = true,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    height: Dp = 44.dp,
    fontSize: androidx.compose.ui.unit.TextUnit = 14.sp,
    compact: Boolean = false,
    container: Color = Primary,
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(height),
        shape = RoundedCornerShape(12.dp),
        colors = ButtonDefaults.buttonColors(containerColor = container, contentColor = Card),
        contentPadding = if (compact) {
            androidx.compose.foundation.layout.PaddingValues(horizontal = 4.dp, vertical = 0.dp)
        } else {
            ButtonDefaults.ContentPadding
        },
    ) { Text(text, fontSize = fontSize, maxLines = 1) }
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
    Text(text, color = if (danger) Danger else Primary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
}

@Composable
fun DialogAction(text: String, enabled: Boolean = true, onClick: () -> Unit) {
    val action = if (LocalPalette.current.dark) Ink else Color.Black
    TextButton(
        onClick = onClick,
        enabled = enabled,
    ) { Text(text, color = if (enabled) action else Muted) }
}

@Composable
fun MiniBars(
    labels: List<String>,
    values: List<Double>,
    modifier: Modifier = Modifier,
    fit: Boolean = false,
    height: Dp = 140.dp,
) {
    val max = (values.maxOrNull() ?: 1.0).coerceAtLeast(1.0)
    BoxWithConstraints(modifier.fillMaxWidth().fillMaxHeight()) {
        val boxH = if (maxHeight.value.isFinite() && maxHeight > 0.dp && maxHeight < 10000.dp) maxHeight else height
        val showValue = !fit || boxH >= 120.dp
        val labelH = if (fit) 14.dp else 18.dp
        val valueH = if (showValue) 14.dp else 0.dp
        val axisH = 1.dp
        val plot = (boxH - labelH - valueH - axisH - 4.dp).coerceAtLeast(24.dp)
        val n = labels.size.coerceAtLeast(1)
        val slot = maxWidth / n
        val minSlot = if (fit) 16.dp else 28.dp
        val fill = labels.isNotEmpty() && minSlot * labels.size <= maxWidth
        val barW = if (fill) (slot * 0.55f).coerceIn(3.dp, if (fit) 28.dp else 22.dp) else 22.dp
        val labelW = if (fill) slot else 28.dp
        val font = if (slot < 14.dp) 7.sp else 10.sp
        val hScroll = rememberScrollState()
        Column(Modifier.fillMaxSize()) {
            Row(
                if (fill) Modifier.fillMaxWidth().weight(1f) else Modifier.horizontalScroll(hScroll).fillMaxWidth().weight(1f),
                horizontalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.spacedBy(6.dp),
                verticalAlignment = Alignment.Bottom,
            ) {
                labels.forEachIndexed { i, _ ->
                    val v = values.getOrElse(i) { 0.0 }
                    Column(
                        if (fill) Modifier.weight(1f).fillMaxHeight() else Modifier.width(labelW).fillMaxHeight(),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Bottom,
                    ) {
                        if (showValue) Text(trim(v), fontSize = font, color = Muted, maxLines = 1)
                        Box(
                            Modifier
                                .padding(top = 2.dp)
                                .width(barW)
                                .height((plot.value * (v / max).toFloat()).dp.coerceAtLeast(2.dp))
                                .clip(RoundedCornerShape(topStart = 4.dp, topEnd = 4.dp))
                                .background(Brush.verticalGradient(listOf(Primary, Cta))),
                        )
                    }
                }
            }
            Box(Modifier.fillMaxWidth().height(axisH).background(Hairline))
            Row(
                if (fill) Modifier.fillMaxWidth() else Modifier.horizontalScroll(hScroll).fillMaxWidth(),
                horizontalArrangement = if (fill) Arrangement.SpaceEvenly else Arrangement.spacedBy(6.dp),
            ) {
                labels.forEach { label ->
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

private fun trim(v: Double): String {
    val i = v.toInt()
    return if (v == i.toDouble()) i.toString() else "%.1f".format(v)
}
