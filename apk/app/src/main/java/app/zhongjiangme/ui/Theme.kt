package app.zhongjiangme.ui

import android.app.Activity
import android.content.Context
import android.content.ContextWrapper
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat

private val LightCanvas = Color(0xFFF3F3F3)
private val LightChrome = Color(0xFFEAEAEB)
private val LightCard = Color(0xFFFFFFFF)
private val LightInk = Color(0xFF0F0D0C)
private val LightMuted = Color(0xFF838280)
private val LightOnPrimary = Color(0xFFFDFDFD)
private val LightOnFill = Color(0xFF2A2724)
private val LightHairline = Color(0xFFE6E6E6)
private val LightChromeLine = Color(0xFFE2E2E3)
private val LightSoft = Color(0xFFF0F0F2)
private val LightWheel = Color(0xFFFFE8CC)
private val LightWheelEdge = Color(0xFFB7B6B3)
private val LightMiss = Color(0xFFB0B0AE)

data class Palette(
    val id: String,
    val label: String,
    val primary: Color,
    val fill: Color,
    val cta: Color,
    val active: Color,
    val danger: Color,
    val redBall: Color,
    val blueBall: Color,
    val accent: Color,
    val warning: Color,
    val lines: List<Color>,
    val canvas: Color = LightCanvas,
    val chrome: Color = LightChrome,
    val card: Color = LightCard,
    val ink: Color = LightInk,
    val muted: Color = LightMuted,
    val onPrimary: Color = LightOnPrimary,
    val onFill: Color = LightOnFill,
    val hairline: Color = LightHairline,
    val chromeLine: Color = LightChromeLine,
    val soft: Color = LightSoft,
    val wheel: Color = LightWheel,
    val wheelEdge: Color = LightWheelEdge,
    val miss: Color = LightMiss,
    val dark: Boolean = false,
)

val PinePalette = Palette(
    id = "pine",
    label = "青松",
    primary = Color(0xFF4F9A7C),
    fill = Color(0xFFB7E4D0),
    cta = Color(0xFF9ED4BE),
    active = Color(0xFFE5F6EE),
    danger = Color(0xFFE08A86),
    redBall = Color(0xFFE08A88),
    blueBall = Color(0xFF7BA3C9),
    accent = Color(0xFF8FCBB0),
    warning = Color(0xFFE8C07A),
    lines = listOf(
        Color(0xFF4F9A7C),
        Color(0xFF8FCBB0),
        Color(0xFFB7E4D0),
        Color(0xFFE8C07A),
        Color(0xFFE08A88),
        Color(0xFF8A8680),
    ),
)

val SkyPalette = Palette(
    id = "sky",
    label = "晴蓝",
    primary = Color(0xFF4E8FBE),
    fill = Color(0xFFB9D9F2),
    cta = Color(0xFFA3CBEA),
    active = Color(0xFFE7F2FB),
    danger = Color(0xFFE08A86),
    redBall = Color(0xFFE08A88),
    blueBall = Color(0xFF7BA3C9),
    accent = Color(0xFF8FBFDF),
    warning = Color(0xFFE8C07A),
    lines = listOf(
        Color(0xFF4E8FBE),
        Color(0xFF8FBFDF),
        Color(0xFFB9D9F2),
        Color(0xFFE8C07A),
        Color(0xFFE08A88),
        Color(0xFF8A8680),
    ),
)

val AmberPalette = Palette(
    id = "amber",
    label = "暮橙",
    primary = Color(0xFFC4845A),
    fill = Color(0xFFF6C9A8),
    cta = Color(0xFFF0B890),
    active = Color(0xFFFBEADF),
    danger = Color(0xFFE08A86),
    redBall = Color(0xFFE08A88),
    blueBall = Color(0xFF7BA3C9),
    accent = Color(0xFFE8B48A),
    warning = Color(0xFFE8C07A),
    lines = listOf(
        Color(0xFFC4845A),
        Color(0xFFE8B48A),
        Color(0xFFF6C9A8),
        Color(0xFFE8C07A),
        Color(0xFFE08A88),
        Color(0xFF8A8680),
    ),
)

val PeachPalette = Palette(
    id = "peach",
    label = "桃粉",
    primary = Color(0xFFC46B86),
    fill = Color(0xFFF4C2D0),
    cta = Color(0xFFEEAFC2),
    active = Color(0xFFFBE8EE),
    danger = Color(0xFFE08A86),
    redBall = Color(0xFFE08A88),
    blueBall = Color(0xFF7BA3C9),
    accent = Color(0xFFE8A8BA),
    warning = Color(0xFFE8C07A),
    lines = listOf(
        Color(0xFFC46B86),
        Color(0xFFE8A8BA),
        Color(0xFFF4C2D0),
        Color(0xFFE8C07A),
        Color(0xFFE08A88),
        Color(0xFF8A8680),
    ),
)

val WisteriaPalette = Palette(
    id = "wisteria",
    label = "紫藤",
    primary = Color(0xFF7A68A8),
    fill = Color(0xFFD4C4EA),
    cta = Color(0xFFC4B2E0),
    active = Color(0xFFF0EAF8),
    danger = Color(0xFFE08A86),
    redBall = Color(0xFFE08A88),
    blueBall = Color(0xFF7BA3C9),
    accent = Color(0xFFB8A6D6),
    warning = Color(0xFFE8C07A),
    lines = listOf(
        Color(0xFF7A68A8),
        Color(0xFFB8A6D6),
        Color(0xFFD4C4EA),
        Color(0xFFE8C07A),
        Color(0xFFE08A88),
        Color(0xFF8A8680),
    ),
)

