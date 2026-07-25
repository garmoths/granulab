package com.example.granularreport.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.NeonCyan
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Frekans yanıt eğrisi — C++ motorundaki RBJ biquad katsayılarını birebir
// yansıtır, böylece çizilen eğri kullanıcının duyduğu EQ ile eşleşir.
private const val FS = 48000f

private data class Biq(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float)

private fun lowShelf(f0: Float, dbGain: Float): Biq {
    val a = 10f.pow(dbGain / 40f)
    val w0 = 2f * PI.toFloat() * f0.coerceIn(10f, FS * 0.49f) / FS
    val cw = cos(w0); val sw = sin(w0)
    val alpha = sw / 2f * 1.4142135f
    val ts = 2f * sqrt(a) * alpha
    val a0 = (a + 1f) + (a - 1f) * cw + ts
    return Biq(
        a * ((a + 1f) - (a - 1f) * cw + ts) / a0,
        2f * a * ((a - 1f) - (a + 1f) * cw) / a0,
        a * ((a + 1f) - (a - 1f) * cw - ts) / a0,
        -2f * ((a - 1f) + (a + 1f) * cw) / a0,
        ((a + 1f) + (a - 1f) * cw - ts) / a0
    )
}

private fun highShelf(f0: Float, dbGain: Float): Biq {
    val a = 10f.pow(dbGain / 40f)
    val w0 = 2f * PI.toFloat() * f0.coerceIn(10f, FS * 0.49f) / FS
    val cw = cos(w0); val sw = sin(w0)
    val alpha = sw / 2f * 1.4142135f
    val ts = 2f * sqrt(a) * alpha
    val a0 = (a + 1f) - (a - 1f) * cw + ts
    return Biq(
        a * ((a + 1f) + (a - 1f) * cw + ts) / a0,
        -2f * a * ((a - 1f) + (a + 1f) * cw) / a0,
        a * ((a + 1f) + (a - 1f) * cw - ts) / a0,
        2f * ((a - 1f) - (a + 1f) * cw) / a0,
        ((a + 1f) - (a - 1f) * cw - ts) / a0
    )
}

private fun peaking(f0: Float, dbGain: Float, q: Float): Biq {
    val a = 10f.pow(dbGain / 40f)
    val w0 = 2f * PI.toFloat() * f0.coerceIn(10f, FS * 0.49f) / FS
    val cw = cos(w0); val sw = sin(w0)
    val alpha = sw / (2f * q.coerceAtLeast(0.1f))
    val a0 = 1f + alpha / a
    return Biq(
        (1f + alpha * a) / a0,
        (-2f * cw) / a0,
        (1f - alpha * a) / a0,
        (-2f * cw) / a0,
        (1f - alpha / a) / a0
    )
}

private fun magDb(b: Biq, w: Float): Float {
    val cw = cos(w); val sw = sin(w)
    val c2 = cos(2f * w); val s2 = sin(2f * w)
    val numRe = b.b0 + b.b1 * cw + b.b2 * c2
    val numIm = -(b.b1 * sw + b.b2 * s2)
    val denRe = 1f + b.a1 * cw + b.a2 * c2
    val denIm = -(b.a1 * sw + b.a2 * s2)
    val num = sqrt(numRe * numRe + numIm * numIm)
    val den = sqrt(denRe * denRe + denIm * denIm)
    return 20f * log10((num / den).coerceAtLeast(1e-6f))
}

@Composable
fun EqCurveCanvas(
    lowFreq: Float,
    lowGain: Float,
    midFreq: Float,
    midGain: Float,
    midQ: Float,
    highFreq: Float,
    highGain: Float,
    modifier: Modifier = Modifier
) {
    Canvas(modifier) {
        val w = size.width
        val h = size.height
        val dbRange = 18f

        // Yatay ızgara (dB) ve orta hat
        for (line in 0..4) {
            val gy = h * line / 4f
            drawLine(
                color = if (line == 2) BorderColor.copy(alpha = .5f) else BorderColor.copy(alpha = .2f),
                start = Offset(0f, gy),
                end = Offset(w, gy),
                strokeWidth = if (line == 2) 1f else 0.5f
            )
        }
        // Dikey ızgara (log frekans: 100, 1k, 10k)
        for (t in listOf(0.25f, 0.5f, 0.75f)) {
            drawLine(
                color = BorderColor.copy(alpha = .2f),
                start = Offset(w * t, 0f),
                end = Offset(w * t, h),
                strokeWidth = 0.5f
            )
        }

        val low = lowShelf(lowFreq, lowGain)
        val mid = peaking(midFreq, midGain, midQ)
        val high = highShelf(highFreq, highGain)

        val steps = 160
        val path = Path()
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val freq = 20f * 1000f.pow(t) // 20 Hz .. 20 kHz log sweep
            val wgt = 2f * PI.toFloat() * freq / FS
            val db = magDb(low, wgt) + magDb(mid, wgt) + magDb(high, wgt)
            val x = t * w
            val y = h * (0.5f - (db / dbRange) * 0.5f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, NeonCyan.copy(alpha = .9f), style = Stroke(width = 2.2f))
    }
}
