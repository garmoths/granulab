package com.example.granularreport.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.R
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.GrainState
import com.example.granularreport.ui.PresetEntry
import com.example.granularreport.ui.SampleBankEntry
import com.example.granularreport.ui.components.neonPulse
import com.example.granularreport.ui.components.pressScale
import com.example.granularreport.ui.theme.*
import java.text.DateFormat
import java.util.Date

private enum class LibraryTab {
    SAMPLES,
    PRESETS
}

@Composable
fun DataLibraryScreen(viewModel: GranularViewModel, onImportSample: () -> Unit) {
    val sampleBank by viewModel.sampleBank.collectAsState()
    val presets by viewModel.presetList.collectAsState()
    val voiceLanes by viewModel.voiceLanes.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val waveform by viewModel.waveformData.collectAsState()
    val startPosition by viewModel.startPosition.collectAsState()
    val playbackPosition by viewModel.playbackPosition.collectAsState()
    val activeGrains by viewModel.activeGrains.collectAsState()
    val outputSpectrum by viewModel.outputSpectrum.collectAsState()
    var selectedTab by remember { mutableStateOf(LibraryTab.SAMPLES) }
    var query by remember { mutableStateOf("") }

    val tabSamplesLabel = stringResource(R.string.lib_tab_samples)
    val tabPresetsLabel = stringResource(R.string.lib_tab_presets)

    // Dialog states
    var showSaveDialog by remember { mutableStateOf(false) }

    val normalizedQuery = query.trim()
    val filteredSamples = remember(sampleBank, normalizedQuery) {
        sampleBank.filter { normalizedQuery.isBlank() || it.fileName.contains(normalizedQuery, ignoreCase = true) }
    }
    val filteredPresets = remember(presets, normalizedQuery) {
        presets.filter {
            normalizedQuery.isBlank() ||
                it.name.contains(normalizedQuery, ignoreCase = true) ||
                it.fileName.contains(normalizedQuery, ignoreCase = true)
        }
    }

    // Save-name Dialog
    if (showSaveDialog) {
        val suggestedName = stringResource(R.string.preset_default_name, presets.size + 1)
        PresetNameDialog(
            title = stringResource(R.string.lib_save_preset_title),
            initialName = suggestedName,
            confirmLabel = stringResource(R.string.lib_btn_save),
            onConfirm = { name ->
                viewModel.saveCurrentPreset(name)
                showSaveDialog = false
            },
            onDismiss = { showSaveDialog = false }
        )
    }

    Column(
        Modifier
            .fillMaxSize()
            .background(DeepBlack.copy(alpha = .74f))
            .padding(horizontal = 12.dp)
    ) {
        // ── Header ──────────────────────────────────────────────────────────
        Row(
            Modifier.fillMaxWidth().padding(top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text(
                    stringResource(R.string.lib_title),
                    color = NeonCyanBright,
                    fontSize = 17.sp,
                    fontWeight = FontWeight.Bold
                )
                Text(
                    stringResource(R.string.lib_summary, sampleBank.size, presets.size),
                    color = TextMuted,
                    fontSize = 11.sp
                )
            }
            Surface(
                color = if (isPlaying) NeonCyan.copy(alpha = .12f) else SurfaceDark,
                border = BorderStroke(1.dp, if (isPlaying) NeonCyan.copy(alpha = .5f) else BorderColor),
                shape = RoundedCornerShape(20.dp)
            ) {
                Row(
                    Modifier.padding(horizontal = 10.dp, vertical = 5.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(7.dp).background(
                            if (isPlaying) NeonCyan else TextMuted,
                            RoundedCornerShape(50)
                        )
                    )
                    Spacer(Modifier.width(5.dp))
                    Text(
                        if (isPlaying) stringResource(R.string.lib_live) else stringResource(R.string.lib_stopped),
                        color = if (isPlaying) NeonCyan else TextMuted,
                        fontSize = 10.sp,
                        fontWeight = FontWeight.Medium
                    )
                }
            }
        }

        // ── Waveform + Spektrum Paneli ───────────────────────────────────────
        WaveformPanel(
            waveform = waveform,
            spectrum = outputSpectrum,
            startPosition = startPosition,
            playbackPosition = playbackPosition,
            activeGrains = activeGrains,
            isPlaying = isPlaying,
            modifier = Modifier.fillMaxWidth().height(148.dp)
        )

        Spacer(Modifier.height(8.dp))

        // ── Arama Kutusu ────────────────────────────────────────────────────
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = {
                Text(stringResource(R.string.lib_search_hint), fontSize = 13.sp, color = TextMuted)
            },
            leadingIcon = { Text("⌕", color = NeonCyan, fontSize = 20.sp) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = NeonCyan,
                unfocusedBorderColor = BorderColor,
                focusedContainerColor = SurfaceDark.copy(alpha = .85f),
                unfocusedContainerColor = SurfaceDark.copy(alpha = .85f),
                cursorColor = NeonPink
            ),
            shape = RoundedCornerShape(8.dp)
        )

        Spacer(Modifier.height(8.dp))

        // ── Tab Bar + Import Butonu ──────────────────────────────────────────
        Row(
            Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(6.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            LibraryTab.values().forEach { tab ->
                LibraryTabButton(
                    label = if (tab == LibraryTab.SAMPLES) tabSamplesLabel else tabPresetsLabel,
                    selected = selectedTab == tab,
                    modifier = Modifier.weight(1f)
                ) { selectedTab = tab }
            }
            Button(
                onClick = onImportSample,
                enabled = !isLoading,
                modifier = Modifier.weight(1.2f).height(42.dp).pressScale(enabled = !isLoading),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = DeepBlack),
                shape = RoundedCornerShape(8.dp),
                contentPadding = PaddingValues(horizontal = 8.dp)
            ) {
                Text(
                    if (isLoading) stringResource(R.string.lib_loading) else stringResource(R.string.lib_add_sound),
                    fontSize = 12.sp,
                    fontWeight = FontWeight.Bold
                )
            }
        }

        Spacer(Modifier.height(6.dp))

        // ── İçerik ──────────────────────────────────────────────────────────
        AnimatedContent(
            targetState = selectedTab,
            modifier = Modifier.fillMaxWidth().weight(1f),
            transitionSpec = { fadeIn(tween(160)) togetherWith fadeOut(tween(120)) },
            label = "libraryContent"
        ) { tab ->
            when (tab) {
                LibraryTab.SAMPLES -> SampleList(
                    samples = filteredSamples,
                    activeSlot = voiceLanes.firstOrNull()?.sampleIndex,
                    onSelect = viewModel::selectSampleSlot,
                    onImportSample = onImportSample
                )
                LibraryTab.PRESETS -> PresetList(
                    presets = filteredPresets,
                    onLoad = viewModel::loadPresetByName,
                    onDelete = viewModel::deletePreset,
                    onRename = viewModel::renamePreset,
                    onSave = { showSaveDialog = true }
                )
            }
        }
    }
}

