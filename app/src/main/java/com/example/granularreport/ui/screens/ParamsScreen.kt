package com.example.granularreport.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlin.math.exp
import kotlin.math.ln
import com.example.granularreport.R
import com.example.granularreport.NativeAudioEngine
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.GrainWindow
import com.example.granularreport.ui.RandomDistribution
import com.example.granularreport.ui.VoiceLane
import com.example.granularreport.ui.VoiceMode
import com.example.granularreport.ui.components.EnvelopeEditorCanvas
import com.example.granularreport.ui.components.EnvelopePoint
import com.example.granularreport.ui.components.EnvelopePresets
import com.example.granularreport.ui.components.pressScale
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.DeepBlack
import com.example.granularreport.ui.theme.ErrorRed
import com.example.granularreport.ui.theme.NeonCyan
import com.example.granularreport.ui.theme.NeonCyanBright
import com.example.granularreport.ui.theme.NeonPink
import com.example.granularreport.ui.theme.NeonPurple
import com.example.granularreport.ui.theme.SurfaceDark
import com.example.granularreport.ui.theme.SurfaceLight
import com.example.granularreport.ui.theme.SurfaceMid
import com.example.granularreport.ui.theme.TextMuted
import com.example.granularreport.ui.theme.TextPrimary
import com.example.granularreport.ui.theme.TextSecondary

