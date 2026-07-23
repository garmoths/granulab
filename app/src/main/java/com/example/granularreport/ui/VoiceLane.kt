package com.example.granularreport.ui

data class VoiceLane(
    val index: Int,
    val label: String,
    val isEnabled: Boolean = true,
    val level: Float = 1f,
    val pan: Float = 0f,
    val pitch: Float = 0f,
    val grainSpread: Float = 1f,
    val sampleIndex: Int = 1,
    val sampleMin: Int = 1,
    val sampleMax: Int = 64,
    val sampleRandomEnabled: Boolean = true,
    val sampleLocked: Boolean = false
)

fun defaultVoiceLanes(): List<VoiceLane> = listOf(
    VoiceLane(index = 1, label = "VOICE 1", isEnabled = true,  pan = 0f, pitch = 0f, grainSpread = 1f),
    VoiceLane(index = 2, label = "VOICE 2", isEnabled = false, pan = 0f, pitch = 0f, grainSpread = 1f),
    VoiceLane(index = 3, label = "VOICE 3", isEnabled = false, pan = 0f, pitch = 0f, grainSpread = 1f),
    VoiceLane(index = 4, label = "VOICE 4", isEnabled = false, pan = 0f, pitch = 0f, grainSpread = 1f)
)