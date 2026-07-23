package com.example.granularreport.ui.screens

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.components.WaveformCanvas
import com.example.granularreport.ui.theme.*

private enum class SynthTab(val title: String, val short: String) {
    PARAMS("Parameters", "PARAMS"),
    XY("XY Pad", "XY PAD"),
    FX("Effects", "FX"),
    JITTER("Jitter", "JITTER")
}

@Composable
fun MainSynthScreen(viewModel: GranularViewModel, onPickFile: () -> Unit, onExportRecording: () -> Unit) {
    val startPosition by viewModel.startPosition.collectAsState()
    val playbackPosition by viewModel.playbackPosition.collectAsState()
    val activeGrains by viewModel.activeGrains.collectAsState()
    val waveformData by viewModel.waveformData.collectAsState()
    val isPlaying by viewModel.isPlaying.collectAsState()
    val fileName by viewModel.loadedFileName.collectAsState()
    val isAudioLoaded by viewModel.isAudioLoaded.collectAsState()
    val isLoading by viewModel.isLoading.collectAsState()
    val statusMessage by viewModel.statusMessage.collectAsState()
    val playheads by viewModel.playheadsPerVoice.collectAsState()
    val granular by viewModel.isGranularEnabled.collectAsState()
    val isRecording by viewModel.isRecording.collectAsState()
    val lastRecording by viewModel.lastRecordingPath.collectAsState()
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Column(
        Modifier.fillMaxSize().background(DeepBlack).windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        MobileTopBar(
            sourceName = fileName.ifBlank { "NO SAMPLE LOADED" },
            canExport = lastRecording != null && !isRecording,
            onImport = onPickFile,
            onReset = viewModel::resetToDefault,
            onExport = onExportRecording
        )

        PlayerCard(
            modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
            isAudioLoaded = isAudioLoaded,
            isLoading = isLoading,
            isPlaying = isPlaying,
            isRecording = isRecording,
            granular = granular,
            status = statusMessage,
            startPosition = startPosition,
            playbackPosition = playbackPosition,
            playheads = playheads.toInt(),
            activeGrains = activeGrains,
            waveformData = waveformData,
            onStartPositionChange = viewModel::setStartPosition,
            onImport = onPickFile,
            onPlay = viewModel::togglePlay,
            onMode = viewModel::toggleGranularEngine,
            onRecord = {
                val shouldExport = isRecording
                viewModel.toggleRecording()
                if (shouldExport) onExportRecording()
            }
        )

        Box(Modifier.fillMaxWidth().weight(1f)) {
            when (selectedTab) {
                0 -> ParamsScreen(viewModel, onPickFile)
                1 -> XyPadScreen(viewModel)
                2 -> FxRackScreen(viewModel)
                else -> JitterVisualizerScreen(viewModel)
            }
        }

        NavigationBar(containerColor = SurfaceDark, tonalElevation = 0.dp) {
            SynthTab.values().forEachIndexed { index, tab ->
                NavigationBarItem(
                    selected = selectedTab == index,
                    onClick = { selectedTab = index },
                    icon = {
                        Text(
                            text = when (index) { 0 -> "≋"; 1 -> "◎"; 2 -> "∿"; else -> "⁘" },
                            fontSize = 18.sp,
                            fontWeight = FontWeight.Bold
                        )
                    },
                    label = { Text(tab.short, fontSize = 10.sp, maxLines = 1) },
                    colors = NavigationBarItemDefaults.colors(
                        selectedIconColor = NeonPurple,
                        selectedTextColor = TextPrimary,
                        indicatorColor = NeonPurpleDim,
                        unselectedIconColor = TextMuted,
                        unselectedTextColor = TextMuted
                    )
                )
            }
        }
    }
}

@Composable
private fun MobileTopBar(sourceName: String, canExport: Boolean, onImport: () -> Unit, onReset: () -> Unit, onExport: () -> Unit) {
    var expanded by remember { mutableStateOf(false) }
    Surface(color = DeepBlack) {
        Row(
            Modifier.fillMaxWidth().height(56.dp).padding(start = 16.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f)) {
                Text("Granulab", color = TextPrimary, fontSize = 20.sp, fontWeight = FontWeight.Bold)
                Text(sourceName, color = TextMuted, fontSize = 12.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Box {
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button) { expanded = true }
                        .semantics { contentDescription = "More options"; role = Role.Button },
                    contentAlignment = Alignment.Center
                ) { Text("⋮", color = TextPrimary, fontSize = 26.sp) }
                DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
                    DropdownMenuItem(text = { Text("Import sample") }, onClick = { expanded = false; onImport() })
                    DropdownMenuItem(text = { Text("Reset parameters") }, onClick = { expanded = false; onReset() })
                    DropdownMenuItem(text = { Text("Export last recording") }, enabled = canExport, onClick = { expanded = false; onExport() })
                }
            }
        }
    }
}

