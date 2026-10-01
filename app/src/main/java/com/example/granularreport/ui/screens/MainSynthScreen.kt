package com.example.granularreport.ui.screens

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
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
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.example.granularreport.R
import com.example.granularreport.ui.GrainState
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.components.WaveformCanvas
import com.example.granularreport.ui.components.ButtonTier
import com.example.granularreport.ui.components.DesignTokens
import com.example.granularreport.ui.components.ProButton
import com.example.granularreport.ui.components.neonPulse
import com.example.granularreport.ui.components.pressScale
import com.example.granularreport.ui.theme.*

private enum class SynthTab(val glyph: String) {
    SYNTH("⌃"),
    GRAIN("◌"),
    FX("≋"),
    DATA("▥")
}

@Composable
fun MainSynthScreen(
    viewModel: GranularViewModel,
    onPickFile: () -> Unit,
    onExportRecording: () -> Unit,
    onShareRecording: () -> Unit = {},
    onOpenSettings: () -> Unit = {},
    onImportPreset: () -> Unit = {}
) {
    val startPosition by viewModel.startPosition.collectAsState()
    val endPosition by viewModel.endPosition.collectAsState()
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
    val errorEvent by viewModel.errorEvent.collectAsState()
    val context = LocalContext.current
    var selectedTab by rememberSaveable { mutableIntStateOf(0) }

    Box(
        Modifier
            .fillMaxSize()
            .background(DeepBlack)
            .windowInsetsPadding(WindowInsets.safeDrawing)
    ) {
        TechGrid(Modifier.matchParentSize())
        Column(Modifier.fillMaxSize()) {
            NeuroTopBar(
                sourceName = fileName.ifBlank { stringResource(R.string.no_sample_loaded) },
                canExport = lastRecording != null && !isRecording,
                onImport = onPickFile,
                onReset = viewModel::resetToDefault,
                onExport = onExportRecording,
                onShare = onShareRecording,
                onOpenSettings = onOpenSettings
            )

            TransportPanel(
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 8.dp),
                isAudioLoaded = isAudioLoaded,
                isLoading = isLoading,
                isPlaying = isPlaying,
                isRecording = isRecording,
                granular = granular,
                status = statusMessage,
                startPosition = startPosition,
                endPosition = endPosition,
                playbackPosition = playbackPosition,
                playheads = playheads.toInt(),
                activeGrains = activeGrains,
                waveformData = waveformData,
                onStartPositionChange = viewModel::setStartPosition,
                onEndPositionChange = viewModel::setEndPosition,
                onImport = onPickFile,
                onPlay = viewModel::togglePlay,
                onMode = viewModel::toggleGranularEngine,
                onRecord = {
                    val shouldExport = isRecording
                    viewModel.toggleRecording()
                    if (shouldExport) onExportRecording()
                }
            )

            AnimatedContent(
                targetState = selectedTab,
                modifier = Modifier.fillMaxWidth().weight(1f),
                transitionSpec = {
                    val forward = targetState > initialState
                    val dir = if (forward) 1 else -1
                    (fadeIn(tween(240, easing = FastOutSlowInEasing)) +
                        slideInHorizontally(tween(280, easing = FastOutSlowInEasing)) { w -> dir * w / 5 }) togetherWith
                        (fadeOut(tween(160)) +
                            slideOutHorizontally(tween(280, easing = FastOutSlowInEasing)) { w -> -dir * w / 5 })
                },
                label = "screen"
            ) { tab ->
                when (tab) {
                    0 -> ParamsScreen(viewModel, onPickFile)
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

            NeuroNavigation(
                selected = selectedTab,
                onSelected = { selectedTab = it }
            )
        }
    }

    // Error Dialog
    errorEvent?.let { error ->
        AlertDialog(
            onDismissRequest = { viewModel.dismissError() },
            title = {
                Text(
                    error.title,
                    color = Color(0xFFFF6B6B),
                    fontFamily = FontFamily.Monospace,
                    fontWeight = FontWeight.Bold,
                    fontSize = 14.sp
                )
            },
            text = {
                Text(error.body, color = TextPrimary, fontSize = 12.sp, lineHeight = 18.sp)
            },
            confirmButton = {
                TextButton(onClick = { viewModel.dismissError() }) {
                    Text(stringResource(R.string.error_dialog_dismiss), color = NeonCyan)
                }
            },
            containerColor = SurfaceDark,
            shape = RoundedCornerShape(12.dp)
        )
    }
}

@Composable
private fun TechGrid(modifier: Modifier = Modifier) {
    Canvas(modifier) {
        val grid = Color.White.copy(alpha = .025f)
        val step = 32.dp.toPx()
        var x = 0f
        while (x < size.width) {
            drawLine(grid, Offset(x, 0f), Offset(x, size.height), 1f)
            x += step
        }
        var y = 0f
        while (y < size.height) {
            drawLine(grid, Offset(0f, y), Offset(size.width, y), 1f)
            y += step
        }
    }
}

@Composable
private fun NeuroTopBar(
    sourceName: String,
    canExport: Boolean,
    onImport: () -> Unit,
    onReset: () -> Unit,
    onExport: () -> Unit,
    onShare: () -> Unit,
    onOpenSettings: () -> Unit
) {
    var expanded by remember { mutableStateOf(false) }
    Surface(color = SurfaceDark.copy(alpha = .95f), border = BorderStroke(1.dp, Color.White.copy(alpha = .06f)), shadowElevation = 4.dp) {
        Row(
            Modifier.fillMaxWidth().height(62.dp).padding(start = 12.dp, end = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Image(
                painter = painterResource(R.drawable.logo_full),
                contentDescription = "Granulab Logo",
                modifier = Modifier.height(28.dp),
                contentScale = ContentScale.Inside
            )
            Spacer(Modifier.width(10.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    sourceName.uppercase(),
                    color = TextMuted,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    letterSpacing = .8.sp,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
            Box {
                IconButton(
                    onClick = { expanded = true },
                    modifier = Modifier.semantics { contentDescription = "More options" }
                ) {
                    Text("⚙", color = if (expanded) NeonCyan else TextSecondary, fontSize = 20.sp)
                }
                DropdownMenu(
                    expanded = expanded,
                    onDismissRequest = { expanded = false },
                    modifier = Modifier
                        .background(SurfaceDark, RoundedCornerShape(DesignTokens.radiusMedium))
                        .border(1.dp, BorderColor.copy(alpha = 0.5f), RoundedCornerShape(DesignTokens.radiusMedium))
                        .widthIn(min = 218.dp)
                ) {
                    MenuSectionLabel(stringResource(R.string.menu_section_sample))
                    NeuroMenuItem("⬇", stringResource(R.string.import_sample)) { expanded = false; onImport() }
                    NeuroMenuItem("↺", stringResource(R.string.reset_parameters)) { expanded = false; onReset() }

                    MenuDivider()
                    MenuSectionLabel(stringResource(R.string.menu_section_recording))
                    NeuroMenuItem("⬆", stringResource(R.string.export_last_recording), enabled = canExport) { expanded = false; onExport() }
                    NeuroMenuItem("↗", stringResource(R.string.btn_share), enabled = canExport) { expanded = false; onShare() }

                    MenuDivider()
                    NeuroMenuItem("⚙", stringResource(R.string.menu_settings), accent = true) { expanded = false; onOpenSettings() }
                }
            }
        }
    }
}

// ── Ayarlar menüsü yapı taşları ──────────────────────────────────────

@Composable
private fun MenuSectionLabel(text: String) {
    Text(
        text.uppercase(),
        color = TextMuted,
        fontFamily = FontFamily.Monospace,
        fontSize = 8.sp,
        fontWeight = FontWeight.Bold,
        letterSpacing = 1.4.sp,
        modifier = Modifier.padding(start = 14.dp, end = 14.dp, top = 8.dp, bottom = 2.dp)
    )
}

@Composable
private fun MenuDivider() {
    Divider(
        color = BorderColor.copy(alpha = 0.35f),
        thickness = 1.dp,
        modifier = Modifier.padding(vertical = 5.dp)
    )
}

@Composable
private fun NeuroMenuItem(
    glyph: String,
    label: String,
    enabled: Boolean = true,
    accent: Boolean = false,
    onClick: () -> Unit
) {
    DropdownMenuItem(
        leadingIcon = {
            Box(
                Modifier
                    .size(26.dp)
                    .background(
                        if (accent) NeonCyan.copy(alpha = .12f) else SurfaceMid.copy(alpha = .8f),
                        RoundedCornerShape(6.dp)
                    ),
                contentAlignment = Alignment.Center
            ) {
                Text(
                    glyph,
                    color = when {
                        !enabled -> TextMuted.copy(alpha = .4f)
                        accent -> NeonCyan
                        else -> TextSecondary
                    },
                    fontSize = 13.sp
                )
            }
        },
        text = {
            Text(
                label,
                color = when {
                    !enabled -> TextMuted.copy(alpha = .4f)
                    accent -> NeonCyanBright
                    else -> TextPrimary
                },
                fontSize = 12.sp,
                fontFamily = FontFamily.Monospace,
                fontWeight = if (accent) FontWeight.Bold else FontWeight.Medium
            )
        },
        enabled = enabled,
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 14.dp, vertical = 2.dp),
        modifier = Modifier.height(40.dp)
    )
}

@Composable
private fun TransportPanel(
    modifier: Modifier,
    isAudioLoaded: Boolean,
    isLoading: Boolean,
    isPlaying: Boolean,
    isRecording: Boolean,
    granular: Boolean,
    status: String,
    startPosition: Float,
    endPosition: Float,
    playbackPosition: Float,
    playheads: Int,
    activeGrains: List<GrainState>,
    waveformData: FloatArray?,
    onStartPositionChange: (Float) -> Unit,
    onEndPositionChange: (Float) -> Unit,
    onImport: () -> Unit,
    onPlay: () -> Unit,
    onMode: () -> Unit,
    onRecord: () -> Unit
) {
    val loadSampleLabel = stringResource(R.string.load_your_sample_cd)
    Surface(
        modifier = modifier.fillMaxWidth(),
        color = SurfaceDark.copy(alpha = .92f),
        shape = RoundedCornerShape(DesignTokens.radiusMedium),
        border = BorderStroke(1.dp, Color.White.copy(alpha = .08f)),
        shadowElevation = 3.dp
    ) {
        Column(Modifier.padding(DesignTokens.spacingMd), verticalArrangement = Arrangement.spacedBy(DesignTokens.spacingSm)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(R.string.signal_monitor),
                    color = NeonPink,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp,
                    fontWeight = FontWeight.Bold,
                    letterSpacing = 1.5.sp
                )
                Spacer(Modifier.weight(1f))
                Text(
                    if (granular) stringResource(R.string.granular_engine) else stringResource(R.string.loop_engine),
                    color = NeonCyan,
                    fontFamily = FontFamily.Monospace,
                    fontSize = 9.sp
                )
            }
            Box(
                Modifier.fillMaxWidth().height(72.dp)
                    .background(DeepBlack.copy(alpha = .85f), RoundedCornerShape(DesignTokens.radiusSmall))
                    .then(
                        if (!isAudioLoaded) Modifier.clickable(
                            enabled = !isLoading,
                            role = Role.Button,
                            onClick = onImport
                        ) else Modifier
                    )
                    .semantics {
                        if (!isAudioLoaded) contentDescription = loadSampleLabel
                    },
                contentAlignment = Alignment.Center
            ) {
                if (isAudioLoaded) {
                    WaveformCanvas(
                        startPosition = startPosition,
                        endPosition = endPosition,
                        playbackPosition = playbackPosition,
                        playheadsPerVoice = playheads,
                        activeGrains = activeGrains,
                        waveformData = waveformData,
                        isGranularEnabled = granular,
                        onStartPositionChange = onStartPositionChange,
                        onEndPositionChange = onEndPositionChange,
                        modifier = Modifier.fillMaxSize().semantics {
                            contentDescription = "Waveform, start ${(startPosition * 100).toInt()} percent, finish ${(endPosition * 100).toInt()} percent"
                        }
                    )
                    TextButton(
                        onClick = onImport,
                        enabled = !isLoading,
                        modifier = Modifier.align(Alignment.TopEnd),
                        contentPadding = PaddingValues(horizontal = 8.dp, vertical = 0.dp)
                    ) {
                        Text(stringResource(R.string.btn_change), color = NeonCyanBright, fontSize = 9.sp, fontFamily = FontFamily.Monospace)
                    }
                    // Yeni dosya seçildiğinde decode sürerken waveform'un üstünde
                    // yarı saydam "ÇÖZÜMLENİYOR" katmanı göster
                    if (isLoading) {
                        val decodeTransition = rememberInfiniteTransition(label = "decodeOverlay")
                        val decodeAlpha by decodeTransition.animateFloat(
                            initialValue = .5f,
                            targetValue = 1f,
                            animationSpec = infiniteRepeatable(
                                tween(600, easing = FastOutSlowInEasing),
                                RepeatMode.Reverse
                            ),
                            label = "decodeOverlayAlpha"
                        )
                        Box(
                            Modifier
                                .matchParentSize()
                                .background(DeepBlack.copy(alpha = .78f), RoundedCornerShape(DesignTokens.radiusSmall)),
                            contentAlignment = Alignment.Center
                        ) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp)
                            ) {
                                CircularProgressIndicator(
                                    modifier = Modifier.size(14.dp),
                                    color = NeonCyan,
                                    strokeWidth = 2.dp
                                )
                                Text(
                                    stringResource(R.string.decoding_audio),
                                    color = NeonCyan.copy(alpha = decodeAlpha),
                                    fontFamily = FontFamily.Monospace,
                                    fontSize = 11.sp,
                                    fontWeight = FontWeight.Bold,
                                    letterSpacing = 1.sp
                                )
                            }
                        }
                    }
                } else {
                    val promptTransition = rememberInfiniteTransition(label = "loadPrompt")
                    val promptAlpha by promptTransition.animateFloat(
                        initialValue = if (isLoading) 1f else .45f,
                        targetValue = 1f,
                        animationSpec = infiniteRepeatable(
                            tween(if (isLoading) 650 else 1300, easing = FastOutSlowInEasing),
                            RepeatMode.Reverse
                        ),
                        label = "loadPromptAlpha"
                    )
                    Column(horizontalAlignment = Alignment.CenterHorizontally) {
                        Text(
                            if (isLoading) stringResource(R.string.decoding_audio) else stringResource(R.string.load_your_sample),
                            color = NeonCyan.copy(alpha = promptAlpha),
                            fontFamily = FontFamily.Monospace,
                            fontSize = 12.sp,
                            fontWeight = FontWeight.Bold,
                            letterSpacing = 1.sp
                        )
                        Text(stringResource(R.string.supported_formats), color = TextMuted, fontSize = 8.sp)
                    }
                }
            }
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(DesignTokens.spacingSm)) {
                ProButton(
                    label = if (isPlaying) stringResource(R.string.btn_stop) else stringResource(R.string.btn_play),
                    modifier = Modifier.weight(1f),
                    tier = ButtonTier.PRIMARY,
                    enabled = isAudioLoaded,
                    active = isPlaying,
                    onClick = onPlay
                )
                ProButton(
                    label = if (granular) stringResource(R.string.btn_grain) else stringResource(R.string.btn_loop),
                    modifier = Modifier.weight(1f),
                    tier = ButtonTier.SECONDARY,
                    active = granular,
                    onClick = onMode
                )
                ProButton(
                    label = if (isRecording) stringResource(R.string.btn_export) else stringResource(R.string.btn_rec_wav),
                    modifier = Modifier.weight(1f),
                    tier = if (isRecording) ButtonTier.DANGER else ButtonTier.SECONDARY,
                    active = isRecording,
                    enabled = isPlaying,
                    onClick = onRecord
                )
            }
            Text(
                status.uppercase(),
                color = if (isPlaying) NeonCyan else TextMuted,
                fontFamily = FontFamily.Monospace,
                fontSize = 9.sp,
                letterSpacing = .5.sp,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis
            )
        }
    }
}

