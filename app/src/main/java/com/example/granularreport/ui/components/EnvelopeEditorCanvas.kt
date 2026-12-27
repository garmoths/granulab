package com.example.granularreport.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.dp
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.Accent
import com.example.granularreport.ui.theme.TextPrimary
import kotlin.math.cos
import kotlin.math.PI
import kotlin.math.sqrt

data class EnvelopePoint(var x: Float, var y: Float, var curveType: Int = 0)

/** Sürüklerken iki nokta arasında korunan minimum yatay boşluk. */
private const val MIN_POINT_GAP = 0.004f

/** Curve interpolation types for segments */
enum class CurveType(val label: String) {
    COSINE("S"),      // Smooth S-curve
    LINEAR("L"),      // Straight line
    EXPONENTIAL("E"), // Fast attack / slow decay
    LOGARITHMIC("R")  // Slow attack / fast decay
}

/** Professional envelope template presets */
object EnvelopePresets {
    val TRIANGLE = listOf(
        EnvelopePoint(0f, 0f), EnvelopePoint(0.5f, 1f), EnvelopePoint(1f, 0f)
    )
    val ADSR = listOf(
        EnvelopePoint(0f, 0f, 2), EnvelopePoint(0.1f, 1f, 0),
        EnvelopePoint(0.3f, 0.7f, 0), EnvelopePoint(0.85f, 0.7f, 0),
        EnvelopePoint(1f, 0f, 3)
    )
    val PLUCK = listOf(
        EnvelopePoint(0f, 0f, 2), EnvelopePoint(0.02f, 1f, 0),
        EnvelopePoint(0.15f, 0.4f, 3), EnvelopePoint(1f, 0f, 3)
    )
    val SWELL = listOf(
        EnvelopePoint(0f, 0f, 3), EnvelopePoint(0.7f, 1f, 0),
        EnvelopePoint(0.9f, 0.8f, 0), EnvelopePoint(1f, 0f, 2)
    )
    val GATE = listOf(
        EnvelopePoint(0f, 0f, 2), EnvelopePoint(0.03f, 1f, 1),
        EnvelopePoint(0.97f, 1f, 1), EnvelopePoint(1f, 0f, 2)
    )
    val RAMP_UP = listOf(
        EnvelopePoint(0f, 0f, 3), EnvelopePoint(0.95f, 1f, 0),
        EnvelopePoint(1f, 0f, 2)
    )
    val RAMP_DOWN = listOf(
        EnvelopePoint(0f, 0f, 2), EnvelopePoint(0.05f, 1f, 0),
        EnvelopePoint(1f, 0f, 3)
    )
}

