package com.example.granularreport.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import com.example.granularreport.R
import com.example.granularreport.ui.FX_MAX_SLOTS
import com.example.granularreport.ui.FxCategory
import com.example.granularreport.ui.FxEffect
import com.example.granularreport.ui.FxType
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.SpectrumAnalyzer
import com.example.granularreport.ui.formatFxParam
import com.example.granularreport.ui.components.AudioSlider
import com.example.granularreport.ui.components.ButtonTier
import com.example.granularreport.ui.components.DesignTokens
import com.example.granularreport.ui.components.EqCurveCanvas
import com.example.granularreport.ui.components.GradientAccentBar
import com.example.granularreport.ui.components.ProButton
import com.example.granularreport.ui.components.neonPulse
import com.example.granularreport.ui.components.pressScale
import com.example.granularreport.ui.theme.*
import kotlin.math.ln

// ── FX Rack: FL Studio tarzı modüler efekt zinciri ──────────────────────────
// 32 slot, 36 efekt tipi; aynı efekt birden fazla kez eklenebilir. Üstte
// gerçek zamanlı Spectrum Analyzer (20 Hz – 20 kHz, dB ölçeği) yer alır.

@OptIn(ExperimentalFoundationApi::class)
@Composable
fun FxRackScreen(viewModel: GranularViewModel) {
    val effects by viewModel.fxEffects.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val outputSpectrum by viewModel.outputSpectrum.collectAsState()
    val outputSpectrumPeaks by viewModel.outputSpectrumPeaks.collectAsState()
    val allBypassed = effects.isNotEmpty() && effects.none { it.isEnabled }
    var showBrowser by remember { mutableStateOf(false) }
    val context = LocalContext.current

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
                Text(stringResource(R.string.fx_slots_used, effects.size, FX_MAX_SLOTS), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp)
                Text(
                    if (isPlaying) stringResource(R.string.fx_dsp_active) else stringResource(R.string.fx_dsp_idle),
                    color = if (isPlaying) NeonCyan else TextMuted,
                    fontFamily = FontFamily.Monospace, fontSize = 9.sp
                )
            }
        }

        SpectrumAnalyzerPanel(outputSpectrum, outputSpectrumPeaks, isPlaying, Modifier.fillMaxWidth().height(120.dp))

        Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            ProButton(
                label = stringResource(R.string.fx_add_effect),
                modifier = Modifier.weight(1.3f),
                tier = ButtonTier.PRIMARY,
                enabled = effects.size < FX_MAX_SLOTS,
                onClick = { showBrowser = true }
            )
            ProButton(
                label = if (allBypassed) stringResource(R.string.fx_enable_all) else stringResource(R.string.fx_bypass_all),
                modifier = Modifier.weight(1f),
                tier = ButtonTier.SECONDARY,
                active = allBypassed,
                enabled = effects.isNotEmpty(),
                onClick = { viewModel.setAllFxEnabled(allBypassed) }
            )
            ProButton(
                label = stringResource(R.string.fx_reset),
                modifier = Modifier.weight(.8f),
                tier = ButtonTier.DANGER,
                enabled = effects.isNotEmpty(),
                onClick = { viewModel.resetFxRack() }
            )
        }

        LazyColumn(
            Modifier.fillMaxWidth().weight(1f).padding(top = 8.dp),
            verticalArrangement = Arrangement.spacedBy(7.dp)
        ) {
            items(effects, key = { it.id }) { effect ->
                val index = effects.indexOfFirst { it.id == effect.id }
                FxCard(
                    effect = effect,
                    slotIndex = index,
                    slotCount = effects.size,
                    modifier = Modifier.animateItemPlacement(
                        spring(
                            dampingRatio = Spring.DampingRatioMediumBouncy,
                            stiffness = Spring.StiffnessMediumLow
                        )
                    ),
                    onToggle = { viewModel.toggleFxEffect(effect.id) },
                    onDelete = { viewModel.removeFxEffect(effect.id) },
                    onMove = { delta -> viewModel.moveFxEffect(effect.id, delta) },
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
            item { Spacer(Modifier.height(8.dp)) }
        }
    }

    if (showBrowser) {
        FxBrowserDialog(
            userEffects = effects,
            onSelect = { type ->
                viewModel.addFxEffect(type)
                showBrowser = false
            },
            onImportFile = { uri ->
                viewModel.importFxEffects(context, uri)
                showBrowser = false
            },
            onDismiss = { showBrowser = false }
        )
    }
}

