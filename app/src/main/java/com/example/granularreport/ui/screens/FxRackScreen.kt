package com.example.granularreport.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.rotate
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringArrayResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.granularreport.R
import com.example.granularreport.ui.*
import com.example.granularreport.ui.components.*
import com.example.granularreport.ui.theme.*

@Composable
private fun categoryName(category: FxCategory): String = stringResource(
    when (category) {
        FxCategory.FILTER_EQ -> R.string.fx_cat_filter
        FxCategory.TIME -> R.string.fx_cat_time
        FxCategory.MODULATION -> R.string.fx_cat_modulation
        FxCategory.DISTORTION -> R.string.fx_cat_distortion
        FxCategory.DYNAMICS -> R.string.fx_cat_dynamics
        FxCategory.UTILITY -> R.string.fx_cat_utility
    }
)

/** Translations for the short parameter names in the effect catalogue ("CUTOFF|Kesim"). */
@Composable
private fun parameterNames(): Map<String, String> {
    val pairs = stringArrayResource(R.array.fx_param_labels)
    return remember(pairs.toList()) { pairs.associate { it.substringBefore('|') to it.substringAfter('|') } }
}

/** "LOW PASS" → "Low pass"; short names such as EQ stay as they are. */
internal fun readableFxName(name: String): String =
    name.lowercase().replaceFirstChar { it.uppercase() }
        .replace(Regex("\\b(eq|q)\\b", RegexOption.IGNORE_CASE)) { it.value.uppercase() }

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FxRackScreen(viewModel: GranularViewModel) {
    val effects by viewModel.fxEffects.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val spectrum by viewModel.outputSpectrum.collectAsState()
    val spectrumPeaks by viewModel.outputSpectrumPeaks.collectAsState()
    val sampleRate by viewModel.outputSampleRate.collectAsState()
    val allBypassed = effects.isNotEmpty() && effects.none { it.isEnabled }
    val names = parameterNames()
    var showBrowser by remember { mutableStateOf(false) }
    val context = LocalContext.current

    if (effects.isEmpty()) {
        Column(
            Modifier.fillMaxSize().padding(horizontal = 32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Text(stringResource(R.string.fx_empty_title), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
            Spacer(Modifier.height(6.dp))
            Text(stringResource(R.string.fx_empty), color = TextMuted, fontSize = 16.sp, lineHeight = 22.sp, textAlign = TextAlign.Center)
            Spacer(Modifier.height(20.dp))
            ProButton(stringResource(R.string.fx_add_effect), tier = ButtonTier.PRIMARY, icon = AppIcons.Plus) { showBrowser = true }
        }
    } else {
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 10.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            item(key = "actions") {
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    ProButton(
                        stringResource(R.string.fx_add_effect), Modifier.weight(1f), ButtonTier.PRIMARY,
                        enabled = effects.size < FX_MAX_SLOTS, icon = AppIcons.Plus
                    ) { showBrowser = true }
                    ProButton(
                        stringResource(if (allBypassed) R.string.fx_enable_all else R.string.fx_bypass_all), Modifier.weight(1f)
                    ) { viewModel.setAllFxEnabled(allBypassed) }
                }
            }
            items(effects, key = { it.id }) { effect ->
                val index = effects.indexOfFirst { it.id == effect.id }
                FxCard(
                    effect = effect,
                    names = names,
                    canMoveUp = index > 0,
                    canMoveDown = index < effects.lastIndex,
                    modifier = Modifier.animateItemPlacement(),
                    onToggle = { viewModel.toggleFxEffect(effect.id) },
                    onDelete = { viewModel.removeFxEffect(effect.id) },
                    onMove = { viewModel.moveFxEffect(effect.id, it) },
                    onParam = { key, value -> viewModel.setFxParameter(effect.id, key, value) }
                ) {
                    EqCurveCanvas(
                        lowFreq = effect.params["lowFreq"] ?: 120f,
                        lowGain = effect.params["lowGain"] ?: 0f,
                        midFreq = effect.params["midFreq"] ?: 1000f,
                        midGain = effect.params["midGain"] ?: 0f,
                        midQ = effect.params["midQ"] ?: 1f,
                        highFreq = effect.params["highFreq"] ?: 6000f,
                        highGain = effect.params["highGain"] ?: 0f,
                        modifier = Modifier.fillMaxWidth().height(160.dp),
                        sampleRate = sampleRate,
                        spectrum = spectrum,
                        spectrumPeaks = spectrumPeaks,
                        analyzerActive = isPlaying && effect.isEnabled,
                        onParametersChange = { k1, v1, k2, v2 -> viewModel.setFxParameters(effect.id, k1, v1, k2, v2) }
                    )
                }
            }
            item(key = "reset") {
                ProButton(stringResource(R.string.fx_reset), Modifier.fillMaxWidth(), ButtonTier.DANGER) { viewModel.resetFxRack() }
            }
        }
    }

    if (showBrowser) {
        FxBrowserDialog(
            onSelect = { viewModel.addFxEffect(it); showBrowser = false },
            onImportFile = { viewModel.importFxEffects(context, it); showBrowser = false },
            onDismiss = { showBrowser = false }
        )
    }
}

