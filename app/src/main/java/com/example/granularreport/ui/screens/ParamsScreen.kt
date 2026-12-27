package com.example.granularreport.ui.screens

import com.example.granularreport.ui.components.SectionTitle
import com.example.granularreport.ui.components.Segmented
import com.example.granularreport.ui.components.AppIcons
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.material3.Icon
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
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
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.sizeIn
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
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
import kotlinx.coroutines.launch
import com.example.granularreport.R
import com.example.granularreport.NativeAudioEngine
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.GrainWindow
import com.example.granularreport.ui.RandomDistribution
import com.example.granularreport.ui.VoiceLane
import com.example.granularreport.ui.VoiceMode
import com.example.granularreport.ui.components.AudioSlider
import com.example.granularreport.ui.components.ButtonTier
import com.example.granularreport.ui.components.DesignTokens
import com.example.granularreport.ui.components.ProButton
import com.example.granularreport.ui.components.EnvelopeEditorCanvas
import com.example.granularreport.ui.components.EnvelopePoint
import com.example.granularreport.ui.components.EnvelopePresets
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.Ink
import com.example.granularreport.ui.theme.ErrorRed
import com.example.granularreport.ui.theme.Accent
import com.example.granularreport.ui.theme.AccentBright
import com.example.granularreport.ui.theme.TextPrimary
import com.example.granularreport.ui.theme.AccentBright
import com.example.granularreport.ui.theme.SurfaceDark
import com.example.granularreport.ui.theme.SurfaceLight
import com.example.granularreport.ui.theme.SurfaceMid
import com.example.granularreport.ui.theme.TextMuted
import com.example.granularreport.ui.theme.TextPrimary
import com.example.granularreport.ui.theme.TextSecondary

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun ParamsScreen(viewModel: GranularViewModel) {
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

    val grainWindowLabels = listOf(
        stringResource(R.string.window_hann),
        stringResource(R.string.window_gaussian),
        stringResource(R.string.window_triangle),
        stringResource(R.string.window_tukey),
        stringResource(R.string.window_custom)
    )
    var group by rememberSaveable { mutableIntStateOf(0) }
    val groups = listOf(
        stringResource(R.string.group_grain),
        stringResource(R.string.group_tone),
        stringResource(R.string.group_motion),
        stringResource(R.string.group_control)
    )

    Column(Modifier.fillMaxSize()) {
        Segmented(groups, group, Modifier.padding(horizontal = 12.dp, vertical = 10.dp), role = Role.Tab) { group = it }
        key(group) {
            when (group) {
            0 -> ParamPage {
                ParameterSlider(stringResource(R.string.param_grain_size), grainSize, 10f..2000f, { "${it.toInt()} ms" }, viewModel::setGrainSizeMs, logarithmic = true)
                ParameterSlider(stringResource(R.string.param_density), density, .5f..80f, { "%.1f Hz".format(it) }, viewModel::setDensity, logarithmic = true)
                ParameterSlider(stringResource(R.string.param_pitch), pitch, -24f..24f, { "%.1f st".format(it) }, viewModel::setPitch)
                ParameterSlider(stringResource(R.string.param_spray), spray, 0f..10f, { "${(it * 10).toInt()}%" }, viewModel::setSpray)
                ParameterSlider(stringResource(R.string.param_position_random), random, 0f..10f, { "${(it * 10).toInt()}%" }, viewModel::setRandom)
                SectionTitle(stringResource(R.string.section_grain_shape))
                ParameterSlider(stringResource(R.string.param_max_grains), maxGrains, 1f..128f, { it.toInt().toString() }, viewModel::setMaxGrains, steps = 126)
                ParameterSlider(stringResource(R.string.param_wave_spacing), spacing, -300f..300f, { "${it.toInt()}%" }, viewModel::setWaveSpacing)
                ChoiceRow(
                    grainWindowLabels,
                    GrainWindow.values().indexOf(grainWindow)) {
                    viewModel.setGrainWindow(GrainWindow.values()[it])
                }
                // Custom envelope editor when CUSTOM is selected
                if (grainWindow == GrainWindow.CUSTOM) {
                    Text(stringResource(R.string.custom_envelope_shape), color = Accent, fontSize = 14.sp, fontWeight = FontWeight.Bold,)
                    // Preset template row
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .horizontalScroll(rememberScrollState()),
                        horizontalArrangement = Arrangement.spacedBy(4.dp)
                    ) {
                        val envPresets = listOf(
                            stringResource(R.string.env_triangle) to EnvelopePresets.TRIANGLE,
                            "ADSR" to EnvelopePresets.ADSR,
                            stringResource(R.string.env_pluck) to EnvelopePresets.PLUCK,
                            stringResource(R.string.env_swell) to EnvelopePresets.SWELL,
                            stringResource(R.string.env_gate) to EnvelopePresets.GATE,
                            stringResource(R.string.env_ramp_up) to EnvelopePresets.RAMP_UP,
                            stringResource(R.string.env_ramp_down) to EnvelopePresets.RAMP_DOWN
                        )
                        for ((label, preset) in envPresets) {
                            Text(
                                text = label,
                                color = if (customWindowPoints == preset) Accent else TextMuted,
                                fontSize = 14.sp,
                                fontWeight = FontWeight.Bold,
                                modifier = Modifier
                                    .background(
                                        if (customWindowPoints == preset) Accent.copy(alpha = 0.15f)
                                        else SurfaceMid.copy(alpha = 0.4f),
                                        RoundedCornerShape(DesignTokens.radiusSmall)
                                    )
                                    .clickable { viewModel.setCustomWindowPoints(preset) }
                                    .padding(horizontal = 14.dp, vertical = 14.dp)
                            )
                        }
                    }
                    Text(stringResource(R.string.custom_env_hint), color = TextMuted, fontSize = 14.sp)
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
                Text(stringResource(R.string.random_distribution), color = TextMuted, fontSize = 14.sp)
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
            1 -> ParamPage {
                ParameterSlider(stringResource(R.string.param_volume), volume, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setVolume)
                val panCenterLabel = stringResource(R.string.pan_center)
                ParameterSlider(stringResource(R.string.param_pan), pan, -1f..1f, { v -> if (v < -.03f) "L ${(v * -100).toInt()}" else if (v > .03f) "R ${(v * 100).toInt()}" else panCenterLabel }, viewModel::setPan)
                ParameterSlider(stringResource(R.string.param_waveguide), resonance, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setWaveguideResonance)
            
                SectionTitle(stringResource(R.string.section_amp_output), hint = stringResource(R.string.amp_env_desc))

                EnvelopeSlider(stringResource(R.string.param_attack), attack, viewModel::setAttack)
                EnvelopeSlider(stringResource(R.string.param_release), release, viewModel::setRelease)
                ParameterSlider(stringResource(R.string.param_playheads), playheads, 1f..4f, { "${it.toInt()}x" }, viewModel::setPlayheadsPerVoice, steps = 2)
            
                SectionTitle(stringResource(R.string.section_pitch_envelope), hint = stringResource(R.string.pitch_env_desc))

                ParameterSlider(stringResource(R.string.param_env_amount), pitchEnvAmount, 0f..24f, { "%.1f st".format(it) }, viewModel::setPitchEnvAmount)
                ParameterSlider(stringResource(R.string.param_env_decay), pitchEnvDecayMs, 1f..500f, { "${it.toInt()} ms" }, viewModel::setPitchEnvDecayMs)
            
            }
            2 -> ParamPage {
                SectionTitle(stringResource(R.string.section_lfo))
                ParameterSlider(stringResource(R.string.param_depth), lfoDepth, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setLfoDepth)
                ParameterSlider(stringResource(R.string.param_speed), lfoSpeed, .01f..10f, { "%.2f Hz".format(it) }, viewModel::setLfoSpeed, logarithmic = true)
                ChoiceRow(
                    options = listOf(stringResource(R.string.lfo_target_spacing), stringResource(R.string.lfo_target_pitch), stringResource(R.string.lfo_target_size)),
                    selected = lfoTarget.toInt(),
                    onSelected = { viewModel.setLfoTarget(it.toFloat()) }
                )
            
                SectionTitle(stringResource(R.string.section_tempo_sync))
                ChoiceRow(listOf(stringResource(R.string.mode_free), stringResource(R.string.mode_sync)), if (tempoSyncEnabled) 1 else 0) {
                    viewModel.setTempoSyncEnabled(it == 1)
                }
                if (tempoSyncEnabled) {
                    ParameterSlider(stringResource(R.string.param_bpm), bpm, 20f..300f, { "%.0f".format(it) }, viewModel::setBpm)
                    // Split into 2 rows for equal button sizes
                    val subdivLabels = listOf("1/4", "1/8", "1/16", "1/32", "1/4T", "1/8T", "1/16T")
                    val subdivRow1 = subdivLabels.subList(0, 4)
                    val subdivRow2 = subdivLabels.subList(4, 7)
                    ChoiceRow(subdivRow1, subdivRow1.indexOf(subdivLabels[tempoSubdivision.toInt()]).takeIf { tempoSubdivision.toInt() < 4 } ?: -1) {
                        viewModel.setTempoSubdivision(it.toFloat())
                    }
                    ChoiceRow(subdivRow2, (tempoSubdivision.toInt() - 4).takeIf { tempoSubdivision.toInt() >= 4 } ?: -1) {
                        viewModel.setTempoSubdivision((it + 4).toFloat())
                    }
                    ParameterSlider(stringResource(R.string.param_tempo_humanize), tempoHumanize, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setTempoHumanize)
                    ParameterSlider(stringResource(R.string.param_tempo_swing), tempoSwing, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setTempoSwing)
                }
            
            }
            else -> ParamPage {
                SectionTitle(stringResource(R.string.section_voices))
                ChoiceRow(listOf(stringResource(R.string.voice_mode_single), stringResource(R.string.voice_mode_dual), stringResource(R.string.voice_mode_quad)), VoiceMode.values().indexOf(voiceMode)) {
                    viewModel.setVoiceMode(VoiceMode.values()[it])
                }
                lanes.forEach { lane -> VoiceRow(lane, viewModel) }
            
                SectionTitle(stringResource(R.string.section_macros), hint = stringResource(R.string.macros_desc))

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
                    Column(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        AudioSlider(
                            label = stringResource(R.string.macro_n, m + 1),
                            value = macroValues[m],
                            range = 0f..1f,
                            formatter = { "${(it * 100).toInt()}%" },
                            onChange = { viewModel.setMacroValue(m, it) }
                        )
                        // Show bound parameters as tags
                        if (macroBindings[m].isNotEmpty()) {
                            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                                macroBindings[m].forEach { binding ->
                                    Surface(
                                        color = Accent.copy(alpha = 0.1f),
                                        shape = RoundedCornerShape(DesignTokens.radiusSmall),
                                        border = BorderStroke(1.dp, BorderColor)
                                    ) {
                                        Row(
                                            Modifier.clickable {
                                                viewModel.removeMacroBinding(m, binding.paramId)
                                            }.padding(horizontal = 12.dp, vertical = 12.dp),
                                            verticalAlignment = Alignment.CenterVertically
                                        ) {
                                            Text(binding.paramName, color = TextSecondary, fontSize = 14.sp)
                                            Spacer(Modifier.width(4.dp))
                                            Text(stringResource(R.string.remove_binding), color = ErrorRed, fontSize = 15.sp, fontWeight = FontWeight.Bold)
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
                                    shape = RoundedCornerShape(DesignTokens.radiusSmall)
                                ) {
                                    Text(option.first, color = TextPrimary, fontSize = 15.sp, modifier = Modifier.padding(horizontal = 14.dp, vertical = 13.dp))
                                }
                            }
                        }
                    }
                }
            
                SectionTitle(stringResource(R.string.section_midi), hint = stringResource(R.string.midi_desc))

                // Device selector
                if (midiDevices.isNotEmpty()) {
                    Text(stringResource(R.string.midi_device), color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    midiDevices.forEach { device ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                device.name,
                                color = if (device.isConnected) AccentBright else TextSecondary,
                                fontSize = 14.sp,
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
                    Text(stringResource(R.string.midi_no_devices), color = TextMuted, fontSize = 15.sp)
                }
                midiConnectedDevice?.let { name ->
                    Text(stringResource(R.string.midi_connected, name), color = Accent, fontSize = 14.sp)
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
                        color = TextPrimary.copy(alpha = pulseAlpha),
                        shape = RoundedCornerShape(DesignTokens.radiusSmall),
                        border = BorderStroke(1.dp, TextPrimary)
                    ) {
                        Row(
                            Modifier.fillMaxWidth().padding(horizontal = 10.dp, vertical = 8.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(stringResource(R.string.midi_learning), color = TextPrimary, fontSize = 15.sp, modifier = Modifier.weight(1f))
                            SmallAction(stringResource(R.string.btn_cancel), accentError = true) { viewModel.cancelMidiLearn() }
                        }
                    }
                }
                // Active mappings
                if (midiMappings.isNotEmpty()) {
                    Text(stringResource(R.string.midi_active_mappings), color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                    midiMappings.forEach { mapping ->
                        Row(
                            Modifier.fillMaxWidth().padding(vertical = 2.dp),
                            horizontalArrangement = Arrangement.spacedBy(6.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Text(
                                "CC${mapping.ccNumber} → ${mapping.paramName}",
                                color = TextPrimary,
                                fontSize = 14.sp,
                                modifier = Modifier.weight(1f)
                            )
                            SmallAction(stringResource(R.string.btn_del), accentError = true) { viewModel.removeMidiMapping(mapping.ccNumber) }
                        }
                    }
                    SmallAction(stringResource(R.string.btn_clear_all), Modifier.fillMaxWidth(), accentError = true) { viewModel.clearAllMidiMappings() }
                }
                // Learn buttons for key parameters
                Text(stringResource(R.string.midi_learn_param), color = TextSecondary, fontSize = 15.sp, fontWeight = FontWeight.Medium)
                if (midiConnectedDevice == null) {
                    Text(stringResource(R.string.midi_connect_first), color = TextMuted, fontSize = 14.sp)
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
        }
    }
}

private fun formatEnvelopeTime(value: Float): String =
    when {
        value < 1f -> "%.1f ms".format(value)
        value < 1000f -> "${value.toInt()} ms"
        else -> "%.2f s".format(value / 1000f)
    }

@Composable
private fun EnvelopeSlider(label: String, value: Float, onChange: (Float) -> Unit) =
    AudioSlider(label, value, .1f..5000f, ::formatEnvelopeTime, onChange, logarithmic = true)

@Composable
private fun ParameterSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    formatter: (Float) -> String,
    onChange: (Float) -> Unit,
    steps: Int = 0,
    logarithmic: Boolean = false
) {
    AudioSlider(
        label = label,
        value = value,
        range = range,
        formatter = formatter,
        onChange = onChange,
        steps = steps,
        logarithmic = logarithmic
    )
}

// Full-page container for each pager section: vertically scrollable, edge-to-edge
@Composable
private fun ParamPage(content: @Composable ColumnScope.() -> Unit) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(6.dp)
    ) {
        content()
        Spacer(Modifier.height(8.dp))
    }
}

@Composable
private fun ChoiceRow(options: List<String>, selected: Int, onSelected: (Int) -> Unit) =
    Segmented(options, selected, onSelected = onSelected)

@Composable
private fun VoiceRow(lane: VoiceLane, viewModel: GranularViewModel) {
    var expanded by rememberSaveable(lane.index) { mutableStateOf(false) }
    val voiceActiveLabel = stringResource(R.string.voice_active)
    val voiceMutedLabel = stringResource(R.string.voice_muted)
    Column(
        Modifier
            .fillMaxWidth()
            .padding(top = 8.dp)
            .background(SurfaceDark, RoundedCornerShape(DesignTokens.radiusMedium))
            .animateContentSize(tween(260, easing = FastOutSlowInEasing))
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.voice_name, lane.index), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.voice_slot_status, lane.sampleIndex, if (lane.isEnabled) voiceActiveLabel else voiceMutedLabel), color = TextSecondary, fontSize = 14.sp)
            }
            val voiceChevron by animateFloatAsState(
                targetValue = if (expanded) 180f else 0f,
                animationSpec = spring(
                    dampingRatio = Spring.DampingRatioMediumBouncy,
                    stiffness = Spring.StiffnessMediumLow
                ),
                label = "voiceChevron"
            )
            Icon(AppIcons.ChevronDown, null, Modifier.size(22.dp).graphicsLayer { rotationZ = voiceChevron }, tint = TextMuted)
        }
        AnimatedVisibility(
            visible = expanded,
            enter = fadeIn(tween(220)) + slideInVertically(tween(240, easing = FastOutSlowInEasing)) { -it / 8 },
            exit = fadeOut(tween(160)) + slideOutVertically(tween(160, easing = FastOutSlowInEasing)) { -it / 8 }
        ) {
        Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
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
        AudioSlider(stringResource(R.string.voice_sample_slot), lane.sampleIndex.toFloat(), lane.sampleMin.toFloat()..lane.sampleMax.toFloat(), { it.toInt().toString() }, {
            viewModel.setVoiceLane(lane.index, lane.copy(sampleIndex = it.toInt().coerceIn(lane.sampleMin, lane.sampleMax)))
        }, steps = (lane.sampleMax - lane.sampleMin - 1).coerceAtLeast(0), containerColor = SurfaceMid)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction(stringResource(R.string.voice_min_minus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin - 1, lane.sampleMax) }
            SmallAction(stringResource(R.string.voice_min_plus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin + 1, lane.sampleMax) }
            SmallAction(stringResource(R.string.voice_max_minus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin, lane.sampleMax - 1) }
            SmallAction(stringResource(R.string.voice_max_plus), Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin, lane.sampleMax + 1) }
        }
        Text(stringResource(R.string.voice_sample_range, lane.sampleMin, lane.sampleMax), color = TextSecondary, fontSize = 14.sp)
        AudioSlider(stringResource(R.string.param_level), lane.level, .2f..1f, { "${(it * 100).toInt()}%" }, { viewModel.setVoiceLane(lane.index, lane.copy(level = it)) }, containerColor = SurfaceMid)
        AudioSlider(stringResource(R.string.param_voice_pan), lane.pan, -1f..1f, { "%.2f".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(pan = it)) }, containerColor = SurfaceMid)
        AudioSlider(stringResource(R.string.param_voice_pitch), lane.pitch, -24f..24f, { "%.1f st".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(pitch = it)) }, containerColor = SurfaceMid)
        AudioSlider(stringResource(R.string.param_grain_spread), lane.grainSpread, .5f..1.5f, { "%.2f".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(grainSpread = it)) }, containerColor = SurfaceMid)
        SmallAction(stringResource(R.string.btn_randomize_lane), Modifier.fillMaxWidth()) { viewModel.randomizeVoiceLaneSample(lane.index) }
        }
        }
    }
}

@Composable
private fun SmallAction(label: String, modifier: Modifier = Modifier, accentError: Boolean = false, onClick: () -> Unit) {
    ProButton(
        label = label,
        modifier = modifier,
        tier = if (accentError) ButtonTier.DANGER else ButtonTier.SECONDARY,
        onClick = onClick
    )
}
