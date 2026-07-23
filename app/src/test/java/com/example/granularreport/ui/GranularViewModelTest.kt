package com.example.granularreport.ui

import com.example.granularreport.NativeAudioEngine
import io.mockk.every
import io.mockk.mockkObject
import io.mockk.unmockkAll
import io.mockk.verify
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.StandardTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.setMain
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue

import android.app.Application
import io.mockk.mockk

@OptIn(ExperimentalCoroutinesApi::class)
class GranularViewModelTest {

    private lateinit var viewModel: GranularViewModel
    private val testDispatcher = StandardTestDispatcher()
    private val mockApplication = mockk<Application>(relaxed = true)

    @Before
    fun setup() {
        Dispatchers.setMain(testDispatcher)
        // Mock NativeAudioEngine object
        mockkObject(NativeAudioEngine)
        every { NativeAudioEngine.setParameter(any(), any()) } returns Unit
        every { NativeAudioEngine.setFxEnabled(any(), any()) } returns Unit
        every { NativeAudioEngine.setVoiceLane(any(), any(), any(), any(), any(), any(), any()) } returns Unit
        every { NativeAudioEngine.loadAudioDataToBank(any(), any(), any()) } returns Unit
        // Mock application.filesDir to prevent NPE in PresetStore
        val tempDir = java.nio.file.Files.createTempDirectory("test_files").toFile()
        every { mockApplication.filesDir } returns tempDir
        every { mockApplication.applicationContext } returns mockApplication
        
        viewModel = GranularViewModel(mockApplication)
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
        unmockkAll()
    }

