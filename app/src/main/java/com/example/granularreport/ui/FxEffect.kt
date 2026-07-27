package com.example.granularreport.ui

import java.util.UUID

// ── Modüler FX Kataloğu ─────────────────────────────────────────────────────
// FL Studio tarzı efekt rafı: 36 efekt tipi, 32 slot, aynı efekt birden fazla
// kez eklenebilir. Enum sırası C++ tarafındaki fxchain::FxTypeId ile birebir
// aynı olmalıdır (ordinal → native tip kimliği).

/** Native motora gönderilebilecek maksimum eşzamanlı efekt sayısı (C++ MAX_SLOTS ile eşit). */
const val FX_MAX_SLOTS = 32

/** Parametre değeri ekranda nasıl biçimlenir. */
enum class FxParamFormat { PERCENT, HZ, MS, DB, RATIO, BITS, TIMES, VOWEL, PAN, RAW }

/**
 * Tek bir efekt parametresinin tanımı.
 * Listedeki sıra native tarafın param index'i ile eşleşir.
 */
data class FxParamSpec(
    val key: String,
    val label: String,
    val min: Float,
    val max: Float,
    val default: Float,
    val format: FxParamFormat
)

enum class FxCategory(val displayName: String) {
    FILTER_EQ("EQ & FILTER"),
    TIME("DELAY & REVERB"),
    MODULATION("MODULATION"),
    DISTORTION("DISTORTION & LO-FI"),
    DYNAMICS("DYNAMICS"),
    UTILITY("STEREO & UTILITY")
}

private fun pct(key: String, label: String, default: Float) =
    FxParamSpec(key, label, 0f, 1f, default, FxParamFormat.PERCENT)

