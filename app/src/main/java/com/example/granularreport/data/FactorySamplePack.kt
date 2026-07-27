package com.example.granularreport.data

import android.content.Context
import kotlin.math.PI
import kotlin.math.sin

/**
 * Built-in factory sample pack.
 *
 * Gerçek, birbirinden farklı karakterde CC0 lisanslı sesler APK asset'i olarak
 * gömülüdür (kaynak: Sonic Pi sample kütüphanesi, public domain / CC0):
 *  - Warm Choir   : koro pad'i
 *  - Soft Piano   : yumuşak piyano akoru
 *  - Guitar Em9   : akustik gitar arpeji (~10 sn)
 *  - Dark Drone   : karanlık ambient drone
 *  - Amen Break   : klasik davul break'i
 *  - Glass Hum    : cam rezonans dokusu (~10 sn)
 *
 * Asset decode edilemezse (bozuk APK vb.) sentezlenmiş yedek ses üretilir,
 * böylece ilk açılış asla boş kalmaz.
 */
object FactorySamplePack {

    private const val PREFS = "app_settings"
    private const val KEY_FACTORY_LOADED = "factory_samples_loaded"

    data class FactorySample(
        val name: String,
        val data: FloatArray,
        val sampleRate: Int
    )

    /** Asset dosyası → kullanıcıya görünen isim eşlemesi. */
    private val ASSET_SAMPLES = listOf(
        "factory/warm_choir.flac" to "Warm Choir",
        "factory/soft_piano.flac" to "Soft Piano",
        "factory/guitar_em9.flac" to "Guitar Em9",
        "factory/dark_drone.flac" to "Dark Drone",
        "factory/amen_break.flac" to "Amen Break",
        "factory/glass_hum.flac" to "Glass Hum"
    )

    fun isAlreadyLoaded(context: Context): Boolean =
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .getBoolean(KEY_FACTORY_LOADED, false)

    fun markAsLoaded(context: Context) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            .edit().putBoolean(KEY_FACTORY_LOADED, true).apply()
    }

    /**
     * APK içindeki gerçek sample'ları decode eder. Her dosya bağımsız olarak
     * denenir; başarısız olanlar atlanır. Hiçbiri açılamazsa sentezlenmiş
     * yedek ses listesi döner.
     */
    suspend fun load(context: Context): List<FactorySample> {
        val samples = mutableListOf<FactorySample>()
        for ((assetPath, displayName) in ASSET_SAMPLES) {
            val decoded = AudioDecoder.decodeAssetToFloatArray(context, assetPath)
            if (decoded != null && decoded.first.isNotEmpty()) {
                samples.add(FactorySample(displayName, decoded.first, decoded.second))
            }
        }
        if (samples.isEmpty()) {
            // Yedek: en azından bir pad sesi üret ki uygulama boş kalmasın
            samples.add(FactorySample("Warm Pad", generateFallbackPad(44100), 44100))
        }
        return samples
    }

    /** Asset'ler açılamazsa kullanılan sentezlenmiş yedek pad. */
    private fun generateFallbackPad(sr: Int): FloatArray {
        val duration = 3.0
        val samples = (sr * duration).toInt()
        val data = FloatArray(samples)
        val freq = 220.0
        for (i in 0 until samples) {
            val t = i.toDouble() / sr
            val env = if (t < 0.1) t / 0.1 else if (t > 2.5) (3.0 - t) / 0.5 else 1.0
            var sample = 0.0
            for (h in 1..8) {
                sample += (1.0 / h) * sin(2.0 * PI * freq * h * t + h * 0.3)
            }
            sample += 0.3 * sin(2.0 * PI * (freq * 1.003) * t)
            sample += 0.3 * sin(2.0 * PI * (freq * 0.997) * t)
            data[i] = (sample * env * 0.15).toFloat().coerceIn(-1f, 1f)
        }
        return data
    }
}
