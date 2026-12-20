package app.zhongjiangme.ui

import androidx.compose.animation.core.LinearEasing
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import kotlin.math.sin
import kotlin.random.Random

@Composable
fun PrizeConfetti(tier: Int) {
    if (tier !in 1..7) return
    val count = when (tier) {
        1 -> 150
        2 -> 100
        3 -> 64
        else -> 28
    }
    val petalColors = ChartColors + listOf(OnPrimary, Active, Primary)
    val pieces = remember(tier, petalColors) {
        List(count) {
            Petal(
                x = Random.nextFloat(),
                speed = 0.35f + Random.nextFloat() * (if (tier <= 2) 0.9f else 0.45f),
                drift = Random.nextFloat() * 6.28f,
                sway = 18f + Random.nextFloat() * (if (tier == 1) 46f else 22f),
                w = 6f + Random.nextFloat() * (if (tier <= 2) 10f else 6f),
                h = 8f + Random.nextFloat() * (if (tier == 1) 14f else 8f),
                color = petalColors[Random.nextInt(petalColors.size)],
            )
        }
    }
    val transition = rememberInfiniteTransition(label = "confetti")
    val t = transition.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = infiniteRepeatable(tween(if (tier <= 2) 2800 else 3600, easing = LinearEasing)),
        label = "fall",
    )
    Canvas(Modifier.fillMaxSize()) {
        val time = t.value
        pieces.forEach { p ->
            val travel = ((time * p.speed) + p.x) % 1f
            val y = travel * (size.height + 40f) - 20f
            val x = p.x * size.width + sin(time * 6f + p.drift) * p.sway
            drawRoundRect(
                color = p.color,
                topLeft = Offset(x, y),
                size = Size(p.w, p.h),
            )
        }
    }
}

private data class Petal(
    val x: Float,
    val speed: Float,
    val drift: Float,
    val sway: Float,
    val w: Float,
    val h: Float,
    val color: Color,
)