@Composable
fun ParamsScreen(viewModel: GranularViewModel, onImportSample: () -> Unit = {}) {
    val grainSize by viewModel.grainSizeMs.collectAsState()
    val density by viewModel.density.collectAsState()
    val maxGrains by viewModel.maxGrains.collectAsState()
    val pitch by viewModel.pitch.collectAsState()
    val spray by viewModel.spray.collectAsState()
    val random by viewModel.random.collectAsState()
    val pan by viewModel.pan.collectAsState()
    val attack by viewModel.attack.collectAsState()
    val release by viewModel.release.collectAsState()
    val volume by viewModel.volume.collectAsState()
    val spacing by viewModel.waveSpacing.collectAsState()
    val lfoDepth by viewModel.lfoDepth.collectAsState()
    val lfoSpeed by viewModel.lfoSpeed.collectAsState()
    val lfoTarget by viewModel.lfoTarget.collectAsState()
    val resonance by viewModel.waveguideResonance.collectAsState()
    val playheads by viewModel.playheadsPerVoice.collectAsState()
    val voiceMode by viewModel.voiceMode.collectAsState()
    val lanes by viewModel.voiceLanes.collectAsState()
    val presets by viewModel.presetList.collectAsState()
    val grainWindow by viewModel.grainWindow.collectAsState()
    val randomDistribution by viewModel.randomDistribution.collectAsState()
    val reverseProbability by viewModel.reverseProbability.collectAsState()
    val stereoSpread by viewModel.stereoSpread.collectAsState()
    val pitchEnvAmount by viewModel.pitchEnvAmount.collectAsState()
    val pitchEnvDecayMs by viewModel.pitchEnvDecayMs.collectAsState()
    val bpm by viewModel.bpm.collectAsState()
    val tempoSyncEnabled by viewModel.tempoSyncEnabled.collectAsState()
    val tempoSubdivision by viewModel.tempoSubdivision.collectAsState()
    val tempoHumanize by viewModel.tempoHumanize.collectAsState()
    val tempoSwing by viewModel.tempoSwing.collectAsState()
    val durationJitter by viewModel.durationJitter.collectAsState()
    val isHeld by viewModel.isHeld.collectAsState()
    val customWindowPoints by viewModel.customWindowPoints.collectAsState()
    val midiDevices by viewModel.midiDevices.collectAsState()
    val midiConnectedDevice by viewModel.midiConnectedDevice.collectAsState()
    val midiMappings by viewModel.midiMappings.collectAsState()
    val midiIsLearnMode by viewModel.midiIsLearnMode.collectAsState()
    val macroValues by viewModel.macroValues.collectAsState()
    val macroBindings by viewModel.macroBindings.collectAsState()
    val isComparing by viewModel.isComparing.collectAsState()
    val comparisonPresetName by viewModel.comparisonPresetName.collectAsState()

    LazyColumn(
        modifier = Modifier.background(DeepBlack.copy(alpha = .72f)).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(7.dp)
    ) {
        item {
            Row(
                Modifier.fillMaxWidth().padding(top = 8.dp, bottom = 2.dp),
                verticalAlignment = Alignment.Bottom
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.synth_control),
                        color = NeonCyan,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 14.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.5.sp
                    )
                    Text(stringResource(R.string.precision_param_matrix), color = TextMuted, fontSize = 9.sp, letterSpacing = 1.sp)
                }
                Text(stringResource(R.string.dsp_badge), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
            }
        }
        item {
            Section(stringResource(R.string.section_grain), defaultExpanded = true) {
                ParameterSlider(stringResource(R.string.param_grain_size), grainSize, 10f..2000f, { "${it.toInt()} ms" }, viewModel::setGrainSizeMs)
                ParameterSlider(stringResource(R.string.param_density), density, .5f..80f, { "%.1f Hz".format(it) }, viewModel::setDensity)
                ParameterSlider(stringResource(R.string.param_max_grains), maxGrains, 1f..128f, { it.toInt().toString() }, viewModel::setMaxGrains, steps = 126)
                ParameterSlider(stringResource(R.string.param_wave_spacing), spacing, -300f..300f, { "${it.toInt()}%" }, viewModel::setWaveSpacing)
                ChoiceRow(
                    GrainWindow.values().map { it.label },
                    GrainWindow.values().indexOf(grainWindow),
                    fontSize = 9
                ) {
                    viewModel.setGrainWindow(GrainWindow.values()[it])
                }
                // Custom envelope editor when CUSTOM is selected
                if (grainWindow == GrainWindow.CUSTOM) {
                    Text(stringResource(R.string.custom_envelope_shape), color = NeonCyan, fontFamily = FontFamily.Monospace, fontSize = 9.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                    // Preset template row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val envPresets = listOf(
                            "TRI" to EnvelopePresets.TRIANGLE,
                            "ADSR" to EnvelopePresets.ADSR,
                            "PLUCK" to EnvelopePresets.PLUCK,
                            "SWELL" to EnvelopePresets.SWELL,
                            "GATE" to EnvelopePresets.GATE,
                            "R.UP" to EnvelopePresets.RAMP_UP,
                            "R.DN" to EnvelopePresets.RAMP_DOWN
                        )
                        for ((label, preset) in envPresets) {
                            Text(
                                text = label,
                                color = if (customWindowPoints == preset) NeonCyan else TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 8.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(
                                        if (customWindowPoints == preset) NeonCyan.copy(alpha = 0.15f)
                                        else SurfaceMid.copy(alpha = 0.4f),
                                        RoundedCornerShape(3.dp)
                                    )
                                    .clickable { viewModel.setCustomWindowPoints(preset) }
                                    .padding(horizontal = 6.dp, vertical = 3.dp)
                            )
                        }
                    }
                    Text(stringResource(R.string.custom_env_hint), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                    Box(
                        modifier = Modifier
                            .fillMaxWidth()
                            .height(220.dp)
                            .background(SurfaceMid.copy(alpha = 0.5f), RoundedCornerShape(8.dp))
                            .padding(8.dp)
                    ) {
                        EnvelopeEditorCanvas(
                            points = customWindowPoints,
                            onPointsChanged = { points -> viewModel.setCustomWindowPoints(points) },
                            modifier = Modifier.fillMaxSize()
                        )
                    }
                }
                Text(stringResource(R.string.random_distribution), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                ChoiceRow(
                    RandomDistribution.values().map { if (it == RandomDistribution.UNIFORM) stringResource(R.string.dist_uniform) else stringResource(R.string.dist_gaussian) },
                    RandomDistribution.values().indexOf(randomDistribution)
                ) {
                    viewModel.setRandomDistribution(RandomDistribution.values()[it])
                }
                ParameterSlider(stringResource(R.string.param_reverse_chance), reverseProbability, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setReverseProbability)
                ParameterSlider(stringResource(R.string.param_stereo_spread), stereoSpread, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setStereoSpread)
                ParameterSlider(stringResource(R.string.param_grain_jitter), durationJitter, 0f..0.5f, { "${(it * 100).toInt()}%" }, viewModel::setDurationJitter)
                ChoiceRow(listOf(stringResource(R.string.mode_scan), stringResource(R.string.mode_freeze)), if (isHeld) 1 else 0) { viewModel.setHeld(it == 1) }
            }
        }
        item {
            Section(stringResource(R.string.section_tone_space)) {
                val panCenterLabel = stringResource(R.string.pan_center)
                ParameterSlider(stringResource(R.string.param_pitch), pitch, -24f..24f, { "%.1f st".format(it) }, viewModel::setPitch)
                ParameterSlider(stringResource(R.string.param_spray), spray, 0f..10f, { "${(it * 10).toInt()}%" }, viewModel::setSpray)
                ParameterSlider(stringResource(R.string.param_position_random), random, 0f..10f, { "${(it * 10).toInt()}%" }, viewModel::setRandom)
                ParameterSlider(stringResource(R.string.param_pan), pan, -1f..1f, { v -> if (v < -.03f) "L ${(v * -100).toInt()}" else if (v > .03f) "R ${(v * 100).toInt()}" else panCenterLabel }, viewModel::setPan)
                ParameterSlider(stringResource(R.string.param_waveguide), resonance, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setWaveguideResonance)
            }
        }
        item {
            Section(stringResource(R.string.section_pitch_envelope)) {
                Text(stringResource(R.string.pitch_env_desc), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                ParameterSlider(stringResource(R.string.param_env_amount), pitchEnvAmount, 0f..24f, { "%.1f st".format(it) }, viewModel::setPitchEnvAmount)
                ParameterSlider(stringResource(R.string.param_env_decay), pitchEnvDecayMs, 1f..500f, { "${it.toInt()} ms" }, viewModel::setPitchEnvDecayMs)
            }
        }
        item {
            Section(stringResource(R.string.section_tempo_sync)) {
                ChoiceRow(listOf(stringResource(R.string.mode_free), stringResource(R.string.mode_sync)), if (tempoSyncEnabled) 1 else 0) {
                    viewModel.setTempoSyncEnabled(it == 1)
                }
                if (tempoSyncEnabled) {
                    ParameterSlider(stringResource(R.string.param_bpm), bpm, 20f..300f, { "%.0f".format(it) }, viewModel::setBpm)
                    // Split into 2 rows for equal button sizes
                    val subdivLabels = listOf("1/4", "1/8", "1/16", "1/32", "1/4T", "1/8T", "1/16T")
                    val subdivRow1 = subdivLabels.subList(0, 4)
                    val subdivRow2 = subdivLabels.subList(4, 7)
                    ChoiceRow(subdivRow1, subdivRow1.indexOf(subdivLabels[tempoSubdivision.toInt()]).takeIf { tempoSubdivision.toInt() < 4 } ?: -1, fontSize = 9) {
                        viewModel.setTempoSubdivision(it.toFloat())
                    }
                    ChoiceRow(subdivRow2, (tempoSubdivision.toInt() - 4).takeIf { tempoSubdivision.toInt() >= 4 } ?: -1, fontSize = 9) {
                        viewModel.setTempoSubdivision((it + 4).toFloat())
                    }
                    ParameterSlider(stringResource(R.string.param_tempo_humanize), tempoHumanize, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setTempoHumanize)
                    ParameterSlider(stringResource(R.string.param_tempo_swing), tempoSwing, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setTempoSwing)
                }
            }
        }
        item {
            Section(stringResource(R.string.section_amp_output)) {
                Text(stringResource(R.string.amp_env_desc), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                EnvelopeSlider(stringResource(R.string.param_attack), attack, viewModel::setAttack)
                EnvelopeSlider(stringResource(R.string.param_release), release, viewModel::setRelease)
                ParameterSlider(stringResource(R.string.param_volume), volume, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setVolume)
                ParameterSlider(stringResource(R.string.param_playheads), playheads, 1f..4f, { "${it.toInt()}x" }, viewModel::setPlayheadsPerVoice, steps = 2)
            }
        }
        item {
            Section(stringResource(R.string.section_lfo)) {
                ParameterSlider(stringResource(R.string.param_depth), lfoDepth, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setLfoDepth)
                ParameterSlider(stringResource(R.string.param_speed), lfoSpeed, .01f..10f, { "%.2f Hz".format(it) }, viewModel::setLfoSpeed)
                ChoiceRow(
                    options = listOf(stringResource(R.string.lfo_target_spacing), stringResource(R.string.lfo_target_pitch), stringResource(R.string.lfo_target_size)),
                    selected = lfoTarget.toInt(),
                    onSelected = { viewModel.setLfoTarget(it.toFloat()) }
                )
            }
        }
        item {
            Section(stringResource(R.string.section_voices)) {
                ChoiceRow(VoiceMode.values().map { it.label }, VoiceMode.values().indexOf(voiceMode)) {
                    viewModel.setVoiceMode(VoiceMode.values()[it])
                }
                lanes.forEach { lane -> VoiceRow(lane, viewModel) }
            }
        }
        item {
            Section(stringResource(R.string.section_macros)) {
                Text(stringResource(R.string.macros_desc), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                val paramOptions = listOf(
                    stringResource(R.string.macro_grain_size) to Triple(NativeAudioEngine.PARAM_GRAIN_SIZE, 10f, 2000f),
                    stringResource(R.string.macro_density) to Triple(NativeAudioEngine.PARAM_DENSITY, 0.5f, 80f),
                    stringResource(R.string.macro_pitch) to Triple(NativeAudioEngine.PARAM_PITCH, -24f, 24f),
                    stringResource(R.string.macro_pan) to Triple(NativeAudioEngine.PARAM_PAN, -1f, 1f),
                    stringResource(R.string.macro_volume) to Triple(NativeAudioEngine.PARAM_VOLUME, 0f, 1f),
                    stringResource(R.string.macro_random) to Triple(NativeAudioEngine.PARAM_RANDOMIZATION, 0f, 100f),
                    stringResource(R.string.macro_spray) to Triple(NativeAudioEngine.PARAM_SPRAY, 0f, 100f),
                    stringResource(R.string.macro_filter_cutoff) to Triple(NativeAudioEngine.PARAM_FILTER_CUTOFF, 0f, 1f),
                    stringResource(R.string.macro_delay_mix) to Triple(NativeAudioEngine.PARAM_DELAY_MIX, 0f, 1f),
                    stringResource(R.string.macro_reverb_mix) to Triple(NativeAudioEngine.PARAM_REVERB_MIX, 0f, 1f),
                    stringResource(R.string.macro_pitch_env) to Triple(NativeAudioEngine.PARAM_PITCH_ENV_AMOUNT, 0f, 24f),
                    stringResource(R.string.macro_wave_spacing) to Triple(NativeAudioEngine.PARAM_WAVE_SPACING, -300f, 300f)
                )
                for (m in 0 until 4) {
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp)) {
                        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                            Text(stringResource(R.string.macro_n, m + 1), color = NeonCyan, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                            Text("${(macroValues[m] * 100).toInt()}%", color = NeonCyanBright, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                        }
                        Slider(
                            value = macroValues[m],
                            onValueChange = { viewModel.setMacroValue(m, it) },
                            valueRange = 0f..1f,
                            colors = SliderDefaults.colors(thumbColor = NeonPink, activeTrackColor = NeonCyan, inactiveTrackColor = SurfaceLight)
                        )
                        // Show bound parameters as tags
                        if (macroBindings[m].isNotEmpty()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                macroBindings[m].forEach { binding ->
                                    Surface(
                                        color = NeonCyan.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(3.dp),
                                        border = BorderStroke(1.dp, BorderColor)
                                    ) {
                                        Row(
                                            Modifier.padding(horizontal = 6.dp, vertical = 3.dp).clickable {
                                                viewModel.removeMacroBinding(m, binding.paramId)
                                            },
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(binding.paramName, color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.remove_binding), color = ErrorRed, fontSize = 10.sp, fontWeight = FontWeight.Bold)
                                        }
                                    }
                                }
                            }
                        }
                        // Assign dropdown
                        var expanded by rememberSaveable(m) { mutableStateOf(false) }
                        SmallAction(stringResource(R.string.btn_assign), Modifier.fillMaxWidth()) { expanded = !expanded }
                        if (expanded) {
                            paramOptions.filter { option ->
                                macroBindings[m].none { it.paramId == option.second.first }
                            }.forEach { option ->
                                Surface(
                                    Modifier.fillMaxWidth().clickable {
                                        viewModel.addMacroBinding(m, option.second.first, option.first, option.second.second, option.second.third)
                                        expanded = false
                                    }.padding(vertical = 2.dp),
                                    color = SurfaceMid,
                                    shape = RoundedCornerShape(2.dp)
                                ) {
                                    Text(option.first, color = TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.padding(8.dp))
                                }
                            }
                        }
                    }
                }
            }
        }
        item {
            Section(stringResource(R.string.section_midi)) {
                Text(stringResource(R.string.midi_desc), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                // Device selector
                if (midiDevices.isNotEmpty()) {
                    Text(stringResource(R.string.midi_device), color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    midiDevices.forEach { device ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                device.name,
                                color = if (device.isConnected) NeonCyanBright else TextSecondary,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            SmallAction(
                                if (device.isConnected) stringResource(R.string.midi_disc) else stringResource(R.string.midi_conn),
                                accentError = device.isConnected
                            ) {
                                if (device.isConnected) viewModel.disconnectMidi()
                                else viewModel.connectMidiDevice(device.id)
                            }
                        }
                    }
                } else {
                    Text(stringResource(R.string.midi_no_devices), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 10.sp)
                }
                midiConnectedDevice?.let { name ->
                    Text(stringResource(R.string.midi_connected, name), color = NeonCyan, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                }
                // Learn mode indicator with pulsing animation
                if (midiIsLearnMode) {
                    val infiniteTransition = rememberInfiniteTransition(label = "midiPulse")
                    val pulseAlpha by infiniteTransition.animateFloat(
                        initialValue = 0.15f,
                        targetValue = 0.35f,
                        animationSpec = infiniteRepeatable(
                            animation = tween(600, easing = FastOutSlowInEasing),
                            repeatMode = RepeatMode.Reverse
                        ),
                        label = "midiPulseAlpha"
                    )
                    Surface(
                        color = NeonPink.copy(alpha = pulseAlpha),
                        shape = RoundedCornerShape(4.dp),
                        border = BorderStroke(1.dp, NeonPink)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.midi_learning), color = NeonPink, fontFamily = FontFamily.Monospace, fontSize = 10.sp, modifier = Modifier.weight(1f))
                            SmallAction(stringResource(R.string.btn_cancel), accentError = true) { viewModel.cancelMidiLearn() }
                        }
                    }
                }
                // Active mappings
                if (midiMappings.isNotEmpty()) {
                    Text(stringResource(R.string.midi_active_mappings), color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                    midiMappings.forEach { mapping ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "CC${mapping.ccNumber} → ${mapping.paramName}",
                                color = TextPrimary,
                                fontSize = 11.sp,
                                modifier = Modifier.weight(1f)
                            )
                            SmallAction(stringResource(R.string.btn_del), accentError = true) { viewModel.removeMidiMapping(mapping.ccNumber) }
                        }
                    }
                    SmallAction(stringResource(R.string.btn_clear_all), Modifier.fillMaxWidth(), accentError = true) { viewModel.clearAllMidiMappings() }
                }
                // Learn buttons for key parameters
                Text(stringResource(R.string.midi_learn_param), color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                if (midiConnectedDevice == null) {
                    Text(stringResource(R.string.midi_connect_first), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                } else {
                // Pre-resolve MIDI param names for use in onClick lambdas
                val midiGrainName = stringResource(R.string.midi_btn_grain_size)
                val midiDensityName = stringResource(R.string.midi_btn_density)
                val midiPitchName = stringResource(R.string.midi_btn_pitch)
                val midiRandomName = stringResource(R.string.midi_btn_random)
                val midiPanName = stringResource(R.string.midi_btn_pan)
                val midiVolumeName = stringResource(R.string.midi_btn_volume)
                val midiFilterName = stringResource(R.string.midi_btn_filter)
                val midiDelayName = stringResource(R.string.midi_btn_delay)
                val midiReverbName = stringResource(R.string.midi_btn_reverb)
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallAction(midiGrainName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_GRAIN_SIZE, midiGrainName, 10f, 2000f)
                    }
                    SmallAction(midiDensityName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_DENSITY, midiDensityName, 0.5f, 80f)
                    }
                    SmallAction(midiPitchName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_PITCH, midiPitchName, -24f, 24f)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallAction(midiRandomName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_RANDOMIZATION, midiRandomName, 0f, 100f)
                    }
                    SmallAction(midiPanName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_PAN, midiPanName, -1f, 1f)
                    }
                    SmallAction(midiVolumeName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_VOLUME, midiVolumeName, 0f, 1f)
                    }
                }
                Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                    SmallAction(midiFilterName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_FILTER_CUTOFF, midiFilterName, 0f, 1f)
                    }
                    SmallAction(midiDelayName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_DELAY_MIX, midiDelayName, 0f, 1f)
                    }
                    SmallAction(midiReverbName, Modifier.weight(1f)) {
                        viewModel.startMidiLearn(NativeAudioEngine.PARAM_REVERB_MIX, midiReverbName, 0f, 1f)
                    }
                }
                }
            }
        }
        // A/B Comparison Banner
        if (isComparing) {
            item {
                Surface(
                    color = NeonPink.copy(alpha = 0.12f),
                    shape = RoundedCornerShape(6.dp),
                    border = BorderStroke(1.dp, NeonPink)
                ) {
                    Column(Modifier.fillMaxWidth().padding(10.dp)) {
                        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                            Column(Modifier.weight(1f)) {
                                Text(stringResource(R.string.ab_comparison), color = NeonPink, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                                Text(stringResource(R.string.ab_label, comparisonPresetName), color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                            }
                            SmallAction(stringResource(R.string.btn_toggle)) { viewModel.toggleAB() }
                            Spacer(Modifier.width(6.dp))
                            SmallAction(stringResource(R.string.btn_close), accentError = true) { viewModel.stopComparison() }
                        }
                    }
                }
            }
        }
        item {
            Section(stringResource(R.string.section_presets)) {
                SmallAction(stringResource(R.string.import_sample), Modifier.fillMaxWidth(), onClick = onImportSample)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallAction(stringResource(R.string.btn_save), Modifier.weight(1f)) { viewModel.saveCurrentPreset() }
                    SmallAction(stringResource(R.string.btn_recall), Modifier.weight(1f)) { viewModel.recallSavedPreset() }
                    SmallAction(stringResource(R.string.btn_init), Modifier.weight(1f)) { viewModel.resetToDefault() }
                }
            }
        }
        items(presets, key = { it.name }) { preset ->
            Surface(color = SurfaceDark, shape = RoundedCornerShape(8.dp), border = BorderStroke(1.dp, BorderColor)) {
                Row(Modifier.fillMaxWidth().padding(10.dp), verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(preset.name, color = TextPrimary, fontSize = 13.sp)
                        Text(preset.fileName, color = TextMuted, fontSize = 11.sp)
                    }
                    SmallAction(if (isComparing) stringResource(R.string.btn_a) else stringResource(R.string.btn_comp)) {
                        if (isComparing) viewModel.stopComparison()
                        else viewModel.startComparison(preset.name)
                    }
                    SmallAction(stringResource(R.string.btn_load)) { viewModel.loadPresetByName(preset.name) }
                    SmallAction(stringResource(R.string.btn_del), accentError = true) { viewModel.deletePreset(preset.name) }
                }
            }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp)) }
    }
}

