package com.example.granularreport.ui.components

import androidx.compose.foundation.Canvas
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.foundation.gestures.detectDragGestures
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.NeonCyan
import com.example.granularreport.ui.theme.NeonCyanBright
import com.example.granularreport.ui.theme.NeonPink
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

// Frekans yanıt eğrisi — C++ motorundaki RBJ biquad katsayılarını birebir
// yansıtır, böylece çizilen eğri kullanıcının duyduğu EQ ile eşleşir.
private const val MIN_FREQ = 20f
private const val MAX_FREQ = 20000f
private const val MAX_GAIN = 15f

private enum class EqBand { LOW, MID, HIGH }

private fun freqToUnit(freq: Float): Float =
    (ln(freq.coerceIn(MIN_FREQ, MAX_FREQ) / MIN_FREQ) / ln(MAX_FREQ / MIN_FREQ)).coerceIn(0f, 1f)

private fun unitToFreq(unit: Float): Float =
    MIN_FREQ * (MAX_FREQ / MIN_FREQ).pow(unit.coerceIn(0f, 1f))

private fun gainToUnit(gain: Float): Float =
    (0.5f - gain.coerceIn(-MAX_GAIN, MAX_GAIN) / (MAX_GAIN * 2f)).coerceIn(0f, 1f)

private data class Biq(val b0: Float, val b1: Float, val b2: Float, val a1: Float, val a2: Float)