// ── Waveform + Spektrum Paneli ─────────────────────────────────────────────
@Composable
private fun WaveformPanel(
    waveform: FloatArray?,
    spectrum: FloatArray,
    startPosition: Float,
    playbackPosition: Float,
    activeGrains: List<GrainState>,
    isPlaying: Boolean,
    modifier: Modifier = Modifier
) {
    Surface(
        modifier = modifier,
        color = SurfaceDark.copy(alpha = .94f),
        border = BorderStroke(1.dp, Color.White.copy(alpha = .09f)),
        shape = RoundedCornerShape(8.dp)
    ) {
        Column(Modifier.fillMaxSize().padding(horizontal = 10.dp, vertical = 8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lib_waveform_title), color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.lib_waveform_legend), color = TextMuted, fontSize = 8.sp)
            }
            Canvas(Modifier.fillMaxWidth().height(60.dp).padding(top = 4.dp)) {
                val centerY = size.height * .5f
                drawLine(BorderColor.copy(alpha = .7f), Offset(0f, centerY), Offset(size.width, centerY), 1f)
                val source = waveform
                if (source != null && source.size > 1) {
                    val step = size.width / (source.size - 1)
                    var previous = Offset(0f, centerY - source[0].coerceIn(-1f, 1f) * centerY * .82f)
                    for (index in 1 until source.size) {
                        val current = Offset(index * step, centerY - source[index].coerceIn(-1f, 1f) * centerY * .82f)
                        drawLine(NeonCyan.copy(alpha = .72f), previous, current, 1.35f)
                        previous = current
                    }
                }
                val markerX = startPosition.coerceIn(0f, 1f) * size.width
                drawRect(color = DeepBlack.copy(alpha = .68f), topLeft = Offset.Zero, size = androidx.compose.ui.geometry.Size(markerX, size.height))
                drawLine(NeonCyanBright, Offset(markerX, 0f), Offset(markerX, size.height), 2f)
                activeGrains.forEach { grain ->
                    val grainX = grain.currentXFraction.coerceIn(startPosition, 1f) * size.width
                    drawLine(NeonPink.copy(alpha = .25f + grain.opacity * .55f), Offset(grainX, size.height * .18f), Offset(grainX, size.height * .82f), 1.5f)
                }
                if (isPlaying) {
                    val playX = playbackPosition.coerceIn(startPosition, 1f) * size.width
                    drawLine(NeonPink, Offset(playX, 0f), Offset(playX, size.height), 1.5f)
                }
            }
            Spacer(Modifier.height(4.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(stringResource(R.string.lib_spectrum_title), color = TextMuted, fontSize = 10.sp, fontWeight = FontWeight.Medium)
                Spacer(Modifier.weight(1f))
                Text(stringResource(R.string.lib_spectrum_legend), color = TextMuted, fontSize = 8.sp)
            }
            Canvas(Modifier.fillMaxWidth().weight(1f).padding(top = 3.dp)) {
                if (spectrum.isEmpty()) return@Canvas
                val gap = 2.dp.toPx()
                val barWidth = ((size.width - gap * (spectrum.size - 1)) / spectrum.size).coerceAtLeast(1f)
                spectrum.forEachIndexed { index, magnitude ->
                    val height = magnitude.coerceIn(0f, 1f) * size.height
                    val x = index * (barWidth + gap)
                    drawLine(
                        color = if (isPlaying) NeonCyan.copy(alpha = .35f + magnitude * .65f) else TextMuted.copy(alpha = .35f),
                        start = Offset(x + barWidth * .5f, size.height),
                        end = Offset(x + barWidth * .5f, size.height - height),
                        strokeWidth = barWidth,
                        cap = StrokeCap.Square
                    )
                }
            }
        }
    }
}

