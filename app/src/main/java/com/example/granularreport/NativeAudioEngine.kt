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

    @JvmStatic
    external fun setVoiceLaneSamplePolicyNative(
        laneIndex: Int,
        sampleMin: Int,
        sampleMax: Int,
        randomEnabled: Boolean,
        locked: Boolean
    )

    fun setVoiceLaneSamplePolicy(
        laneIndex: Int,
        sampleMin: Int,
        sampleMax: Int,
        randomEnabled: Boolean,
        locked: Boolean
    ) {
        try {
            setVoiceLaneSamplePolicyNative(laneIndex, sampleMin, sampleMax, randomEnabled, locked)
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

    // ── Modüler FX Zinciri (slot tabanlı, FL Studio tarzı) ────────────────
    /**
     * Bir FX slotuna efekt atar. type = FxType.ordinal, -1 = slot boş.
     */
    @JvmStatic
    external fun setFxSlotNative(slot: Int, type: Int, enabled: Boolean)

    fun setFxSlot(slot: Int, type: Int, enabled: Boolean) {
        try {
            setFxSlotNative(slot, type, enabled)
        } catch (e: UnsatisfiedLinkError) {}
    }

    /**
     * Slot parametresini günceller; paramIndex = FxType.params listesindeki sıra.
     */
    @JvmStatic
    external fun setFxSlotParamNative(slot: Int, paramIndex: Int, value: Float)

    fun setFxSlotParam(slot: Int, paramIndex: Int, value: Float) {
        try {
            setFxSlotParamNative(slot, paramIndex, value)
        } catch (e: UnsatisfiedLinkError) {}
    }

    @JvmStatic
    external fun getOutputSampleRateNative(): Int

    fun getOutputSampleRate(): Int = try {
        getOutputSampleRateNative()
    } catch (e: UnsatisfiedLinkError) { 48000 }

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

    @JvmStatic
    external fun getOutputAnalysisNative(): FloatArray

    // Custom Window Envelope
    @JvmStatic
    external fun setCustomWindowPointNative(index: Int, x: Float, y: Float)

    @JvmStatic
    external fun setCustomWindowPointCountNative(count: Int)

    @JvmStatic
    external fun rebuildCustomWindowNative()

    @JvmStatic
    external fun setCustomWindowCurveTypeNative(index: Int, curveType: Int)

    fun setCustomWindowPoint(index: Int, x: Float, y: Float) {
        try { setCustomWindowPointNative(index, x, y) } catch (_: UnsatisfiedLinkError) {}
    }

    fun setCustomWindowPointCount(count: Int) {
        try { setCustomWindowPointCountNative(count) } catch (_: UnsatisfiedLinkError) {}
    }

    fun rebuildCustomWindow() {
        try { rebuildCustomWindowNative() } catch (_: UnsatisfiedLinkError) {}
    }

    fun setCustomWindowCurveType(index: Int, curveType: Int) {
        try { setCustomWindowCurveTypeNative(index, curveType) } catch (_: UnsatisfiedLinkError) {}
    }

    fun getOutputAnalysis(): FloatArray = try {
        getOutputAnalysisNative()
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
    const val PARAM_PITCH_ENV_AMOUNT = 33
    const val PARAM_PITCH_ENV_DECAY_MS = 34
    const val PARAM_BPM = 35
    const val PARAM_TEMPO_SYNC = 36
    const val PARAM_TEMPO_SUBDIVISION = 37

    // Parametrik EQ (3-band) + Filter rezonans + Reverb damping
    const val PARAM_EQ_LOW_FREQ = 38
    const val PARAM_EQ_LOW_GAIN = 39
    const val PARAM_EQ_MID_FREQ = 40
    const val PARAM_EQ_MID_GAIN = 41
    const val PARAM_EQ_MID_Q = 42
    const val PARAM_EQ_HIGH_FREQ = 43
    const val PARAM_EQ_HIGH_GAIN = 44
    const val PARAM_EQ_MIX = 45
    const val PARAM_FILTER_RESO = 46
    const val PARAM_REVERB_DAMPING = 47

    // Professional Audio Engine Upgrade: Humanize / Swing / Jitter / Reverb params
    const val PARAM_TEMPO_HUMANIZE = 48
    const val PARAM_TEMPO_SWING = 49
    const val PARAM_DURATION_JITTER = 50
    const val PARAM_REVERB_SIZE = 51
    const val PARAM_REVERB_PRE_DELAY = 52
    const val PARAM_REVERB_WIDTH = 53
    const val PARAM_END_POS_STATIC = 54
}
