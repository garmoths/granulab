package com.example.granularreport.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.R
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.components.*
import com.example.granularreport.ui.theme.*

private const val TAB_SYNTH = 0
private const val TAB_LIBRARY = 3

@Composable
fun MainSynthScreen(
    viewModel: GranularViewModel,
    onPickFile: () -> Unit,
    onExportRecording: () -> Unit,
    onShareRecording: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onImportPreset: () -> Unit = {}
) {
    val fileName by viewModel.loadedFileName.collectAsState()
    val sampleBank by viewModel.sampleBank.collectAsState()
    val voiceLanes by viewModel.voiceLanes.collectAsState()
    val isAudioLoaded by viewModel.isAudioLoaded.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val granular by viewModel.isGranularEnabled.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val lastRecording by viewModel.lastRecordingPath.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val errorEvent by viewModel.errorEvent.collectAsState()
    val canUndo by viewModel.canUndo.collectAsState()
    val canRedo by viewModel.canRedo.collectAsState()
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(TAB_SYNTH) }

    BackHandler(enabled = selectedTab != TAB_SYNTH) { selectedTab = TAB_SYNTH }

    val soundName = sampleBank.firstOrNull { it.slot == voiceLanes.firstOrNull()?.sampleIndex }?.fileName ?: fileName

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Ink)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        val stageHeight = when {
            selectedTab != TAB_SYNTH -> 72.dp
            maxHeight < 700.dp -> 120.dp
            else -> 176.dp
        }
        Column(Modifier.fillMaxSize()) {
            TopBar(
                soundName = soundName.ifBlank { stringResource(R.string.no_sample_loaded) },
                status = statusMessage,
                recording = isRecording,
                canUndo = canUndo,
                canRedo = canRedo,
                canExport = lastRecording != null && !isRecording,
                onOpenLibrary = { selectedTab = TAB_LIBRARY },
                onUndo = viewModel::undo,
                onRedo = viewModel::redo,
                onImport = onPickFile,
                onReset = viewModel::resetToDefault,
                onExport = onExportRecording,
                onShare = onShareRecording,
                onOpenSettings = onOpenSettings
            )
            Stage(viewModel, stageHeight, onPickFile)
            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxWidth().weight(1f),
                transitionSpec = { fadeIn(tween(140)) togetherWith fadeOut(tween(90)) },
                label = "tab"
            ) { tab ->
                when (tab) {
                    TAB_SYNTH -> ParamsScreen(viewModel)
                    1 -> XyPadScreen(viewModel)
                    2 -> FxRackScreen(viewModel)
                    else -> DataLibraryScreen(
                        viewModel = viewModel,
                        onImportSample = onPickFile,
                        onSharePreset = { viewModel.sharePreset(context, fileName.ifBlank { "My Preset" }) },
                        onImportPreset = onImportPreset
                    )
                }
            }
            Column(Modifier.background(SurfaceDark)) {
                TransportBar(
                    enabled = isAudioLoaded,
                    isPlaying = isPlaying,
                    isRecording = isRecording,
                    granular = granular,
                    onPlay = viewModel::togglePlay,
                    onMode = viewModel::toggleGranularEngine,
                    onRecord = {
                        when {
                            isRecording -> {
                                viewModel.toggleRecording()
                                onExportRecording()
                            }
                            else -> viewModel.startRecordingFromUi()
                        }
                    }
                )
                NavigationTabs(selected = selectedTab, onSelected = { selectedTab = it })
            }
        }
    }

    errorEvent?.let { error ->
        AlertDialog(
            onDismissRequest = viewModel::dismissError,
            title = { Text(error.title, fontWeight = FontWeight.Bold, fontSize = 20.sp) },
            text = { Text(error.body, color = TextSecondary, fontSize = 16.sp, lineHeight = 22.sp) },
            confirmButton = {
                ProButton(stringResource(R.string.error_dialog_dismiss), tier = ButtonTier.GHOST, onClick = viewModel::dismissError)
            },
            containerColor = SurfaceMid,
            shape = RoundedCornerShape(DesignTokens.radiusLarge)
        )
    }
}

