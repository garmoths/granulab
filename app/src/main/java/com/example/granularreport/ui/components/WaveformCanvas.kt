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
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.unit.dp
import com.example.granularreport.ui.GrainState
import com.example.granularreport.ui.theme.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.sin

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

        // ── 1. Dalga Formu (Oscilloscope Style) ─────────────────────────────
        val linePath = Path()
        val fillPath = Path() // Dalganın altını doldurmak için
        
        if (waveformData != null && waveformData.isNotEmpty()) {
            val step = maxOf(1, waveformData.size / 1000)
            var first = true
            fillPath.moveTo(offsetX, midY) // Sol orta
            
            for (i in waveformData.indices step step) {
                val baseDataX = (i.toFloat() / waveformData.size) * w
                val x = baseDataX * scale + offsetX
                val y = midY - waveformData[i] * midY * 0.9f
                
                if (first) {
                    linePath.moveTo(x, y)
                    fillPath.lineTo(x, y)
                    first = false
                } else {
                    linePath.lineTo(x, y)
                    fillPath.lineTo(x, y)
                }
            }
            // Fill path'i kapat (sağ orta)
            fillPath.lineTo(w * scale + offsetX, midY)
        } else {
            // Placeholder dalga
            fillPath.moveTo(offsetX, midY)
            for (px in 0..w.toInt() step 3) {
                val t = px.toFloat() / w
                val amp = midY * 0.5f
                val x = px.toFloat() * scale + offsetX
                val y = midY + amp * sin(t * 18 * PI).toFloat() * sin(t * 2.3 * PI).toFloat()
                if (px == 0) linePath.moveTo(x, y) else linePath.lineTo(x, y)
                fillPath.lineTo(x, y)
            }
            fillPath.lineTo(w * scale + offsetX, midY)
        }
        
        // Dalga İçi Gradient (Oscilloscope Glow Fill)
        drawPath(
            path = fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(NeonCyan.copy(alpha = 0.2f), Color.Transparent),
                startY = midY * 0.2f,
                endY = midY
            ),
            style = Fill
        )

        // Dalga Çizgisi (Üst Hat)
        drawPath(linePath, NeonCyan, style = Stroke(width = 2.5f))

        // ── 2. Transport İlerleme (Puslu Şerit) ───────────────────────────
        val bpStart = startPosition    * w * scale + offsetX
        val bpEnd   = endPosition      * w * scale + offsetX
        val bpCur   = playbackPosition * w * scale + offsetX
        if (bpCur > bpStart && bpCur - bpStart > 2f) {
            drawRect(
                brush = Brush.horizontalGradient(
                    colors = listOf(
                        NeonCyan.copy(alpha = 0.05f),
                        NeonCyan.copy(alpha = 0.2f)
                    ),
                    startX = bpStart,
                    endX   = bpCur
                ),
                topLeft = Offset(bpStart.coerceAtLeast(0f), 0f),
                size    = Size((bpCur - bpStart.coerceAtLeast(0f)).coerceAtLeast(0f), h)
            )
        }

        // Seçili playback bölgesi dışında kalan sesi görsel olarak karart.
        if (bpStart > 0f) {
            drawRect(
                color = DeepBlack.copy(alpha = .48f),
                topLeft = Offset.Zero,
                size = Size(bpStart.coerceAtMost(w), h)
            )
        }
        if (bpEnd < w) {
            val clippedEnd = bpEnd.coerceAtLeast(0f)
            drawRect(
                color = DeepBlack.copy(alpha = .48f),
                topLeft = Offset(clippedEnd, 0f),
                size = Size((w - clippedEnd).coerceAtLeast(0f), h)
            )
        }

        // ── 3. Multi-Playhead Lazerleri (Gecikmeli Cursors) ────────────────
        val numPlayheads = playheadsPerVoice.coerceIn(1, 4)
        val visibleRegionWidth = (bpEnd - bpStart).coerceAtLeast(1f)
        for (p in numPlayheads - 1 downTo 0) {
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
                val headColor = if (p == 0) NeonCyan else NeonPurple
                
                // İnce lazer
                drawLine(
                    color       = headColor.copy(alpha = alpha * 0.85f),
                    start       = Offset(cursorX, 0f),
                    end         = Offset(cursorX, h),
                    strokeWidth = if (p == 0) 1.5f else 1f
                )
                
                // Playhead ok işareti
                drawCircle(headColor.copy(alpha = alpha), radius = if (p==0) 5f else 3f, center = Offset(cursorX, 6f))
                if (p == 0) {
                    drawCircle(headColor.copy(alpha = 0.4f), radius = 10f, center = Offset(cursorX, 6f)) // Glow
                }
            }
        }

        // ── 4. Granular Mode Grains (Professional Visualization) ──────────
        if (isGranularEnabled && activeGrains.isNotEmpty()) {
            // Lane accent hues (4 distinct hues)
            val laneHues = floatArrayOf(185f, 280f, 45f, 340f)

            // Density glow: accumulate grain positions for bloom
            val densityBins = IntArray(32)
            for (grain in activeGrains) {
                val bin = (grain.currentXFraction * 31).toInt().coerceIn(0, 31)
                densityBins[bin]++
            }
            // Draw density bloom underlayer
            for (bin in densityBins.indices) {
                if (densityBins[bin] > 2) {
                    val intensity = (densityBins[bin] - 2).coerceAtMost(10) / 10f
                    val bx = (bin.toFloat() / 31f) * w * scale + offsetX
                    val bw = (w * scale) / 32f
                    drawRect(
                        brush = Brush.radialGradient(
                            colors = listOf(
                                NeonCyan.copy(alpha = intensity * 0.25f),
                                Color.Transparent
                            ),
                            center = Offset(bx + bw / 2f, h / 2f),
                            radius = bw * 1.5f
                        ),
                        topLeft = Offset(bx - bw * 0.5f, 0f),
                        size = Size(bw * 2f, h)
                    )
                }
            }

            // Draw each grain
            for (grain in activeGrains) {
                val gx = grain.currentXFraction * w * scale + offsetX
                if (gx !in -40f..(w + 40f)) continue

                val alpha = grain.opacity
                if (alpha < 0.01f) continue

                // Grain width proportional to duration (min 4px, max 60px)
                val grainWidth = (grain.durationFraction * 50f + 4f).coerceIn(4f, 60f) * (scale * 0.3f + 0.7f)
                val halfW = grainWidth / 2f

                // Color: lane-based base + pitch tint
                val laneIdx = grain.laneIndex.coerceIn(0, 3)
                val pitchHueShift = when {
                    grain.pitchRatio > 1.5f -> 30f   // High pitch → warmer
                    grain.pitchRatio < 0.7f -> -30f  // Low pitch → cooler
                    else -> 0f
                }
                val baseHue = (laneHues[laneIdx] + pitchHueShift).mod(360f)
                val grainColor = Color.hsv(baseHue, 0.8f, 1f)

                // Envelope shape path (mini window curve inside grain box)
                val envPath = Path()
                val envSteps = 16
                for (step in 0..envSteps) {
                    val t = step.toFloat() / envSteps
                    val ex = gx - halfW + t * grainWidth
                    // Approximate window shape based on type
                    val envVal = when (grain.windowType) {
                        0 -> 0.5f * (1f - cos(2f * PI.toFloat() * t)) // Hann
                        1 -> { // Gaussian
                            val x = (t - 0.5f) / 0.125f
                            exp(-0.5f * x * x)
                        }
                        2 -> 1f - abs(2f * t - 1f)  // Triangle
                        3 -> if (t < 0.25f) 0.5f * (1f + cos(PI.toFloat() * (4f * t - 1f)))
                             else if (t > 0.75f) 0.5f * (1f + cos(PI.toFloat() * (4f * t - 3f)))
                             else 1f // Tukey
                        else -> 0.5f * (1f - cos(2f * PI.toFloat() * t)) // default Hann
                    }
                    val ey = h * (1f - envVal * 0.7f * alpha) // scale to canvas
                    if (step == 0) envPath.moveTo(ex, ey) else envPath.lineTo(ex, ey)
                }
                // Close path to bottom
                envPath.lineTo(gx + halfW, h)
                envPath.lineTo(gx - halfW, h)
                envPath.close()

                // Filled envelope shape with gradient
                drawPath(
                    path = envPath,
                    brush = Brush.verticalGradient(
                        colors = listOf(
                            grainColor.copy(alpha = alpha * 0.4f),
                            grainColor.copy(alpha = alpha * 0.08f)
                        ),
                        startY = h * 0.3f,
                        endY = h
                    )
                )
                // Envelope outline
                drawPath(
                    path = envPath,
                    color = grainColor.copy(alpha = alpha * 0.7f),
                    style = Stroke(width = 1.2f)
                )

                // Center playhead line
                drawLine(
                    color = grainColor.copy(alpha = alpha * 0.9f),
                    start = Offset(gx, h * 0.05f),
                    end = Offset(gx, h * 0.95f),
                    strokeWidth = 1.5f
                )

                // Bottom position dot
                drawCircle(
                    color = grainColor.copy(alpha = alpha),
                    radius = 3f,
                    center = Offset(gx, h - 5f)
                )

                // Reverse grain indicator (small arrow pointing left)
                if (grain.isReverse) {
                    val arrowPath = Path().apply {
                        moveTo(gx - 2f, 8f)
                        lineTo(gx - 6f, 12f)
                        lineTo(gx - 2f, 16f)
                    }
                    drawPath(
                        path = arrowPath,
                        color = grainColor.copy(alpha = alpha * 0.9f),
                        style = Stroke(width = 1.5f)
                    )
                }
            }
        }

        // Start/finish marker'ları en son çizilir; grain görselleri sınırları
        // örtemez ve dokunma hedefleri her zaman net kalır.
        val startX = startPosition * w * scale + offsetX
        if (startX in 0f..w) {
            drawLine(color = NeonPink.copy(alpha = .6f), start = Offset(startX, 0f), end = Offset(startX, h), strokeWidth = 6f)
            drawLine(color = Color.White.copy(alpha = .9f), start = Offset(startX, 0f), end = Offset(startX, h), strokeWidth = 2f)
            drawCircle(Color.White, radius = 5f, center = Offset(startX, 15f))
            drawCircle(NeonPink, radius = 3f, center = Offset(startX, 15f))
        }
        val finishX = endPosition * w * scale + offsetX
        if (finishX in 0f..w) {
            drawLine(color = NeonPurple.copy(alpha = .65f), start = Offset(finishX, 0f), end = Offset(finishX, h), strokeWidth = 6f)
            drawLine(color = Color.White.copy(alpha = .9f), start = Offset(finishX, 0f), end = Offset(finishX, h), strokeWidth = 2f)
            drawCircle(Color.White, radius = 5f, center = Offset(finishX, h - 15f))
            drawCircle(NeonPurple, radius = 3f, center = Offset(finishX, h - 15f))
        }
    }
}