enum class FxType(
    val displayName: String,
    val category: FxCategory,
    val description: String,
    val params: List<FxParamSpec>
) {
    // ── EQ & FİLTRE ─────────────────────────────────────────────────────
    PARAM_EQ("PARAMETRIC EQ", FxCategory.FILTER_EQ, "3-band shelf/peak equalizer", listOf(
        FxParamSpec("lowFreq", "LOW FREQ", 20f, 500f, 120f, FxParamFormat.HZ),
        FxParamSpec("lowGain", "LOW GAIN", -15f, 15f, 0f, FxParamFormat.DB),
        FxParamSpec("midFreq", "MID FREQ", 200f, 8000f, 1000f, FxParamFormat.HZ),
        FxParamSpec("midGain", "MID GAIN", -15f, 15f, 0f, FxParamFormat.DB),
        FxParamSpec("midQ", "MID Q", .3f, 6f, 1f, FxParamFormat.RAW),
        FxParamSpec("highFreq", "HIGH FREQ", 1500f, 18000f, 6000f, FxParamFormat.HZ),
        FxParamSpec("highGain", "HIGH GAIN", -15f, 15f, 0f, FxParamFormat.DB),
        pct("mix", "MIX", 1f)
    )),
    LOWPASS("LOW PASS", FxCategory.FILTER_EQ, "12dB/oct resonant low-pass", listOf(
        FxParamSpec("cutoff", "CUTOFF", 40f, 18000f, 8000f, FxParamFormat.HZ),
        pct("reso", "RESO", .15f),
        pct("mix", "MIX", 1f)
    )),
    HIGHPASS("HIGH PASS", FxCategory.FILTER_EQ, "12dB/oct resonant high-pass", listOf(
        FxParamSpec("cutoff", "CUTOFF", 20f, 12000f, 120f, FxParamFormat.HZ),
        pct("reso", "RESO", .15f),
        pct("mix", "MIX", 1f)
    )),
    BANDPASS("BAND PASS", FxCategory.FILTER_EQ, "Band isolation filter", listOf(
        FxParamSpec("freq", "FREQ", 50f, 12000f, 1200f, FxParamFormat.HZ),
        FxParamSpec("q", "Q", .3f, 8f, 1.5f, FxParamFormat.RAW),
        pct("mix", "MIX", 1f)
    )),
    NOTCH("NOTCH", FxCategory.FILTER_EQ, "Narrow band reject filter", listOf(
        FxParamSpec("freq", "FREQ", 50f, 12000f, 1000f, FxParamFormat.HZ),
        FxParamSpec("q", "Q", .3f, 8f, 2f, FxParamFormat.RAW),
        pct("mix", "MIX", 1f)
    )),
    TILT_EQ("TILT EQ", FxCategory.FILTER_EQ, "One-knob spectral tilt", listOf(
        FxParamSpec("center", "CENTER", 100f, 8000f, 800f, FxParamFormat.HZ),
        FxParamSpec("tilt", "TILT", -12f, 12f, 0f, FxParamFormat.DB),
        pct("mix", "MIX", 1f)
    )),
    COMB_FILTER("COMB FILTER", FxCategory.FILTER_EQ, "Tuned feedback comb resonator", listOf(
        FxParamSpec("freq", "FREQ", 25f, 2000f, 220f, FxParamFormat.HZ),
        FxParamSpec("feedback", "FEEDBACK", 0f, .95f, .7f, FxParamFormat.PERCENT),
        pct("mix", "MIX", .5f)
    )),
    AUTO_WAH("AUTO WAH", FxCategory.FILTER_EQ, "Envelope-following wah filter", listOf(
        pct("sens", "SENS", .6f),
        FxParamSpec("base", "BASE", 100f, 1000f, 250f, FxParamFormat.HZ),
        FxParamSpec("range", "RANGE", 200f, 8000f, 2500f, FxParamFormat.HZ),
        FxParamSpec("reso", "RESO", 0f, .95f, .7f, FxParamFormat.PERCENT),
        pct("mix", "MIX", .7f)
    )),
    FORMANT("FORMANT", FxCategory.FILTER_EQ, "Vowel morphing filter (A-E-I-O-U)", listOf(
        FxParamSpec("vowel", "VOWEL", 0f, 4f, 0f, FxParamFormat.VOWEL),
        pct("reso", "RESO", .5f),
        pct("mix", "MIX", .7f)
    )),

    // ── DELAY & REVERB ──────────────────────────────────────────────────
    DELAY("DELAY", FxCategory.TIME, "Stereo feedback echo", listOf(
        FxParamSpec("time", "TIME", 20f, 2000f, 300f, FxParamFormat.MS),
        FxParamSpec("feedback", "FEEDBACK", 0f, .95f, .45f, FxParamFormat.PERCENT),
        pct("mix", "MIX", .35f)
    )),
    PING_PONG("PING PONG", FxCategory.TIME, "L/R cross-feedback delay", listOf(
        FxParamSpec("time", "TIME", 20f, 2000f, 350f, FxParamFormat.MS),
        FxParamSpec("feedback", "FEEDBACK", 0f, .95f, .5f, FxParamFormat.PERCENT),
        pct("width", "WIDTH", 1f),
        pct("mix", "MIX", .35f)
    )),
    REVERB("REVERB", FxCategory.TIME, "8-comb Schroeder-Moorer hall", listOf(
        FxParamSpec("decay", "DECAY", 0f, .95f, .78f, FxParamFormat.PERCENT),
        pct("damping", "DAMPING", .35f),
        pct("size", "SIZE", .7f),
        FxParamSpec("preDelay", "PRE-DELAY", 0f, 100f, 0f, FxParamFormat.MS),
        FxParamSpec("width", "WIDTH", 0f, 2f, 1f, FxParamFormat.TIMES),
        pct("mix", "MIX", .3f)
    )),
    GATED_REVERB("GATED REVERB", FxCategory.TIME, "80s style gated ambience", listOf(
        FxParamSpec("decay", "DECAY", 0f, .95f, .85f, FxParamFormat.PERCENT),
        pct("damping", "DAMPING", .3f),
        FxParamSpec("hold", "HOLD", 20f, 500f, 120f, FxParamFormat.MS),
        pct("mix", "MIX", .4f)
    )),

    // ── MODÜLASYON ──────────────────────────────────────────────────────
    CHORUS("CHORUS", FxCategory.MODULATION, "Quadrature stereo chorus", listOf(
        FxParamSpec("rate", "RATE", .05f, 5f, .8f, FxParamFormat.HZ),
        FxParamSpec("depth", "DEPTH", 1f, 20f, 6f, FxParamFormat.MS),
        pct("mix", "MIX", .35f)
    )),
    FLANGER("FLANGER", FxCategory.MODULATION, "Jet-sweep feedback flanger", listOf(
        FxParamSpec("rate", "RATE", .05f, 2f, .25f, FxParamFormat.HZ),
        FxParamSpec("depth", "DEPTH", .5f, 8f, 3f, FxParamFormat.MS),
        FxParamSpec("feedback", "FEEDBACK", 0f, .9f, .5f, FxParamFormat.PERCENT),
        pct("mix", "MIX", .5f)
    )),
    PHASER("PHASER", FxCategory.MODULATION, "4-stage allpass phaser", listOf(
        FxParamSpec("rate", "RATE", .05f, 4f, .4f, FxParamFormat.HZ),
        pct("depth", "DEPTH", .8f),
        FxParamSpec("feedback", "FEEDBACK", 0f, .9f, .4f, FxParamFormat.PERCENT),
        pct("mix", "MIX", .7f)
    )),
    VIBRATO("VIBRATO", FxCategory.MODULATION, "True pitch modulation", listOf(
        FxParamSpec("rate", "RATE", .5f, 12f, 5f, FxParamFormat.HZ),
        FxParamSpec("depth", "DEPTH", .1f, 8f, 2f, FxParamFormat.MS)
    )),
    TREMOLO("TREMOLO", FxCategory.MODULATION, "Amplitude modulation, sine-square morph", listOf(
        FxParamSpec("rate", "RATE", .5f, 20f, 5f, FxParamFormat.HZ),
        pct("depth", "DEPTH", .8f),
        pct("shape", "SHAPE", 0f)
    )),
    AUTO_PAN("AUTO PAN", FxCategory.MODULATION, "Equal-power stereo panner LFO", listOf(
        FxParamSpec("rate", "RATE", .05f, 10f, .5f, FxParamFormat.HZ),
        pct("depth", "DEPTH", .8f)
    )),
    RING_MOD("RING MOD", FxCategory.MODULATION, "Carrier multiplication, metallic tones", listOf(
        FxParamSpec("freq", "FREQ", 20f, 4000f, 440f, FxParamFormat.HZ),
        pct("mix", "MIX", .5f)
    )),

    // ── DISTORTION & LO-FI ──────────────────────────────────────────────
    OVERDRIVE("OVERDRIVE", FxCategory.DISTORTION, "Warm tanh soft clipping", listOf(
        FxParamSpec("drive", "DRIVE", 1f, 10f, 3f, FxParamFormat.TIMES),
        FxParamSpec("tone", "TONE", 500f, 12000f, 5000f, FxParamFormat.HZ),
        pct("mix", "MIX", .6f)
    )),
    DISTORTION("DISTORTION", FxCategory.DISTORTION, "Hard asymmetric clipping", listOf(
        FxParamSpec("drive", "DRIVE", 1f, 20f, 5f, FxParamFormat.TIMES),
        FxParamSpec("tone", "TONE", 500f, 12000f, 4500f, FxParamFormat.HZ),
        pct("mix", "MIX", .6f)
    )),
    FUZZ("FUZZ", FxCategory.DISTORTION, "Exponential vintage fuzz", listOf(
        FxParamSpec("drive", "DRIVE", 1f, 20f, 8f, FxParamFormat.TIMES),
        pct("mix", "MIX", .5f)
    )),
    SATURATOR("SATURATOR", FxCategory.DISTORTION, "Subtle tape-style saturation", listOf(
        pct("amount", "AMOUNT", .4f),
        pct("mix", "MIX", .7f)
    )),
    BITCRUSH("BITCRUSHER", FxCategory.DISTORTION, "Bit depth reduction", listOf(
        FxParamSpec("bits", "BITS", 2f, 16f, 8f, FxParamFormat.BITS),
        pct("mix", "MIX", .5f)
    )),
    DECIMATOR("DECIMATOR", FxCategory.DISTORTION, "Sample rate reduction", listOf(
        FxParamSpec("factor", "DOWNSAMPLE", 1f, 50f, 8f, FxParamFormat.TIMES),
        pct("mix", "MIX", .5f)
    )),
    WAVEFOLDER("WAVEFOLDER", FxCategory.DISTORTION, "Sine-fold west coast shaper", listOf(
        pct("amount", "AMOUNT", .4f),
        pct("mix", "MIX", .5f)
    )),
    EXCITER("EXCITER", FxCategory.DISTORTION, "High frequency harmonic enhancer", listOf(
        pct("amount", "AMOUNT", .5f),
        FxParamSpec("freq", "FREQ", 1000f, 12000f, 4000f, FxParamFormat.HZ),
        pct("mix", "MIX", .6f)
    )),
    LOFI("LO-FI", FxCategory.DISTORTION, "Telephone band + crush combo", listOf(
        pct("amount", "AMOUNT", .6f),
        pct("mix", "MIX", .6f)
    )),

    // ── DİNAMİK ─────────────────────────────────────────────────────────
    COMPRESSOR("COMPRESSOR", FxCategory.DYNAMICS, "Feed-forward peak compressor", listOf(
        FxParamSpec("threshold", "THRESHOLD", -48f, 0f, -18f, FxParamFormat.DB),
        FxParamSpec("ratio", "RATIO", 1f, 20f, 4f, FxParamFormat.RATIO),
        FxParamSpec("attack", "ATTACK", .1f, 100f, 10f, FxParamFormat.MS),
        FxParamSpec("release", "RELEASE", 10f, 1000f, 150f, FxParamFormat.MS),
        FxParamSpec("makeup", "MAKEUP", 0f, 24f, 0f, FxParamFormat.DB)
    )),
    LIMITER("LIMITER", FxCategory.DYNAMICS, "Brickwall peak limiter", listOf(
        FxParamSpec("ceiling", "CEILING", -24f, 0f, -1f, FxParamFormat.DB),
        FxParamSpec("release", "RELEASE", 10f, 1000f, 80f, FxParamFormat.MS)
    )),
    GATE("NOISE GATE", FxCategory.DYNAMICS, "Threshold noise gate", listOf(
        FxParamSpec("threshold", "THRESHOLD", -72f, -6f, -40f, FxParamFormat.DB),
        FxParamSpec("attack", "ATTACK", .1f, 50f, 1f, FxParamFormat.MS),
        FxParamSpec("release", "RELEASE", 5f, 1000f, 120f, FxParamFormat.MS)
    )),
    TRANCE_GATE("TRANCE GATE", FxCategory.DYNAMICS, "Rhythmic LFO volume gate", listOf(
        FxParamSpec("rate", "RATE", .5f, 16f, 4f, FxParamFormat.HZ),
        pct("depth", "DEPTH", 1f),
        pct("smooth", "SMOOTH", .3f)
    )),

    // ── STEREO & YARDIMCI ───────────────────────────────────────────────
    STEREO_WIDTH("STEREO WIDTH", FxCategory.UTILITY, "Mid/side width control", listOf(
        FxParamSpec("width", "WIDTH", 0f, 2f, 1.4f, FxParamFormat.TIMES)
    )),
    HAAS("HAAS WIDENER", FxCategory.UTILITY, "Psychoacoustic micro-delay widener", listOf(
        FxParamSpec("delay", "DELAY", 1f, 40f, 15f, FxParamFormat.MS),
        pct("amount", "AMOUNT", .8f)
    )),
    GAIN_PAN("GAIN / PAN", FxCategory.UTILITY, "Utility gain and pan", listOf(
        FxParamSpec("gain", "GAIN", -24f, 24f, 0f, FxParamFormat.DB),
        FxParamSpec("pan", "PAN", -1f, 1f, 0f, FxParamFormat.PAN)
    ));

    /** Parametre anahtarının native param index'i (listedeki sırası). */
    fun paramIndex(key: String): Int = params.indexOfFirst { it.key == key }

    fun defaultParams(): Map<String, Float> = params.associate { it.key to it.default }
}

