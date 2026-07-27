package com.example.granularreport.ui.components

import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.*
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.ui.theme.*

/**
 * Professional audio-style parameter slider with:
 * - Gradient glow track
 * - Thin vertical line thumb with outer glow
 * - Zero-crossing haptic detent
 * - Animated value display
 */
@Composable
fun AudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatter: (Float) -> String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = NeonCyan,
    steps: Int = 0
) {
    val haptic = LocalHapticFeedback.current
    val hasZeroCrossing = range.start < 0f && range.endInclusive > 0f
    var lastValue by remember { mutableStateOf(value) }
    val textMeasurer = rememberTextMeasurer()
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)

    val normalized = ((value - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)

    // Animate the thumb position for smoothness
    val animatedNorm by animateFloatAsState(
        targetValue = normalized,
        animationSpec = tween(60, easing = LinearEasing),
        label = "sliderNorm"
    )

    // Glow pulse when near zero
    val glowAlpha by animateFloatAsState(
        targetValue = if (hasZeroCrossing && kotlin.math.abs(value) < (range.endInclusive - range.start) * 0.02f) 0.9f else 0.5f,
        animationSpec = tween(200),
        label = "glowAlpha"
    )

    Column(modifier = modifier.fillMaxWidth()) {
        // Label row
        Row(
            Modifier.fillMaxWidth().padding(bottom = 4.dp),
            horizontalArrangement = Arrangement.SpaceBetween,
            verticalAlignment = Alignment.CenterVertically
        ) {
            // Nothing here - drawn in canvas for consistency
        }

        Canvas(
            modifier = Modifier
                .fillMaxWidth()
                .height(52.dp)
                .pointerInput(range, steps) {
                    detectTapGestures { offset ->
                        val fraction = (offset.x / size.width).coerceIn(0f, 1f)
                        val newValue = range.start + fraction * (range.endInclusive - range.start)
                        val snapped = if (steps > 0) snapToStep(newValue, range, steps) else newValue
                        if (hasZeroCrossing) {
                            val crossedZero = (lastValue < 0f && snapped >= 0f) || (lastValue > 0f && snapped <= 0f)
                            if (crossedZero) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                        lastValue = snapped
                        onChange(snapped)
                    }
                }
                .pointerInput(range, steps) {
                    // Drag adjusts the value only when it starts near the thumb (generous hit zone).
                    // Drags starting elsewhere stay unconsumed so the pager can swipe pages.
                    awaitEachGesture {
                        val down = awaitFirstDown(requireUnconsumed = false)
                        val norm = ((currentValue - range.start) / (range.endInclusive - range.start)).coerceIn(0f, 1f)
                        val thumbX = norm * size.width
                        val hitRadius = 28.dp.toPx()
                        if (kotlin.math.abs(down.position.x - thumbX) > hitRadius) return@awaitEachGesture
                        val applyPosition = { x: Float ->
                            val fraction = (x / size.width.toFloat()).coerceIn(0f, 1f)
                            val newValue = range.start + fraction * (range.endInclusive - range.start)
                            val snapped = if (steps > 0) snapToStep(newValue, range, steps) else newValue
                            if (hasZeroCrossing) {
                                val crossedZero = (lastValue < 0f && snapped >= 0f) || (lastValue > 0f && snapped <= 0f)
                                if (crossedZero) haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                            lastValue = snapped
                            currentOnChange(snapped)
                        }
                        // Claim the gesture only after horizontal slop wins over vertical scroll
                        val slopChange = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ ->
                            change.consume()
                        } ?: return@awaitEachGesture
                        applyPosition(slopChange.position.x)
                        horizontalDrag(slopChange.id) { change ->
                            change.consume()
                            applyPosition(change.position.x)
                        }
                    }
                }
        ) {
            val trackY = size.height * 0.7f
            val trackHeight = 4.dp.toPx()
            val thumbX = animatedNorm * size.width

            // ── Label text (top-left) ──
            val labelResult = textMeasurer.measure(
                label.uppercase(),
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 10.sp,
                    fontWeight = FontWeight.Medium,
                    letterSpacing = 0.8.sp,
                    color = TextSecondary
                )
            )
            drawText(labelResult, topLeft = Offset(0f, 2.dp.toPx()))

            // ── Value text (top-right) ──
            val valueResult = textMeasurer.measure(
                formatter(value),
                style = TextStyle(
                    fontFamily = FontFamily.Monospace,
                    fontSize = 11.sp,
                    fontWeight = FontWeight.Bold,
                    color = accentColor
                )
            )
            drawText(valueResult, topLeft = Offset(size.width - valueResult.size.width, 2.dp.toPx()))

            // ── Inactive track (full width, dark) ──
            drawRoundRect(
                color = SurfaceLight,
                topLeft = Offset(0f, trackY - trackHeight / 2),
                size = Size(size.width, trackHeight),
                cornerRadius = CornerRadius(trackHeight / 2)
            )

            // ── Active track with gradient glow ──
            if (thumbX > 0f) {
                val gradientBrush = Brush.horizontalGradient(
                    colors = listOf(
                        accentColor.copy(alpha = 0.2f),
                        accentColor.copy(alpha = 0.7f),
                        accentColor
                    ),
                    startX = 0f,
                    endX = thumbX
                )
                drawRoundRect(
                    brush = gradientBrush,
                    topLeft = Offset(0f, trackY - trackHeight / 2),
                    size = Size(thumbX, trackHeight),
                    cornerRadius = CornerRadius(trackHeight / 2)
                )
                // Glow under active track
                drawRoundRect(
                    color = accentColor.copy(alpha = 0.15f),
                    topLeft = Offset(0f, trackY - trackHeight * 1.5f),
                    size = Size(thumbX, trackHeight * 3f),
                    cornerRadius = CornerRadius(trackHeight * 1.5f)
                )
            }

            // ── Zero marker ──
            if (hasZeroCrossing) {
                val zeroX = ((0f - range.start) / (range.endInclusive - range.start)) * size.width
                drawLine(
                    color = TextMuted.copy(alpha = 0.5f),
                    start = Offset(zeroX, trackY - 8.dp.toPx()),
                    end = Offset(zeroX, trackY + 8.dp.toPx()),
                    strokeWidth = 1.dp.toPx()
                )
            }

            // ── Thumb: vertical line with glow ──
            val thumbWidth = 2.dp.toPx()
            val thumbHeight = 18.dp.toPx()

            // Outer glow
            drawRoundRect(
                color = accentColor.copy(alpha = glowAlpha * 0.4f),
                topLeft = Offset(thumbX - 4.dp.toPx(), trackY - thumbHeight / 2 - 2.dp.toPx()),
                size = Size(8.dp.toPx(), thumbHeight + 4.dp.toPx()),
                cornerRadius = CornerRadius(4.dp.toPx())
            )
            // Thumb line
            drawRoundRect(
                color = NeonPink,
                topLeft = Offset(thumbX - thumbWidth / 2, trackY - thumbHeight / 2),
                size = Size(thumbWidth, thumbHeight),
                cornerRadius = CornerRadius(thumbWidth / 2)
            )
            // Bright center dot
            drawCircle(
                color = Color.White,
                radius = 2.5.dp.toPx(),
                center = Offset(thumbX, trackY)
            )
        }
    }
}

private fun snapToStep(value: Float, range: ClosedFloatingPointRange<Float>, steps: Int): Float {
    val stepSize = (range.endInclusive - range.start) / (steps + 1)
    val snapped = range.start + ((value - range.start) / stepSize).let { kotlin.math.round(it) } * stepSize
    return snapped.coerceIn(range)
}
