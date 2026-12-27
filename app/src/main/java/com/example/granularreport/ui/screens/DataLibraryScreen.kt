package com.example.granularreport.ui.screens

import com.example.granularreport.ui.components.Segmented
import com.example.granularreport.ui.components.IconAction
import com.example.granularreport.ui.components.AppIcons
import androidx.compose.material3.Icon
import androidx.compose.foundation.selection.selectable
import androidx.compose.ui.draw.clip
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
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
import com.example.granularreport.ui.PresetEntry
import com.example.granularreport.ui.SampleBankEntry
import com.example.granularreport.ui.components.ButtonTier
import com.example.granularreport.ui.components.DesignTokens
import com.example.granularreport.ui.components.ProButton
import com.example.granularreport.ui.theme.*
import java.text.DateFormat
import java.util.Date

private enum class LibraryTab {
    SAMPLES,
    PRESETS
}

@Composable
fun DataLibraryScreen(
    viewModel: GranularViewModel,
    onImportSample: () -> Unit,
    onSharePreset: () -> Unit = {},
    onImportPreset: () -> Unit = {}
) {
    val sampleBank by viewModel.sampleBank.collectAsState()
    val presets by viewModel.presetList.collectAsState()
    val voiceLanes by viewModel.voiceLanes.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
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
            .padding(horizontal = 12.dp)
    ) {
        Spacer(Modifier.height(10.dp))
        Segmented(
            options = listOf(tabSamplesLabel, tabPresetsLabel),
            selected = selectedTab.ordinal,
            role = Role.Tab
        ) { selectedTab = LibraryTab.values()[it] }

        Spacer(Modifier.height(8.dp))

        // ── Arama Kutusu ────────────────────────────────────────────────────
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
            placeholder = {
                Text(stringResource(R.string.lib_search_hint), fontSize = 15.sp, color = TextMuted)
            },
            leadingIcon = { Icon(AppIcons.Search, contentDescription = null, tint = TextMuted, modifier = Modifier.size(20.dp)) },
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = Accent,
                unfocusedBorderColor = SurfaceLight,
                focusedContainerColor = SurfaceDark.copy(alpha = .85f),
                unfocusedContainerColor = SurfaceDark.copy(alpha = .85f),
                cursorColor = TextPrimary
            ),
            shape = RoundedCornerShape(DesignTokens.radiusMedium)
        )

        Spacer(Modifier.height(8.dp))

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
                    isLoading = isLoading,
                    onSelect = viewModel::selectSampleSlot,
                    onImportSample = onImportSample
                )
                LibraryTab.PRESETS -> PresetList(
                    presets = filteredPresets,
                    onLoad = viewModel::loadPresetByName,
                    onDelete = viewModel::deletePreset,
                    onRename = viewModel::renamePreset,
                    onSave = { showSaveDialog = true },
                    onShare = onSharePreset,
                    onImport = onImportPreset
                )
            }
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
                    fontSize = 14.sp
                )
                Spacer(Modifier.height(10.dp))
                OutlinedTextField(
                    value = textField,
                    onValueChange = { textField = it },
                    modifier = Modifier
                        .fillMaxWidth()
                        .focusRequester(focusRequester),
                    singleLine = true,
                    placeholder = { Text(stringResource(R.string.lib_save_preset_placeholder), color = TextMuted, fontSize = 15.sp) },
                    colors = OutlinedTextFieldDefaults.colors(
                        focusedBorderColor = Accent,
                        unfocusedBorderColor = SurfaceLight,
                        focusedContainerColor = SurfaceMid,
                        unfocusedContainerColor = SurfaceMid,
                        cursorColor = Accent,
                        focusedTextColor = TextPrimary,
                        unfocusedTextColor = TextPrimary
                    ),
                    shape = RoundedCornerShape(DesignTokens.radiusMedium),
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
                colors = ButtonDefaults.buttonColors(containerColor = Accent, contentColor = Ink),
                shape = RoundedCornerShape(DesignTokens.radiusMedium)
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
    isLoading: Boolean,
    onSelect: (Int) -> Unit,
    onImportSample: () -> Unit
) {
    if (samples.isEmpty()) {
        LibraryEmptyState(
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
        // Ses ekle butonu
        item {
            ProButton(
                label = stringResource(if (isLoading) R.string.lib_loading else R.string.lib_add_sound),
                modifier = Modifier.fillMaxWidth(),
                tier = ButtonTier.PRIMARY,
                enabled = !isLoading,
                icon = AppIcons.Plus,
                onClick = onImportSample
            )
        }
        items(samples, key = { it.slot }) { sample ->
            val isActive = sample.slot == activeSlot
            Row(
                Modifier
                    .animateItemPlacement()
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignTokens.radiusMedium))
                    .background(if (isActive) SurfaceMid else SurfaceDark)
                    .selectable(selected = isActive, role = Role.RadioButton) { onSelect(sample.slot) }
                    .padding(horizontal = 14.dp, vertical = 11.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        sample.fileName,
                        color = if (isActive) Accent else TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        stringResource(R.string.lib_sample_details, sample.slot, formatDuration(sample.durationSeconds), "%.1f".format(sample.sampleRate / 1000f)),
                        color = TextMuted,
                        fontSize = 14.sp
                    )
                }
                if (isActive) Icon(AppIcons.Check, stringResource(R.string.lib_active), Modifier.size(22.dp), tint = Accent)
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
    onSave: () -> Unit,
    onShare: () -> Unit,
    onImport: () -> Unit
) {
    // Rename dialog state – hangi preset'in adı değiştiriliyor
    var renamingPreset by remember { mutableStateOf<PresetEntry?>(null) }

    var deletingPreset by remember { mutableStateOf<PresetEntry?>(null) }
    deletingPreset?.let { target ->
        AlertDialog(
            onDismissRequest = { deletingPreset = null },
            containerColor = SurfaceMid,
            shape = RoundedCornerShape(DesignTokens.radiusLarge),
            title = { Text(stringResource(R.string.lib_delete_title, target.name), fontSize = 20.sp, fontWeight = FontWeight.Bold) },
            text = { Text(stringResource(R.string.lib_delete_body), color = TextSecondary, fontSize = 16.sp) },
            confirmButton = {
                ProButton(stringResource(R.string.lib_btn_delete), tier = ButtonTier.DANGER) { onDelete(target.name); deletingPreset = null }
            },
            dismissButton = {
                ProButton(stringResource(R.string.lib_btn_cancel), tier = ButtonTier.GHOST) { deletingPreset = null }
            }
        )
    }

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
            ProButton(
                label = stringResource(R.string.lib_save_current),
                modifier = Modifier.fillMaxWidth(),
                tier = ButtonTier.PRIMARY,
                onClick = onSave
            )
        }

        // Paylaş / İçe aktar
        item {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                ProButton(
                    label = stringResource(R.string.share_preset),
                    tier = ButtonTier.SECONDARY,
                    modifier = Modifier.weight(1f),
                    onClick = onShare
                )
                ProButton(
                    label = stringResource(R.string.import_preset),
                    tier = ButtonTier.SECONDARY,
                    modifier = Modifier.weight(1f),
                    onClick = onImport
                )
            }
        }

        if (presets.isEmpty()) {
            item {
                Column(
                    Modifier.fillMaxWidth().padding(top = 32.dp, start = 24.dp, end = 24.dp),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) {
                    Text(
                        stringResource(R.string.lib_no_presets_title),
                        color = TextPrimary,
                        fontSize = 15.sp,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        stringResource(R.string.lib_no_presets_detail),
                        color = TextMuted,
                        fontSize = 14.sp,
                        textAlign = TextAlign.Center,
                        lineHeight = 16.sp
                    )
                }
            }
        }

        items(presets, key = { it.name }) { preset ->
            Row(
                Modifier
                    .animateItemPlacement()
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignTokens.radiusMedium))
                    .background(SurfaceDark)
                    .clickable(role = Role.Button, onClickLabel = stringResource(R.string.lib_btn_load)) { onLoad(preset.name) }
                    .padding(start = 14.dp, end = 2.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(Modifier.weight(1f)) {
                    Text(
                        preset.name,
                        color = TextPrimary,
                        fontSize = 17.sp,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis
                    )
                    Text(
                        DateFormat.getDateInstance(DateFormat.MEDIUM).format(Date(preset.lastModified)),
                        color = TextMuted,
                        fontSize = 14.sp
                    )
                }
                IconAction(AppIcons.Edit, stringResource(R.string.lib_rename_title)) { renamingPreset = preset }
                IconAction(AppIcons.Delete, stringResource(R.string.lib_btn_delete)) { deletingPreset = preset }
            }
        }
    }
}

// ── Boş Durum ──────────────────────────────────────────────────────────────
@Composable
private fun LibraryEmptyState(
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
        Text(title, color = TextPrimary, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, textAlign = TextAlign.Center)
        Spacer(Modifier.height(6.dp))
        Text(detail, color = TextMuted, fontSize = 14.sp, textAlign = TextAlign.Center, lineHeight = 17.sp)
        Spacer(Modifier.height(18.dp))
        ProButton(
            label = action,
            tier = ButtonTier.PRIMARY,
            onClick = onAction
        )
    }
}

private fun formatDuration(seconds: Float): String {
    val totalSeconds = seconds.coerceAtLeast(0f).toInt()
    return "%02d:%02d".format(totalSeconds / 60, totalSeconds % 60)
}