val NightPalette = Palette(
    id = "night",
    label = "夜色",
    primary = Color(0xFFB7E4D0),
    fill = Color(0xFFA8DCC4),
    cta = Color(0xFF8FCBB0),
    active = Color(0xFF2A3D34),
    danger = Color(0xFFE8A09C),
    redBall = Color(0xFFE08A88),
    blueBall = Color(0xFF8BB0D0),
    accent = Color(0xFF8FCBB0),
    warning = Color(0xFFE8C07A),
    lines = listOf(
        Color(0xFFB7E4D0),
        Color(0xFF8FCBB0),
        Color(0xFFA8DCC4),
        Color(0xFFE8C07A),
        Color(0xFFE08A88),
        Color(0xFF9A9A98),
    ),
    canvas = Color(0xFF161618),
    chrome = Color(0xFF1E1E20),
    card = Color(0xFF262628),
    ink = Color(0xFFF3F1EE),
    muted = Color(0xFFA3A09C),
    onPrimary = Color(0xFFFDFDFD),
    onFill = Color(0xFF1A2E26),
    hairline = Color(0xFF3A3A3C),
    chromeLine = Color(0xFF2C2C2E),
    soft = Color(0xFF2C2C2E),
    wheel = Color(0xFF3A3220),
    wheelEdge = Color(0xFF6E6E6C),
    miss = Color(0xFF6E6E6C),
    dark = true,
)

val Palettes = listOf(PinePalette, SkyPalette, AmberPalette, PeachPalette, WisteriaPalette, NightPalette)

fun paletteOf(id: String) = Palettes.firstOrNull { it.id == id } ?: PinePalette

val LocalPalette = staticCompositionLocalOf { PinePalette }

val Primary: Color
    @Composable get() = LocalPalette.current.primary
val Fill: Color
    @Composable get() = LocalPalette.current.fill
val Cta: Color
    @Composable get() = LocalPalette.current.cta
val Active: Color
    @Composable get() = LocalPalette.current.active
val Danger: Color
    @Composable get() = LocalPalette.current.danger
val RedBall: Color
    @Composable get() = LocalPalette.current.redBall
val BlueBall: Color
    @Composable get() = LocalPalette.current.blueBall
val Accent: Color
    @Composable get() = LocalPalette.current.accent
val Warning: Color
    @Composable get() = LocalPalette.current.warning
val ChartColors: List<Color>
    @Composable get() = LocalPalette.current.lines
val Canvas: Color
    @Composable get() = LocalPalette.current.canvas
val Chrome: Color
    @Composable get() = LocalPalette.current.chrome
val Card: Color
    @Composable get() = LocalPalette.current.card
val Ink: Color
    @Composable get() = LocalPalette.current.ink
val Muted: Color
    @Composable get() = LocalPalette.current.muted
val OnPrimary: Color
    @Composable get() = LocalPalette.current.onPrimary
val OnFill: Color
    @Composable get() = LocalPalette.current.onFill
val Hairline: Color
    @Composable get() = LocalPalette.current.hairline
val ChromeLine: Color
    @Composable get() = LocalPalette.current.chromeLine
val Soft: Color
    @Composable get() = LocalPalette.current.soft
val Wheel: Color
    @Composable get() = LocalPalette.current.wheel
val WheelEdge: Color
    @Composable get() = LocalPalette.current.wheelEdge
val Miss: Color
    @Composable get() = LocalPalette.current.miss

@Composable
fun LotteryTheme(paletteId: String = PinePalette.id, content: @Composable () -> Unit) {
    val palette = paletteOf(paletteId)
    val scheme = if (palette.dark) {
        darkColorScheme(
            primary = palette.fill,
            onPrimary = palette.onFill,
            secondary = palette.primary,
            secondaryContainer = palette.active,
            onSecondaryContainer = palette.primary,
            background = palette.canvas,
            surface = palette.card,
            onBackground = palette.ink,
            onSurface = palette.ink,
            onSurfaceVariant = palette.muted,
            error = palette.danger,
            outline = palette.hairline,
        )
    } else {
        lightColorScheme(
            primary = palette.fill,
            onPrimary = palette.onFill,
            secondary = palette.primary,
            secondaryContainer = palette.active,
            onSecondaryContainer = palette.primary,
            background = palette.canvas,
            surface = palette.card,
            onBackground = palette.ink,
            onSurface = palette.ink,
            onSurfaceVariant = palette.muted,
            error = palette.danger,
            outline = palette.hairline,
        )
    }
    val view = LocalView.current
    if (!view.isInEditMode) {
        SideEffect {
            val window = view.context.findActivity()?.window ?: return@SideEffect
            WindowCompat.getInsetsController(window, view).apply {
                isAppearanceLightStatusBars = !palette.dark
                isAppearanceLightNavigationBars = !palette.dark
            }
        }
    }
    CompositionLocalProvider(LocalPalette provides palette) {
        MaterialTheme(colorScheme = scheme, content = content)
    }
}

private fun Context.findActivity(): Activity? {
    var ctx = this
    while (ctx is ContextWrapper) {
        if (ctx is Activity) return ctx
        ctx = ctx.baseContext
    }
    return null
}