@Composable
private fun FxCard(
    effect: FxEffect,
    names: Map<String, String>,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    modifier: Modifier,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    onParam: (String, Float) -> Unit,
    eqCurve: @Composable () -> Unit
) {
    var expanded by remember(effect.id) { mutableStateOf(false) }
    val chevron by animateFloatAsState(if (expanded) 180f else 0f, label = "chevron")
    val title = readableFxName(effect.type.displayName)
    Column(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(DesignTokens.radiusLarge))
            .background(SurfaceDark)
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = stringResource(if (expanded) R.string.fx_close else R.string.fx_edit)) { expanded = !expanded }
                .padding(start = 4.dp, end = 14.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            IconAction(
                AppIcons.Power,
                title + ": " + stringResource(if (effect.isEnabled) R.string.fx_on else R.string.fx_off),
                tint = if (effect.isEnabled) Accent else TextMuted,
                onClick = onToggle
            )
            Column(Modifier.weight(1f)) {
                Text(title, color = if (effect.isEnabled) TextPrimary else TextMuted, fontSize = 17.sp, fontWeight = FontWeight.Bold)
                Text(categoryName(effect.type.category), color = TextMuted, fontSize = 14.sp)
            }
            Icon(AppIcons.ChevronDown, null, Modifier.size(22.dp).rotate(chevron), tint = TextMuted)
        }
        AnimatedVisibility(expanded) {
            Column(Modifier.padding(start = 12.dp, end = 12.dp, bottom = 10.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                if (effect.type == FxType.PARAM_EQ) eqCurve()
                effect.type.params.forEach { spec ->
                    AudioSlider(
                        label = names[spec.label] ?: readableFxName(spec.label),
                        value = effect.params[spec.key] ?: spec.default,
                        range = spec.min..spec.max,
                        formatter = { formatFxParam(spec, it) },
                        onChange = { onParam(spec.key, it) },
                        containerColor = SurfaceMid,
                        logarithmic = spec.format == FxParamFormat.HZ
                    )
                }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    IconAction(AppIcons.ArrowUp, stringResource(R.string.fx_move_up), enabled = canMoveUp) { onMove(-1) }
                    IconAction(AppIcons.ArrowDown, stringResource(R.string.fx_move_down), enabled = canMoveDown) { onMove(1) }
                    Spacer(Modifier.weight(1f))
                    IconAction(AppIcons.Delete, stringResource(R.string.fx_remove), tint = ErrorRed, onClick = onDelete)
                }
            }
        }
    }
}

@Composable
private fun FxBrowserDialog(onSelect: (FxType) -> Unit, onImportFile: (Uri) -> Unit, onDismiss: () -> Unit) {
    val importLauncher = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) onImportFile(uri)
    }
    val descriptions = stringArrayResource(R.array.fx_descriptions)
    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SurfaceDark,
            shape = RoundedCornerShape(DesignTokens.radiusLarge),
            modifier = Modifier.fillMaxWidth().fillMaxHeight(.86f)
        ) {
            Column(Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(stringResource(R.string.fx_browser_title), Modifier.weight(1f), color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    IconAction(AppIcons.Close, stringResource(R.string.btn_close), onClick = onDismiss)
                }
                LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(end = 8.dp, bottom = 12.dp)) {
                    FxCategory.values().forEach { category ->
                        item(key = category.name) { SectionTitle(categoryName(category)) }
                        items(FxType.values().filter { it.category == category }, key = { it.name }) { type ->
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .clip(RoundedCornerShape(DesignTokens.radiusSmall))
                                    .clickable(role = Role.Button) { onSelect(type) }
                                    .padding(vertical = 9.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Column(Modifier.weight(1f)) {
                                    Text(readableFxName(type.displayName), color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                    Text(
                                        descriptions.getOrElse(type.ordinal) { type.description },
                                        color = TextMuted, fontSize = 14.sp, maxLines = 2, overflow = TextOverflow.Ellipsis
                                    )
                                }
                                Icon(AppIcons.Plus, null, Modifier.size(20.dp), tint = Accent)
                            }
                        }
                    }
                }
                ProButton(
                    stringResource(R.string.fx_browser_add_from_device),
                    Modifier.fillMaxWidth().padding(end = 8.dp, bottom = 12.dp)
                ) { importLauncher.launch(arrayOf("*/*")) }
            }
        }
    }
}