@Composable
fun EnvelopeEditorCanvas(
    points: List<EnvelopePoint>,
    onPointsChanged: (List<EnvelopePoint>) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var dragIndex by remember { mutableIntStateOf(-1) }
    var isDragging by remember { mutableStateOf(false) }

    // Gesture blokları pointerInput(Unit) ile sabitlenir; güncel liste buradan okunur.
    // pointerInput(points) kullanılsaydı her drag frame'inde gesture yeniden başlar
    // ve sürükleme takıla takıla ilerlerdi.
    val currentPoints by rememberUpdatedState(points)

    // Larger touch target in dp converted to normalized fraction
    val density = LocalDensity.current
    val touchRadiusPx = with(density) { 28.dp.toPx() }

    // Convert points to sorted list for drawing
    val sortedPoints = remember(points) { points.sortedBy { it.x } }

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures(
                    onDoubleTap = { position ->
                        // Add new point on double-tap
                        val pts = currentPoints
                        if (pts.size < 16) {
                            val nx = (position.x / size.width).coerceIn(0.01f, 0.99f)
                            val ny = 1f - (position.y / size.height).coerceIn(0f, 1f)
                            val newPoints = pts.toMutableList()
                            newPoints.add(EnvelopePoint(nx, ny, 0))
                            onPointsChanged(newPoints.sortedBy { it.x })
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onLongPress = { position ->
                        // Long-press: cycle curve type of nearest point
                        val pts = currentPoints
                        val nearest = findNearestPoint(position, pts, size.width.toFloat(), size.height.toFloat(), touchRadiusPx * 1.5f)
                        if (nearest >= 0) {
                            val newPoints = pts.toMutableList()
                            val current = newPoints[nearest].curveType
                            newPoints[nearest] = newPoints[nearest].copy(
                                curveType = (current + 1) % 4
                            )
                            onPointsChanged(newPoints)
                            haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                        }
                    },
                    onPress = { /* reserved */ }
                )
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { position ->
                        val nearest = findNearestPoint(position, currentPoints, size.width.toFloat(), size.height.toFloat(), touchRadiusPx)
                        dragIndex = nearest
                        isDragging = nearest >= 0
                        if (nearest >= 0) {
                            haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        }
                    },
                    onDragEnd = {
                        // Remove point if dragged below canvas bottom
                        val pts = currentPoints
                        if (dragIndex >= 0 && dragIndex < pts.size && pts.size > 2) {
                            val pt = pts[dragIndex]
                            if (pt.y < -0.08f) {
                                val newPoints = pts.toMutableList()
                                newPoints.removeAt(dragIndex)
                                onPointsChanged(newPoints.sortedBy { it.x })
                                haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                            }
                        }
                        dragIndex = -1
                        isDragging = false
                    },
                    onDragCancel = { dragIndex = -1; isDragging = false }
                ) { change, _ ->
                    change.consume()
                    val pts = currentPoints
                    if (dragIndex >= 0 && dragIndex < pts.size) {
                        val w = size.width.toFloat()
                        val h = size.height.toFloat()
                        val rawNx = change.position.x / w
                        val rawNy = 1f - (change.position.y / h)

                        // Liste her zaman x'e göre sıralı tutulur; sürükleme sırasında
                        // yeniden sıralamak yerine X komşu noktalar arasına kilitlenir.
                        // Böylece dragIndex sabit kalır ve node parmaktan kaçmaz.
                        val isFirst = dragIndex == 0
                        val isLast = dragIndex == pts.lastIndex
                        val nx = when {
                            isFirst -> 0f
                            isLast -> 1f
                            else -> rawNx.coerceIn(
                                pts[dragIndex - 1].x + MIN_POINT_GAP,
                                pts[dragIndex + 1].x - MIN_POINT_GAP
                            )
                        }
                        // Allow dragging below 0 for deletion gesture
                        val ny = rawNy.coerceIn(-0.25f, 1f)

                        val newPoints = pts.toMutableList()
                        newPoints[dragIndex] = newPoints[dragIndex].copy(x = nx, y = ny)
                        onPointsChanged(newPoints)
                    }
                }
            }
    ) {
        val w = size.width
        val h = size.height

        // ── Background ──────────────────────────────────────────────────────
        // Subtle grid
        for (i in 1 until 8) {
            val gx = i * w / 8f
            drawLine(BorderColor.copy(alpha = 0.1f), Offset(gx, 0f), Offset(gx, h), 0.5f)
            val gy = i * h / 8f
            drawLine(BorderColor.copy(alpha = 0.1f), Offset(0f, gy), Offset(w, gy), 0.5f)
        }
        // Horizontal midline (50% level)
        drawLine(Accent.copy(alpha = 0.12f), Offset(0f, h / 2), Offset(w, h / 2), 1f)
        // Bottom baseline (0 level)
        drawLine(BorderColor.copy(alpha = 0.3f), Offset(0f, h - 1f), Offset(w, h - 1f), 1f)

        if (sortedPoints.size < 2) return@Canvas

        // ── Build envelope curve path ───────────────────────────────────────
        val path = Path().apply {
            val first = sortedPoints.first()
            moveTo(first.x * w, h - first.y.coerceAtLeast(0f) * h)
            val stepsPerSegment = 40
            for (i in 0 until sortedPoints.size - 1) {
                val p0 = sortedPoints[i]
                val p1 = sortedPoints[i + 1]
                val curveType = p0.curveType
                for (s in 1..stepsPerSegment) {
                    val t = s.toFloat() / stepsPerSegment
                    val shaped = when (curveType) {
                        1 -> t
                        2 -> t * t
                        3 -> 1f - (1f - t) * (1f - t)
                        else -> 0.5f * (1f - cos(t * PI.toFloat()))
                    }
                    val cx = p0.x + t * (p1.x - p0.x)
                    val cy = (p0.y + shaped * (p1.y - p0.y)).coerceAtLeast(0f)
                    lineTo(cx * w, h - cy * h)
                }
            }
        }

        // ── Gradient fill under curve ────────────────────────────────────────
        val fillPath = Path().apply {
            addPath(path)
            val last = sortedPoints.last()
            lineTo(last.x * w, h)
            val first = sortedPoints.first()
            lineTo(first.x * w, h)
            close()
        }
        drawPath(
            fillPath,
            brush = Brush.verticalGradient(
                colors = listOf(
                    Accent.copy(alpha = 0.18f),
                    Accent.copy(alpha = 0.03f)
                ),
                startY = 0f,
                endY = h
            ),
            style = Fill
        )

        // ── Envelope line (glow + main stroke) ──────────────────────────────
        drawPath(path, color = Accent.copy(alpha = 0.2f),
            style = Stroke(width = 6f, cap = StrokeCap.Round, join = StrokeJoin.Round))
        drawPath(path, color = Accent.copy(alpha = 0.9f),
            style = Stroke(width = 2.5f, cap = StrokeCap.Round, join = StrokeJoin.Round))

        // ── Segment curve type color hints (colored segment underline) ────────
        val curveColors = arrayOf(
            Accent,                       // 0: Cosine = cyan
            Color(0xFF93E08F),              // 1: Linear = green
            Color(0xFF7CC7FF),              // 2: Exp = orange
            Color(0xFFFF9DB5)               // 3: Log = purple
        )

        // ── Node handles ──────────────────────────────────────────────────
        for ((idx, pt) in sortedPoints.withIndex()) {
            val cx = pt.x * w
            val cy = (h - pt.y.coerceAtLeast(0f) * h).coerceIn(0f, h)
            val cType = pt.curveType.coerceIn(0, 3)

            // Check if this point is being dragged
            val isBeingDragged = isDragging && idx == dragIndex
            val isInDeleteZone = pt.y < 0f

            val handleColor = when {
                isInDeleteZone -> Color(0xFFFF4444)
                isBeingDragged -> TextPrimary
                else -> curveColors[cType]
            }
            val handleAlpha = if (isInDeleteZone) (1f + pt.y * 4f).coerceIn(0.3f, 1f) else 1f
            val handleRadius = (if (isBeingDragged) 9.dp else 7.dp).toPx()

            // Touch target ring (visible feedback)
            if (isBeingDragged) {
                drawCircle(
                    color = handleColor.copy(alpha = 0.08f),
                    radius = touchRadiusPx * 0.7f,
                    center = Offset(cx, cy)
                )
            }

            // Outer glow
            drawCircle(color = handleColor.copy(alpha = 0.15f * handleAlpha), radius = handleRadius + 10f, center = Offset(cx, cy))
            drawCircle(color = handleColor.copy(alpha = 0.3f * handleAlpha), radius = handleRadius + 4f, center = Offset(cx, cy))
            // Main circle
            drawCircle(color = handleColor.copy(alpha = 0.9f * handleAlpha), radius = handleRadius, center = Offset(cx, cy))
            // Inner white dot
            drawCircle(color = Color.White.copy(alpha = 0.9f * handleAlpha), radius = handleRadius * 0.35f, center = Offset(cx, cy))

            // Small colored pip below the node to indicate segment curve type
            if (!isInDeleteZone && idx < sortedPoints.size - 1) {
                drawCircle(
                    color = curveColors[cType].copy(alpha = 0.7f),
                    radius = 3f,
                    center = Offset(cx, cy + handleRadius + 8f)
                )
            }
        }

        // ── Deletion zone indicator ──────────────────────────────────────────
        if (isDragging && dragIndex >= 0 && dragIndex < points.size && points[dragIndex].y < 0f) {
            drawRect(
                brush = Brush.verticalGradient(
                    colors = listOf(Color.Transparent, Color(0x33FF4444)),
                    startY = h * 0.7f,
                    endY = h
                ),
                topLeft = Offset(0f, h * 0.7f),
                size = Size(w, h * 0.3f)
            )
        }
    }
}

/** Find nearest point index within touch radius */
private fun findNearestPoint(
    position: Offset,
    points: List<EnvelopePoint>,
    canvasWidth: Float,
    canvasHeight: Float,
    maxDistance: Float
): Int {
    var bestIdx = -1
    var bestDist = Float.MAX_VALUE
    for (i in points.indices) {
        val px = points[i].x * canvasWidth
        val py = (1f - points[i].y.coerceIn(0f, 1f)) * canvasHeight
        val dx = position.x - px
        val dy = position.y - py
        val dist = sqrt(dx * dx + dy * dy)
        if (dist < bestDist && dist < maxDistance) {
            bestDist = dist
            bestIdx = i
        }
    }
    return bestIdx
}
