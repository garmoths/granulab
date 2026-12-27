package com.example.granularreport.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitHorizontalTouchSlopOrCancellation
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.horizontalDrag
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.*
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.ui.theme.*
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.round

/** Maps a parameter value to a 0..1 position and back, linearly or by ratio. */
internal class SliderScale(
    private val range: ClosedFloatingPointRange<Float>,
    private val steps: Int = 0,
    logarithmic: Boolean = false
) {
    private val log = logarithmic && range.start > 0f
    private val span = (range.endInclusive - range.start).takeIf { it > 0f } ?: 1f

    fun toPosition(value: Float): Float {
        val v = value.coerceIn(range)
        return if (log) ln(v / range.start) / ln(range.endInclusive / range.start) else (v - range.start) / span
    }

    fun toValue(position: Float): Float {
        val p = position.coerceIn(0f, 1f)
        if (log) return (range.start * exp(p * ln(range.endInclusive / range.start))).coerceIn(range)
        if (steps <= 0) return range.start + p * span
        val step = span / (steps + 1)
        return (range.start + round(p * span / step) * step).coerceIn(range)
    }
}

/**
 * A bar that is its own label: name on the left, value on the right, and the
 * fill behind them shows the amount. Drag anywhere on it to change the value
 * from where it is; tap to jump. Ranges that cross zero fill from the zero mark.
 */
@Composable
fun AudioSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatter: (Float) -> String,
    onChange: (Float) -> Unit,
    modifier: Modifier = Modifier,
    accentColor: Color = Accent,
    steps: Int = 0,
    logarithmic: Boolean = false,
    containerColor: Color = SurfaceDark
) {
    val haptic = LocalHapticFeedback.current
    val scale = remember(range, steps, logarithmic) { SliderScale(range, steps, logarithmic) }
    val crossesZero = range.start < 0f && range.endInclusive > 0f
    val currentValue by rememberUpdatedState(value)
    val currentOnChange by rememberUpdatedState(onChange)
    val position = scale.toPosition(value)
    val origin = if (crossesZero) scale.toPosition(0f) else 0f
    val valueText = formatter(value)

    fun commit(newPosition: Float) {
        val old = currentValue
        val new = scale.toValue(newPosition)
        if (crossesZero && (old < 0f && new >= 0f || old > 0f && new <= 0f)) {
            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
        }
        currentOnChange(new)
    }

    Row(
        modifier
            .fillMaxWidth()
            .heightIn(min = DesignTokens.touch)
            .clip(RoundedCornerShape(DesignTokens.radiusMedium))
            .background(containerColor)
            .drawBehind {
                val x = position * size.width
                val zero = origin * size.width
                drawRect(accentColor.copy(alpha = .2f), Offset(minOf(x, zero), 0f), Size(kotlin.math.abs(x - zero), size.height))
                if (crossesZero) drawRect(BorderColor, Offset(zero - .5.dp.toPx(), 0f), Size(1.dp.toPx(), size.height))
                val edge = 3.dp.toPx()
                val left = (x - edge / 2).coerceIn(0f, size.width - edge)
                // Two ticks, above and below the text, so the marker never crosses the label.
                val tick = Size(edge, 9.dp.toPx())
                // At either end the rounded corner would cut them into specks.
                if (x in tick.height..size.width - tick.height) {
                    drawRect(accentColor, Offset(left, 0f), tick)
                    drawRect(accentColor, Offset(left, size.height - tick.height), tick)
                }
            }
            .clearAndSetSemantics {
                contentDescription = label
                stateDescription = valueText
                progressBarRangeInfo = ProgressBarRangeInfo(position, 0f..1f)
                setProgress { target -> commit(target); true }
            }
            .pointerInput(scale) { detectTapGestures { commit(it.x / size.width) } }
            .pointerInput(scale) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    // A mostly vertical move is left alone, so the page still scrolls.
                    val slop = awaitHorizontalTouchSlopOrCancellation(down.id) { change, _ -> change.consume() }
                        ?: return@awaitEachGesture
                    val startX = slop.position.x
                    val startPosition = scale.toPosition(currentValue)
                    horizontalDrag(slop.id) { change ->
                        change.consume()
                        commit(startPosition + (change.position.x - startX) / size.width)
                    }
                }
            }
            .padding(horizontal = 14.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f), color = TextSecondary, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Spacer(Modifier.width(8.dp))
        Text(valueText, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}