// ── Spectrum Analyzer Paneli ────────────────────────────────────────────────
// X ekseni: 20 Hz – 20 kHz (logaritmik), Y ekseni: 0 .. -84 dB. Sinyali
// değiştirmez, yalnızca motor çıkışını görselleştirir.

@Composable
private fun SpectrumAnalyzerPanel(spectrum: FloatArray, peaks: FloatArray, active: Boolean, modifier: Modifier = Modifier) {
    Surface(
        modifier = modifier,
        color = SurfaceDark.copy(alpha = .95f),
        shape = RoundedCornerShape(DesignTokens.radiusMedium),
        border = BorderStroke(1.dp, if (active) NeonCyan.copy(alpha = .25f) else BorderColor.copy(alpha = .4f)),
        shadowElevation = 2.dp
    ) {
        Box {
            Canvas(Modifier.fillMaxSize().padding(start = 8.dp, end = 30.dp, top = 18.dp, bottom = 14.dp)) {
                val w = size.width
                val h = size.height
                val gridColor = BorderColor.copy(alpha = .35f)
                val dash = PathEffect.dashPathEffect(floatArrayOf(3f, 5f))

                // Yatay dB ızgarası: her -12 dB'de bir çizgi (0 .. -84)
                for (db in 0..84 step 12) {
                    val y = h * db / 84f
                    drawLine(gridColor, Offset(0f, y), Offset(w, y), 1f, pathEffect = dash)
                }
                // Dikey frekans ızgarası: 100 Hz, 1 kHz, 10 kHz işaretleri
                val logRange = ln(SpectrumAnalyzer.MAX_FREQ / SpectrumAnalyzer.MIN_FREQ)
                listOf(50f, 100f, 500f, 1000f, 5000f, 10000f).forEach { freq ->
                    val x = w * (ln(freq / SpectrumAnalyzer.MIN_FREQ) / logRange)
                    drawLine(gridColor, Offset(x, 0f), Offset(x, h), 1f, pathEffect = dash)
                }

                // Bant çubukları
                val bars = spectrum.size.coerceAtLeast(1)
                val gap = 1.5f
                val barWidth = (w - gap * (bars - 1)) / bars
                repeat(bars) { index ->
                    val energy = spectrum.getOrElse(index) { 0f }.coerceIn(0f, 1f)
                    if (energy <= 0.004f) return@repeat
                    val x = index * (barWidth + gap) + barWidth / 2f
                    val color = if (active) {
                        // Yüksek enerji camgöbeğinden pembeye kayar (klip uyarısı hissi)
                        if (energy > .86f) NeonPink.copy(alpha = .9f)
                        else NeonCyan.copy(alpha = .25f + energy * .75f)
                    } else {
                        TextMuted.copy(alpha = .25f)
                    }
                    drawLine(
                        color = color,
                        start = Offset(x, h),
                        end = Offset(x, h * (1f - energy)),
                        strokeWidth = barWidth
                    )
                }
                // Peak-hold işaretleri: tepe değeri bir süre asılı kalır, sonra süzülür
                repeat(bars) { index ->
                    val peak = peaks.getOrElse(index) { 0f }.coerceIn(0f, 1f)
                    if (peak <= 0.012f) return@repeat
                    val x0 = index * (barWidth + gap)
                    val y = h * (1f - peak)
                    drawLine(
                        color = if (active) NeonCyanBright.copy(alpha = .85f) else TextMuted.copy(alpha = .3f),
                        start = Offset(x0, y),
                        end = Offset(x0 + barWidth, y),
                        strokeWidth = 1.6f
                    )
                }
            }
            // Eksen etiketleri
            Text(
                stringResource(R.string.fx_spectrum_analyzer),
                color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp,
                modifier = Modifier.padding(start = 8.dp, top = 5.dp)
            )
            Column(
                Modifier.align(Alignment.CenterEnd).padding(end = 4.dp).fillMaxHeight().padding(top = 16.dp, bottom = 12.dp),
                verticalArrangement = Arrangement.SpaceBetween,
                horizontalAlignment = Alignment.End
            ) {
                listOf("0", "-24", "-48", "-84").forEach {
                    Text(it, color = TextMuted.copy(alpha = .8f), fontFamily = FontFamily.Monospace, fontSize = 7.sp)
                }
            }
            Row(
                Modifier.align(Alignment.BottomStart).fillMaxWidth().padding(start = 8.dp, end = 30.dp, bottom = 2.dp)
            ) {
                // 20 Hz-20 kHz log ölçeğinde yaklaşık konumlar
                Text("100", color = TextMuted.copy(alpha = .8f), fontFamily = FontFamily.Monospace, fontSize = 7.sp, modifier = Modifier.weight(.233f))
                Text("1k", color = TextMuted.copy(alpha = .8f), fontFamily = FontFamily.Monospace, fontSize = 7.sp, modifier = Modifier.weight(.333f))
                Text("10k", color = TextMuted.copy(alpha = .8f), fontFamily = FontFamily.Monospace, fontSize = 7.sp, modifier = Modifier.weight(.434f))
            }
        }
    }
}