private fun formatEnvelopeTime(value: Float): String =
    when {
        value < 1f -> "%.1f ms".format(value)
        value < 1000f -> "${value.toInt()} ms"
        else -> "%.2f s".format(value / 1000f)
    }

@Composable
private fun EnvelopeSlider(label: String, value: Float, onChange: (Float) -> Unit) {
    val minimum = .1f
    val maximum = 5000f
    val normalized = ((ln(value.coerceIn(minimum, maximum)) - ln(minimum)) /
        (ln(maximum) - ln(minimum))).coerceIn(0f, 1f)
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label.uppercase(), color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = .7.sp)
            Text(formatEnvelopeTime(value), color = NeonCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = normalized,
            onValueChange = { position ->
                val logarithmicValue = exp(ln(minimum) + position * (ln(maximum) - ln(minimum)))
                onChange(logarithmicValue)
            },
            valueRange = 0f..1f,
            colors = SliderDefaults.colors(
                thumbColor = NeonPink,
                activeTrackColor = NeonCyan,
                inactiveTrackColor = SurfaceLight
            )
        )
    }
}

@Composable
private fun ParameterSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatter: (Float) -> String,
    onChange: (Float) -> Unit,
    steps: Int = 0
) {
    val haptic = LocalHapticFeedback.current
    // Detect if zero is within range (for center detent haptic)
    val hasZeroCrossing = range.start < 0f && range.endInclusive > 0f
    var lastValue by remember { mutableStateOf(value) }

    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label.uppercase(), color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Medium, letterSpacing = .7.sp)
            Text(formatter(value), color = NeonCyan, fontFamily = FontFamily.Monospace, fontSize = 11.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = { newValue ->
                // Haptic at zero crossing (pitch=0, pan center)
                if (hasZeroCrossing) {
                    val crossedZero = (lastValue < 0f && newValue >= 0f) || (lastValue > 0f && newValue <= 0f)
                    if (crossedZero) {
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    }
                }
                lastValue = newValue
                onChange(newValue)
            },
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(
                thumbColor = NeonPink,
                activeTrackColor = NeonCyan,
                inactiveTrackColor = SurfaceLight
            )
        )
    }
}

