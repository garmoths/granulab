package com.example.granularreport.ui

import androidx.annotation.StringRes
import com.example.granularreport.R
import com.example.granularreport.ui.components.EnvelopePoint

/**
 * Uygulamayla birlikte gelen hazır (factory) preset koleksiyonu.
 * Her preset birbirinden belirgin şekilde farklı bir granüler karakter sunar.
 * FX listesi boş bırakılır; applyPreset boş listeyi varsayılan FX rack ile doldurur.
 */
object FactoryPresets {

    data class FactoryPreset(
        val name: String,
        @StringRes val descriptionRes: Int,
        val preset: SynthPreset
    )

    /** Tüm preset'lerin türediği nötr temel ayar. */
    private fun base(): SynthPreset = SynthPreset(
        sourceName = "",
        playbackPosition = 0f,
        startPosition = 0f,
        grainSizeMs = 200f,
        density = 10f,
        maxGrains = 8f,
        pitch = 0f,
        spray = 0f,
        random = 1f,
        pan = 0f,
        attack = 100f,
        release = 100f,
        volume = 0.8f,
        waveSpacing = 100f,
        lfoDepth = 0f,
        lfoSpeed = 0.5f,
        lfoTarget = 0f,
        waveguideResonance = 0f,
        playheadsPerVoice = 1f,
        isGranularEnabled = true,
        randomDistribution = RandomDistribution.GAUSSIAN,
        grainWindow = GrainWindow.HANN,
        reverseProbability = 0f,
        stereoSpread = 0.65f,
        isHeld = false,
        xyPadX = 0.5f,
        xyPadY = 0.5f,
        xMapping = 0,
        yMapping = 1,
        voiceMode = VoiceMode.SINGLE,
        voiceLanes = emptyList(),
        fxEffects = emptyList(),
        customWindowPoints = listOf(
            EnvelopePoint(0f, 0f), EnvelopePoint(0.5f, 1f), EnvelopePoint(1f, 0f)
        )
    )

    val ALL: List<FactoryPreset> = listOf(
        FactoryPreset(
            name = "Ambient Cloud",
            descriptionRes = R.string.fp_desc_ambient_cloud,
            preset = base().copy(
                grainSizeMs = 480f, density = 14f, maxGrains = 32f,
                spray = 3.5f, random = 2f,
                attack = 250f, release = 400f,
                grainWindow = GrainWindow.GAUSSIAN,
                stereoSpread = 0.9f, reverseProbability = 0.25f,
                durationJitter = 0.3f
            )
        ),
        FactoryPreset(
            name = "Shimmer Halo",
            descriptionRes = R.string.fp_desc_shimmer_halo,
            preset = base().copy(
                pitch = 12f, grainSizeMs = 220f, density = 22f, maxGrains = 48f,
                spray = 2f, attack = 180f, release = 320f,
                stereoSpread = 1f, reverseProbability = 0.15f
            )
        ),
        FactoryPreset(
            name = "Dark Drift",
            descriptionRes = R.string.fp_desc_dark_drift,
            preset = base().copy(
                pitch = -12f, grainSizeMs = 600f, density = 8f, maxGrains = 24f,
                spray = 4f, random = 3f,
                attack = 300f, release = 500f,
                grainWindow = GrainWindow.TUKEY,
                stereoSpread = 0.7f, reverseProbability = 0.35f,
                durationJitter = 0.4f
            )
        ),
        FactoryPreset(
            name = "Micro Glitch",
            descriptionRes = R.string.fp_desc_micro_glitch,
            preset = base().copy(
                grainSizeMs = 24f, density = 55f, maxGrains = 40f,
                spray = 6f, random = 8f,
                attack = 2f, release = 8f,
                grainWindow = GrainWindow.TRIANGLE,
                randomDistribution = RandomDistribution.UNIFORM,
                stereoSpread = 0.85f, reverseProbability = 0.5f,
                durationJitter = 0.5f
            )
        ),
        FactoryPreset(
            name = "Pulse Gate",
            descriptionRes = R.string.fp_desc_pulse_gate,
            preset = base().copy(
                grainSizeMs = 90f, density = 16f, maxGrains = 16f,
                attack = 5f, release = 60f,
                grainWindow = GrainWindow.TUKEY,
                tempoSyncEnabled = true, bpm = 120f,
                tempoSwing = 0.2f, tempoHumanize = 0.1f,
                stereoSpread = 0.5f
            )
        ),
        FactoryPreset(
            name = "Frozen Texture",
            descriptionRes = R.string.fp_desc_frozen_texture,
            preset = base().copy(
                grainSizeMs = 350f, density = 30f, maxGrains = 64f,
                spray = 1f, random = 1.5f,
                attack = 150f, release = 250f,
                grainWindow = GrainWindow.GAUSSIAN,
                stereoSpread = 0.95f, isHeld = true,
                durationJitter = 0.2f
            )
        )
    )
}
