package com.example.granularreport.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.ui.FxEffect
import com.example.granularreport.ui.FxType
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.theme.*

@Composable
fun FxRackScreen(viewModel: GranularViewModel) {
    val effects by viewModel.fxEffects.collectAsState()
    Column(Modifier.fillMaxSize().background(DeepBlack).padding(12.dp)) {
        Column(Modifier.fillMaxWidth()) {
            Text("FX RACK", color = NeonCyan, fontSize = 16.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.5.sp)
            Text("Gerçek zamanlı native DSP zinciri", color = TextSecondary, fontSize = 12.sp)
            Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FxButton("+ ADD EFFECT", Modifier.weight(1f), enabled = effects.size < FxType.values().size) { viewModel.addNextFxEffect() }
                FxButton("RESET RACK", Modifier.weight(1f)) { viewModel.resetFxRack() }
            }
        }
        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).padding(top = 10.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            items(effects, key = { it.id }) { effect ->
                FxCard(
                    effect = effect,
                    onToggle = { viewModel.toggleFxEffect(effect.id) },
                    onDelete = { viewModel.removeFxEffect(effect.id) },
                    onParam = { key, value -> viewModel.setFxParameter(effect.id, key, value) }
                )
            }
            if (effects.isEmpty()) item { Text("Rack boş · ADD ile efekt ekleyin", color = TextMuted, modifier = Modifier.padding(24.dp)) }
        }
    }
}

@Composable
private fun FxCard(effect: FxEffect, onToggle: () -> Unit, onDelete: () -> Unit, onParam: (String, Float) -> Unit) {
    var expanded by remember(effect.id) { mutableStateOf(false) }
    Surface(color = SurfaceDark, shape = RoundedCornerShape(10.dp), border = BorderStroke(1.dp, if (effect.isEnabled) NeonCyan else BorderColor)) {
        Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Column(Modifier.weight(1f)) {
                    Text(effect.type.displayName, color = if (effect.isEnabled) NeonCyan else TextPrimary, fontSize = 15.sp, fontWeight = FontWeight.Bold)
                    Text(effect.summary, color = TextSecondary, fontSize = 11.sp)
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                FxButton(if (effect.isEnabled) "ON" else "OFF", Modifier.weight(1f), active = effect.isEnabled, onClick = onToggle)
                FxButton(if (expanded) "HIDE" else "EDIT", Modifier.weight(1f), onClick = { expanded = !expanded })
                FxButton("DEL", Modifier.weight(1f), error = true, onClick = onDelete)
            }
            if (expanded) {
            when (effect.type) {
                FxType.FILTER -> FxSlider("Cutoff", effect.params["cutoff"] ?: .65f, 0f..1f, { "${(it * 100).toInt()}%" }) { onParam("cutoff", it) }
                FxType.DELAY -> {
                    FxSlider("Time", effect.params["time"] ?: .3f, .05f..1.5f, { "${(it * 1000).toInt()} ms" }) { onParam("time", it) }
                    FxSlider("Feedback", effect.params["feedback"] ?: .45f, 0f .. .92f, { "${(it * 100).toInt()}%" }) { onParam("feedback", it) }
                }
                FxType.REVERB -> FxSlider("Decay", effect.params["decay"] ?: .78f, 0f .. .95f, { "${(it * 100).toInt()}%" }) { onParam("decay", it) }
                FxType.CHORUS -> {
                    FxSlider("Rate", effect.params["rate"] ?: 1f, .1f..5f, { "%.1f Hz".format(it) }) { onParam("rate", it) }
                    FxSlider("Depth", effect.params["depth"] ?: .005f, .001f .. .02f, { "%.1f ms".format(it * 1000) }) { onParam("depth", it) }
                }
            }
            FxSlider("Mix", effect.params["mix"] ?: 1f, 0f..1f, { "${(it * 100).toInt()}%" }) { onParam("mix", it) }
            }
        }
    }
}

@Composable
private fun FxSlider(label: String, value: Float, range: ClosedFloatingPointRange<Float>, format: (Float) -> String, onChange: (Float) -> Unit) {
    Column {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, color = TextSecondary, fontSize = 13.sp, fontWeight = FontWeight.Medium)
            Text(format(value), color = NeonCyan, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
        Slider(value.coerceIn(range), onChange, valueRange = range, colors = SliderDefaults.colors(thumbColor = NeonCyan, activeTrackColor = NeonCyan, inactiveTrackColor = SurfaceMid))
    }
}

@Composable
private fun FxButton(label: String, modifier: Modifier = Modifier, enabled: Boolean = true, active: Boolean = false, error: Boolean = false, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.sizeIn(minHeight = 48.dp),
        colors = ButtonDefaults.buttonColors(containerColor = if (active) NeonCyan else SurfaceMid, contentColor = if (active) DeepBlack else if (error) ErrorRed else NeonCyan),
        shape = RoundedCornerShape(7.dp),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(horizontal = 12.dp)
    ) { Text(label, fontSize = 11.sp, fontWeight = FontWeight.Bold, maxLines = 1) }
}