@Composable
private fun PlayerCard(
    modifier: Modifier,
    isAudioLoaded: Boolean,
    isLoading: Boolean,
    isPlaying: Boolean,
    isRecording: Boolean,
    granular: Boolean,
    status: String,
    startPosition: Float,
    playbackPosition: Float,
    playheads: Int,
    activeGrains: List<com.example.granularreport.ui.GrainState>,
    waveformData: FloatArray?,
    onStartPositionChange: (Float) -> Unit,
    onImport: () -> Unit,
    onPlay: () -> Unit,
    onMode: () -> Unit,
    onRecord: () -> Unit
) {
    Surface(modifier = modifier.fillMaxWidth(), color = SurfaceDark, shape = RoundedCornerShape(16.dp), border = BorderStroke(1.dp, BorderColor)) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(
                Modifier.fillMaxWidth().height(76.dp).background(DeepBlack, RoundedCornerShape(10.dp))
                    .then(
                        if (!isAudioLoaded) Modifier.clickable(
                            enabled = !isLoading,
                            role = Role.Button,
                            onClick = onImport
                        ) else Modifier
                    )
                    .semantics {
                        if (!isAudioLoaded) contentDescription = "Load your sample"
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isAudioLoaded) {
                    WaveformCanvas(
                        startPosition = startPosition,
                        playbackPosition = playbackPosition,
                        playheadsPerVoice = playheads,
                        activeGrains = activeGrains,
                        waveformData = waveformData,
                        isGranularEnabled = granular,
                        onStartPositionChange = onStartPositionChange,
                        modifier = Modifier.fillMaxSize().semantics {
                            contentDescription = "Waveform, start ${(startPosition * 100).toInt()} percent"
                        }
                    )
                    TextButton(
                        onClick = onImport,
                        modifier = Modifier.align(Alignment.TopEnd),
                        contentPadding = PaddingValues(horizontal = 10.dp, vertical = 0.dp)
                    ) {
                        Text("CHANGE", color = TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Bold)
                    }
                } else {
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (isLoading) "LOADING AUDIO…" else "LOAD YOUR SAMPLE",
                            color = NeonCyan,
                            fontSize = 14.sp,
                            fontWeight = FontWeight.Bold
                        )
                        Text(
                            "WAV · MP3 · FLAC · M4A · AAC · OGG · OPUS",
                            color = TextMuted,
                            fontSize = 10.sp
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                MobileAction(
                    label = if (isPlaying) "Stop" else "Play",
                    modifier = Modifier.weight(1f),
                    primary = true,
                    enabled = isAudioLoaded,
                    onClick = onPlay
                )
                MobileAction(label = if (granular) "Granular" else "Loop", modifier = Modifier.weight(1f), active = granular, onClick = onMode)
                MobileAction(label = if (isRecording) "Stop & Export" else "Record WAV", modifier = Modifier.weight(1f), active = isRecording, enabled = isPlaying, onClick = onRecord)
            }
            Text(status, color = if (isPlaying) NeonCyan else TextSecondary, fontSize = 12.sp, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
private fun MobileAction(
    label: String,
    modifier: Modifier = Modifier,
    primary: Boolean = false,
    active: Boolean = false,
    enabled: Boolean = true,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        enabled = enabled,
        modifier = modifier.height(48.dp),
        shape = RoundedCornerShape(12.dp),
        contentPadding = PaddingValues(horizontal = 8.dp),
        colors = ButtonDefaults.buttonColors(
            containerColor = when { active -> NeonPink; primary -> NeonPurple; else -> SurfaceMid },
            contentColor = when { active || primary -> DeepBlack; else -> TextPrimary },
            disabledContainerColor = SurfaceMid.copy(alpha = .5f),
            disabledContentColor = TextMuted
        )
    ) { Text(label, fontSize = 12.sp, fontWeight = FontWeight.SemiBold, maxLines = 1) }
}
