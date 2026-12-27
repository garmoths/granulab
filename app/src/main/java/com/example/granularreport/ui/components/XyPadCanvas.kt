package com.example.granularreport.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.pointerInput
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.Accent
import androidx.compose.ui.unit.dp

import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback

@Composable
fun XyPadCanvas(
    xValue: Float, // 0..1
    yValue: Float, // 0..1
    onValueChange: (Float, Float) -> Unit,
    modifier: Modifier = Modifier
) {
    val haptic = LocalHapticFeedback.current
    var lastHapticTime by remember { mutableLongStateOf(0L) }

    val currentOnValueChange by rememberUpdatedState(onValueChange)

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(Unit) {
                detectTapGestures { position ->
                    currentOnValueChange(
                        (position.x / size.width).coerceIn(0f, 1f),
                        1f - (position.y / size.height).coerceIn(0f, 1f)
                    )
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { position ->
                        currentOnValueChange(
                            (position.x / size.width).coerceIn(0f, 1f),
                            1f - (position.y / size.height).coerceIn(0f, 1f)
                        )
                    }
                ) { change, _ ->
                    val w = size.width.toFloat()
                    val h = size.height.toFloat()
                    val newX = (change.position.x / w).coerceIn(0f, 1f)
                    val newY = 1f - (change.position.y / h).coerceIn(0f, 1f) // Y yukarı doğru artar
                    
                    val now = System.currentTimeMillis()
                    if (now - lastHapticTime > 100) {
                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                        lastHapticTime = now
                    }

                    currentOnValueChange(newX, newY)
                }
            }
    ) {
        val w = size.width
        val h = size.height

        // Izgara (Grid) çizimi
        val steps = 4
        for (i in 1 until steps) {
            val x = i * w / steps
            drawLine(color = BorderColor.copy(alpha = 0.3f), start = Offset(x, 0f), end = Offset(x, h), strokeWidth = 1f)
            val y = i * h / steps
            drawLine(color = BorderColor.copy(alpha = 0.3f), start = Offset(0f, y), end = Offset(w, y), strokeWidth = 1f)
        }

        // Merkez eksenleri (biraz daha belirgin)
        drawLine(color = BorderColor.copy(alpha = 0.5f), start = Offset(w / 2, 0f), end = Offset(w / 2, h), strokeWidth = 1.5f)
        drawLine(color = BorderColor.copy(alpha = 0.5f), start = Offset(0f, h / 2), end = Offset(w, h / 2), strokeWidth = 1.5f)

        // Nokta konumu
        val px = xValue * w
        val py = h - (yValue * h) // UI'da Y aşağı artar, müzikte yukarı artar

        // Crosshair and a thumb big enough to see around a finger
        drawLine(Accent.copy(alpha = .45f), Offset(px, 0f), Offset(px, h), 1.dp.toPx())
        drawLine(Accent.copy(alpha = .45f), Offset(0f, py), Offset(w, py), 1.dp.toPx())
        drawCircle(Accent.copy(alpha = .18f), radius = 30.dp.toPx(), center = Offset(px, py))
        drawCircle(Accent, radius = 12.dp.toPx(), center = Offset(px, py))
    }
}
