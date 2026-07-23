package com.example.granularreport.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.NeonCyan
import com.example.granularreport.ui.theme.NeonCyan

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

    Canvas(
        modifier = modifier
            .fillMaxSize()
            .pointerInput(xValue, yValue) {
                detectTapGestures { position ->
                    onValueChange(
                        (position.x / size.width).coerceIn(0f, 1f),
                        1f - (position.y / size.height).coerceIn(0f, 1f)
                    )
                }
            }
            .pointerInput(Unit) {
                detectDragGestures(
                    onDragStart = { position ->
                        onValueChange(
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

                    onValueChange(newX, newY)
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

        // Parlayan (Glow) nokta
        drawCircle(color = NeonCyan.copy(alpha = 0.2f), radius = 24f, center = Offset(px, py))
        drawCircle(color = NeonCyan.copy(alpha = 0.4f), radius = 16f, center = Offset(px, py))
        drawCircle(color = NeonCyan, radius = 6f, center = Offset(px, py))
        drawCircle(color = Color.White, radius = 2f, center = Offset(px, py))
    }
}
