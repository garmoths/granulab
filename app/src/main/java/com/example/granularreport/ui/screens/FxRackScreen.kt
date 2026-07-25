package com.example.granularreport.ui.screens

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.R
import com.example.granularreport.ui.FxEffect
import com.example.granularreport.ui.FxType
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.components.EqCurveCanvas
import com.example.granularreport.ui.components.neonPulse
import com.example.granularreport.ui.components.pressScale
import com.example.granularreport.ui.theme.*
import kotlin.math.pow

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FxRackScreen(viewModel: GranularViewModel) {
    val effects by viewModel.fxEffects.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val outputSpectrum by viewModel.outputSpectrum.collectAsState()
    val allBypassed = effects.isNotEmpty() && effects.none { it.isEnabled }
    val orderedEffects = effects.sortedBy { effect ->
        when (effect.type) {
            FxType.EQ -> 0
            FxType.CHORUS -> 1
            FxType.FILTER -> 2
            FxType.DELAY -> 3
            FxType.REVERB -> 4
        }
    }

    Column(Modifier.fillMaxSize().background(DeepBlack.copy(alpha = .72f)).padding(horizontal = 12.dp)) {
        Row(
            Modifier.fillMaxWidth().padding(top = 9.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(stringResource(R.string.fx_signal_chain), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp, letterSpacing = 1.4.sp)
                Text(stringResource(R.string.fx_title), color = NeonCyanBright, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
            }
            Column(horizontalAlignment = Alignment.End) {
                Text(stringResource(R.string.fx_dsp_state), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                Text(if (isPlaying) stringResource(R.string.fx_dsp_active) else stringResource(R.string.fx_dsp_idle), color = if (isPlaying) NeonCyan else TextMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
            }
        }

        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            FxButton(
                label = if (allBypassed) stringResource(R.string.fx_enable_all) else stringResource(R.string.fx_bypass_all),
                modifier = Modifier.weight(1f),
                active = allBypassed
            ) { viewModel.setAllFxEnabled(allBypassed) }
            FxButton(stringResource(R.string.fx_add_effect), Modifier.weight(1f), enabled = effects.size < FxType.values().size) {
                viewModel.addNextFxEffect()
            }
            FxButton(stringResource(R.string.fx_reset), Modifier.weight(1f)) { viewModel.resetFxRack() }
        }

        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(orderedEffects, key = { it.id }) { effect ->
                FxCard(
                    effect = effect,
                    modifier = Modifier.animateItemPlacement(
                        spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                    onToggle = { viewModel.toggleFxEffect(effect.id) },
                    onDelete = { viewModel.removeFxEffect(effect.id) },
                    onParam = { key, value -> viewModel.setFxParameter(effect.id, key, value) }
                )
            }
            if (effects.isEmpty()) {
                item {
                    Text(
                        stringResource(R.string.fx_empty),
                        color = TextMuted,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 10.sp,
                        modifier = Modifier.padding(24.dp)
                    )
                }
            }
            item {
                MasterSpectrum(outputSpectrum, isPlaying, Modifier.fillMaxWidth().height(86.dp))
                Spacer(Modifier.height(8.dp))
            }
        }
    }
}

@Composable
private fun FxCard(
    effect: FxEffect,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onParam: (String, Float) -> Unit
) {
    var expanded by remember(effect.id) { mutableStateOf(false) }
    val accent = when (effect.type) {
        FxType.FILTER -> NeonPink
        FxType.DELAY -> Color(0xFFB9C7E0)
        FxType.EQ -> Color(0xFFFFC66B)
        else -> NeonCyan
    }
    val chainSlot = when (effect.type) {
        FxType.EQ -> 1
        FxType.CHORUS -> 2
        FxType.FILTER -> 3
        FxType.DELAY -> 4
        FxType.REVERB -> 5
    }
    Surface(
        color = SurfaceDark.copy(alpha = .92f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, if (effect.isEnabled) accent.copy(alpha = .55f) else BorderColor),
        modifier = modifier
            .neonPulse(accent, enabled = effect.isEnabled, cornerRadius = 4.dp)
            .animateContentSize(tween(220, easing = FastOutSlowInEasing))
    ) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(7.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.width(3.dp).height(35.dp).background(if (effect.isEnabled) accent else BorderColor))
                Spacer(Modifier.width(9.dp))
                Column(Modifier.weight(1f)) {
                    Text("FX 0$chainSlot", color = accent.copy(alpha = .7f), fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                    val fxTypeName = when (effect.type) {
                        com.example.granularreport.ui.FxType.FILTER -> stringResource(R.string.fx_type_filter)
                        com.example.granularreport.ui.FxType.DELAY -> stringResource(R.string.fx_type_delay)
                        com.example.granularreport.ui.FxType.REVERB -> stringResource(R.string.fx_type_reverb)
                        com.example.granularreport.ui.FxType.CHORUS -> stringResource(R.string.fx_type_chorus)
                        com.example.granularreport.ui.FxType.EQ -> stringResource(R.string.fx_type_eq)
                    }
                    Text(fxTypeName, color = if (effect.isEnabled) accent else TextPrimary, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.sp)
                }
                Column(horizontalAlignment = Alignment.End) {
                    Text(if (effect.isEnabled) stringResource(R.string.fx_state_active) else stringResource(R.string.fx_state_bypassed), color = if (effect.isEnabled) TextPrimary else TextMuted, fontFamily = FontFamily.Monospace, fontSize = 9.sp)
                    val fxSummary = when (effect.type) {
                        com.example.granularreport.ui.FxType.FILTER -> stringResource(R.string.fx_summary_filter)
                        com.example.granularreport.ui.FxType.DELAY -> stringResource(R.string.fx_summary_delay)
                        com.example.granularreport.ui.FxType.REVERB -> stringResource(R.string.fx_summary_reverb)
                        com.example.granularreport.ui.FxType.CHORUS -> stringResource(R.string.fx_summary_chorus)
                        com.example.granularreport.ui.FxType.EQ -> stringResource(R.string.fx_summary_eq)
                    }
                    Text(fxSummary.uppercase(), color = TextMuted, fontSize = 8.sp, maxLines = 1)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FxButton(if (effect.isEnabled) stringResource(R.string.fx_on) else stringResource(R.string.fx_off), Modifier.weight(1f), active = effect.isEnabled, onClick = onToggle)
                FxButton(if (expanded) stringResource(R.string.fx_close) else stringResource(R.string.fx_edit), Modifier.weight(1f), onClick = { expanded = !expanded })
                FxButton(stringResource(R.string.fx_remove), Modifier.weight(1f), error = true, onClick = onDelete)
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    when (effect.type) {
                        FxType.FILTER -> {
                            FxSlider(stringResource(R.string.fx_cutoff), effect.params["cutoff"] ?: .65f, 0f..1f, ::formatFilterCutoff) { onParam("cutoff", it) }
                            FxSlider(stringResource(R.string.fx_reso), effect.params["reso"] ?: .15f, 0f..1f, { "${(it * 100).toInt()}%" }) { onParam("reso", it) }
                        }
                        FxType.DELAY -> {
                            FxSlider(stringResource(R.string.fx_time), effect.params["time"] ?: .3f, .05f..1.5f, { "${(it * 1000).toInt()} ms" }) { onParam("time", it) }
                            FxSlider(stringResource(R.string.fx_feedback), effect.params["feedback"] ?: .45f, 0f.. .92f, { "${(it * 100).toInt()}%" }) { onParam("feedback", it) }
                        }
                        FxType.REVERB -> {
                            FxSlider(stringResource(R.string.fx_decay), effect.params["decay"] ?: .78f, 0f.. .95f, { "${(it * 100).toInt()}%" }) { onParam("decay", it) }
                            FxSlider(stringResource(R.string.fx_damping), effect.params["damping"] ?: .35f, 0f..1f, { "${(it * 100).toInt()}%" }) { onParam("damping", it) }
                            FxSlider(stringResource(R.string.fx_reverb_size), effect.params["size"] ?: .7f, 0f..1f, { "${(it * 100).toInt()}%" }) { onParam("size", it) }
                            FxSlider(stringResource(R.string.fx_reverb_pre_delay), effect.params["preDelay"] ?: 0f, 0f..100f, { "${it.toInt()} ms" }) { onParam("preDelay", it) }
                            FxSlider(stringResource(R.string.fx_reverb_width), effect.params["width"] ?: 1f, 0f..2f, { "%.0f%%".format(it * 50) }) { onParam("width", it) }
                        }
                        FxType.CHORUS -> {
                            FxSlider(stringResource(R.string.fx_rate), effect.params["rate"] ?: 1f, .1f..5f, { "%.1f Hz".format(it) }) { onParam("rate", it) }
                            FxSlider(stringResource(R.string.fx_depth), effect.params["depth"] ?: .005f, .001f.. .02f, { "%.1f ms".format(it * 1000) }) { onParam("depth", it) }
                        }
                        FxType.EQ -> {
                            EqCurveCanvas(
                                lowFreq = effect.params["lowFreq"] ?: 120f,
                                lowGain = effect.params["lowGain"] ?: 0f,
                                midFreq = effect.params["midFreq"] ?: 1000f,
                                midGain = effect.params["midGain"] ?: 0f,
                                midQ = effect.params["midQ"] ?: 1f,
                                highFreq = effect.params["highFreq"] ?: 6000f,
                                highGain = effect.params["highGain"] ?: 0f,
                                modifier = Modifier.fillMaxWidth().height(96.dp).padding(vertical = 4.dp)
                            )
                            val lowLbl = stringResource(R.string.fx_eq_low)
                            val midLbl = stringResource(R.string.fx_eq_mid)
                            val highLbl = stringResource(R.string.fx_eq_high)
                            val gainLbl = stringResource(R.string.fx_eq_gain)
                            val freqLbl = stringResource(R.string.fx_eq_freq)
                            val qLbl = stringResource(R.string.fx_eq_q)
                            FxSlider("$lowLbl · $gainLbl", effect.params["lowGain"] ?: 0f, -15f..15f, ::formatDb) { onParam("lowGain", it) }
                            FxSlider("$lowLbl · $freqLbl", effect.params["lowFreq"] ?: 120f, 20f..500f, ::formatHz) { onParam("lowFreq", it) }
                            FxSlider("$midLbl · $gainLbl", effect.params["midGain"] ?: 0f, -15f..15f, ::formatDb) { onParam("midGain", it) }
                            FxSlider("$midLbl · $freqLbl", effect.params["midFreq"] ?: 1000f, 200f..8000f, ::formatHz) { onParam("midFreq", it) }
                            FxSlider("$midLbl · $qLbl", effect.params["midQ"] ?: 1f, .3f..6f, { "%.1f".format(it) }) { onParam("midQ", it) }
                            FxSlider("$highLbl · $gainLbl", effect.params["highGain"] ?: 0f, -15f..15f, ::formatDb) { onParam("highGain", it) }
                            FxSlider("$highLbl · $freqLbl", effect.params["highFreq"] ?: 6000f, 1500f..18000f, ::formatHz) { onParam("highFreq", it) }
                        }
                    }
                    FxSlider(stringResource(R.string.fx_wet_dry), effect.params["mix"] ?: 1f, 0f..1f, { "${(it * 100).toInt()}%" }) { onParam("mix", it) }
                }
            }
        }
    }
}