// ── Efekt Kartı ─────────────────────────────────────────────────────────────

private fun categoryAccent(category: FxCategory): Color = when (category) {
    FxCategory.FILTER_EQ -> Color(0xFFFFC66B)
    FxCategory.TIME -> Color(0xFFB9C7E0)
    FxCategory.MODULATION -> NeonCyan
    FxCategory.DISTORTION -> NeonPink
    FxCategory.DYNAMICS -> Color(0xFF8BE98B)
    FxCategory.UTILITY -> Color(0xFFC9A2FF)
}

@Composable
private fun FxCard(
    effect: FxEffect,
    slotIndex: Int,
    slotCount: Int,
    modifier: Modifier = Modifier,
    onToggle: () -> Unit,
    onDelete: () -> Unit,
    onMove: (Int) -> Unit,
    onParam: (String, Float) -> Unit
) {
    var expanded by remember(effect.id) { mutableStateOf(false) }
    val accent = categoryAccent(effect.type.category)
    Surface(
        color = SurfaceDark.copy(alpha = .95f),
        shape = RoundedCornerShape(DesignTokens.radiusMedium),
        border = BorderStroke(1.dp, if (effect.isEnabled) accent.copy(alpha = .45f) else BorderColor.copy(alpha = .3f)),
        shadowElevation = if (effect.isEnabled) 4.dp else 1.dp,
        modifier = modifier
            .neonPulse(accent, enabled = effect.isEnabled, cornerRadius = DesignTokens.radiusMedium)
            .animateContentSize(tween(220, easing = FastOutSlowInEasing))
    ) {
        Column(Modifier.fillMaxWidth().padding(DesignTokens.spacingMd), verticalArrangement = Arrangement.spacedBy(DesignTokens.spacingSm)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                GradientAccentBar(color = if (effect.isEnabled) accent else BorderColor, isActive = effect.isEnabled)
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(
                        stringResource(R.string.fx_slot, slotIndex + 1) + " · " + effect.type.category.displayName,
                        color = accent.copy(alpha = .7f), fontFamily = FontFamily.Monospace, fontSize = 8.sp
                    )
                    Text(
                        effect.type.displayName,
                        color = if (effect.isEnabled) accent else TextPrimary,
                        fontFamily = FontFamily.Monospace, fontSize = 14.sp,
                        fontWeight = FontWeight.Bold, letterSpacing = 1.sp
                    )
                }
                // Zincir sırası taşıma okları
                MoveArrow("▲", enabled = slotIndex > 0) { onMove(-1) }
                Spacer(Modifier.width(4.dp))
                MoveArrow("▼", enabled = slotIndex < slotCount - 1) { onMove(1) }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DesignTokens.spacingSm)) {
                ProButton(
                    label = if (effect.isEnabled) stringResource(R.string.fx_on) else stringResource(R.string.fx_off),
                    modifier = Modifier.weight(1f),
                    tier = ButtonTier.PRIMARY,
                    active = effect.isEnabled,
                    onClick = onToggle
                )
                ProButton(
                    label = if (expanded) stringResource(R.string.fx_close) else stringResource(R.string.fx_edit),
                    modifier = Modifier.weight(1f),
                    tier = ButtonTier.SECONDARY,
                    onClick = { expanded = !expanded }
                )
                ProButton(
                    label = stringResource(R.string.fx_remove),
                    modifier = Modifier.weight(1f),
                    tier = ButtonTier.DANGER,
                    onClick = onDelete
                )
            }
            AnimatedVisibility(visible = expanded) {
                Column {
                    if (effect.type == FxType.PARAM_EQ) {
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
                    }
                    // Parametreler doğrudan katalog spec'inden üretilir
                    effect.type.params.forEach { spec ->
                        AudioSlider(
                            label = spec.label,
                            value = effect.params[spec.key] ?: spec.default,
                            range = spec.min..spec.max,
                            formatter = { formatFxParam(spec, it) },
                            onChange = { onParam(spec.key, it) }
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun MoveArrow(symbol: String, enabled: Boolean, onClick: () -> Unit) {
    Surface(
        color = SurfaceMid.copy(alpha = if (enabled) .9f else .4f),
        shape = RoundedCornerShape(6.dp),
        border = BorderStroke(1.dp, BorderColor.copy(alpha = if (enabled) .6f else .25f)),
        modifier = Modifier
            .size(30.dp)
            .pressScale(enabled = enabled)
            .clickable(enabled = enabled, onClick = onClick)
    ) {
        Box(contentAlignment = Alignment.Center) {
            Text(
                symbol,
                color = if (enabled) NeonCyan else TextMuted.copy(alpha = .4f),
                fontSize = 11.sp
            )
        }
    }
}

// ── Efekt Tarayıcısı (FL Studio "add effect" tarzı) ─────────────────────────

@Composable
private fun FxBrowserDialog(
    userEffects: List<FxEffect>,
    onSelect: (FxType) -> Unit,
    onImportFile: (Uri) -> Unit,
    onDismiss: () -> Unit
) {
    // Cihazdan uyumlu efekt dosyası (.granulab / json) seçtirir
    val importLauncher = rememberLauncherForActivityResult(
        ActivityResultContracts.OpenDocument()
    ) { uri -> if (uri != null) onImportFile(uri) }

    Dialog(onDismissRequest = onDismiss) {
        Surface(
            color = SurfaceDark,
            shape = RoundedCornerShape(DesignTokens.radiusLarge),
            border = BorderStroke(1.dp, NeonCyan.copy(alpha = .35f)),
            modifier = Modifier.fillMaxWidth().fillMaxHeight(.86f)
        ) {
            Column(Modifier.padding(14.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Column(Modifier.weight(1f)) {
                        Text(stringResource(R.string.fx_browser_subtitle), color = TextMuted, fontFamily = FontFamily.Monospace, fontSize = 8.sp, letterSpacing = 1.4.sp)
                        Text(stringResource(R.string.fx_browser_title), color = NeonCyanBright, fontFamily = FontFamily.Monospace, fontSize = 14.sp, fontWeight = FontWeight.Bold, letterSpacing = 1.2.sp)
                    }
                    Surface(
                        color = SurfaceMid.copy(alpha = .7f),
                        shape = RoundedCornerShape(6.dp),
                        border = BorderStroke(1.dp, NeonCyan.copy(alpha = .4f)),
                        modifier = Modifier
                            .pressScale()
                            .clickable { importLauncher.launch(arrayOf("*/*")) }
                    ) {
                        Text(
                            stringResource(R.string.fx_browser_add_from_device),
                            color = NeonCyan,
                            fontFamily = FontFamily.Monospace,
                            fontSize = 8.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp,
                            modifier = Modifier.padding(horizontal = 8.dp, vertical = 5.dp)
                        )
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(
                        "✕",
                        color = TextMuted,
                        fontSize = 16.sp,
                        modifier = Modifier.pressScale().clickable(onClick = onDismiss).padding(6.dp)
                    )
                }
                Spacer(Modifier.height(8.dp))
                LazyColumn(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    FxCategory.values().forEach { category ->
                        val types = FxType.values().filter { it.category == category }
                        item(key = "cat_${category.name}") {
                            Row(
                                Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                                verticalAlignment = Alignment.CenterVertically
                            ) {
                                Box(
                                    Modifier.size(7.dp).background(categoryAccent(category), RoundedCornerShape(2.dp))
                                )
                                Spacer(Modifier.width(7.dp))
                                Text(
                                    category.displayName,
                                    color = categoryAccent(category),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 10.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.2.sp
                                )
                            }
                        }
                        items(types, key = { it.name }) { type ->
                            Surface(
                                color = SurfaceMid.copy(alpha = .6f),
                                shape = RoundedCornerShape(DesignTokens.radiusSmall),
                                border = BorderStroke(1.dp, BorderColor.copy(alpha = .35f)),
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .pressScale()
                                    .clickable { onSelect(type) }
                            ) {
                                Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                    Column(Modifier.weight(1f)) {
                                        Text(
                                            type.displayName,
                                            color = TextPrimary,
                                            fontFamily = FontFamily.Monospace,
                                            fontSize = 11.sp,
                                            fontWeight = FontWeight.Bold
                                        )
                                        Text(
                                            type.description,
                                            color = TextMuted,
                                            fontSize = 9.sp,
                                            maxLines = 1
                                        )
                                    }
                                    Text("+", color = categoryAccent(category), fontSize = 16.sp, fontWeight = FontWeight.Bold)
                                }
                            }
                        }
                    }
                    // ── Kullanıcının rafındaki efektler (en altta, kategori gibi) ──
                    item(key = "cat_user_fx") {
                        Row(
                            Modifier.fillMaxWidth().padding(top = 10.dp, bottom = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(
                                Modifier.size(7.dp).background(NeonCyanBright, RoundedCornerShape(2.dp))
                            )
                            Spacer(Modifier.width(7.dp))
                            Text(
                                stringResource(R.string.fx_browser_your_effects),
                                color = NeonCyanBright,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 10.sp,
                                fontWeight = FontWeight.Bold,
                                letterSpacing = 1.2.sp
                            )
                        }
                    }
                    if (userEffects.isEmpty()) {
                        item(key = "user_fx_empty") {
                            Text(
                                stringResource(R.string.fx_browser_your_effects_empty),
                                color = TextMuted,
                                fontFamily = FontFamily.Monospace,
                                fontSize = 9.sp,
                                modifier = Modifier.padding(horizontal = 10.dp, vertical = 6.dp)
                            )
                        }
                    }
                    itemsIndexed(userEffects, key = { _, effect -> "user_${effect.id}" }) { index, effect ->
                        val accent = categoryAccent(effect.type.category)
                        Surface(
                            color = SurfaceMid.copy(alpha = .6f),
                            shape = RoundedCornerShape(DesignTokens.radiusSmall),
                            border = BorderStroke(1.dp, accent.copy(alpha = if (effect.isEnabled) .45f else .2f)),
                            modifier = Modifier
                                .fillMaxWidth()
                                .pressScale()
                                .clickable { onSelect(effect.type) }
                        ) {
                            Row(Modifier.padding(horizontal = 10.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                Text(
                                    stringResource(R.string.fx_slot, index + 1),
                                    color = accent.copy(alpha = .8f),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 9.sp
                                )
                                Spacer(Modifier.width(10.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(
                                        effect.type.displayName,
                                        color = if (effect.isEnabled) TextPrimary else TextMuted,
                                        fontFamily = FontFamily.Monospace,
                                        fontSize = 11.sp,
                                        fontWeight = FontWeight.Bold
                                    )
                                    Text(
                                        effect.type.category.displayName,
                                        color = TextMuted,
                                        fontSize = 9.sp,
                                        maxLines = 1
                                    )
                                }
                                // Aynı tipten bir kopya daha ekler
                                Text("+", color = accent, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            }
                        }
                    }
                    item { Spacer(Modifier.height(6.dp)) }
                }
            }
        }
    }
}
