package com.example.granularreport.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.granularreport.ui.GrainState
import com.example.granularreport.ui.theme.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp

private enum class WaveformMarker { START, END }

@Composable
fun WaveformCanvas(
    startPosition:     Float,
    endPosition:       Float,
    playbackPosition:  Float,   // ← transport cursor (0..1), hareketli
    playheadsPerVoice: Int,     // ← Kaç playhead lazeri çizilecek?
    activeGrains:      List<GrainState>,
    waveformData:      FloatArray?,
    isGranularEnabled: Boolean,
    isPlaying:         Boolean,
    onStartPositionChange: (Float) -> Unit,
    onEndPositionChange: (Float) -> Unit,
    modifier:          Modifier = Modifier
) {
    var canvasWidthPx by remember { mutableFloatStateOf(1f) }
    val currentEndPosition by rememberUpdatedState(endPosition)
    val currentOnStartPositionChange by rememberUpdatedState(onStartPositionChange)
    val currentOnEndPositionChange by rememberUpdatedState(onEndPositionChange)
    
    // Zoom ve Pan state'leri
    var scale   by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                val down = awaitFirstDown()
                val endX = currentEndPosition * canvasWidthPx * scale + offsetX
                val endHandleRadius = 32.dp.toPx()
                val activeMarker = if (abs(down.position.x - endX) <= endHandleRadius) {
                    WaveformMarker.END
                } else {
                    WaveformMarker.START
                }
                do {
                    val event   = awaitPointerEvent()
                    val changes = event.changes

                    if (changes.size == 1) {
                        // Tek parmak: gesture başında seçilen marker'ı sürükle.
                        val x     = changes[0].position.x
                        val dataX = (x - offsetX) / scale
                        val position = (dataX / canvasWidthPx).coerceIn(0f, 1f)
                        when (activeMarker) {
                            WaveformMarker.START -> currentOnStartPositionChange(position)
                            WaveformMarker.END -> currentOnEndPositionChange(position)
                        }
                    } else if (changes.size >= 2) {
                        // Çoklu parmak: Pinch-to-Zoom ve Kaydırma (Pan)
                        val zoom      = event.calculateZoom()
                        val pan       = event.calculatePan()
                        val centroid  = event.calculateCentroid()

                        val oldScale  = scale
                        scale         = (scale * zoom).coerceIn(1f, 20f)
                        
                        val minOffset = -canvasWidthPx * (scale - 1f)
                        val newOffsetX = centroid.x - (centroid.x - offsetX) * (scale / oldScale) + pan.x
                        offsetX = newOffsetX.coerceIn(minOffset, 0f)
                    }
                    
                    changes.forEach { it.consume() }
                } while (event.changes.any { it.pressed })
            }
        }
    ) {
        canvasWidthPx = size.width
        val w   = size.width
        val h   = size.height
        val midY = h / 2f

        val bpStart = startPosition    * w * scale + offsetX
        val bpEnd   = endPosition      * w * scale + offsetX
        val bpCur   = playbackPosition * w * scale + offsetX

        // ── 1. Loudness bars: bright inside the loop region, faint outside ──
        if (waveformData != null && waveformData.isNotEmpty()) {
            val pitch = 5.dp.toPx()
            val barWidth = 3.dp.toPx()
            val bars = (w / pitch).toInt().coerceAtLeast(1)
            val loudest = waveformData.maxOf { abs(it) }.coerceAtLeast(.05f)
            for (bar in 0 until bars) {
                val x = bar * pitch
                val from = (((x - offsetX) / (w * scale)) * waveformData.size).toInt().coerceIn(0, waveformData.lastIndex)
                val to = (((x + pitch - offsetX) / (w * scale)) * waveformData.size).toInt().coerceIn(from, waveformData.lastIndex)
                var peak = 0f
                for (i in from..to) peak = maxOf(peak, abs(waveformData[i]))
                val barHeight = (peak / loudest * h * .92f).coerceAtLeast(barWidth)
                val inside = x + barWidth / 2 in bpStart..bpEnd
                drawRoundRect(
                    color = TextSecondary.copy(alpha = if (inside) .62f else .16f),
                    topLeft = Offset(x, midY - barHeight / 2),
                    size = Size(barWidth, barHeight),
                    cornerRadius = CornerRadius(barWidth / 2)
                )
            }
        }

        // ── 3. Multi-Playhead Lazerleri (Gecikmeli Cursors) ────────────────
        val numPlayheads = playheadsPerVoice.coerceIn(1, 4)
        val visibleRegionWidth = (bpEnd - bpStart).coerceAtLeast(1f)
        if (isPlaying) for (p in numPlayheads - 1 downTo 0) {
            // Playhead delay simülasyonu (ekranda hafifçe arkadan gelsin)
            // C++'ta playheadTimeOffset = p * 0.02 * rate (yaklaşık 20ms)
            // UI'da görsel olarak (p * 8px) geride gösterelim
            val pxDelay = p * 12f * scale
            var cursorX = bpCur + pxDelay
            
            // Loop sarmalaması (wrap)
            while (cursorX > bpEnd) cursorX -= visibleRegionWidth
            while (cursorX < bpStart) cursorX += visibleRegionWidth
            
            if (cursorX in 0f..w) {
                val alpha = 1f - (p * 0.25f) // Arkadaki kafalar daha saydam
                drawLine(
                    color = TextPrimary.copy(alpha = alpha),
                    start = Offset(cursorX, 0f),
                    end = Offset(cursorX, h),
                    strokeWidth = (if (p == 0) 2.dp else 1.dp).toPx()
                )
            }
        }

        // ── 4. Granular Mode Grains (Professional Visualization) ──────────
        if (isGranularEnabled && activeGrains.isNotEmpty()) {

            // Each grain is a capsule over the spot it reads: its height follows
            // the grain's loudness, its width the grain's length.
            for (grain in activeGrains) {
                val gx = grain.currentXFraction * w * scale + offsetX
                val alpha = grain.opacity
                if (alpha < 0.01f || gx !in -40f..(w + 40f)) continue

                val voiceColor = VoiceColors[grain.laneIndex.coerceIn(0, VoiceColors.lastIndex)]
                val color = if (grain.pitchRatio > 1.5f) lerp(voiceColor, Color.White, .35f) else voiceColor
                val grainWidth = (8f + 18f * grain.durationFraction).dp.toPx()
                val grainHeight = (h * .9f * alpha).coerceAtLeast(grainWidth)
                val topLeft = Offset(gx - grainWidth / 2, midY - grainHeight / 2)
                val size = Size(grainWidth, grainHeight)
                val corner = CornerRadius(grainWidth / 2)
                drawRoundRect(color.copy(alpha = .2f + .45f * alpha), topLeft, size, corner)
                // Grains played backwards are outlined.
                if (grain.isReverse) drawRoundRect(color, topLeft, size, corner, style = Stroke(1.5.dp.toPx()))
            }
        }

        // Region handles come last, so grains never cover them.
        for (handleX in listOf(bpStart, bpEnd)) {
            if (handleX !in -1f..(w + 1f)) continue
            val line = 2.dp.toPx()
            drawRect(Accent, Offset(handleX - line / 2, 0f), Size(line, h))
            val grip = Size(10.dp.toPx(), 26.dp.toPx())
            drawRoundRect(Accent, Offset(handleX - grip.width / 2, midY - grip.height / 2), grip, CornerRadius(grip.width / 2))
            drawRect(OnAccent.copy(alpha = .6f), Offset(handleX - .75.dp.toPx(), midY - 5.dp.toPx()), Size(1.5.dp.toPx(), 10.dp.toPx()))
        }
    }
}
