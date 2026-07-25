package com.example.granularreport.ui.components

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.waitForUpOrCancellation
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.launch

/**
 * Tüm dokunulabilir öğelere spring tabanlı "basma-küçülme" geri bildirimi ekler.
 * Butonların kendi ripple efektini bozmadan, üzerine dokunsal bir his katar.
 */
fun Modifier.pressScale(
    pressedScale: Float = 0.94f,
    enabled: Boolean = true
): Modifier = if (!enabled) this else composed {
    val scale = remember { Animatable(1f) }
    val scope = rememberCoroutineScope()
    this
        .graphicsLayer {
            scaleX = scale.value
            scaleY = scale.value
        }
        .pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown(requireUnconsumed = false)
                scope.launch {
                    scale.animateTo(pressedScale, spring(stiffness = Spring.StiffnessHigh))
                }
                waitForUpOrCancellation()
                scope.launch {
                    scale.animateTo(
                        1f,
                        spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMedium
                        )
                    )
                }
            }
        }
}

/**
 * Aktif öğenin çevresine nabız gibi atan neon bir kenarlık çizer. Sadece
 * [enabled] true iken görünür; kapalıyken ölçüm/yerleşimi etkilemez.
 */
fun Modifier.neonPulse(
    color: Color,
    enabled: Boolean,
    cornerRadius: Dp = 3.dp,
    strokeWidth: Dp = 1.5.dp
): Modifier = composed {
    val transition = rememberInfiniteTransition(label = "neonPulse")
    val alpha by transition.animateFloat(
        initialValue = 0.25f,
        targetValue = 0.85f,
        animationSpec = infiniteRepeatable(
            animation = tween(950, easing = FastOutSlowInEasing),
            repeatMode = RepeatMode.Reverse
        ),
        label = "neonPulseAlpha"
    )
    drawWithContent {
        drawContent()
        if (enabled) {
            drawRoundRect(
                color = color.copy(alpha = alpha),
                cornerRadius = CornerRadius(cornerRadius.toPx()),
                style = Stroke(width = strokeWidth.toPx())
            )
        }
    }
}