    @Test
    fun `setDensity correctly updates state and NativeAudioEngine`() {
        val targetDensity = 15f
        viewModel.setDensity(targetDensity)
        
        // Assert state is updated
        assertEquals(targetDensity, viewModel.density.value)
        
        // Verify native call is correct
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_DENSITY, targetDensity) }
    }

    @Test
    fun `setStartPosition correctly updates state and sends PARAM_START_POS_STATIC to NativeAudioEngine`() {
        val targetStartPos = 0.5f
        viewModel.setStartPosition(targetStartPos)
        
        assertEquals(targetStartPos, viewModel.startPosition.value)
        // Check if correct param ID (PARAM_START_POS_STATIC = 17) is used and multiplied by 100
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, targetStartPos * 100f) }
    }

    @Test
    fun `setMaxGrains correctly bounds limits and sends PARAM_MAX_GRAINS`() {
        val targetGrains = 24f
        viewModel.setMaxGrains(targetGrains)
        
        assertEquals(targetGrains, viewModel.maxGrains.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_MAX_GRAINS, targetGrains) }
        
        // Test bounds (should coerce to 1..128)
        viewModel.setMaxGrains(999f)
        assertEquals(128f, viewModel.maxGrains.value)
        
        viewModel.setMaxGrains(0f)
        assertEquals(1f, viewModel.maxGrains.value)
    }

    @Test
    fun `setPitch correctly updates pitch state`() {
        val targetPitch = -12f
        viewModel.setPitch(targetPitch)
        
        assertEquals(targetPitch, viewModel.pitch.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PITCH, targetPitch) }
    }

    @Test
    fun `app starts without silently selecting a source`() {
        assertFalse(viewModel.isAudioLoaded.value)
        assertEquals("", viewModel.loadedFileName.value)
        assertEquals(null, viewModel.waveformData.value)
    }

    @Test
    fun `reset keeps explicit defaults instead of applying XY mappings`() {
        viewModel.setXyPad(1f, 1f)

        viewModel.resetToDefault()

        assertEquals(200f, viewModel.grainSizeMs.value)
        assertEquals(10f, viewModel.density.value)
        assertEquals(.5f, viewModel.xyPadX.value)
        assertEquals(.5f, viewModel.xyPadY.value)
    }

    @Test
    fun `out of range values send the clamped value to native engine`() {
        viewModel.setPitch(99f)
        viewModel.setStartPosition(-1f)
        viewModel.setPlayheadsPerVoice(3.8f)

        assertEquals(24f, viewModel.pitch.value)
        assertEquals(0f, viewModel.startPosition.value)
        assertEquals(3f, viewModel.playheadsPerVoice.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PITCH, 24f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, 0f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PLAYHEADS, 3f) }
    }

    @Test
    fun `FX controls update state and send clamped values to native DSP`() {
        val filter = viewModel.fxEffects.value.first { it.type == FxType.FILTER }

        viewModel.setFxParameter(filter.id, "cutoff", 4f)

        assertEquals(1f, viewModel.fxEffects.value.first { it.id == filter.id }.params["cutoff"] ?: -1f)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_FILTER_CUTOFF, 1f) }
    }

    @Test
    fun `jitter distribution affects native grain generation`() {
        viewModel.setRandomDistribution(RandomDistribution.UNIFORM)

        assertEquals(RandomDistribution.UNIFORM, viewModel.randomDistribution.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RANDOM_DISTRIBUTION, 0f) }
    }

    @Test
    fun `professional grain controls update state and native engine`() {
        viewModel.setGrainWindow(GrainWindow.TUKEY)
        viewModel.setReverseProbability(.4f)
        viewModel.setStereoSpread(.8f)

        assertEquals(GrainWindow.TUKEY, viewModel.grainWindow.value)
        assertEquals(.4f, viewModel.reverseProbability.value)
        assertEquals(.8f, viewModel.stereoSpread.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRAIN_WINDOW, 3f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_REVERSE_PROBABILITY, .4f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_STEREO_SPREAD, .8f) }
    }

    @Test
    fun `voice mode enables the expected number of lanes`() {
        viewModel.setVoiceMode(VoiceMode.DUAL)

        assertEquals(2, viewModel.voiceLanes.value.count { it.isEnabled })
        assertTrue(viewModel.voiceLanes.value[0].isEnabled)
        assertTrue(viewModel.voiceLanes.value[1].isEnabled)
        assertFalse(viewModel.voiceLanes.value[2].isEnabled)
    }

    @Test
    fun `audio bank loads each source once and constrains voice ranges`() {
        val results = listOf(
            AudioLoadResult(floatArrayOf(0f, .5f), 44100, "one.wav"),
            AudioLoadResult(floatArrayOf(0f, -.5f), 48000, "two.wav")
        )

        viewModel.onMultipleAudioLoaded(results)

        assertTrue(viewModel.isAudioLoaded.value)
        assertEquals(2, viewModel.voiceLanes.value.first().sampleMax)
        verify(exactly = 1) { NativeAudioEngine.loadAudioDataToBank(0, results[0].floatData, 44100) }
        verify(exactly = 1) { NativeAudioEngine.loadAudioDataToBank(1, results[1].floatData, 48000) }
    }

    @Test
    fun `verify all remaining parameter setters update state and NativeAudioEngine`() {
        // test grainSize (10..2000)
        viewModel.setGrainSizeMs(150f)
        assertEquals(150f, viewModel.grainSizeMs.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRAIN_SIZE, 150f) }

        // test spray (0..10) -> sends v * 10f
        viewModel.setSpray(5f)
        assertEquals(5f, viewModel.spray.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_SPRAY, 50f) }

        // test random (0..10) -> sends v * 10f
        viewModel.setRandom(5f)
        assertEquals(5f, viewModel.random.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RANDOMIZATION, 50f) }

        // test pan (-1..1)
        viewModel.setPan(0.5f)
        assertEquals(0.5f, viewModel.pan.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PAN, 0.5f) }

        // test attack (1..500)
        viewModel.setAttack(120f)
        assertEquals(120f, viewModel.attack.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_ATTACK, 120f) }

        // test release (1..500)
        viewModel.setRelease(180f)
        assertEquals(180f, viewModel.release.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RELEASE, 180f) }

        // test volume (0..1)
        viewModel.setVolume(0.8f)
        assertEquals(0.8f, viewModel.volume.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_VOLUME, 0.8f) }

        // test waveSpacing (-300..300)
        viewModel.setWaveSpacing(150f)
        assertEquals(150f, viewModel.waveSpacing.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_WAVE_SPACING, 150f) }

        // test lfoDepth (0..1)
        viewModel.setLfoDepth(0.5f)
        assertEquals(0.5f, viewModel.lfoDepth.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_LFO_DEPTH, 0.5f) }

        // test lfoSpeed (0.01..10)
        viewModel.setLfoSpeed(5f)
        assertEquals(5f, viewModel.lfoSpeed.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_LFO_SPEED, 5f) }

        // test lfoTarget
        viewModel.setLfoTarget(2f)
        assertEquals(2f, viewModel.lfoTarget.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_LFO_TARGET, 2f) }

        // test waveguideResonance
        viewModel.setWaveguideResonance(0.5f)
        assertEquals(0.5f, viewModel.waveguideResonance.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_WAVEGUIDE_RES, 0.5f) }

        // test playheadsPerVoice (1..4)
        viewModel.setPlayheadsPerVoice(3f)
        assertEquals(3f, viewModel.playheadsPerVoice.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PLAYHEADS, 3f) }
    }
}