@Composable
private fun Section(title: String, defaultExpanded: Boolean = false, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(defaultExpanded) }
    val indicatorColor by animateColorAsState(
        targetValue = if (expanded) NeonCyan else BorderColor,
        animationSpec = tween(250),
        label = "sectionIndicator"
    )
    val titleColor by animateColorAsState(
        targetValue = if (expanded) NeonCyanBright else TextPrimary,
        animationSpec = tween(250),
        label = "sectionTitle"
    )
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 4.dp)
            .background(SurfaceDark.copy(alpha = .9f), RoundedCornerShape(4.dp))
            .animateContentSize(tween(280, easing = FastOutSlowInEasing)),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button) { expanded = !expanded }
                .padding(horizontal = 13.dp, vertical = 13.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(Modifier.width(3.dp).height(18.dp).background(indicatorColor))
            Spacer(Modifier.width(9.dp))
            Column(Modifier.weight(1f)) {
                Text(title, color = titleColor, fontFamily = FontFamily.Monospace, fontSize = 12.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                Text(if (expanded) stringResource(R.string.controls_open) else stringResource(R.string.controls_hidden), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
            }
            val chevronRotation by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "sectionChevron"
            )
            Text(
                "▾",
                color = NeonCyan,
                fontSize = 16.sp,
                fontWeight = FontWeight.Bold,
                modifier = Modifier.graphicsLayer { rotationZ = chevronRotation }
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(250)) + slideInVertically(tween(250, easing = FastOutSlowInEasing)) { -it / 8 },
            exit = fadeOut(tween(180)) + slideOutVertically(tween(180, easing = FastOutSlowInEasing)) { -it / 8 }
        ) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun ChoiceRow(options: List<String>, selected: Int, fontSize: Int = 10, onSelected: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { index, label ->
            val isSelected = index == selected
            val bgColor by animateColorAsState(
                targetValue = if (isSelected) NeonCyan.copy(alpha = .13f) else SurfaceMid,
                animationSpec = tween(200),
                label = "choiceBg"
            )
            val borderColor by animateColorAsState(
                targetValue = if (isSelected) NeonCyan else BorderColor,
                animationSpec = tween(200),
                label = "choiceBorder"
            )
            val textColor by animateColorAsState(
                targetValue = if (isSelected) NeonCyanBright else TextSecondary,
                animationSpec = tween(200),
                label = "choiceText"
            )
            Surface(
                modifier = Modifier.weight(1f).sizeIn(minHeight = 48.dp),
                color = bgColor,
                shape = RoundedCornerShape(3.dp),
                border = BorderStroke(1.dp, borderColor)
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { onSelected(index) }.padding(horizontal = 4.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.Center,
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        label,
                        color = textColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = fontSize.sp,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                }
            }
        }
    }
}

