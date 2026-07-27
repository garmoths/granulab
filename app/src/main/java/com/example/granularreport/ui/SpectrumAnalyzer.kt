package com.example.granularreport.ui

import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

// ── Spectrum Analyzer Çekirdeği ─────────────────────────────────────────────
// Motor çıkışının 2048 örneklik son penceresini gerçek zamanlı FFT ile analiz
// eder ve 20 Hz – 20 kHz arası logaritmik frekans bantlarına indirger.
// Yalnızca analiz eder; sinyali değiştirmez.

/** UI'da çizilen logaritmik bant sayısı. */
const val SPECTRUM_BANDS = 64

/** dB ekseni alt sınırı (0 dBFS tepe kabulüyle). */
const val SPECTRUM_FLOOR_DB = -84f

object SpectrumAnalyzer {

    const val MIN_FREQ = 20f
    const val MAX_FREQ = 20000f

    private var fftSize = 0
    private var window = FloatArray(0)
    private var real = FloatArray(0)
    private var imag = FloatArray(0)
    private var cosTable = FloatArray(0)
    private var sinTable = FloatArray(0)
    private var bitRev = IntArray(0)

    // Zamana göre yumuşatılmış bant değerleri (peak-hold benzeri düşüş).
    private val smoothed = FloatArray(SPECTRUM_BANDS)

    // Profesyonel peak-hold: tepe işareti bir süre asılı kalır, sonra süzülür.
    private val peakHold = FloatArray(SPECTRUM_BANDS)
    private val peakAge = IntArray(SPECTRUM_BANDS)
    private const val PEAK_HOLD_FRAMES = 45   // ~0.75 sn @ 60 fps
    private const val PEAK_FALL = 0.012f      // hold sonrası kare başına düşüş

    /** FFT tablolarını pencere boyutuna göre (yalnızca değişince) kurar. */
    private fun ensureTables(size: Int) {
        if (size == fftSize) return
        fftSize = size
        window = FloatArray(size) { i ->
            (.5 - .5 * cos(2.0 * PI * i / (size - 1))).toFloat()
        }
        real = FloatArray(size)
        imag = FloatArray(size)
        cosTable = FloatArray(size / 2) { i -> cos(2.0 * PI * i / size).toFloat() }
        sinTable = FloatArray(size / 2) { i -> sin(2.0 * PI * i / size).toFloat() }
        bitRev = IntArray(size)
        val bits = Integer.numberOfTrailingZeros(size)
        for (i in 0 until size) {
            bitRev[i] = Integer.reverse(i) ushr (32 - bits)
        }
    }

    /**
     * Ses penceresinden normalize bant genlikleri üretir (0..1, dB ölçekli).
     * Dönen dizi [SPECTRUM_BANDS] uzunluğundadır; 0 = 20 Hz, son = 20 kHz.
     * Frame boyutu 2'nin kuvveti değilse en yakın alt kuvvete kırpılır.
     */
    fun analyze(frame: FloatArray, sampleRate: Int): FloatArray {
        if (frame.size < 64) return smoothed.copyOf()
        val size = Integer.highestOneBit(frame.size)
        ensureTables(size)

        for (i in 0 until size) {
            real[i] = frame[i] * window[i]
            imag[i] = 0f
        }
        fftInPlace(size)

        // Bin genliklerini logaritmik bantlara topla (bant içi tepe değeri).
        val fs = sampleRate.coerceAtLeast(8000).toFloat()
        val maxBin = size / 2 - 1
        val out = FloatArray(SPECTRUM_BANDS)
        // Hann penceresi tutarlı kazanç telafisi (0.5) dahil normalizasyon
        val norm = 4f / size
        val logMin = ln(MIN_FREQ.toDouble())
        val logRange = ln((MAX_FREQ / MIN_FREQ).toDouble())
        for (band in 0 until SPECTRUM_BANDS) {
            val f0 = kotlin.math.exp(logMin + logRange * band / SPECTRUM_BANDS).toFloat()
            val f1 = kotlin.math.exp(logMin + logRange * (band + 1) / SPECTRUM_BANDS).toFloat()
            var b0 = (f0 / fs * size).toInt().coerceIn(1, maxBin)
            var b1 = (f1 / fs * size).toInt().coerceIn(1, maxBin)
            if (b1 < b0) { val t = b0; b0 = b1; b1 = t }
            var peak = 0f
            for (bin in b0..b1) {
                val m = sqrt(real[bin] * real[bin] + imag[bin] * imag[bin]) * norm
                if (m > peak) peak = m
            }
            val db = 20f * log10(peak.coerceAtLeast(1e-9f))
            out[band] = ((db - SPECTRUM_FLOOR_DB) / -SPECTRUM_FLOOR_DB).coerceIn(0f, 1f)
        }

        // Yükselişte hızlı, düşüşte yavaş (ballistics) — titremeyi azaltır.
        for (i in 0 until SPECTRUM_BANDS) {
            smoothed[i] = if (out[i] > smoothed[i]) {
                smoothed[i] + (out[i] - smoothed[i]) * .7f
            } else {
                smoothed[i] + (out[i] - smoothed[i]) * .18f
            }
            // Peak-hold: yeni tepe anında yakalanır, süre dolunca süzülerek iner.
            if (out[i] >= peakHold[i]) {
                peakHold[i] = out[i]
                peakAge[i] = 0
            } else if (++peakAge[i] > PEAK_HOLD_FRAMES) {
                peakHold[i] = (peakHold[i] - PEAK_FALL).coerceAtLeast(smoothed[i])
            }
        }
        return smoothed.copyOf()
    }

    /** Son peak-hold değerleri (0..1); UI bunlarla tepe işaretlerini çizer. */
    fun peaks(): FloatArray = peakHold.copyOf()

    /** Oynatma durunca çağrılır: bantlar ve tepe işaretleri sıfırlanır. */
    fun reset() {
        smoothed.fill(0f)
        peakHold.fill(0f)
        peakAge.fill(0)
    }

    /** Yerinde yinelemeli radix-2 Cooley-Tukey FFT. */
    private fun fftInPlace(size: Int) {
        for (i in 0 until size) {
            val j = bitRev[i]
            if (j > i) {
                var t = real[i]; real[i] = real[j]; real[j] = t
                t = imag[i]; imag[i] = imag[j]; imag[j] = t
            }
        }
        var len = 2
        while (len <= size) {
            val half = len / 2
            val step = size / len
            var i = 0
            while (i < size) {
                var k = 0
                for (j in i until i + half) {
                    val wr = cosTable[k]
                    val wi = -sinTable[k]
                    val xr = real[j + half] * wr - imag[j + half] * wi
                    val xi = real[j + half] * wi + imag[j + half] * wr
                    real[j + half] = real[j] - xr
                    imag[j + half] = imag[j] - xi
                    real[j] += xr
                    imag[j] += xi
                    k += step
                }
                i += len
            }
            len = len shl 1
        }
    }

    /** Bant merkez frekansı (etiketler için). */
    fun bandCenterHz(band: Int): Float {
        val logMin = ln(MIN_FREQ.toDouble())
        val logRange = ln((MAX_FREQ / MIN_FREQ).toDouble())
        return kotlin.math.exp(logMin + logRange * (band + .5) / SPECTRUM_BANDS).toFloat()
    }
}
