package com.example.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutLinearInEasing
import androidx.compose.animation.core.tween
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.offset
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

data class FloatingEmojiBurst(
    val id: Long,
    val emoji: String,
    val startXFraction: Float,
    val swayPx: Float,
    val durationMs: Int,
    val fontSizeSp: Float,
    val phaseRad: Float
)

fun createEmojiBurst(emoji: String, seedId: Long): List<FloatingEmojiBurst> {
    val rng = Random(seedId)
    return List(6) { idx ->
        FloatingEmojiBurst(
            id = seedId * 10L + idx,
            emoji = emoji,
            startXFraction = (0.18f + rng.nextFloat() * 0.68f).coerceIn(0.10f, 0.88f),
            swayPx = 18f + rng.nextFloat() * 34f,
            durationMs = 1750 + idx * 170 + rng.nextInt(260),
            fontSizeSp = 26f + rng.nextFloat() * 14f,
            phaseRad = rng.nextFloat() * 6.28f
        )
    }
}

@Composable
fun FloatingEmojiOverlay(
    emojis: List<FloatingEmojiBurst>,
    onEmojiFinished: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    if (emojis.isEmpty()) return

    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val containerWidthPx = constraints.maxWidth.toFloat().coerceAtLeast(1f)
        val containerHeightPx = constraints.maxHeight.toFloat().coerceAtLeast(1f)

        emojis.forEach { item ->
            FloatingEmojiItem(
                item = item,
                containerWidthPx = containerWidthPx,
                containerHeightPx = containerHeightPx,
                onFinished = { onEmojiFinished(item.id) }
            )
        }
    }
}

@Composable
private fun FloatingEmojiItem(
    item: FloatingEmojiBurst,
    containerWidthPx: Float,
    containerHeightPx: Float,
    onFinished: () -> Unit
) {
    val progress = remember(item.id) { Animatable(0f) }

    LaunchedEffect(item.id) {
        progress.animateTo(
            targetValue = 1f,
            animationSpec = tween(durationMillis = item.durationMs, easing = FastOutLinearInEasing)
        )
        onFinished()
    }

    val p = progress.value
    val startY = containerHeightPx * 0.80f
    val endY = containerHeightPx * 0.08f
    val currentY = startY + (endY - startY) * p
    val sway = sin((p * 6.28f) + item.phaseRad) * item.swayPx
    val currentX = (containerWidthPx * item.startXFraction) + sway
    val alphaVal = when {
        p < 0.14f -> p / 0.14f
        p > 0.72f -> ((1f - p) / 0.28f).coerceIn(0f, 1f)
        else -> 1f
    }
    val scaleVal = when {
        p < 0.18f -> 0.65f + (p / 0.18f) * 0.50f
        else -> 1.15f - ((p - 0.18f) * 0.20f)
    }

    Text(
        text = item.emoji,
        fontSize = item.fontSizeSp.sp,
        modifier = Modifier
            .offset { IntOffset(currentX.roundToInt(), currentY.roundToInt()) }
            .graphicsLayer {
                alpha = alphaVal
                scaleX = scaleVal
                scaleY = scaleVal
            }
    )
}