@Composable
private fun NeuroNavigation(selected: Int, onSelected: (Int) -> Unit) {
    Surface(
        color = Color(0xF20E0E10),
        border = BorderStroke(1.dp, Color.White.copy(alpha = .08f)),
        shadowElevation = 8.dp
    ) {
        Row(Modifier.fillMaxWidth().height(64.dp)) {
            val tabLabels = listOf(
                stringResource(R.string.tab_synth),
                stringResource(R.string.tab_grain),
                stringResource(R.string.tab_fx),
                stringResource(R.string.tab_data)
            )
            SynthTab.values().forEachIndexed { index, tab ->
                val active = index == selected
                val glyphColor by animateColorAsState(
                    targetValue = if (active) NeonCyan else TextMuted,
                    animationSpec = tween(280),
                    label = "navGlyphColor"
                )
                val labelColor by animateColorAsState(
                    targetValue = if (active) NeonCyanBright else TextMuted,
                    animationSpec = tween(280),
                    label = "navLabelColor"
                )
                val glyphScale by animateFloatAsState(
                    targetValue = if (active) 1.18f else 1f,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioMediumBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "navGlyphScale"
                )
                val indicatorWidth by animateDpAsState(
                    targetValue = if (active) 28.dp else 0.dp,
                    animationSpec = spring(
                        dampingRatio = Spring.DampingRatioLowBouncy,
                        stiffness = Spring.StiffnessMediumLow
                    ),
                    label = "navIndicator"
                )
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxHeight()
                        .clickable(role = Role.Tab) { onSelected(index) }
                        .semantics { contentDescription = "${tabLabels[index]} tab"; role = Role.Tab },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center
                ) {
                    Text(
                        tab.glyph,
                        color = glyphColor,
                        fontSize = 19.sp,
                        modifier = Modifier.graphicsLayer {
                            scaleX = glyphScale
                            scaleY = glyphScale
                        }
                    )
                    Spacer(Modifier.height(2.dp))
                    Text(
                        tabLabels[index],
                        color = labelColor,
                        fontFamily = FontFamily.Monospace,
                        fontSize = 9.sp,
                        fontWeight = FontWeight.Bold,
                        letterSpacing = 1.sp
                    )
                    Spacer(Modifier.height(5.dp))
                    Box(
                        Modifier
                            .width(indicatorWidth)
                            .height(2.5.dp)
                            .background(
                                brush = androidx.compose.ui.graphics.Brush.horizontalGradient(
                                    colors = listOf(
                                        NeonCyan.copy(alpha = 0.3f),
                                        NeonCyan,
                                        NeonCyan.copy(alpha = 0.3f)
                                    )
                                ),
                                shape = RoundedCornerShape(1.25.dp)
                            )
                    )
                }
            }
        }
    }
}