// ── Tab Butonu ─────────────────────────────────────────────────────────────
@Composable
private fun LibraryTabButton(
    label: String,
    selected: Boolean,
    modifier: Modifier = Modifier,
    onClick: () -> Unit
) {
    Surface(
        modifier = modifier
            .height(42.dp)
            .neonPulse(NeonCyan, enabled = selected, cornerRadius = 8.dp)
            .pressScale(),
        color = if (selected) NeonCyan.copy(alpha = .14f) else SurfaceMid,
        border = BorderStroke(1.dp, if (selected) NeonCyan else BorderColor),
        shape = RoundedCornerShape(8.dp)
    ) {
        Box(
            Modifier.fillMaxSize().clickable(role = Role.Tab, onClick = onClick),
            contentAlignment = Alignment.Center
        ) {
            Text(
                label,
                color = if (selected) NeonCyanBright else TextMuted,
                fontSize = 12.sp,
                fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal
            )
        }
    }
}

// ── Preset İsmi / Rename Dialog ────────────────────────────────────────────
@Composable
private fun PresetNameDialog(
    title: String,
    initialName: String,
    confirmLabel: String,
    onConfirm: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var textField by remember {
        mutableStateOf(TextFieldValue(initialName, TextRange(0, initialName.length)))
    }
    val focusRequester = remember { FocusRequester() }

    AlertDialog(
        onDismissRequest = onDismiss,
        containerColor = SurfaceDark,
        shape = RoundedCornerShape(12.dp),
        title = {
            Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold)
        },
        text = {
            Column {
                Text(
                    stringResource(R.string.lib_save_preset_prompt),
                    color = TextMuted,
                    fontSize = 12.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = textField,
                    onValueChange = { textField = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.lib_save_preset_placeholder), color = TextMuted, fontSize = 13.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = NeonCyan,
                        unfocusedBorderColor = BorderColor,
                        focusedContainerColor = SurfaceMid,
                        unfocusedContainerColor = SurfaceMid,
                        cursorColor = NeonCyan,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(8.dp),
                    keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(
                        onDone = { if (textField.text.isNotBlank()) onConfirm(textField.text.trim()) }
                    )
                )
            }
        },
        confirmButton = {
            Button(
                onClick = { if (textField.text.isNotBlank()) onConfirm(textField.text.trim()) },
                enabled = textField.text.isNotBlank(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = DeepBlack),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(confirmLabel, fontWeight = FontWeight.Bold)
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) {
                Text(stringResource(R.string.lib_btn_cancel), color = TextMuted)
            }
        }
    )

    LaunchedEffect(Unit) {
        focusRequester.requestFocus()
    }
}