private fun formatFilterCutoff(normalized: Float): String {
    val hertz = 80f * 200f.pow(normalized.coerceIn(0f, 1f))
    return if (hertz < 1000f) "${hertz.toInt()} Hz" else "%.1f kHz".format(hertz / 1000f)
}

private fun formatHz(hz: Float): String =
    if (hz < 1000f) "${hz.toInt()} Hz" else "%.2f kHz".format(hz / 1000f)

private fun formatDb(db: Float): String = "%+.1f dB".format(db)

@Composable
private fun FxSlider(
    label: String,
    value: Float,
    range: ClosedFloatingPointRange<Float>,
    format: (Float) -> String,
    onChange: (Float) -> Unit
) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label.uppercase(), color = TextSecondary, fontFamily = FontFamily.Monospace, fontSize = 9.sp, letterSpacing = .7.sp)
            Text(format(value), color = NeonCyan, fontFamily = FontFamily.Monospace, fontSize = 10.sp, fontWeight = FontWeight.Bold)
        }
        Slider(
            value.coerceIn(range),
            onChange,
            valueRange = range,
            colors = SliderDefaults.colors(thumbColor = NeonPink, activeTrackColor = NeonCyan, inactiveTrackColor = SurfaceLight)
        )
    }
}

@Composable
private fun FxButton(
    label: String,
    modifier: Modifier = Modifier,
    enabled: Boolean = true,
    active: Boolean = false,
    error: Boolean = false,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier
            .sizeIn(minHeight = 44.dp)
            .neonPulse(NeonCyan, enabled = enabled && active)
            .pressScale(enabled = enabled),
        colors = ButtonDefaults.buttonColors(
            containerColor = if (active) NeonCyan else SurfaceMid,
            contentColor = if (active) DeepBlack else if (error) ErrorRed else NeonCyan
        ),
        border = BorderStroke(1.dp, if (active) NeonCyan else BorderColor),
        shape = RoundedCornerShape(3.dp),
        contentPadding = PaddingValues(horizontal = 6.dp)
    ) {
        Text(label, fontFamily = FontFamily.Monospace, fontSize = 8.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

@Composable
private fun MasterSpectrum(spectrum: FloatArray, active: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = SurfaceDark.copy(alpha = .9f),
        shape = RoundedCornerShape(4.dp),
        border = BorderStroke(1.dp, BorderColor)
    ) {
        Box {
            Canvas(Modifier.fillMaxSize().padding(10.dp)) {
                val bars = spectrum.size.coerceAtLeast(1)
                val gap = 3f
                val barWidth = (size.width - gap * (bars - 1)) / bars
                repeat(bars) { index ->
                    val energy = spectrum.getOrElse(index) { 0f }.coerceIn(0f, 1f)
                    drawLine(
                        color = if (active) {
                            NeonCyan.copy(alpha = .2f + energy * .8f)
                        } else {
                            TextMuted.copy(alpha = .28f)
                        },
                        start = Offset(index * (barWidth + gap), size.height),
                        end = Offset(index * (barWidth + gap), size.height * (1f - energy)),
                        strokeWidth = barWidth
                    )
                }
            }
            Text(stringResource(R.string.fx_master_spectrum), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp, modifier = Modifier.padding(8.dp))
        }
    }
}
