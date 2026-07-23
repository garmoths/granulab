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
import com.example.granularreport.ui.GrainState
import com.example.granularreport.ui.theme.*
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin

@Composable
fun WaveformCanvas(
    startPosition:     Float,
    playbackPosition:  Float,   // ← transport cursor (0..1), hareketli
    playheadsPerVoice: Int,     // ← Kaç playhead lazeri çizilecek?
    activeGrains:      List<GrainState>,
    waveformData:      FloatArray?,
    isGranularEnabled: Boolean,
    onStartPositionChange: (Float) -> Unit,
    modifier:          Modifier = Modifier
) {
    var canvasWidthPx by remember { mutableFloatStateOf(1f) }
    
    // Zoom ve Pan state'leri
    var scale   by remember { mutableFloatStateOf(1f) }
    var offsetX by remember { mutableFloatStateOf(0f) }

    Canvas(
        modifier = modifier.pointerInput(Unit) {
            awaitEachGesture {
                awaitFirstDown()
                do {
                    val event   = awaitPointerEvent()
                    val changes = event.changes

                    if (changes.size == 1) {
                        // Tek parmak: Start Position (Playhead) Sürükleme
                        val x     = changes[0].position.x
                        val dataX = (x - offsetX) / scale
                        onStartPositionChange((dataX / canvasWidthPx).coerceIn(0f, 1f))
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

        // ── 3. Multi-Playhead Lazerleri (Gecikmeli Cursors) ────────────────
        val numPlayheads = playheadsPerVoice.coerceIn(1, 4)
        for (p in numPlayheads - 1 downTo 0) {
            // Playhead delay simülasyonu (ekranda hafifçe arkadan gelsin)
            // C++'ta playheadTimeOffset = p * 0.02 * rate (yaklaşık 20ms)
            // UI'da görsel olarak (p * 8px) geride gösterelim
            val pxDelay = p * 12f * scale
            var cursorX = bpCur + pxDelay
            
            // Loop sarmalaması (wrap)
            while(cursorX > (w * scale + offsetX)) cursorX -= (w * scale)
            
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

        // ── 4. Kırmızı/Mor Ana Playhead (Start Position — Statik) ──────────
        val sx = startPosition * w * scale + offsetX
        if (sx in 0f..w) {
            drawLine(color = NeonPink.copy(alpha = 0.6f), start = Offset(sx, 0f), end = Offset(sx, h), strokeWidth = 6f)
            drawLine(color = Color.White.copy(alpha = 0.9f), start = Offset(sx, 0f), end = Offset(sx, h), strokeWidth = 2f)
            drawCircle(Color.White, radius = 5f, center = Offset(sx, 15f))
            drawCircle(NeonPink, radius = 3f, center = Offset(sx, 15f))
        }

        // ── 5. Granular Mode Grains (Playheads) ────────────────
        if (isGranularEnabled) {
            for (grain in activeGrains) {
                val gx = grain.currentXFraction * w * scale + offsetX
                if (gx !in -10f..(w + 10f)) continue
    
                val alpha = grain.opacity
    
                // Grain color based on progress (Cyan to Purple)
                val hue = if (grain.progress < 0.5f) 185f else 185f + (grain.progress - 0.5f) * 2f * 115f
                val grainColor = Color.hsv(hue, 0.8f, 1f)
                
                // Draw a professional vertical playhead for the grain, similar to HISE / Oi-Grandad
                // A semi-transparent block representing the grain window
                drawRect(
                    color = grainColor.copy(alpha = alpha * 0.15f),
                    topLeft = Offset(gx - 4f, 0f),
                    size = Size(8f, h)
                )
                // The sharp playhead line
                drawLine(
                    color = grainColor.copy(alpha = alpha),
                    start = Offset(gx, 0f),
                    end = Offset(gx, h),
                    strokeWidth = 2.5f
                )
                drawCircle(
                    color = grainColor.copy(alpha = alpha),
                    radius = 3.5f,
                    center = Offset(gx, h - 6f)
                )
            }
        }
    }
}
