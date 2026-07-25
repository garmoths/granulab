package com.example.granularreport.ui

/** A real grain snapshot published by the native audio callback. */
data class GrainState(
    val id: Int,
    val currentXFraction: Float,
    val progress: Float,
    val envelope: Float,
    val windowType: Int = 0,
    val baseIncrement: Float = 1.0f,
    val laneIndex: Int = 0,
    val durationFraction: Float = 0.5f  // Relative grain width (0..1)
) {
    val opacity: Float
        get() {
            val env = envelope.coerceIn(0f, 1f)
            // Spawn fade-in (0..5% progress) and death fade-out (95..100%)
            val lifeFade = when {
                progress < 0.05f -> progress / 0.05f
                progress > 0.95f -> (1f - progress) / 0.05f
                else -> 1f
            }
            return (0.15f + env * 0.85f) * lifeFade.coerceIn(0f, 1f)
        }

    /** Pitch indicator: <1 = pitch down, ~1 = unity, >1 = pitch up */
    val pitchRatio: Float
        get() = kotlin.math.abs(baseIncrement)

    /** True if this grain plays in reverse */
    val isReverse: Boolean
        get() = baseIncrement < 0f
}
