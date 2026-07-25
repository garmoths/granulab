package com.example.granularreport.ui

import com.example.granularreport.ui.components.EnvelopePoint

data class SynthPreset(
    val sourceName: String,
    val playbackPosition: Float,
    val startPosition: Float,
    val grainSizeMs: Float,
    val density: Float,
    val maxGrains: Float,
    val pitch: Float,
    val spray: Float,
    val random: Float,
    val pan: Float,
    val attack: Float,
    val release: Float,
    val volume: Float,
    val waveSpacing: Float,
    val lfoDepth: Float,
    val lfoSpeed: Float,
    val lfoTarget: Float,
    val waveguideResonance: Float,
    val playheadsPerVoice: Float,
    val isGranularEnabled: Boolean,
    val randomDistribution: RandomDistribution,
    val grainWindow: GrainWindow,
    val reverseProbability: Float,
    val stereoSpread: Float,
    val pitchEnvAmount: Float = 0f,
    val pitchEnvDecayMs: Float = 50f,
    val bpm: Float = 120f,
    val tempoSyncEnabled: Boolean = false,
    val tempoSubdivision: Float = 0f,
    val tempoHumanize: Float = 0f,
    val tempoSwing: Float = 0f,
    val durationJitter: Float = 0.15f,
    val isHeld: Boolean,
    val xyPadX: Float,
    val xyPadY: Float,
    val xMapping: Int,
    val yMapping: Int,
    val voiceMode: VoiceMode,
    val voiceLanes: List<VoiceLane>,
    val fxEffects: List<FxEffect>,
    val customWindowPoints: List<EnvelopePoint> = listOf(
        EnvelopePoint(0f, 0f), EnvelopePoint(0.5f, 1f), EnvelopePoint(1f, 0f)
    )
)
