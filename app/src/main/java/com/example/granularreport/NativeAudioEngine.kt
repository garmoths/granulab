package com.example.granularreport

/**
 * Kotlin tarafında C++ ses motoruna JNI üzerinden erişim sağlar.
 */
object NativeAudioEngine {

    init {
        try {
            System.loadLibrary("granular-engine")
        } catch (e: UnsatisfiedLinkError) {
            // JVM test ortamında NDK library'si olmadığı için hatayı yoksayıyoruz.
        }
    }

    @JvmStatic
    external fun startEngineNative(): Boolean
    
    fun startEngine(): Boolean {
        return try {
            startEngineNative()
        } catch (e: UnsatisfiedLinkError) { false }
    }

    @JvmStatic
    external fun stopEngineNative()
    
    fun stopEngine() {
        try {
            stopEngineNative()
        } catch (e: UnsatisfiedLinkError) {}
    }

    @JvmStatic
    external fun loadAudioDataToBankNative(slotIndex: Int, data: FloatArray, sampleRate: Int)
    
    fun loadAudioDataToBank(slotIndex: Int, data: FloatArray, sampleRate: Int) {
        try {
            loadAudioDataToBankNative(slotIndex, data, sampleRate)
        } catch (e: UnsatisfiedLinkError) {}
    }
    
    @JvmStatic
    external fun setVoiceLaneNative(
        laneIndex: Int,
        enabled: Boolean,
        sampleIndex: Int,
        level: Float,
        pan: Float,
        pitch: Float,
        grainSpread: Float
    )
    
    fun setVoiceLane(
        laneIndex: Int,
        enabled: Boolean,
        sampleIndex: Int,
        level: Float,
        pan: Float,
        pitch: Float,
        grainSpread: Float
    ) {
        try {
            setVoiceLaneNative(laneIndex, enabled, sampleIndex, level, pan, pitch, grainSpread)
        } catch (e: UnsatisfiedLinkError) {}
    }

    /**
     * Granüler parametre günceller (thread-safe, atomik).
     *
     * ID → Parametre:
     *  0 = GrainSize (ms)
     *  1 = Density (Hz)
     *  2 = Position (0-100 %)
     *  3 = Pitch (semitones, ±24)
     *  4 = Randomization (0-100 %)
     *  5 = Pan (-1.0 .. +1.0)
     *  6 = WaveSpacing (-300 .. 300 %)
     *  7 = LFO Depth (0.0 .. 1.0)
     *  8 = LFO Speed (Hz, 0.01 .. 10)
     *  9 = Volume (0.0 .. 1.0)
     * 10 = Spray (0-100 %)
     * 11 = Attack (ms)
     * 12 = Release (ms)
     */
    @JvmStatic
    external fun setParameterNative(paramId: Int, value: Float)

    fun setParameter(paramId: Int, value: Float) {
        try {
            setParameterNative(paramId, value)
        } catch (e: UnsatisfiedLinkError) {}
    }

    /**
     * Efekt durumunu (aç/kapat) günceller.
     * 0=Filter  1=Delay  2=Reverb  3=Chorus
     */
    @JvmStatic
    external fun setFxEnabledNative(fxId: Int, enabled: Boolean)

    fun setFxEnabled(fxId: Int, enabled: Boolean) {
        try {
            setFxEnabledNative(fxId, enabled)
        } catch (e: UnsatisfiedLinkError) {}
    }

    // ── Ses Kaydetme (Bounce) ─────────────────────────────────────────────
    @JvmStatic
    external fun startRecordingNative(filePath: String): Boolean

    fun startRecording(filePath: String): Boolean {
        return try {
            startRecordingNative(filePath)
        } catch (e: UnsatisfiedLinkError) { false }
    }

    @JvmStatic
    external fun stopRecordingNative()

    fun stopRecording() {
        try {
            stopRecordingNative()
        } catch (e: UnsatisfiedLinkError) {}
    }

    @JvmStatic
    external fun getActiveGrainsNative(): FloatArray

    fun getActiveGrains(): FloatArray = try {
        getActiveGrainsNative()
    } catch (e: UnsatisfiedLinkError) {
        FloatArray(0)
    }

    // ── Parametre ID sabitleri ────────────────────────────────────────────
    const val PARAM_GRAIN_SIZE    = 0
    const val PARAM_DENSITY       = 1
    const val PARAM_POSITION      = 2
    const val PARAM_PITCH         = 3
    const val PARAM_RANDOMIZATION = 4
    const val PARAM_PAN           = 5
    const val PARAM_WAVE_SPACING  = 6
    const val PARAM_LFO_DEPTH     = 7
    const val PARAM_LFO_SPEED     = 8
    const val PARAM_VOLUME        = 9
    const val PARAM_SPRAY         = 10
    const val PARAM_ATTACK        = 11
    const val PARAM_RELEASE       = 12
    const val PARAM_WAVEGUIDE_RES = 13
    const val PARAM_PLAYHEADS     = 14
    const val PARAM_LFO_TARGET    = 15
    const val PARAM_GRANULAR_MODE = 16
    const val PARAM_START_POS_STATIC = 17
    const val PARAM_MAX_GRAINS    = 18
    const val PARAM_FILTER_CUTOFF = 19
    const val PARAM_DELAY_TIME = 20
    const val PARAM_DELAY_FEEDBACK = 21
    const val PARAM_REVERB_DECAY = 22
    const val PARAM_CHORUS_RATE = 23
    const val PARAM_CHORUS_DEPTH = 24
    const val PARAM_RANDOM_DISTRIBUTION = 25
    const val PARAM_GRAIN_WINDOW = 26
    const val PARAM_REVERSE_PROBABILITY = 27
    const val PARAM_STEREO_SPREAD = 28
    const val PARAM_FILTER_MIX = 29
    const val PARAM_DELAY_MIX = 30
    const val PARAM_REVERB_MIX = 31
    const val PARAM_CHORUS_MIX = 32
}
