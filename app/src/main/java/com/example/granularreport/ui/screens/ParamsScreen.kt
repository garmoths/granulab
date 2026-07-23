package com.example.granularreport.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.sizeIn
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.GrainWindow
import com.example.granularreport.ui.VoiceLane
import com.example.granularreport.ui.VoiceMode
import com.example.granularreport.ui.theme.BorderColor
import com.example.granularreport.ui.theme.DeepBlack
import com.example.granularreport.ui.theme.ErrorRed
import com.example.granularreport.ui.theme.NeonCyan
import com.example.granularreport.ui.theme.NeonPurple
import com.example.granularreport.ui.theme.SurfaceDark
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
    val reverseProbability by viewModel.reverseProbability.collectAsState()
    val stereoSpread by viewModel.stereoSpread.collectAsState()
    val isHeld by viewModel.isHeld.collectAsState()

    LazyColumn(
        modifier = Modifier.background(DeepBlack).padding(horizontal = 12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp)
    ) {
        item {
            Section("GRAIN") {
                ParameterSlider("Grain size", grainSize, 10f..2000f, { "${it.toInt()} ms" }, viewModel::setGrainSizeMs)
                ParameterSlider("Density", density, .5f..80f, { "%.1f Hz".format(it) }, viewModel::setDensity)
                ParameterSlider("Maximum grains", maxGrains, 1f..128f, { it.toInt().toString() }, viewModel::setMaxGrains, steps = 126)
                ParameterSlider("Wave spacing", spacing, -300f..300f, { "${it.toInt()}%" }, viewModel::setWaveSpacing)
                ChoiceRow(GrainWindow.values().map { it.label }, GrainWindow.values().indexOf(grainWindow)) {
                    viewModel.setGrainWindow(GrainWindow.values()[it])
                }
                ParameterSlider("Reverse chance", reverseProbability, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setReverseProbability)
                ParameterSlider("Stereo spread", stereoSpread, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setStereoSpread)
                ChoiceRow(listOf("SCAN", "FREEZE"), if (isHeld) 1 else 0) { viewModel.setHeld(it == 1) }
            }
        }
        item {
            Section("TONE & SPACE") {
                ParameterSlider("Pitch", pitch, -24f..24f, { "%.1f st".format(it) }, viewModel::setPitch)
                ParameterSlider("Spray", spray, 0f..10f, { "%.1f".format(it) }, viewModel::setSpray)
                ParameterSlider("Random", random, 0f..10f, { "%.1f".format(it) }, viewModel::setRandom)
                ParameterSlider("Pan", pan, -1f..1f, { if (it < -.03f) "L ${(it * -100).toInt()}" else if (it > .03f) "R ${(it * 100).toInt()}" else "Center" }, viewModel::setPan)
                ParameterSlider("Waveguide", resonance, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setWaveguideResonance)
            }
        }
        item {
            Section("ENVELOPE & OUTPUT") {
                ParameterSlider("Attack", attack, 1f..500f, { "${it.toInt()} ms" }, viewModel::setAttack)
                ParameterSlider("Release", release, 1f..500f, { "${it.toInt()} ms" }, viewModel::setRelease)
                ParameterSlider("Volume", volume, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setVolume)
                ParameterSlider("Playheads", playheads, 1f..4f, { "${it.toInt()}x" }, viewModel::setPlayheadsPerVoice, steps = 2)
            }
        }
        item {
            Section("LFO") {
                ParameterSlider("Depth", lfoDepth, 0f..1f, { "${(it * 100).toInt()}%" }, viewModel::setLfoDepth)
                ParameterSlider("Speed", lfoSpeed, .01f..10f, { "%.2f Hz".format(it) }, viewModel::setLfoSpeed)
                ChoiceRow(
                    options = listOf("Spacing", "Pitch", "Size"),
                    selected = lfoTarget.toInt(),
                    onSelected = { viewModel.setLfoTarget(it.toFloat()) }
                )
            }
        }
        item {
            Section("VOICES") {
                ChoiceRow(VoiceMode.values().map { it.label }, VoiceMode.values().indexOf(voiceMode)) {
                    viewModel.setVoiceMode(VoiceMode.values()[it])
                }
                lanes.forEach { lane -> VoiceRow(lane, viewModel) }
            }
        }
        item {
            Section("PRESETS") {
                SmallAction("IMPORT SAMPLE", Modifier.fillMaxWidth(), onClick = onImportSample)
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    SmallAction("SAVE", Modifier.weight(1f)) { viewModel.saveCurrentPreset() }
                    SmallAction("RECALL", Modifier.weight(1f)) { viewModel.recallSavedPreset() }
                    SmallAction("INIT", Modifier.weight(1f)) { viewModel.resetToDefault() }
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
                    SmallAction("LOAD") { viewModel.loadPresetByName(preset.name) }
                    SmallAction("DEL", accentError = true) { viewModel.deletePreset(preset.name) }
                }
            }
        }
        item { androidx.compose.foundation.layout.Spacer(Modifier.padding(8.dp)) }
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
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(formatter(value), color = NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value = value.coerceIn(range),
            onValueChange = onChange,
            valueRange = range,
            steps = steps,
            colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan, inactiveTrackColor = SurfaceMid)
        )
    }
}

