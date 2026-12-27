package com.example.granularreport

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioManager
import android.os.Bundle
import android.widget.Toast
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.activity.viewModels
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.Surface
import androidx.compose.ui.Modifier
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import androidx.core.splashscreen.SplashScreen.Companion.installSplashScreen
import androidx.lifecycle.lifecycleScope
import com.example.granularreport.ui.GranularViewModel
import com.example.granularreport.analytics.AnalyticsTracker
import com.example.granularreport.ui.navigation.AppNavigation
import com.example.granularreport.ui.theme.Ink
import com.example.granularreport.ui.theme.GranularReportTheme
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class MainActivity : ComponentActivity() {

    private val viewModel: GranularViewModel by viewModels()
    private var audioPickerOpen = false
    private var noisyReceiverRegistered = false
    private val becomingNoisyReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context?, intent: Intent?) {
            if (intent?.action == AudioManager.ACTION_AUDIO_BECOMING_NOISY) viewModel.stopForLifecycle()
        }
    }

    private val audioPicker =
        registerForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { uris ->
            audioPickerOpen = false
            viewModel.loadAudioFiles(uris)
        }

    private val recordingExporter =
        registerForActivityResult(ActivityResultContracts.CreateDocument("audio/wav")) { uri ->
            val source = viewModel.lastRecordingPath.value?.let(::File)
            if (uri == null || source?.exists() != true) return@registerForActivityResult
            lifecycleScope.launch {
                val result = withContext(Dispatchers.IO) {
                    runCatching {
                        requireNotNull(contentResolver.openOutputStream(uri)).use { output ->
                            source.inputStream().use { it.copyTo(output) }
                        }
                    }
                }
                result.onSuccess {
                    viewModel.reportExportResult(true)
                    Toast.makeText(this@MainActivity, R.string.status_wav_exported, Toast.LENGTH_SHORT).show()
                }.onFailure {
                    viewModel.reportExportResult(false)
                    Toast.makeText(this@MainActivity, R.string.status_wav_export_failed, Toast.LENGTH_LONG).show()
                }
            }
        }

    private val presetImporter =
        registerForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
            if (uri != null) {
                viewModel.importPreset(this, uri)
                AnalyticsTracker.trackImportPreset()
            }
        }

    override fun attachBaseContext(newBase: Context) {
        super.attachBaseContext(LocaleManager.wrap(newBase))
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        installSplashScreen()
        super.onCreate(savedInstanceState)
        setContent {
            GranularReportTheme {
                Surface(modifier = Modifier.fillMaxSize(), color = Ink) {
                    AppNavigation(
                        viewModel = viewModel,
                        onPickWavFile = ::openAudioPicker,
                        onExportRecording = { recordingExporter.launch(exportFileName()) },
                        onShareRecording = ::shareRecording,
                        onImportPreset = ::openPresetImporter
                    )
                }
            }
        }
        handleViewIntent(intent)
    }

    /** Dışarıdan (dosya yöneticisi, paylaşım vb.) açılan .granulab preset dosyasını yükler. */
    private fun handleViewIntent(intent: Intent?) {
        if (intent?.action != Intent.ACTION_VIEW) return
        val uri = intent.data ?: return
        viewModel.importPreset(this, uri)
        AnalyticsTracker.trackImportPreset()
    }

    override fun onStop() {
        if (noisyReceiverRegistered) {
            unregisterReceiver(becomingNoisyReceiver)
            noisyReceiverRegistered = false
        }
        viewModel.stopForLifecycle()
        super.onStop()
    }

    override fun onStart() {
        super.onStart()
        if (!noisyReceiverRegistered) {
            ContextCompat.registerReceiver(
                this,
                becomingNoisyReceiver,
                IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY),
                ContextCompat.RECEIVER_NOT_EXPORTED
            )
            noisyReceiverRegistered = true
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        audioPickerOpen = false
        handleViewIntent(intent)
    }

    private fun openAudioPicker() {
        if (audioPickerOpen) return
        audioPickerOpen = true
        runCatching {
            audioPicker.launch(
                arrayOf(
                    "audio/*",
                    "application/ogg",
                    "application/x-ogg",
                    "application/octet-stream"
                )
            )
        }
            .onFailure { audioPickerOpen = false }
    }

    /** Her dışa aktarmada benzersiz ad üretir; kaydın zaman damgalı adını kullanır, yoksa yenisini oluşturur. */
    private fun exportFileName(): String {
        val recordingName = viewModel.lastRecordingPath.value?.let { File(it).name }
        if (!recordingName.isNullOrBlank() && recordingName.endsWith(".wav")) return recordingName
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        return "Granular_$stamp.wav"
    }

    private fun shareRecording() {
        val path = viewModel.lastRecordingPath.value ?: return
        val file = File(path)
        if (!file.exists()) {
            Toast.makeText(this, getString(R.string.share_no_recording), Toast.LENGTH_SHORT).show()
            return
        }
        val uri = FileProvider.getUriForFile(this, "${packageName}.fileprovider", file)
        val shareIntent = Intent(Intent.ACTION_SEND).apply {
            type = "audio/wav"
            putExtra(Intent.EXTRA_STREAM, uri)
            addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        }
        startActivity(Intent.createChooser(shareIntent, getString(R.string.share_title)))
        AnalyticsTracker.trackShareRecording()
    }

    private fun openPresetImporter() {
        runCatching {
            presetImporter.launch(arrayOf("application/json", "application/octet-stream", "*/*"))
        }
    }

}
