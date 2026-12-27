package com.example.granularreport.ui

import com.example.granularreport.NativeAudioEngine
import io.mockk.every
import io.mockk.clearMocks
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
        every { NativeAudioEngine.setVoiceLaneSamplePolicy(any(), any(), any(), any(), any()) } returns Unit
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
        assertEquals(targetStartPos, viewModel.playbackPosition.value)
        // Check if correct param ID (PARAM_START_POS_STATIC = 17) is used and multiplied by 100
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, targetStartPos * 100f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, targetStartPos * 100f) }
    }

    @Test
    fun `playback region keeps start before finish and updates native end marker`() {
        viewModel.setEndPosition(0.7f)
        viewModel.setStartPosition(0.9f)

        assertEquals(0.7f, viewModel.endPosition.value)
        assertEquals(0.69f, viewModel.startPosition.value, 0.0001f)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_END_POS_STATIC, 70f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, 69f) }

        viewModel.setEndPosition(0.2f)
        assertEquals(0.7f, viewModel.endPosition.value)
    }

    @Test
    fun `continuous EQ edit updates only target native slot parameters`() {
        viewModel.addFxEffect(FxType.PARAM_EQ)
        clearMocks(NativeAudioEngine, answers = false, recordedCalls = true)

        viewModel.setFxParameters(
            viewModel.fxEffects.value.single().id,
            "midFreq",
            2400f,
            "midGain",
            4.5f
        )

        assertEquals(2400f, viewModel.fxEffects.value.single().params["midFreq"])
        assertEquals(4.5f, viewModel.fxEffects.value.single().params["midGain"])
        verify(exactly = 1) { NativeAudioEngine.setFxSlotParam(0, 2, 2400f) }
        verify(exactly = 1) { NativeAudioEngine.setFxSlotParam(0, 3, 4.5f) }
        verify(exactly = 0) { NativeAudioEngine.setFxSlot(any(), any(), any()) }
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
    fun `voice random and lock controls reach native grain scheduler`() {
        viewModel.setVoiceLaneSampleRandomEnabled(1, false)
        viewModel.setVoiceLaneSampleLocked(1, true)

        val lane = viewModel.voiceLanes.value.first()
        assertFalse(lane.sampleRandomEnabled)
        assertTrue(lane.sampleLocked)
        verify {
            NativeAudioEngine.setVoiceLaneSamplePolicy(
                laneIndex = 0,
                sampleMin = lane.sampleMin,
                sampleMax = lane.sampleMax,
                randomEnabled = false,
                locked = true
            )
        }
    }

    @Test
    fun `audio bank loads each source once and constrains voice ranges`() {
        val results = listOf(
            AudioLoadResult(floatArrayOf(0f, .5f), 44100, "one.wav"),
            AudioLoadResult(floatArrayOf(0f, -.5f), 48000, "two.wav")
        )

        viewModel.onMultipleAudioLoaded(results)

        assertTrue(viewModel.isAudioLoaded.value)
        assertEquals(listOf("one.wav", "two.wav"), viewModel.sampleBank.value.map { it.fileName })
        assertEquals(2, viewModel.sampleBank.value.size)
        assertEquals(2, viewModel.voiceLanes.value.first().sampleMax)
        verify(exactly = 1) { NativeAudioEngine.loadAudioDataToBank(0, results[0].floatData, 44100) }
        verify(exactly = 1) { NativeAudioEngine.loadAudioDataToBank(1, results[1].floatData, 48000) }
    }

    @Test
    fun `library selection assigns primary voice and updates source metadata`() {
        val results = listOf(
            AudioLoadResult(FloatArray(44100), 44100, "one.wav"),
            AudioLoadResult(FloatArray(96000), 48000, "two.wav")
        )
        viewModel.onMultipleAudioLoaded(results)

        viewModel.selectSampleSlot(2)

        assertEquals(2, viewModel.voiceLanes.value.first().sampleIndex)
        assertEquals("two.wav", viewModel.loadedFileName.value)
        assertEquals(1000, viewModel.waveformData.value?.size)
        assertEquals(0f, viewModel.startPosition.value)
        verify { NativeAudioEngine.setVoiceLane(0, true, 2, any(), any(), any(), any()) }
    }

    @Test
    fun `preset never pretends an unloaded source exists and clamps voice slots`() {
        viewModel.onMultipleAudioLoaded(
            listOf(AudioLoadResult(FloatArray(44100), 44100, "current.wav"))
        )
        val incompatiblePreset = viewModel.capturePreset().copy(
            sourceName = "missing.wav",
            voiceLanes = viewModel.voiceLanes.value.map {
                it.copy(sampleIndex = 64, sampleMin = 1, sampleMax = 64)
            }
        )

        viewModel.applyPreset(incompatiblePreset)

        assertEquals("current.wav", viewModel.loadedFileName.value)
        assertTrue(viewModel.voiceLanes.value.all { it.sampleIndex == 1 && it.sampleMax == 1 })
    }

    @Test
    fun `preset restores the complete playback region`() {
        val preset = viewModel.capturePreset().copy(startPosition = .2f, endPosition = .8f)

        viewModel.applyPreset(preset)

        assertEquals(.2f, viewModel.startPosition.value)
        assertEquals(.8f, viewModel.endPosition.value)
        assertEquals(.2f, viewModel.playbackPosition.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, 20f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_END_POS_STATIC, 80f) }
    }

    @Test
    fun `amp envelope supports transient and long pad ranges`() {
        viewModel.setAttack(0f)
        viewModel.setRelease(9000f)

        assertEquals(.1f, viewModel.attack.value)
        assertEquals(5000f, viewModel.release.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_ATTACK, .1f) }
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RELEASE, 5000f) }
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

        // test attack (0.1..5000)
        viewModel.setAttack(120f)
        assertEquals(120f, viewModel.attack.value)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_ATTACK, 120f) }

        // test release (0.1..5000)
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

    // ─── FX Rack Testleri (slot tabanlı modüler zincir) ────────────────────

    @Test
    fun `fx rack bos baslar`() {
        assertTrue("Rack boş başlamalı (FL Studio mantığı)", viewModel.fxEffects.value.isEmpty())
    }

    @Test
    fun `efekt ekleme slot 0a atanir ve nativeye gider`() {
        viewModel.addFxEffect(FxType.REVERB)
        val effects = viewModel.fxEffects.value
        assertEquals(1, effects.size)
        assertTrue("Yeni eklenen efekt açık başlamalı", effects[0].isEnabled)
        verify { NativeAudioEngine.setFxSlot(0, FxType.REVERB.ordinal, true) }
    }

    @Test
    fun `ayni efekt birden fazla kez eklenebilir`() {
        viewModel.addFxEffect(FxType.DELAY)
        viewModel.addFxEffect(FxType.DELAY)
        val effects = viewModel.fxEffects.value
        assertEquals(2, effects.size)
        assertTrue(effects.all { it.type == FxType.DELAY })
        verify { NativeAudioEngine.setFxSlot(1, FxType.DELAY.ordinal, true) }
    }

    @Test
    fun `slot siniri asilinca ekleme reddedilir`() {
        repeat(FX_MAX_SLOTS + 3) { viewModel.addFxEffect(FxType.CHORUS) }
        assertEquals(FX_MAX_SLOTS, viewModel.fxEffects.value.size)
    }

    @Test
    fun `fx toggle acip kapama nativeyi dogru cagiriyor`() {
        viewModel.addFxEffect(FxType.LOWPASS)
        val effect = viewModel.fxEffects.value.first()
        viewModel.toggleFxEffect(effect.id)
        assertFalse("Toggle sonrası kapalı olmalı", viewModel.fxEffects.value.first().isEnabled)
        verify { NativeAudioEngine.setFxSlot(0, FxType.LOWPASS.ordinal, false) }
        viewModel.toggleFxEffect(effect.id)
        assertTrue("İkinci toggle sonrası açık olmalı", viewModel.fxEffects.value.first().isEnabled)
    }

    @Test
    fun `parametre spec sinirina kirpilir ve dogru indexe gider`() {
        viewModel.addFxEffect(FxType.DELAY)
        val delay = viewModel.fxEffects.value.first()
        // time param index 0, spec 20..2000 ms
        viewModel.setFxParameter(delay.id, "time", 500f)
        verify { NativeAudioEngine.setFxSlotParam(0, 0, 500f) }
        // feedback param index 1, spec 0..0.95 → 1.5 kırpılmalı
        viewModel.setFxParameter(delay.id, "feedback", 1.5f)
        verify { NativeAudioEngine.setFxSlotParam(0, 1, 0.95f) }
        assertEquals(0.95f, viewModel.fxEffects.value.first().params["feedback"])
    }

    @Test
    fun `efekt tasima slot sirasini gunceller`() {
        viewModel.addFxEffect(FxType.REVERB)
        viewModel.addFxEffect(FxType.DELAY)
        val delayId = viewModel.fxEffects.value[1].id
        viewModel.moveFxEffect(delayId, -1)
        assertEquals("Delay slot 0'a taşınmalı", FxType.DELAY, viewModel.fxEffects.value[0].type)
        verify { NativeAudioEngine.setFxSlot(0, FxType.DELAY.ordinal, true) }
        verify { NativeAudioEngine.setFxSlot(1, FxType.REVERB.ordinal, true) }
    }

    @Test
    fun `efekt silme slotu bosaltir`() {
        viewModel.addFxEffect(FxType.PHASER)
        val id = viewModel.fxEffects.value.first().id
        viewModel.removeFxEffect(id)
        assertTrue(viewModel.fxEffects.value.isEmpty())
        verify { NativeAudioEngine.setFxSlot(0, -1, false) }
    }

    @Test
    fun `setAllFxEnabled tum efektleri acip kapiyor`() {
        viewModel.addFxEffect(FxType.CHORUS)
        viewModel.addFxEffect(FxType.REVERB)
        viewModel.setAllFxEnabled(false)
        assertTrue(viewModel.fxEffects.value.all { !it.isEnabled })
        viewModel.setAllFxEnabled(true)
        assertTrue(viewModel.fxEffects.value.all { it.isEnabled })
    }

    @Test
    fun `resetFxRack racki bosaltiyor`() {
        viewModel.addFxEffect(FxType.BITCRUSH)
        viewModel.resetFxRack()
        assertTrue("Reset sonrası rack boş olmalı", viewModel.fxEffects.value.isEmpty())
    }

    private fun loadSounds(count: Int = 2) = viewModel.onMultipleAudioLoaded(
        List(count) { AudioLoadResult(FloatArray(4000) { i -> if (i == 1234) -.9f else 0f }, 1000 * (it + 1), "sound$it") }
    )

    @Test
    fun `undo and redo restore every kind of setting`() {
        viewModel.setMaxGrains(40f)
        viewModel.undo()
        assertEquals(8f, viewModel.maxGrains.value)
        assertTrue(viewModel.canRedo.value)
        viewModel.redo()
        assertEquals(40f, viewModel.maxGrains.value)

        viewModel.addFxEffect(FxType.DELAY)
        viewModel.undo()
        assertTrue(viewModel.fxEffects.value.isEmpty())
        assertEquals(40f, viewModel.maxGrains.value)
    }

    @Test
    fun `redo survives the delayed checkpoint that follows an undo`() {
        viewModel.setPitch(5f)
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.canUndo.value)
        viewModel.undo()
        testDispatcher.scheduler.advanceUntilIdle()
        assertTrue(viewModel.canRedo.value)
        viewModel.redo()
        assertEquals(5f, viewModel.pitch.value)
    }

    @Test
    fun `macros move the setting on screen in its own scale`() {
        viewModel.addMacroBinding(0, NativeAudioEngine.PARAM_RANDOMIZATION, "random", 0f, 100f)
        viewModel.setMacroValue(0, .7f)
        assertEquals(7f, viewModel.random.value, .001f)
        verify { NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RANDOMIZATION, match { kotlin.math.abs(it - 70f) < .01f }) }
    }

    @Test
    fun `binding a macro does not change the sound`() {
        viewModel.setPitch(12f)
        viewModel.addMacroBinding(1, NativeAudioEngine.PARAM_PITCH, "pitch", -24f, 24f)
        assertEquals(12f, viewModel.pitch.value)
        assertEquals(.75f, viewModel.macroValues.value[1], .001f)
    }

    @Test
    fun `effect controls update the effect in the rack and add it when missing`() {
        viewModel.addMacroBinding(0, NativeAudioEngine.PARAM_DELAY_MIX, "delay", 0f, 1f)
        assertEquals(FxType.DELAY, viewModel.fxEffects.value.single().type)
        viewModel.applyParameter(NativeAudioEngine.PARAM_DELAY_MIX, .9f)
        assertEquals(.9f, viewModel.fxEffects.value.single().params["mix"])
        verify { NativeAudioEngine.setFxSlotParam(0, 2, .9f) }
    }

    @Test
    fun `reset restores tempo, envelope and pad settings and turns grains on`() {
        viewModel.toggleGranularEngine()
        viewModel.setBpm(90f)
        viewModel.setTempoSyncEnabled(true)
        viewModel.setPitchEnvAmount(12f)
        viewModel.setDurationJitter(.5f)
        viewModel.setXMapping(3)
        viewModel.resetToDefault()

        assertTrue(viewModel.isGranularEnabled.value)
        assertEquals(120f, viewModel.bpm.value)
        assertFalse(viewModel.tempoSyncEnabled.value)
        assertEquals(0f, viewModel.pitchEnvAmount.value)
        assertEquals(.15f, viewModel.durationJitter.value)
        assertEquals(0, viewModel.xMapping.value)
    }

    @Test
    fun `saving under a used name keeps both presets`() {
        viewModel.setPitch(1f)
        viewModel.saveCurrentPreset("Uzay Yağmuru")
        viewModel.setPitch(2f)
        viewModel.saveCurrentPreset("Uzay Yağmuru")
        viewModel.loadPresetByName("Uzay Yağmuru")
        assertEquals(1f, viewModel.pitch.value)
        viewModel.loadPresetByName("Uzay Yağmuru 2")
        assertEquals(2f, viewModel.pitch.value)

        viewModel.renamePreset("Uzay Yağmuru 2", "uzay yağmuru")
        viewModel.loadPresetByName("Uzay Yağmuru")
        assertEquals(1f, viewModel.pitch.value)
    }

    @Test
    fun `preset names cannot leave the preset folder`() {
        viewModel.saveCurrentPreset("../../evil")
        assertTrue(viewModel.presetList.value.any { it.name.endsWith("evil") && '/' !in it.name })
    }

    @Test
    fun `comparison switches back to the original on the first press`() {
        viewModel.setPitch(3f)
        viewModel.saveCurrentPreset("other")
        viewModel.setPitch(-7f)
        viewModel.startComparison("other")
        assertEquals(3f, viewModel.pitch.value)
        viewModel.toggleAB()
        assertEquals(-7f, viewModel.pitch.value)
    }

    @Test
    fun `a failed export is reported as failed`() {
        every { mockApplication.getString(any<Int>()) } answers { "text" + firstArg<Int>() }
        viewModel.reportExportResult(false)
        assertEquals("text" + com.example.granularreport.R.string.status_wav_export_failed, viewModel.statusMessage.value)
    }

    @Test
    fun `waveform keeps a single loud sample`() {
        val samples = FloatArray(100_000).also { it[12_345] = -.8f }
        val peaks = waveformPeaks(samples)
        assertEquals(1000, peaks.size)
        assertEquals(.8f, peaks[123])
        assertEquals(3, waveformPeaks(FloatArray(3)).size)
        assertEquals(0, waveformPeaks(FloatArray(0)).size)
    }

    @Test
    fun `a preset shows the waveform of the sound it plays`() {
        loadSounds()
        val preset = viewModel.capturePreset()
        val first = viewModel.waveformData.value
        viewModel.selectSampleSlot(2)
        assertTrue(first !== viewModel.waveformData.value)
        viewModel.applyPreset(preset)
        assertTrue(first === viewModel.waveformData.value)
    }

    @Test
    fun `releasing the last MIDI key stops only what a key started`() {
        every { NativeAudioEngine.startEngine() } returns true
        every { NativeAudioEngine.stopEngine() } returns Unit
        loadSounds()
        viewModel.onMidiNoteOn(60, 127)
        viewModel.onMidiNoteOn(64, 127)
        viewModel.onMidiNoteOff(60)
        assertTrue(viewModel.isPlaying.value)
        viewModel.onMidiNoteOff(64)
        assertFalse(viewModel.isPlaying.value)

        viewModel.togglePlay()
        viewModel.onMidiNoteOn(60, 127)
        viewModel.onMidiNoteOff(60)
        assertTrue(viewModel.isPlaying.value)
        viewModel.togglePlay()
    }
}
