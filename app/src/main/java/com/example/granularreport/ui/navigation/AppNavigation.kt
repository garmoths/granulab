package com.example.granularreport.ui.navigation

import androidx.compose.runtime.*
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.screens.MainSynthScreen

@Composable
fun AppNavigation(
    viewModel: GranularViewModel,
    onPickWavFile: () -> Unit,
    onExportRecording: () -> Unit
) {
    // Uygulama doğrudan MainSynthScreen ile başlar.
    MainSynthScreen(
        viewModel = viewModel,
        onPickFile = onPickWavFile,
        onExportRecording = onExportRecording
    )
}
