package com.example.granularreport

import android.net.Uri
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.example.granularreport.data.AudioDecoder
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.sin

@RunWith(AndroidJUnit4::class)
class AudioPipelineInstrumentedTest {

    @Test
    fun wavDecodeGranularPlaybackFxAndRecordingWorkEndToEnd() {
        runBlocking {
            Log.i("AudioPipelineTest", "test started")
        val context = ApplicationProvider.getApplicationContext<android.content.Context>()
        val sourceFile = File(context.cacheDir, "pipeline_source.wav")
        writeTestWav(sourceFile)

        val decoded = AudioDecoder.decodeAudioToFloatArray(context, Uri.fromFile(sourceFile))
        Log.i("AudioPipelineTest", "decode finished")
        requireNotNull(decoded)
        assertEquals(48_000, decoded.second)
        assertTrue(decoded.first.size >= 12_000)

        NativeAudioEngine.loadAudioDataToBank(0, decoded.first, decoded.second)
        NativeAudioEngine.setVoiceLane(0, true, 1, .8f, 0f, 0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRANULAR_MODE, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_DENSITY, 24f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRAIN_SIZE, 80f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_MAX_GRAINS, 64f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_STEREO_SPREAD, .75f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_REVERSE_PROBABILITY, .25f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RANDOMIZATION, 100f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RANDOM_DISTRIBUTION, 0f)
        NativeAudioEngine.setFxEnabled(1, true)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_DELAY_MIX, .2f)

        assertTrue(NativeAudioEngine.startEngine())
        Log.i("AudioPipelineTest", "engine started")
        val recording = File(context.cacheDir, "pipeline_recording.wav")
        assertTrue(NativeAudioEngine.startRecording(recording.absolutePath))
        Log.i("AudioPipelineTest", "recording started")
        repeat(4) { window ->
            NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRAIN_WINDOW, window.toFloat())
            Thread.sleep(120)
        }
        val visualGrains = NativeAudioEngine.getActiveGrains()
        assertTrue("native engine should publish active grain triplets", visualGrains.isNotEmpty())
        assertEquals(0, visualGrains.size % 3)
        assertTrue(visualGrains.all { it.isFinite() && it in 0f..1f })
        val positions = visualGrains.indices.step(3).map { visualGrains[it] }
        assertTrue("active grains should occupy distinct source positions", positions.size >= 2)
        assertTrue("random spread should be visible", positions.max() - positions.min() > .03f)
        NativeAudioEngine.stopRecording()
        Log.i("AudioPipelineTest", "recording stopped")
        NativeAudioEngine.stopEngine()
        Log.i("AudioPipelineTest", "engine stop requested")
        Thread.sleep(180)

        assertTrue(recording.exists())
        assertTrue("recorded WAV should contain audio frames", recording.length() > 44L)
            Log.i("AudioPipelineTest", "test finished")
        }
    }

    private fun writeTestWav(file: File) {
        val sampleRate = 48_000
        val frameCount = 12_000
        val dataBytes = frameCount * 2
        val bytes = ByteBuffer.allocate(44 + dataBytes).order(ByteOrder.LITTLE_ENDIAN)
        bytes.put("RIFF".toByteArray())
        bytes.putInt(36 + dataBytes)
        bytes.put("WAVE".toByteArray())
        bytes.put("fmt ".toByteArray())
        bytes.putInt(16)
        bytes.putShort(1)
        bytes.putShort(1)
        bytes.putInt(sampleRate)
        bytes.putInt(sampleRate * 2)
        bytes.putShort(2)
        bytes.putShort(16)
        bytes.put("data".toByteArray())
        bytes.putInt(dataBytes)
        repeat(frameCount) { index ->
            val sample = sin(2.0 * PI * 220.0 * index / sampleRate)
            bytes.putShort((sample * 12_000).toInt().toShort())
        }
        file.writeBytes(bytes.array())
    }
}