// ── Sample Listesi ─────────────────────────────────────────────────────────
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun SampleList(
    samples: List<SampleBankEntry>,
    activeSlot: Int?,
    onSelect: (Int) -> Unit,
    onImportSample: () -> Unit
) {
    if (samples.isEmpty()) {
        LibraryEmptyState(
            icon = "🎵",
            title = stringResource(R.string.lib_no_samples_title),
            detail = stringResource(R.string.lib_no_samples_detail),
            action = stringResource(R.string.lib_add_audio_file),
            onAction = onImportSample
        )
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        items(samples, key = { it.slot }) { sample ->
            val isActive = sample.slot == activeSlot
            Surface(
                color = SurfaceDark.copy(alpha = .92f),
                border = BorderStroke(1.dp, if (isActive) NeonCyan.copy(alpha = .65f) else Color.White.copy(alpha = .08f)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier
                    .animateItemPlacement(spring(stiffness = Spring.StiffnessMediumLow))
                    .neonPulse(NeonCyan, enabled = isActive, cornerRadius = 8.dp)
                    .pressScale()
                    .clickable(role = Role.Button) { onSelect(sample.slot) }
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = 12.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Box(
                        Modifier.size(38.dp).background(NeonCyan.copy(alpha = .09f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("≋", color = NeonCyan, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                    }
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            sample.fileName,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            stringResource(R.string.lib_channel, sample.slot + 1) + "  ·  ${sample.sampleRate / 1000f} kHz",
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(formatDuration(sample.durationSeconds), color = NeonCyan, fontSize = 11.sp, fontWeight = FontWeight.Medium)
                        Text(
                            if (isActive) stringResource(R.string.lib_active) else formatSampleCount(sample.sampleCount, stringResource(R.string.lib_sample_count_k), stringResource(R.string.lib_sample_count_m)),
                            color = if (isActive) NeonCyanBright else TextMuted,
                            fontSize = 10.sp,
                            fontWeight = if (isActive) FontWeight.SemiBold else FontWeight.Normal
                        )
                    }
                }
            }
        }
    }
}

// ── Preset Listesi ─────────────────────────────────────────────────────────
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PresetList(
    presets: List<PresetEntry>,
    onLoad: (String) -> Unit,
    onDelete: (String) -> Unit,
    onRename: (String, String) -> Unit,
    onSave: () -> Unit
) {
    // Rename dialog state – hangi preset'in adı değiştiriliyor
    var renamingPreset by remember { mutableStateOf<PresetEntry?>(null) }

    if (renamingPreset != null) {
        val target = renamingPreset!!
        PresetNameDialog(
            title = stringResource(R.string.lib_rename_title),
            initialName = target.name,
            confirmLabel = stringResource(R.string.lib_btn_save),
            onConfirm = { newName ->
                onRename(target.name, newName)
                renamingPreset = null
            },
            onDismiss = { renamingPreset = null }
        )
    }

    LazyColumn(
        Modifier.fillMaxSize(),
        verticalArrangement = Arrangement.spacedBy(6.dp),
        contentPadding = PaddingValues(bottom = 10.dp)
    ) {
        // Kaydet butonu
        item {
            Button(
                onClick = onSave,
                modifier = Modifier.fillMaxWidth().height(48.dp).pressScale(),
                colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = DeepBlack),
                shape = RoundedCornerShape(8.dp)
            ) {
                Text(stringResource(R.string.lib_save_current), fontSize = 13.sp, fontWeight = FontWeight.Bold)
            }
        }

        if (presets.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 32.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text("🎛", fontSize = 36.sp)
                    Spacer(Modifier.height(8.dp))
                    Text(
                        stringResource(R.string.lib_no_presets_title),
                        color = TextPrimary,
                        fontSize = 13.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.lib_no_presets_detail),
                        color = TextMuted,
                        fontSize = 11.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        items(presets, key = { it.name }) { preset ->
            Surface(
                color = SurfaceDark.copy(alpha = .92f),
                border = BorderStroke(1.dp, Color.White.copy(alpha = .08f)),
                shape = RoundedCornerShape(8.dp),
                modifier = Modifier.animateItemPlacement(spring(stiffness = Spring.StiffnessMediumLow))
            ) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 12.dp, end = 4.dp, top = 10.dp, bottom = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    // İkon
                    Box(
                        Modifier.size(38.dp).background(NeonPink.copy(alpha = .08f), RoundedCornerShape(8.dp)),
                        contentAlignment = Alignment.Center
                    ) {
                        Text("🎛", fontSize = 16.sp)
                    }
                    Spacer(Modifier.width(10.dp))
                    // İsim + tarih
                    Column(Modifier.weight(1f)) {
                        Text(
                            preset.name,
                            color = TextPrimary,
                            fontSize = 13.sp,
                            fontWeight = FontWeight.SemiBold,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                        Text(
                            DateFormat.getDateTimeInstance(DateFormat.SHORT, DateFormat.SHORT).format(Date(preset.lastModified)),
                            color = TextMuted,
                            fontSize = 10.sp,
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis
                        )
                    }
                    // ✏️ Yeniden adlandır
                    IconTextButton(
                        label = "✏️",
                        onClick = { renamingPreset = preset }
                    )
                    // Yükle
                    TextButton(onClick = { onLoad(preset.name) }) {
                        Text(stringResource(R.string.lib_btn_load), color = NeonCyan, fontSize = 12.sp, fontWeight = FontWeight.SemiBold)
                    }
                    // Sil
                    TextButton(onClick = { onDelete(preset.name) }) {
                        Text(stringResource(R.string.lib_btn_delete), color = ErrorRed, fontSize = 12.sp)
                    }
                }
            }
        }
    }
}

@Composable
private fun IconTextButton(
    label: String,
    onClick: () -> Unit
) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 6.dp, vertical = 4.dp)
    ) {
        Text(label, fontSize = 14.sp)
    }
}

