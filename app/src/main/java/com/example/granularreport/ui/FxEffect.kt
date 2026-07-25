package com.example.granularreport.ui

import java.util.UUID

enum class FxType(val displayName: String, val defaultSummary: String) {
    FILTER("FILTER", "Low Pass"),
    DELAY("DELAY", "Echo"),
    REVERB("REVERB", "Hall"),
    CHORUS("CHORUS", "Stereo"),
    EQ("EQ", "Parametric")
}

data class FxEffect(
    val id: String = UUID.randomUUID().toString(),
    val type: FxType,
    val isEnabled: Boolean = false,
    val summary: String = "",
    val params: Map<String, Float> = emptyMap()
)

fun defaultFxEffects() = listOf(
    FxEffect(type = FxType.EQ, summary = "Parametric", params = mapOf(
        "lowFreq" to 120f, "lowGain" to 0f,
        "midFreq" to 1000f, "midGain" to 0f, "midQ" to 1f,
        "highFreq" to 6000f, "highGain" to 0f,
        "mix" to 1f
    )),
    FxEffect(type = FxType.FILTER, summary = "Low Pass", params = mapOf("cutoff" to .65f, "reso" to .15f, "mix" to 1f)),
    FxEffect(type = FxType.DELAY, summary = "Echo", params = mapOf("time" to .30f, "feedback" to .45f, "mix" to .35f)),
    FxEffect(type = FxType.REVERB, summary = "Hall", params = mapOf("decay" to .78f, "damping" to .35f, "mix" to .3f)),
    FxEffect(type = FxType.CHORUS, summary = "Stereo", params = mapOf("rate" to 1f, "depth" to .005f, "mix" to .3f))
)