@Composable
private fun TopBar(
    soundName: String,
    status: String,
    recording: Boolean,
    canUndo: Boolean,
    canRedo: Boolean,
    canExport: Boolean,
    onOpenLibrary: () -> Unit,
    onUndo: () -> Unit,
    onRedo: () -> Unit,
    onImport: () -> Unit,
    onReset: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var menuOpen by remember { mutableStateOf(false) }
    val openLibraryLabel = stringResource(R.string.open_library)
    Row(
        Modifier.fillMaxWidth().padding(start = 16.dp, end = 4.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            Modifier
                .weight(1f)
                .clip(RoundedCornerShape(DesignTokens.radiusSmall))
                .clickable(role = Role.Button, onClickLabel = openLibraryLabel, onClick = onOpenLibrary)
                .padding(vertical = 4.dp)
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    soundName,
                    Modifier.weight(1f, fill = false),
                    color = TextPrimary,
                    fontSize = 21.sp,
                    fontWeight = FontWeight.Bold,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
                Icon(AppIcons.ChevronDown, null, Modifier.padding(start = 4.dp).size(18.dp), tint = TextMuted)
            }
            Text(
                status,
                color = if (recording) RecordRed else TextMuted,
                fontSize = 14.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
        IconAction(AppIcons.Undo, stringResource(R.string.status_undo), enabled = canUndo, onClick = onUndo)
        IconAction(AppIcons.Redo, stringResource(R.string.status_redo), enabled = canRedo, onClick = onRedo)
        Box {
            IconAction(AppIcons.More, stringResource(R.string.more_options)) { menuOpen = true }
            DropdownMenu(menuOpen, { menuOpen = false }, Modifier.background(SurfaceMid).widthIn(min = 230.dp)) {
                @Composable
                fun Item(label: String, enabled: Boolean = true, action: () -> Unit) = DropdownMenuItem(
                    text = { Text(label, fontSize = 16.sp) },
                    enabled = enabled,
                    colors = MenuDefaults.itemColors(textColor = TextPrimary, disabledTextColor = TextMuted.copy(alpha = .5f)),
                    onClick = { menuOpen = false; action() }
                )
                Item(stringResource(R.string.import_sample), action = onImport)
                Item(stringResource(R.string.reset_parameters), action = onReset)
                Item(stringResource(R.string.export_last_recording), canExport, onExport)
                Item(stringResource(R.string.btn_share), canExport, onShare)
                Item(stringResource(R.string.menu_settings), action = onOpenSettings)
            }
        }
    }
}

/** The loaded sound with its loop region, and the live grains drawn over it. */
@Composable
private fun Stage(viewModel: GranularViewModel, height: Dp, onImport: () -> Unit) {
    val start by viewModel.startPosition.collectAsState()
    val end by viewModel.endPosition.collectAsState()
    val playback by viewModel.playbackPosition.collectAsState()
    val playheads by viewModel.playheadsPerVoice.collectAsState()
    val grains by viewModel.activeGrains.collectAsState()
    val waveform by viewModel.waveformData.collectAsState()
    val granular by viewModel.isGranularEnabled.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val loaded by viewModel.isAudioLoaded.collectAsState()
    val loading by viewModel.isLoading.collectAsState()
    val waveformLabel = stringResource(R.string.waveform_description, (start * 100).toInt(), (end * 100).toInt())

    Box(
        Modifier
            .fillMaxWidth()
            .padding(horizontal = 12.dp)
            .height(height)
            .clip(RoundedCornerShape(DesignTokens.radiusLarge))
            .background(SurfaceDark),
        contentAlignment = Alignment.Center
    ) {
        if (loaded) {
            WaveformCanvas(
                startPosition = start,
                endPosition = end,
                playbackPosition = playback,
                playheadsPerVoice = playheads.toInt(),
                activeGrains = grains,
                waveformData = waveform,
                isGranularEnabled = granular,
                isPlaying = isPlaying,
                onStartPositionChange = viewModel::setStartPosition,
                onEndPositionChange = viewModel::setEndPosition,
                modifier = Modifier.fillMaxSize().padding(horizontal = 14.dp, vertical = 10.dp)
                    .semantics { contentDescription = waveformLabel }
            )
        } else if (!loading) {
            Column(
                Modifier.fillMaxSize().clickable(role = Role.Button, onClick = onImport),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center
            ) {
                Text(stringResource(R.string.load_your_sample), color = Accent, fontSize = 18.sp, fontWeight = FontWeight.Bold)
                Text(stringResource(R.string.supported_formats), color = TextMuted, fontSize = 13.sp)
            }
        }
        if (loading) {
            Row(
                Modifier.fillMaxSize().background(SurfaceDark.copy(alpha = .85f)),
                horizontalArrangement = Arrangement.Center,
                verticalAlignment = Alignment.CenterVertically
            ) {
                CircularProgressIndicator(Modifier.size(18.dp), color = Accent, strokeWidth = 2.dp)
                Spacer(Modifier.width(10.dp))
                Text(stringResource(R.string.decoding_audio), color = TextPrimary, fontSize = 16.sp)
            }
        }
    }
}

@Composable
private fun TransportBar(
    enabled: Boolean,
    isPlaying: Boolean,
    isRecording: Boolean,
    granular: Boolean,
    onPlay: () -> Unit,
    onMode: () -> Unit,
    onRecord: () -> Unit
) {
    Row(
        Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Box(Modifier.weight(1.1f)) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(DesignTokens.radiusMedium))
                    .background(Ink)
            ) {
                Segmented(
                    options = listOf(stringResource(R.string.btn_grain), stringResource(R.string.btn_loop)),
                    selected = if (granular) 0 else 1,
                    modifier = Modifier.background(Ink)
                ) { if ((it == 0) != granular) onMode() }
            }
        }
        Spacer(Modifier.width(12.dp))
        FilledIconButton(
            onClick = onPlay,
            enabled = enabled,
            modifier = Modifier.size(64.dp),
            shape = CircleShape,
            colors = IconButtonDefaults.filledIconButtonColors(
                containerColor = Accent,
                contentColor = OnAccent,
                disabledContainerColor = SurfaceMid,
                disabledContentColor = TextMuted
            )
        ) {
            Icon(
                if (isPlaying) AppIcons.Stop else AppIcons.Play,
                contentDescription = stringResource(if (isPlaying) R.string.btn_stop else R.string.btn_play),
                modifier = Modifier.size(30.dp)
            )
        }
        Spacer(Modifier.width(12.dp))
        Button(
            onClick = onRecord,
            enabled = enabled,
            modifier = Modifier.weight(1f).heightIn(min = DesignTokens.touch),
            shape = RoundedCornerShape(DesignTokens.radiusMedium),
            contentPadding = PaddingValues(horizontal = 10.dp),
            colors = ButtonDefaults.buttonColors(
                containerColor = if (isRecording) RecordRed else SurfaceMid,
                contentColor = if (isRecording) Ink else TextPrimary,
                disabledContainerColor = SurfaceMid,
                disabledContentColor = TextMuted
            )
        ) {
            Icon(
                if (isRecording) AppIcons.Stop else AppIcons.Record,
                contentDescription = null,
                modifier = Modifier.size(18.dp),
                tint = if (isRecording) Ink else RecordRed
            )
            Spacer(Modifier.width(8.dp))
            Text(
                stringResource(if (isRecording) R.string.btn_export else R.string.btn_rec_wav),
                fontSize = 15.sp,
                fontWeight = FontWeight.Bold,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NavigationTabs(selected: Int, onSelected: (Int) -> Unit) {
    val tabs: List<Pair<ImageVector, String>> = listOf(
        AppIcons.Wave to stringResource(R.string.tab_synth),
        AppIcons.Pad to stringResource(R.string.tab_grain),
        AppIcons.Effects to stringResource(R.string.tab_fx),
        AppIcons.Library to stringResource(R.string.tab_data)
    )
    Row(Modifier.fillMaxWidth().padding(top = 4.dp).selectableGroup()) {
        tabs.forEachIndexed { index, (icon, label) ->
            val active = index == selected
            val color: Color = if (active) Accent else TextMuted
            Column(
                Modifier
                    .weight(1f)
                    .selectable(selected = active, role = Role.Tab) { onSelected(index) }
                    .padding(top = 8.dp, bottom = 10.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(24.dp), tint = color)
                Spacer(Modifier.height(3.dp))
                Text(label, color = color, fontSize = 13.sp, fontWeight = if (active) FontWeight.Bold else FontWeight.Normal, maxLines = 1)
            }
        }
    }
}