// ── Boş Durum ──────────────────────────────────────────────────────────────
@Composable
private fun LibraryEmptyState(
    icon: String,
    title: String,
    detail: String,
    action: String,
    onAction: () -> Unit
) {
    Column(
        Modifier.fillMaxSize().padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Text(icon, fontSize = 40.sp)
        Spacer(Modifier.height(12.dp))
        Text(title, color = TextPrimary, fontSize = 14.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(detail, color = TextMuted, fontSize = 12.sp, textAlign = TextAlign.Center, lineHeight = 17.sp)
        Spacer(Modifier.height(18.dp))
        Button(
            onClick = onAction,
            modifier = Modifier.pressScale(),
            colors = ButtonDefaults.buttonColors(containerColor = NeonCyan, contentColor = DeepBlack),
            shape = RoundedCornerShape(8.dp)
        ) {
            Text(action, fontSize = 13.sp, fontWeight = FontWeight.Bold)
        }
    }
}

private fun formatDuration(seconds: Float): String {
    val totalSeconds = seconds.coerceAtLeast(0f).toInt()
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}

private fun formatSampleCount(count: Int, fmtK: String, fmtM: String): String =
    if (count >= 1_000_000) fmtM.format(count / 1_000_000f) else fmtK.format(count / 1000)