data class FxEffect(
    val id: String = UUID.randomUUID().toString(),
    val type: FxType,
    val isEnabled: Boolean = false,
    val summary: String = "",
    val params: Map<String, Float> = emptyMap()
)

/** Verilen tipte, varsayılan parametrelerle yeni bir efekt örneği üretir. */
fun newFxEffect(type: FxType, enabled: Boolean = true) = FxEffect(
    type = type,
    isEnabled = enabled,
    summary = type.description,
    params = type.defaultParams()
)

/** Yeni kurulumda rack boş başlar (FL Studio mantığı). */
fun defaultFxEffects(): List<FxEffect> = emptyList()

// ── Legacy Preset Uyumluluğu ────────────────────────────────────────────────
// Eski 5 efektli sistemin tip adlarını ve parametre birimlerini yeni kataloğa
// dönüştürür (eski preset JSON'ları ve paylaşım dosyaları için).

/** Eski/yeni tip adını çözer; bilinmeyen tipler için null döner. */
fun resolveFxTypeOrNull(name: String): FxType? = when (name) {
    "FILTER" -> FxType.LOWPASS
    "EQ" -> FxType.PARAM_EQ
    else -> runCatching { FxType.valueOf(name) }.getOrNull()
}

/**
 * Eski parametre birimlerini yeni spec birimlerine göçürür ve tüm değerleri
 * spec aralığına kırpar. Eksik parametreler varsayılanla tamamlanır.
 */