@Composable
private fun VoiceRow(lane: VoiceLane, viewModel: GranularViewModel) {
    var expanded by rememberSaveable(lane.index) { mutableStateOf(false) }
    val voiceActiveLabel = stringResource(R.string.voice_active)
    val voiceMutedLabel = stringResource(R.string.voice_muted)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(SurfaceMid, RoundedCornerShape(3.dp))
            .animateContentSize(tween(260, easing = FastOutSlowInEasing))
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(lane.label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.voice_slot_status, lane.sampleIndex, if (lane.isEnabled) voiceActiveLabel else voiceMutedLabel), color = TextSecondary, fontSize = 11.sp)
            }
            val voiceChevron by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "voiceChevron"
            )
            Text(
                "▾",
                color = NeonCyan,
                fontSize = 16.sp,
                modifier = Modifier.graphicsLayer { rotationZ = voiceChevron }
            )
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { -it / 8 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 8 }
        ) {
        Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallAction(if (lane.isEnabled) stringResource(R.string.voice_on) else stringResource(R.string.voice_off), Modifier.weight(1f)) {
                viewModel.setVoiceLane(lane.index, lane.copy(isEnabled = !lane.isEnabled))
            }
            SmallAction(if (lane.sampleRandomEnabled) stringResource(R.string.voice_auto_rnd) else stringResource(R.string.voice_fixed), Modifier.weight(1f)) {
                viewModel.setVoiceLaneSampleRandomEnabled(lane.index, !lane.sampleRandomEnabled)
            }
            SmallAction(if (lane.sampleLocked) stringResource(R.string.voice_locked) else stringResource(R.string.voice_unlocked), Modifier.weight(1f)) {
                viewModel.setVoiceLaneSampleLocked(lane.index, !lane.sampleLocked)
            }
        }
        ParameterSlider(stringResource(R.string.voice_sample_slot), lane.sampleIndex.toFloat(), lane.sampleMin.toFloat()..lane.sampleMax.toFloat(), { it.toInt().toString() }, {
            viewModel.setVoiceLane(lane.index, lane.copy(sampleIndex = it.toInt().coerceIn(lane.sampleMin, lane.sampleMax)))
        }, steps = (lane.sampleMax - lane.sampleMin - 1).coerceAtLeast(0))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction(stringResource(R.string.voice_min_minus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin - 1, lane.sampleMax) }
            SmallAction(stringResource(R.string.voice_min_plus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin + 1, lane.sampleMax) }
            SmallAction(stringResource(R.string.voice_max_minus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin, lane.sampleMax - 1) }
            SmallAction(stringResource(R.string.voice_max_plus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin, lane.sampleMax + 1) }
        }
        Text(stringResource(R.string.voice_sample_range, lane.sampleMin, lane.sampleMax), color = TextSecondary, fontSize = 11.sp)
        ParameterSlider(stringResource(R.string.param_level), lane.level, .2f..1f, { "${(it * 100).toInt()}%" }, { viewModel.setVoiceLane(lane.index, lane.copy(level = it)) })
        ParameterSlider(stringResource(R.string.param_voice_pan), lane.pan, -1f..1f, { "%.2f".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(pan = it)) })
        ParameterSlider(stringResource(R.string.param_voice_pitch), lane.pitch, -24f..24f, { "%.1f st".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(pitch = it)) })
        ParameterSlider(stringResource(R.string.param_grain_spread), lane.grainSpread, .5f..1.5f, { "%.2f".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(grainSpread = it)) })
        SmallAction(stringResource(R.string.btn_randomize_lane), Modifier.fillMaxWidth()) { viewModel.randomizeVoiceLaneSample(lane.index) }
        }
        }
    }
}

@Composable
private fun SmallAction(label: String, modifier: Modifier = Modifier, accentError: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.sizeIn(minHeight = 48.dp).pressScale(),
        colors = ButtonDefaults.buttonColors(containerColor = SurfaceMid, contentColor = if (accentError) ErrorRed else NeonCyan),
        shape = RoundedCornerShape(3.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
    ) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}
