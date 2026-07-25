package com.example.granularreport.data

import android.content.Context
import kotlin.math.PI
import kotlin.math.sin
import kotlin.math.pow

/**
 * Generates built-in factory sample pack (synthesized waveforms).
 * These load automatically on first launch so users can immediately explore
 * the granular engine without importing their own audio files.
 */
object FactorySamplePack {

    private const val PREFS = "app_settings"
    private const val KEY_FACTORY_LOADED = "factory_samples_loaded"

    data class FactorySample(
        val name: String,
        val data: FloatArray,
        val sampleRate: Int
    )

    fun isAlreadyLoaded(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_FACTORY_LOADED, false)

    fun markAsLoaded(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FACTORY_LOADED, true).apply()
    }

    /**
     * Generate 6 factory samples:
     * 1. Warm Pad (rich layered sine harmonics)
     * 2. Texture Noise (filtered noise burst)
     * 3. Pluck String (karplus-strong style)
     * 4. Sub Drone (low sine with slow modulation)
     * 5. Metallic Hit (FM synthesis bell)
     * 6. Vocal Formant (formant-filtered buzz)
     */
    fun generate(): List<FactorySample> {
        val sr = 44100
        return listOf(
            FactorySample("Warm Pad", generateWarmPad(sr), sr),
            FactorySample("Texture Noise", generateTextureNoise(sr), sr),
            FactorySample("Pluck String", generatePluck(sr), sr),
            FactorySample("Sub Drone", generateSubDrone(sr), sr),
            FactorySample("Metallic Hit", generateMetallicHit(sr), sr),
            FactorySample("Vocal Formant", generateVocalFormant(sr), sr)
        )
    }

    private fun generateWarmPad(sr: Int): FloatArray {
        val duration = 3.0 // seconds
        val samples = (sr * duration).toInt()
        val data = FloatArray(samples)
        val freq = 220.0 // A3
        for (i in 0 until samples) {
            val t = i.toDouble() / sr
            val env = if (t < 0.1) t / 0.1 else if (t > 2.5) (3.0 - t) / 0.5 else 1.0
            var sample = 0.0
            // Add harmonics with decreasing amplitude
            for (h in 1..8) {
                val amplitude = 1.0 / h.toDouble()
                sample += amplitude * sin(2.0 * PI * freq * h * t + h * 0.3)
            }
            // Slow chorus-like detune
            sample += 0.3 * sin(2.0 * PI * (freq * 1.003) * t)
            sample += 0.3 * sin(2.0 * PI * (freq * 0.997) * t)
            data[i] = (sample * env * 0.15).toFloat().coerceIn(-1f, 1f)
        }
        return data
    }

    private fun generateTextureNoise(sr: Int): FloatArray {
        val duration = 2.5
        val samples = (sr * duration).toInt()
        val data = FloatArray(samples)
        val random = java.util.Random(42)
        var filtered = 0.0
        val cutoff = 0.15 // Low-pass factor
        for (i in 0 until samples) {
            val t = i.toDouble() / sr
            val env = if (t < 0.01) t / 0.01
            else if (t < 0.5) 1.0
            else (duration - t) / (duration - 0.5)
            val noise = random.nextGaussian()
            filtered = filtered * (1.0 - cutoff) + noise * cutoff
            // Add some grainy bursts
            val burst = if ((i % (sr / 12)) < (sr / 48)) 2.0 else 0.5
            data[i] = (filtered * env * burst * 0.6).toFloat().coerceIn(-1f, 1f)
        }
        return data
    }

    private fun generatePluck(sr: Int): FloatArray {
        val duration = 2.0
        val samples = (sr * duration).toInt()
        val freq = 330.0 // E4
        val delayLen = (sr / freq).toInt()
        val buffer = FloatArray(delayLen) { (Math.random() * 2 - 1).toFloat() * 0.9f }
        val data = FloatArray(samples)
        var writePos = 0
        for (i in 0 until samples) {
            val readPos = (writePos + 1) % delayLen
            val nextPos = (readPos + 1) % delayLen
            // Karplus-Strong averaging filter
            val newVal = (buffer[readPos] + buffer[nextPos]) * 0.499f
            buffer[writePos] = newVal
            data[i] = newVal
            writePos = (writePos + 1) % delayLen
        }
        return data
    }

    private fun generateSubDrone(sr: Int): FloatArray {
        val duration = 4.0
        val samples = (sr * duration).toInt()
        val data = FloatArray(samples)
        val baseFreq = 55.0 // A1
        for (i in 0 until samples) {
            val t = i.toDouble() / sr
            val env = if (t < 0.5) t / 0.5 else if (t > 3.0) (4.0 - t) / 1.0 else 1.0
            // Slow modulation
            val modFreq = baseFreq * (1.0 + 0.005 * sin(2.0 * PI * 0.2 * t))
            val sample = sin(2.0 * PI * modFreq * t) +
                    0.5 * sin(2.0 * PI * modFreq * 2 * t) +
                    0.25 * sin(2.0 * PI * modFreq * 3 * t + sin(2.0 * PI * 0.1 * t) * 0.5)
            data[i] = (sample * env * 0.3).toFloat().coerceIn(-1f, 1f)
        }
        return data
    }

    private fun generateMetallicHit(sr: Int): FloatArray {
        val duration = 2.0
        val samples = (sr * duration).toInt()
        val data = FloatArray(samples)
        val carrier = 440.0
        val modRatio = 7.13 // Inharmonic ratio for metallic tone
        val modIndex = 8.0
        for (i in 0 until samples) {
            val t = i.toDouble() / sr
            val env = Math.exp(-t * 4.0) // Fast decay
            val modFreq = carrier * modRatio
            val modSignal = sin(2.0 * PI * modFreq * t)
            val sample = sin(2.0 * PI * carrier * t + modIndex * modSignal * env)
            data[i] = (sample * env * 0.5).toFloat().coerceIn(-1f, 1f)
        }
        return data
    }

    private fun generateVocalFormant(sr: Int): FloatArray {
        val duration = 3.0
        val samples = (sr * duration).toInt()
        val data = FloatArray(samples)
        val f0 = 110.0 // Fundamental buzz
        // Formant frequencies for "ah" vowel
        val formants = doubleArrayOf(730.0, 1090.0, 2440.0)
        val bandwidths = doubleArrayOf(90.0, 110.0, 170.0)
        for (i in 0 until samples) {
            val t = i.toDouble() / sr
            val env = if (t < 0.2) t / 0.2 else if (t > 2.5) (3.0 - t) / 0.5 else 1.0
            // Generate buzz (pulse train approximation)
            var buzz = 0.0
            for (h in 1..20) {
                buzz += sin(2.0 * PI * f0 * h * t) / h
            }
            // Apply formant emphasis (simplified)
            var sample = 0.0
            for (f in formants.indices) {
                val resonance = sin(2.0 * PI * formants[f] * t)
                val formantEnv = Math.exp(-((t * sr % (sr / f0)) / (sr / bandwidths[f])).pow(2.0))
                sample += buzz * resonance * formantEnv * 0.3
            }
            data[i] = (sample * env * 0.25).toFloat().coerceIn(-1f, 1f)
        }
        return data
    }
}