@Composable
private fun Section(title: String, content: @Composable ColumnScope.() -> Unit) {
    var expanded by rememberSaveable(title) { mutableStateOf(title == "GRAIN") }
    Column(
        Modifier.fillMaxWidth().padding(top = 8.dp).background(SurfaceDark, RoundedCornerShape(14.dp)),
        verticalArrangement = Arrangement.spacedBy(4.dp)
    ) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }.padding(horizontal = 14.dp, vertical = 15.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(title, modifier = Modifier.weight(1f), color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
            Text(if (expanded) "−" else "+", color = NeonPurple, fontSize = 20.sp, fontWeight = FontWeight.Bold)
        }
        if (expanded) {
            Column(Modifier.padding(start = 14.dp, end = 14.dp, bottom = 14.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                content()
            }
        }
    }
}

@Composable
private fun ChoiceRow(options: List<String>, selected: Int, onSelected: (Int) -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        options.forEachIndexed { index, label ->
            Surface(
                modifier = Modifier.weight(1f).sizeIn(minHeight = 48.dp),
                color = if (index == selected) NeonCyan.copy(alpha = .16f) else SurfaceMid,
                shape = RoundedCornerShape(7.dp),
                border = BorderStroke(1.dp, if (index == selected) NeonCyan else BorderColor)
            ) {
                Row(
                    Modifier.fillMaxWidth().clickable(role = Role.RadioButton) { onSelected(index) }.padding(12.dp),
                    horizontalArrangement = Arrangement.Center
                ) { Text(label, color = if (index == selected) NeonCyan else TextSecondary, fontSize = 12.sp, fontWeight = FontWeight.SemiBold) }
            }
        }
    }
}

@Composable
private fun VoiceRow(lane: VoiceLane, viewModel: GranularViewModel) {
    var expanded by rememberSaveable(lane.index) { mutableStateOf(false) }
    Column(Modifier.fillMaxWidth().padding(top = 8.dp).background(SurfaceMid, RoundedCornerShape(12.dp))) {
        Row(
            Modifier.fillMaxWidth().clickable(role = Role.Button) { expanded = !expanded }.padding(12.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(lane.label, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.Bold)
                Text("Slot ${lane.sampleIndex} · ${if (lane.isEnabled) "Active" else "Muted"}", color = TextSecondary, fontSize = 11.sp)
            }
            Text(if (expanded) "−" else "+", color = NeonCyan, fontSize = 20.sp)
        }
        if (expanded) Column(Modifier.padding(start = 10.dp, end = 10.dp, bottom = 10.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            SmallAction(if (lane.isEnabled) "ON" else "OFF", Modifier.weight(1f)) {
                viewModel.setVoiceLane(lane.index, lane.copy(isEnabled = !lane.isEnabled))
            }
            SmallAction(if (lane.sampleRandomEnabled) "RND ON" else "RND OFF", Modifier.weight(1f)) {
                viewModel.setVoiceLaneSampleRandomEnabled(lane.index, !lane.sampleRandomEnabled)
            }
            SmallAction(if (lane.sampleLocked) "LOCK" else "FREE", Modifier.weight(1f)) {
                viewModel.setVoiceLaneSampleLocked(lane.index, !lane.sampleLocked)
            }
        }
        ParameterSlider("Sample slot", lane.sampleIndex.toFloat(), lane.sampleMin.toFloat()..lane.sampleMax.toFloat(), { it.toInt().toString() }, {
            viewModel.setVoiceLane(lane.index, lane.copy(sampleIndex = it.toInt().coerceIn(lane.sampleMin, lane.sampleMax)))
        }, steps = (lane.sampleMax - lane.sampleMin - 1).coerceAtLeast(0))
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SmallAction("MIN −", Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin - 1, lane.sampleMax) }
            SmallAction("MIN +", Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin + 1, lane.sampleMax) }
            SmallAction("MAX −", Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin, lane.sampleMax - 1) }
            SmallAction("MAX +", Modifier.weight(1f)) { viewModel.setVoiceLaneSampleRange(lane.index, lane.sampleMin, lane.sampleMax + 1) }
        }
        Text("Sample range: ${lane.sampleMin}–${lane.sampleMax}", color = TextSecondary, fontSize = 11.sp)
        ParameterSlider("Level", lane.level, .2f..1f, { "${(it * 100).toInt()}%" }, { viewModel.setVoiceLane(lane.index, lane.copy(level = it)) })
        ParameterSlider("Voice pan", lane.pan, -1f..1f, { "%.2f".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(pan = it)) })
        ParameterSlider("Voice pitch", lane.pitch, -24f..24f, { "%.1f st".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(pitch = it)) })
        ParameterSlider("Grain spread", lane.grainSpread, .5f..1.5f, { "%.2f".format(it) }, { viewModel.setVoiceLane(lane.index, lane.copy(grainSpread = it)) })
        SmallAction("RANDOMIZE", Modifier.fillMaxWidth()) { viewModel.randomizeVoiceLaneSample(lane.index) }
        }
    }
}

@Composable
private fun SmallAction(label: String, modifier: Modifier = Modifier, accentError: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier.sizeIn(minHeight = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = SurfaceMid, contentColor = if (accentError) ErrorRed else NeonCyan),
        shape = RoundedCornerShape(7.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 10.dp)
    ) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}
