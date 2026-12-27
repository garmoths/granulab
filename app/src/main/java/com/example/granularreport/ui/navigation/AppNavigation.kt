package com.example.granularreport.ui.navigation

import android.content.Context
import androidx.activity.compose.BackHandler
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.platform.LocalContext
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.ui.screens.MainSynthScreen
import com.example.granularreport.ui.screens.OnboardingScreen
import com.example.granularreport.ui.screens.SettingsScreen

private const val PREFS_ONBOARDING = "app_settings"
private const val KEY_ONBOARDING_DONE = "onboarding_complete"

private enum class AppScreen { ONBOARDING, MAIN, SETTINGS }

@Composable
fun AppNavigation(
    viewModel: GranularViewModel,
    onPickWavFile: () -> Unit,
    onExportRecording: () -> Unit,
    onShareRecording: () -> Unit = {},
    onImportPreset: () -> Unit = {}
) {
    val context = LocalContext.current
    val prefs = remember { context.getSharedPreferences(PREFS_ONBOARDING, Context.MODE_PRIVATE) }
    var currentScreen by rememberSaveable {
        mutableStateOf(
            if (!prefs.getBoolean(KEY_ONBOARDING_DONE, false)) AppScreen.ONBOARDING
            else AppScreen.MAIN
        )
    }

    when (currentScreen) {
        AppScreen.ONBOARDING -> {
            OnboardingScreen(
                onComplete = {
                    prefs.edit().putBoolean(KEY_ONBOARDING_DONE, true).apply()
                    currentScreen = AppScreen.MAIN
                }
            )
        }
        AppScreen.MAIN -> {
            // Auto-load factory samples if nothing loaded
            LaunchedEffect(Unit) {
                if (!viewModel.isAudioLoaded.value) {
                    viewModel.loadFactorySamples()
                }
            }
            MainSynthScreen(
                viewModel = viewModel,
                onPickFile = onPickWavFile,
                onExportRecording = onExportRecording,
                onShareRecording = onShareRecording,
                onOpenSettings = { currentScreen = AppScreen.SETTINGS },
                onImportPreset = onImportPreset
            )
        }
        AppScreen.SETTINGS -> {
            BackHandler { currentScreen = AppScreen.MAIN }
            SettingsScreen(
                onShowOnboarding = {
                    prefs.edit().putBoolean(KEY_ONBOARDING_DONE, false).apply()
                    currentScreen = AppScreen.ONBOARDING
                },
                onBack = { currentScreen = AppScreen.MAIN }
            )
        }
    }
}
