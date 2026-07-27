package com.example.granularreport.ui

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import kotlin.math.PI
import kotlin.math.ln
import kotlin.math.sin

/**
 * Spectrum Analyzer doğruluk testleri: grafiğin gerçek sinyalle birebir
 * çalıştığını kanıtlar (doğru bant, doğru seviye, peak-hold davranışı).
 */
class SpectrumAnalyzerTest {

    private val sampleRate = 48000
    private val frameSize = 2048

    @Before
    fun setUp() {
        SpectrumAnalyzer.reset()
    }

    /** Verilen frekansta tam ölçekli (0 dBFS) sinüs penceresi üretir. */
    private fun sineFrame(freq: Float): FloatArray =
        FloatArray(frameSize) { i -> sin(2.0 * PI * freq * i / sampleRate).toFloat() }

    /** Frekansın düşmesi gereken logaritmik bant indeksi. */
    private fun expectedBand(freq: Float): Int {
        val logMin = ln(SpectrumAnalyzer.MIN_FREQ.toDouble())
        val logRange = ln((SpectrumAnalyzer.MAX_FREQ / SpectrumAnalyzer.MIN_FREQ).toDouble())
        return ((ln(freq.toDouble()) - logMin) / logRange * SPECTRUM_BANDS).toInt()
            .coerceIn(0, SPECTRUM_BANDS - 1)
    }

    private fun analyzeSettled(frame: FloatArray): FloatArray {
        var result = FloatArray(SPECTRUM_BANDS)
        repeat(12) { result = SpectrumAnalyzer.analyze(frame, sampleRate) }
        return result
    }

    @Test
    fun `full-scale 1 kHz sine peaks in the correct log band near 0 dBFS`() {
        val bands = analyzeSettled(sineFrame(1000f))
        val maxBand = bands.indices.maxBy { bands[it] }
        val expected = expectedBand(1000f)
        assertTrue(
            "1 kHz tepe bandı $maxBand, beklenen $expected +-1",
            kotlin.math.abs(maxBand - expected) <= 1
        )
        // 0 dBFS sinüs: Hann scalloping kaybıyla bile -2 dB üstünde kalmalı
        assertTrue("Tepe seviyesi çok düşük: ${bands[maxBand]}", bands[maxBand] > 0.95f)
    }

    @Test
    fun `100 Hz and 10 kHz sines land in their own bands`() {
        for (freq in listOf(100f, 10000f)) {
            SpectrumAnalyzer.reset()
            val bands = analyzeSettled(sineFrame(freq))
            val maxBand = bands.indices.maxBy { bands[it] }
            val expected = expectedBand(freq)
            assertTrue(
                "$freq Hz tepe bandı $maxBand, beklenen $expected +-1",
                kotlin.math.abs(maxBand - expected) <= 1
            )
        }
    }

    @Test
    fun `sine energy stays localized - far bands remain near floor`() {
        val bands = analyzeSettled(sineFrame(1000f))
        val expected = expectedBand(1000f)
        for (i in 0 until SPECTRUM_BANDS) {
            if (kotlin.math.abs(i - expected) > 8) {
                assertTrue(
                    "Bant $i sızıntısı çok yüksek: ${bands[i]}",
                    bands[i] < bands[expected] * 0.75f
                )
            }
        }
    }

    @Test
    fun `silence produces empty spectrum`() {
        val bands = analyzeSettled(FloatArray(frameSize))
        for (i in 0 until SPECTRUM_BANDS) {
            assertEquals("Sessizlikte bant $i sıfır olmalı", 0f, bands[i], 1e-3f)
        }
    }

    @Test
    fun `peak-hold keeps the peak after signal drops`() {
        val loud = analyzeSettled(sineFrame(1000f))
        val expected = expectedBand(1000f)
        val heldPeak = SpectrumAnalyzer.peaks()[expected]
        assertTrue("Peak-hold sinyal seviyesini yakalamalı", heldPeak >= loud[expected] - 1e-4f)

        // Sinyal kesildikten birkaç kare sonra çubuk düşer ama tepe asılı kalır
        repeat(10) { SpectrumAnalyzer.analyze(FloatArray(frameSize), sampleRate) }
        val bars = SpectrumAnalyzer.analyze(FloatArray(frameSize), sampleRate)
        val peaks = SpectrumAnalyzer.peaks()
        assertTrue("Çubuk düşmeli", bars[expected] < heldPeak * 0.5f)
        assertTrue("Tepe işareti hold süresince asılı kalmalı", peaks[expected] > heldPeak * 0.9f)
    }

    @Test
    fun `reset clears bars and peaks`() {
        analyzeSettled(sineFrame(1000f))
        SpectrumAnalyzer.reset()
        val bars = SpectrumAnalyzer.analyze(FloatArray(frameSize), sampleRate)
        val peaks = SpectrumAnalyzer.peaks()
        for (i in 0 until SPECTRUM_BANDS) {
            assertEquals(0f, bars[i], 1e-6f)
            assertEquals(0f, peaks[i], 1e-6f)
        }
    }

    @Test
    fun `band center frequencies cover 20 Hz to 20 kHz monotonically`() {
        var prev = 0f
        for (band in 0 until SPECTRUM_BANDS) {
            val center = SpectrumAnalyzer.bandCenterHz(band)
            assertTrue("Merkez frekans artan olmalı", center > prev)
            assertTrue(center > SpectrumAnalyzer.MIN_FREQ * 0.99f)
            assertTrue(center < SpectrumAnalyzer.MAX_FREQ * 1.01f)
            prev = center
        }
    }
}
