package com.example.granularreport.ui

/** A real grain snapshot published by the native audio callback. */
data class GrainState(
    val id: Int,
    val currentXFraction: Float,
    val progress: Float,
    val envelope: Float
) {
    val opacity: Float
        get() = 0.2f + envelope.coerceIn(0f, 1f) * 0.8f
}