private fun lowShelf(f0: Float, dbGain: Float, sampleRate: Float): Biq {
    val fs = sampleRate.coerceAtLeast(8000f)
    val a = 10f.pow(dbGain / 40f)
    val w0 = 2f * PI.toFloat() * f0.coerceIn(10f, fs * 0.49f) / fs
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

private fun highShelf(f0: Float, dbGain: Float, sampleRate: Float): Biq {
    val fs = sampleRate.coerceAtLeast(8000f)
    val a = 10f.pow(dbGain / 40f)
    val w0 = 2f * PI.toFloat() * f0.coerceIn(10f, fs * 0.49f) / fs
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

private fun peaking(f0: Float, dbGain: Float, q: Float, sampleRate: Float): Biq {
    val fs = sampleRate.coerceAtLeast(8000f)
    val a = 10f.pow(dbGain / 40f)
    val w0 = 2f * PI.toFloat() * f0.coerceIn(10f, fs * 0.49f) / fs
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
    modifier: Modifier = Modifier,
    sampleRate: Int = 48000,
    spectrum: FloatArray = FloatArray(0),
    spectrumPeaks: FloatArray = FloatArray(0),
    analyzerActive: Boolean = false,
    onParametersChange: (String, Float, String, Float) -> Unit = { _, _, _, _ -> }
) {
    val currentLowFreq by rememberUpdatedState(lowFreq)
    val currentLowGain by rememberUpdatedState(lowGain)
    val currentMidFreq by rememberUpdatedState(midFreq)
    val currentMidGain by rememberUpdatedState(midGain)
    val currentHighFreq by rememberUpdatedState(highFreq)
    val currentHighGain by rememberUpdatedState(highGain)
    val currentOnParametersChange by rememberUpdatedState(onParametersChange)

    Canvas(
        modifier.pointerInput(Unit) {
            var selectedBand: EqBand? = null
            detectDragGestures(
                onDragStart = { position ->
                    val nodes = listOf(
                        EqBand.LOW to Offset(
                            freqToUnit(currentLowFreq) * size.width,
                            gainToUnit(currentLowGain) * size.height
                        ),
                        EqBand.MID to Offset(
                            freqToUnit(currentMidFreq) * size.width,
                            gainToUnit(currentMidGain) * size.height
                        ),
                        EqBand.HIGH to Offset(
                            freqToUnit(currentHighFreq) * size.width,
                            gainToUnit(currentHighGain) * size.height
                        )
                    )
                    selectedBand = nodes.minByOrNull { (_, node) ->
                        val dx = position.x - node.x
                        val dy = position.y - node.y
                        dx * dx + dy * dy
                    }?.first
                },
                onDragEnd = { selectedBand = null },
                onDragCancel = { selectedBand = null }
            ) { change, _ ->
                val band = selectedBand ?: return@detectDragGestures
                val frequency = unitToFreq(change.position.x / size.width.coerceAtLeast(1))
                val gain = ((0.5f - change.position.y / size.height.coerceAtLeast(1)) * MAX_GAIN * 2f)
                    .coerceIn(-MAX_GAIN, MAX_GAIN)
                when (band) {
                    EqBand.LOW -> currentOnParametersChange(
                        "lowFreq", frequency.coerceIn(20f, 500f), "lowGain", gain
                    )
                    EqBand.MID -> currentOnParametersChange(
                        "midFreq", frequency.coerceIn(200f, 8000f), "midGain", gain
                    )
                    EqBand.HIGH -> currentOnParametersChange(
                        "highFreq", frequency.coerceIn(1500f, 18000f), "highGain", gain
                    )
                }
                change.consume()
            }
        }
    ) {
        val w = size.width
        val h = size.height
        val dbRange = 18f

        // Analyzer önce çizilir; EQ ızgarası, eğrisi ve dokunma noktaları üstünde kalır.
        val bars = spectrum.size.coerceAtLeast(1)
        val gap = 1.5f
        val barWidth = ((w - gap * (bars - 1)) / bars).coerceAtLeast(1f)
        repeat(bars) { index ->
            val energy = spectrum.getOrElse(index) { 0f }.coerceIn(0f, 1f)
            if (energy > .004f) {
                val x = index * (barWidth + gap) + barWidth / 2f
                val color = when {
                    !analyzerActive -> BorderColor.copy(alpha = .16f)
                    energy > .86f -> NeonPink.copy(alpha = .38f)
                    else -> NeonCyan.copy(alpha = .10f + energy * .30f)
                }
                drawLine(color, Offset(x, h), Offset(x, h * (1f - energy)), barWidth)
            }
            val peak = spectrumPeaks.getOrElse(index) { 0f }.coerceIn(0f, 1f)
            if (peak > .012f) {
                val x0 = index * (barWidth + gap)
                val y = h * (1f - peak)
                drawLine(
                    if (analyzerActive) NeonCyanBright.copy(alpha = .38f) else BorderColor.copy(alpha = .18f),
                    Offset(x0, y),
                    Offset(x0 + barWidth, y),
                    1.2f
                )
            }
        }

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

        val fs = sampleRate.coerceAtLeast(8000).toFloat()
        val low = lowShelf(lowFreq, lowGain, fs)
        val mid = peaking(midFreq, midGain, midQ, fs)
        val high = highShelf(highFreq, highGain, fs)

        val steps = 160
        val path = Path()
        for (i in 0..steps) {
            val t = i / steps.toFloat()
            val freq = 20f * 1000f.pow(t) // 20 Hz .. 20 kHz log sweep
            val wgt = 2f * PI.toFloat() * freq / fs
            val db = magDb(low, wgt) + magDb(mid, wgt) + magDb(high, wgt)
            val x = t * w
            val y = h * (0.5f - (db / dbRange) * 0.5f)
            if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
        }
        drawPath(path, NeonCyan.copy(alpha = .9f), style = Stroke(width = 2.2f))

        val nodes = listOf(
            Triple(lowFreq, lowGain, Color(0xFFFFC66B)),
            Triple(midFreq, midGain, NeonCyanBright),
            Triple(highFreq, highGain, NeonPink)
        )
        nodes.forEach { (frequency, gain, color) ->
            val center = Offset(freqToUnit(frequency) * w, gainToUnit(gain) * h)
            drawCircle(Color.Black.copy(alpha = .65f), radius = 10f, center = center)
            drawCircle(color.copy(alpha = .95f), radius = 7f, center = center)
            drawCircle(color.copy(alpha = .85f), radius = 11f, center = center, style = Stroke(width = 1.5f))
        }
    }
}
