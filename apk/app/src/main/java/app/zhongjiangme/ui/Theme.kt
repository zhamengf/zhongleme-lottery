package app.zhongjiangme.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color

val Canvas = Color(0xFFF2F4F2)
val Card = Color(0xFFFFFFFF)
val Ink = Color(0xFF0F0D0C)
val Muted = Color(0xFF838280)
val Primary = Color(0xFF255A41)
val OnPrimary = Color(0xFFFDFDFD)
val Active = Color(0xFFDAF0E7)
val Danger = Color(0xFFEC5B56)
val Warning = Color(0xFFEFB041)
val Hairline = Color(0xFFE6E6E6)
val Soft = Color(0xFFF0F0F2)

private val scheme = lightColorScheme(
    primary = Primary,
    onPrimary = OnPrimary,
    secondary = Primary,
    secondaryContainer = Active,
    onSecondaryContainer = Primary,
    background = Canvas,
    surface = Card,
    onSurface = Ink,
    error = Danger,
    outline = Hairline,
)

@Composable
fun LotteryTheme(content: @Composable () -> Unit) {
    MaterialTheme(colorScheme = scheme, content = content)
}
