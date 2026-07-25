package com.example.granularreport.analytics

import android.content.Context
import android.os.Bundle
import com.google.firebase.analytics.FirebaseAnalytics
import com.google.firebase.analytics.ktx.analytics
import com.google.firebase.ktx.Firebase

/**
 * Centralized analytics tracking.
 * Tracks which features are used to guide development priorities.
 */
object AnalyticsTracker {

    private var analytics: FirebaseAnalytics? = null

    @Suppress("UNUSED_PARAMETER")
    fun initialize(context: Context) {
        try {
            analytics = Firebase.analytics
        } catch (_: Exception) {
            // Firebase not configured yet (missing google-services.json)
        }
    }

    // ─── Feature Usage Events ────────────────────────────────────────

    fun trackGranularPlay() = logEvent("granular_play")

    fun trackRecordStart() = logEvent("record_start")

    fun trackRecordStop() = logEvent("record_stop")

    fun trackExportWav() = logEvent("export_wav")

    fun trackShareRecording() = logEvent("share_recording")

    fun trackSharePreset() = logEvent("share_preset")

    fun trackImportPreset() = logEvent("import_preset")

    fun trackFileImport(fileCount: Int) {
        logEvent("file_import", Bundle().apply {
            putInt("file_count", fileCount)
        })
    }

    fun trackPresetSave(presetName: String) {
        logEvent("preset_save", Bundle().apply {
            putString("preset_name", presetName)
        })
    }

    fun trackPresetLoad(presetName: String) {
        logEvent("preset_load", Bundle().apply {
            putString("preset_name", presetName)
        })
    }

    fun trackFxToggle(fxType: String, enabled: Boolean) {
        logEvent("fx_toggle", Bundle().apply {
            putString("fx_type", fxType)
            putBoolean("enabled", enabled)
        })
    }

    fun trackParameterChange(paramName: String) {
        logEvent("param_change", Bundle().apply {
            putString("param_name", paramName)
        })
    }

    fun trackScreenView(screenName: String) {
        logEvent(FirebaseAnalytics.Event.SCREEN_VIEW, Bundle().apply {
            putString(FirebaseAnalytics.Param.SCREEN_NAME, screenName)
        })
    }

    fun trackUndoRedo(isUndo: Boolean) {
        logEvent(if (isUndo) "undo_used" else "redo_used")
    }

    fun trackProUpgradeTapped() = logEvent("pro_upgrade_tapped")

    fun trackFactorySampleUsed() = logEvent("factory_sample_used")

    fun trackVoiceModeChange(mode: String) {
        logEvent("voice_mode_change", Bundle().apply {
            putString("mode", mode)
        })
    }

    fun trackOnboardingComplete() = logEvent("onboarding_complete")

    // ─── Internal ────────────────────────────────────────────────────

    private fun logEvent(name: String, params: Bundle? = null) {
        analytics?.logEvent(name, params)
    }
}