fun migrateFxParams(rawTypeName: String, type: FxType, raw: Map<String, Float>): Map<String, Float> {
    val migrated = raw.toMutableMap()
    when {
        // Eski FILTER: cutoff 0..1 normalize idi → Hz'e çevir
        rawTypeName == "FILTER" -> migrated["cutoff"]?.let { normalized ->
            if (normalized <= 1f) {
                migrated["cutoff"] = 80f * Math.pow(200.0, normalized.toDouble()).toFloat()
            }
        }
        // Eski DELAY: time saniye idi → ms'e çevir
        type == FxType.DELAY -> migrated["time"]?.let { if (it <= 5f) migrated["time"] = it * 1000f }
        // Eski CHORUS: depth saniye idi → ms'e çevir
        type == FxType.CHORUS -> migrated["depth"]?.let { if (it < .1f) migrated["depth"] = it * 1000f }
    }
    return type.params.associate { spec ->
        spec.key to (migrated[spec.key]?.coerceIn(spec.min, spec.max) ?: spec.default)
    }
}

/** Parametre değerini formatına göre okunur metne çevirir. */
fun formatFxParam(spec: FxParamSpec, value: Float): String = when (spec.format) {
    FxParamFormat.PERCENT -> "${(value * 100).toInt()}%"
    FxParamFormat.HZ -> if (value < 1000f) "${value.toInt()} Hz" else "%.2f kHz".format(value / 1000f)
    FxParamFormat.MS -> if (value < 1000f) "%.1f ms".format(value) else "%.2f s".format(value / 1000f)
    FxParamFormat.DB -> "%+.1f dB".format(value)
    FxParamFormat.RATIO -> "%.1f:1".format(value)
    FxParamFormat.BITS -> "${value.toInt()} bit"
    FxParamFormat.TIMES -> "%.1fx".format(value)
    FxParamFormat.VOWEL -> {
        val vowels = listOf("A", "E", "I", "O", "U")
        val i = value.toInt().coerceIn(0, 3)
        val f = value - i
        if (f < .25f) vowels[i] else if (f > .75f) vowels[i + 1] else "${vowels[i]}→${vowels[i + 1]}"
    }
    FxParamFormat.PAN -> when {
        value < -.02f -> "L${(-value * 100).toInt()}"
        value > .02f -> "R${(value * 100).toInt()}"
        else -> "C"
    }
    FxParamFormat.RAW -> "%.2f".format(value)
}
