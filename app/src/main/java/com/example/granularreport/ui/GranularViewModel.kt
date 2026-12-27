package com.example.granularreport.ui

import kotlin.math.pow
import kotlin.math.abs
import kotlinx.coroutines.flow.merge
import android.app.Application
import android.content.Context
import android.content.Intent
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.Build
import android.os.Environment
import android.net.Uri
import android.provider.OpenableColumns
import androidx.lifecycle.AndroidViewModel
import androidx.lifecycle.viewModelScope
import com.example.granularreport.NativeAudioEngine
import com.example.granularreport.data.AudioDecoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.random.Random
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.ln
import kotlin.math.log10
import kotlin.math.sin
import kotlin.math.sqrt

import com.example.granularreport.ui.components.EnvelopePoint
import com.example.granularreport.R
import com.example.granularreport.data.FactorySamplePack
import com.example.granularreport.analytics.AnalyticsTracker
import com.example.granularreport.midi.MidiController
import com.example.granularreport.midi.MidiMapping
import com.example.granularreport.midi.MidiDeviceInfo
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private const val MIN_PLAYBACK_REGION = 0.01f

data class AudioLoadResult(
    val floatData: FloatArray,
    val sampleRate: Int,
    val fileName: String
)

data class SampleBankEntry(
    val slot: Int,
    val fileName: String,
    val sampleRate: Int,
    val durationSeconds: Float,
    val sampleCount: Int
)

data class ErrorEvent(
    val title: String,
    val body: String
)

class GranularViewModel(application: Application) : AndroidViewModel(application) {

    // ── Ses dosyası durumu ────────────────────────────────────────────────
    private val _isAudioLoaded   = MutableStateFlow(false)
    val isAudioLoaded: StateFlow<Boolean> = _isAudioLoaded.asStateFlow()

    private val _loadedFileName  = MutableStateFlow("")
    val loadedFileName: StateFlow<String> = _loadedFileName.asStateFlow()

    private val _sampleBank = MutableStateFlow<List<SampleBankEntry>>(emptyList())
    val sampleBank: StateFlow<List<SampleBankEntry>> = _sampleBank.asStateFlow()
    private var sampleWaveformPreviews: List<FloatArray> = emptyList()

    private val _waveformData    = MutableStateFlow<FloatArray?>(null)
    val waveformData: StateFlow<FloatArray?> = _waveformData.asStateFlow()

    private val _isPlaying       = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _statusMessage = MutableStateFlow("")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _lastRecordingPath = MutableStateFlow<String?>(null)
    val lastRecordingPath: StateFlow<String?> = _lastRecordingPath.asStateFlow()

    private val _isGranularEnabled = MutableStateFlow(true)
    val isGranularEnabled: StateFlow<Boolean> = _isGranularEnabled.asStateFlow()

    // Oynatılan ses dosyasının toplam süresi (saniye)
    private var audioDurationSec = 0f

    // Transport (Hareket eden okuma kafası): startPosition → endPosition
    private val _playbackPosition = MutableStateFlow(0f)
    val playbackPosition: StateFlow<Float> = _playbackPosition.asStateFlow()

    // ── Granüler parametreler ─────────────────────────────────────────────
    private val _startPosition   = MutableStateFlow(0f)   // 0 – 1.0
    val startPosition: StateFlow<Float> = _startPosition.asStateFlow()
    private val _endPosition = MutableStateFlow(1f)
    val endPosition: StateFlow<Float> = _endPosition.asStateFlow()

    private val _grainSizeMs     = MutableStateFlow(200f)   // ms
    val grainSizeMs: StateFlow<Float> = _grainSizeMs.asStateFlow()

    private val _density         = MutableStateFlow(10f)     // Hz
    val density: StateFlow<Float> = _density.asStateFlow()

    private val _maxGrains       = MutableStateFlow(8f)      // 1..32
    val maxGrains: StateFlow<Float> = _maxGrains.asStateFlow()

    private val _pitch           = MutableStateFlow(0f)     // semitones
    val pitch: StateFlow<Float> = _pitch.asStateFlow()

    private val _spray       = MutableStateFlow(0f)
    val spray:  StateFlow<Float> = _spray.asStateFlow()

    private val _random      = MutableStateFlow(10f)
    val random: StateFlow<Float> = _random.asStateFlow()

    private val _pan         = MutableStateFlow(0f)
    val pan:    StateFlow<Float> = _pan.asStateFlow()

    private val _attack      = MutableStateFlow(100f)
    val attack: StateFlow<Float> = _attack.asStateFlow()

    private val _release     = MutableStateFlow(100f)
    val release:StateFlow<Float> = _release.asStateFlow()

    private val _volume      = MutableStateFlow(0.8f)
    val volume: StateFlow<Float> = _volume.asStateFlow()

    // ── Fruity Granulizer tarzı yeni parametreler ─────────────────────────
    // Wave Spacing: Grain okuma hızı çarpanı (-300..300 %). 100=normal, -100=reverse
    private val _waveSpacing  = MutableStateFlow(100f)
    val waveSpacing: StateFlow<Float> = _waveSpacing.asStateFlow()

    // LFO Depth: Wave Spacing'e uygulanacak LFO genliği (0..1)
    private val _lfoDepth     = MutableStateFlow(0f)
    val lfoDepth: StateFlow<Float> = _lfoDepth.asStateFlow()

    // LFO Speed: LFO frekansı (0.01..10 Hz)
    private val _lfoSpeed     = MutableStateFlow(0.5f)
    val lfoSpeed: StateFlow<Float> = _lfoSpeed.asStateFlow()

    // LFO Target: 0=WaveSpacing, 1=Pitch, 2=GrainSize
    private val _lfoTarget    = MutableStateFlow(0f)
    val lfoTarget: StateFlow<Float> = _lfoTarget.asStateFlow()

    // Waveguide Resonance: 0.0 .. 1.0
    private val _waveguideResonance = MutableStateFlow(0f)
    val waveguideResonance: StateFlow<Float> = _waveguideResonance.asStateFlow()

    // Playheads Per Voice: 1.0 .. 4.0
    private val _playheadsPerVoice = MutableStateFlow(1f)
    val playheadsPerVoice: StateFlow<Float> = _playheadsPerVoice.asStateFlow()

    // HOLD Transport: true iken playback position ilerlemez
    private val _isHeld       = MutableStateFlow(false)
    val isHeld: StateFlow<Boolean> = _isHeld.asStateFlow()

    // ── XY Pad ────────────────────────────────────────────────────────────
    private val _xyPadX          = MutableStateFlow(0.5f)   // 0-1
    val xyPadX: StateFlow<Float> = _xyPadX.asStateFlow()

    private val _xyPadY          = MutableStateFlow(0.5f)   // 0-1
    val xyPadY: StateFlow<Float> = _xyPadY.asStateFlow()

    // 0=GrainSize 1=Density 2=Pitch 3=Spray 4=Random
    private val _xMapping        = MutableStateFlow(0)
    val xMapping: StateFlow<Int> = _xMapping.asStateFlow()

    private val _yMapping        = MutableStateFlow(1)
    val yMapping: StateFlow<Int> = _yMapping.asStateFlow()

    private val _voiceMode = MutableStateFlow(VoiceMode.SINGLE)
    val voiceMode: StateFlow<VoiceMode> = _voiceMode.asStateFlow()

    private val _voiceLanes = MutableStateFlow(defaultVoiceLanes())
    val voiceLanes: StateFlow<List<VoiceLane>> = _voiceLanes.asStateFlow()

    // ── FX Rack ───────────────────────────────────────────────────────────
    private val _fxEffects       = MutableStateFlow(defaultFxEffects())
    val fxEffects: StateFlow<List<FxEffect>> = _fxEffects.asStateFlow()

    private val _randomDistribution = MutableStateFlow(RandomDistribution.GAUSSIAN)
    val randomDistribution: StateFlow<RandomDistribution> = _randomDistribution.asStateFlow()

    private val _grainWindow = MutableStateFlow(GrainWindow.HANN)
    val grainWindow: StateFlow<GrainWindow> = _grainWindow.asStateFlow()

    private val _reverseProbability = MutableStateFlow(0f)
    val reverseProbability: StateFlow<Float> = _reverseProbability.asStateFlow()

    private val _stereoSpread = MutableStateFlow(.65f)
    val stereoSpread: StateFlow<Float> = _stereoSpread.asStateFlow()

    // Per-Grain Pitch Envelope
    private val _pitchEnvAmount = MutableStateFlow(0f)   // 0..24 semitones
    val pitchEnvAmount: StateFlow<Float> = _pitchEnvAmount.asStateFlow()
    private val _pitchEnvDecayMs = MutableStateFlow(50f) // 1..500 ms
    val pitchEnvDecayMs: StateFlow<Float> = _pitchEnvDecayMs.asStateFlow()

    // Custom Window Envelope
    private val _customWindowPoints = MutableStateFlow(
        listOf(EnvelopePoint(0f, 0f), EnvelopePoint(0.5f, 1f), EnvelopePoint(1f, 0f))
    )
    val customWindowPoints: StateFlow<List<EnvelopePoint>> = _customWindowPoints.asStateFlow()

    // Tempo-Synced Granulation
    private val _bpm = MutableStateFlow(120f)
    val bpm: StateFlow<Float> = _bpm.asStateFlow()
    private val _tempoSyncEnabled = MutableStateFlow(false)
    val tempoSyncEnabled: StateFlow<Boolean> = _tempoSyncEnabled.asStateFlow()
    private val _tempoSubdivision = MutableStateFlow(0f) // 0=1/4, 1=1/8, 2=1/16, 3=1/32, 4=1/4T, 5=1/8T, 6=1/16T
    val tempoSubdivision: StateFlow<Float> = _tempoSubdivision.asStateFlow()

    // Tempo Humanize & Swing
    private val _tempoHumanize = MutableStateFlow(0f)
    val tempoHumanize: StateFlow<Float> = _tempoHumanize.asStateFlow()
    private val _tempoSwing = MutableStateFlow(0f)
    val tempoSwing: StateFlow<Float> = _tempoSwing.asStateFlow()

    // Grain Duration Jitter
    private val _durationJitter = MutableStateFlow(0.15f)
    val durationJitter: StateFlow<Float> = _durationJitter.asStateFlow()

    // ── Görsel grain animasyonu ───────────────────────────────────────────
    private val _activeGrains    = MutableStateFlow<List<GrainState>>(emptyList())
    val activeGrains: StateFlow<List<GrainState>> = _activeGrains.asStateFlow()

    private val _outputWaveform = MutableStateFlow(FloatArray(0))
    val outputWaveform: StateFlow<FloatArray> = _outputWaveform.asStateFlow()

    private val _outputSpectrum = MutableStateFlow(FloatArray(SPECTRUM_BANDS))
    val outputSpectrum: StateFlow<FloatArray> = _outputSpectrum.asStateFlow()

    // Spectrum peak-hold işaretleri (profesyonel analizör davranışı)
    private val _outputSpectrumPeaks = MutableStateFlow(FloatArray(SPECTRUM_BANDS))
    val outputSpectrumPeaks: StateFlow<FloatArray> = _outputSpectrumPeaks.asStateFlow()
    private val _outputSampleRate = MutableStateFlow(48000)
    val outputSampleRate: StateFlow<Int> = _outputSampleRate.asStateFlow()

    private var visualSyncJob: Job? = null
    private var transportJob: Job? = null  // İlerleyen okuma kafası
    private var transportSeekRequest: Float? = null
    private var savedPreset: SynthPreset? = null
    // Ses bankası boşken yüklenen bir preset'in voice-lane sample atamaları burada
    // saklanır; ses yüklendiğinde gerçek bank boyutuna göre uygulanır.
    private var pendingPresetLanes: List<VoiceLane>? = null
    private val presetStore = PresetStore(application.applicationContext)
    private val audioManager = application.getSystemService(Context.AUDIO_SERVICE) as? AudioManager
    private val audioFocusListener = AudioManager.OnAudioFocusChangeListener { change ->
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS,
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> viewModelScope.launch { if (_isPlaying.value) stopPlayback() }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT_CAN_DUCK ->
                NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_VOLUME, _volume.value * .25f)
            AudioManager.AUDIOFOCUS_GAIN ->
                NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_VOLUME, _volume.value)
        }
    }
    // Helper for localized strings from ViewModel (non-composable context)
    private fun str(resId: Int): String = getApplication<Application>().getString(resId)
    private fun str(resId: Int, vararg args: Any): String = getApplication<Application>().getString(resId, *args)
    private var focusRequest: AudioFocusRequest? = null

    private val _hasSavedPreset = MutableStateFlow(false)
    val hasSavedPreset: StateFlow<Boolean> = _hasSavedPreset.asStateFlow()

    private val _presetList = MutableStateFlow<List<PresetEntry>>(emptyList())
    val presetList: StateFlow<List<PresetEntry>> = _presetList.asStateFlow()

    // MIDI Controller
    private val midiController = MidiController(application.applicationContext)
    val midiMappings = midiController.mappings
    val midiDevices = midiController.availableDevices
    val midiConnectedDevice = midiController.connectedDeviceName
    val midiIsLearnMode = midiController.isLearnMode

    // Macro Controls (4 knobs, each can drive multiple parameters)
    private val _macroValues = MutableStateFlow(FloatArray(4) { 0.5f })
    val macroValues: StateFlow<FloatArray> = _macroValues.asStateFlow()
    private val _macroBindings = MutableStateFlow(List(4) { emptyList<MacroBinding>() })
    val macroBindings: StateFlow<List<List<MacroBinding>>> = _macroBindings.asStateFlow()

    // A/B Preset Comparison
    private var _snapshotA: SynthPreset? = null
    private var _snapshotB: SynthPreset? = null
    private var _showingB = false
    private val _isComparing = MutableStateFlow(false)
    val isComparing: StateFlow<Boolean> = _isComparing.asStateFlow()
    private val _comparisonPresetName = MutableStateFlow("")
    val comparisonPresetName: StateFlow<String> = _comparisonPresetName.asStateFlow()

    // ── Undo/Redo History ────────────────────────────────────────────────
    private val undoStack = ArrayDeque<SynthPreset>()
    private val redoStack = ArrayDeque<SynthPreset>()
    private val _canUndo = MutableStateFlow(false)
    val canUndo: StateFlow<Boolean> = _canUndo.asStateFlow()
    private val _canRedo = MutableStateFlow(false)
    val canRedo: StateFlow<Boolean> = _canRedo.asStateFlow()
    private var undoDebounceJob: Job? = null
    private companion object { const val MAX_UNDO = 30 }

    // ── Error Dialog ─────────────────────────────────────────────────────
    private val _errorEvent = MutableStateFlow<ErrorEvent?>(null)
    val errorEvent: StateFlow<ErrorEvent?> = _errorEvent.asStateFlow()

    fun dismissError() { _errorEvent.value = null }

    init {
        // Initialize MIDI
        // MIDI arrives on its own thread; state is only changed on the main one.
        midiController.onNoteOn = { note, velocity -> viewModelScope.launch { onMidiNoteOn(note, velocity) } }
        midiController.onNoteOff = { note -> viewModelScope.launch { onMidiNoteOff(note) } }
        midiController.onParamUpdate = { paramId, value -> viewModelScope.launch { applyParameter(paramId, value) } }
        midiController.initialize()
        loadMacroBindings()

        presetStore.seedFactoryPresetsOnce()
        refreshPresetList()
        val storedPreset = presetStore.load()
        storedPreset?.let { preset ->
            savedPreset = preset
            applyPreset(preset)
        } ?: run {
            // UI ile native motor ilk frame'den itibaren aynı değerleri kullanır.
            resetToDefault()
        }
        clearAudioBank()
        _isAudioLoaded.value = false
        _loadedFileName.value = ""
        _sampleBank.value = emptyList()
        sampleWaveformPreviews = emptyList()
        _waveformData.value = null
        _statusMessage.value = str(R.string.status_initial)
        _hasSavedPreset.value = presetStore.exists()
        resetUndoHistory()
        viewModelScope.launch {
            // Every setting a preset stores can be undone.
            merge(
                _startPosition, _endPosition, _grainSizeMs, _density, _maxGrains, _pitch, _spray, _random, _pan,
                _attack, _release, _volume, _waveSpacing, _lfoDepth, _lfoSpeed, _lfoTarget, _waveguideResonance,
                _playheadsPerVoice, _isGranularEnabled, _randomDistribution, _grainWindow, _reverseProbability,
                _stereoSpread, _pitchEnvAmount, _pitchEnvDecayMs, _bpm, _tempoSyncEnabled, _tempoSubdivision,
                _tempoHumanize, _tempoSwing, _durationJitter, _customWindowPoints, _isHeld, _xMapping, _yMapping,
                _voiceMode, _voiceLanes, _fxEffects
            ).collect { pushUndoCheckpoint() }
        }
    }

    private val heldMidiNotes = mutableSetOf<Int>()
    private var playbackStartedByMidi = false

    internal fun onMidiNoteOn(note: Int, velocity: Int) {
        heldMidiNotes += note
        // C3 (48) plays the sound at its own pitch.
        setPitch((note - 48).toFloat())
        if (!_isPlaying.value && _isAudioLoaded.value) {
            startPlayback()
            playbackStartedByMidi = _isPlaying.value
        }
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_VOLUME, _volume.value * velocity / 127f)
    }

    /** Releasing the last key stops the sound, but only if a key started it. */
    internal fun onMidiNoteOff(note: Int) {
        heldMidiNotes -= note
        if (heldMidiNotes.isEmpty() && playbackStartedByMidi && _isPlaying.value) stopPlayback()
    }

    /**
     * Sets a parameter by its engine id, for MIDI controllers and macros. It goes
     * through the normal setters, so the sliders and presets follow.
     */
    internal fun applyParameter(paramId: Int, value: Float) {
        when (paramId) {
            NativeAudioEngine.PARAM_GRAIN_SIZE -> setGrainSizeMs(value)
            NativeAudioEngine.PARAM_DENSITY -> setDensity(value)
            NativeAudioEngine.PARAM_PITCH -> setPitch(value)
            NativeAudioEngine.PARAM_PAN -> setPan(value)
            NativeAudioEngine.PARAM_VOLUME -> setVolume(value)
            NativeAudioEngine.PARAM_RANDOMIZATION -> setRandom(value / 10f) // engine scale is 0..100
            NativeAudioEngine.PARAM_SPRAY -> setSpray(value / 10f)
            NativeAudioEngine.PARAM_PITCH_ENV_AMOUNT -> setPitchEnvAmount(value)
            NativeAudioEngine.PARAM_WAVE_SPACING -> setWaveSpacing(value)
            NativeAudioEngine.PARAM_FILTER_CUTOFF ->
                // 0..1 sweeps 80 Hz..16 kHz, as in the engine
                firstEffect(FxType.LOWPASS)?.let { setFxParameter(it.id, "cutoff", 80f * 200f.pow(value.coerceIn(0f, 1f))) }
            NativeAudioEngine.PARAM_DELAY_MIX -> firstEffect(FxType.DELAY)?.let { setFxParameter(it.id, "mix", value) }
            NativeAudioEngine.PARAM_REVERB_MIX -> firstEffect(FxType.REVERB)?.let { setFxParameter(it.id, "mix", value) }
            else -> NativeAudioEngine.setParameter(paramId, value)
        }
    }

    /** The current value of a parameter in the scale [applyParameter] takes, or null if unknown. */
    private fun currentParameter(paramId: Int): Float? = when (paramId) {
        NativeAudioEngine.PARAM_GRAIN_SIZE -> _grainSizeMs.value
        NativeAudioEngine.PARAM_DENSITY -> _density.value
        NativeAudioEngine.PARAM_PITCH -> _pitch.value
        NativeAudioEngine.PARAM_PAN -> _pan.value
        NativeAudioEngine.PARAM_VOLUME -> _volume.value
        NativeAudioEngine.PARAM_RANDOMIZATION -> _random.value * 10f
        NativeAudioEngine.PARAM_SPRAY -> _spray.value * 10f
        NativeAudioEngine.PARAM_PITCH_ENV_AMOUNT -> _pitchEnvAmount.value
        NativeAudioEngine.PARAM_WAVE_SPACING -> _waveSpacing.value
        NativeAudioEngine.PARAM_FILTER_CUTOFF ->
            firstEffect(FxType.LOWPASS)?.params?.get("cutoff")?.let { ln(it / 80f) / ln(200f) }
        NativeAudioEngine.PARAM_DELAY_MIX -> firstEffect(FxType.DELAY)?.params?.get("mix")
        NativeAudioEngine.PARAM_REVERB_MIX -> firstEffect(FxType.REVERB)?.params?.get("mix")
        else -> null
    }

    private fun firstEffect(type: FxType) = _fxEffects.value.firstOrNull { it.type == type }

    /** A control for an effect does nothing without that effect, so add it when it is missing. */
    private fun ensureEffectFor(paramId: Int) {
        val type = when (paramId) {
            NativeAudioEngine.PARAM_FILTER_CUTOFF -> FxType.LOWPASS
            NativeAudioEngine.PARAM_DELAY_MIX -> FxType.DELAY
            NativeAudioEngine.PARAM_REVERB_MIX -> FxType.REVERB
            else -> return
        }
        if (firstEffect(type) == null) addFxEffect(type)
    }

    private fun clearAudioBank() {
        for (index in 0 until 64) {
            NativeAudioEngine.loadAudioDataToBank(index, FloatArray(0), 48000)
        }
        val lanes = _voiceLanes.value.map { it.copy(sampleMin = 1, sampleMax = 1, sampleIndex = 1) }
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)
    }

    fun capturePreset(): SynthPreset {
        return SynthPreset(
            sourceName = _loadedFileName.value,
            playbackPosition = _playbackPosition.value,
            startPosition = _startPosition.value,
            endPosition = _endPosition.value,
            grainSizeMs = _grainSizeMs.value,
            density = _density.value,
            maxGrains = _maxGrains.value,
            pitch = _pitch.value,
            spray = _spray.value,
            random = _random.value,
            pan = _pan.value,
            attack = _attack.value,
            release = _release.value,
            volume = _volume.value,
            waveSpacing = _waveSpacing.value,
            lfoDepth = _lfoDepth.value,
            lfoSpeed = _lfoSpeed.value,
            lfoTarget = _lfoTarget.value,
            waveguideResonance = _waveguideResonance.value,
            playheadsPerVoice = _playheadsPerVoice.value,
            isGranularEnabled = _isGranularEnabled.value,
            randomDistribution = _randomDistribution.value,
            grainWindow = _grainWindow.value,
            reverseProbability = _reverseProbability.value,
            stereoSpread = _stereoSpread.value,
            pitchEnvAmount = _pitchEnvAmount.value,
            pitchEnvDecayMs = _pitchEnvDecayMs.value,
            bpm = _bpm.value,
            tempoSyncEnabled = _tempoSyncEnabled.value,
            tempoSubdivision = _tempoSubdivision.value,
            tempoHumanize = _tempoHumanize.value,
            tempoSwing = _tempoSwing.value,
            durationJitter = _durationJitter.value,
            customWindowPoints = _customWindowPoints.value.map { EnvelopePoint(it.x, it.y, it.curveType) },
            isHeld = _isHeld.value,
            xyPadX = _xyPadX.value,
            xyPadY = _xyPadY.value,
            xMapping = _xMapping.value,
            yMapping = _yMapping.value,
            voiceMode = _voiceMode.value,
            voiceLanes = _voiceLanes.value,
            fxEffects = _fxEffects.value.map { effect -> effect.copy(params = effect.params.toMap()) }
        )
    }

    fun applyPreset(preset: SynthPreset) {
        setPlaybackRegion(preset.startPosition, preset.endPosition)
        setGrainSizeMs(preset.grainSizeMs)
        setDensity(preset.density)
        setMaxGrains(preset.maxGrains)
        setPitch(preset.pitch)
        setSpray(preset.spray)
        setRandom(preset.random)
        setPan(preset.pan)
        setAttack(preset.attack)
        setRelease(preset.release)
        setVolume(preset.volume)
        setWaveSpacing(preset.waveSpacing)
        setLfoDepth(preset.lfoDepth)
        setLfoSpeed(preset.lfoSpeed)
        setLfoTarget(preset.lfoTarget)
        setWaveguideResonance(preset.waveguideResonance)
        setPlayheadsPerVoice(preset.playheadsPerVoice)
        _isGranularEnabled.value = preset.isGranularEnabled
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRANULAR_MODE, if (preset.isGranularEnabled) 1f else 0f)
        setRandomDistribution(preset.randomDistribution)
        setGrainWindow(preset.grainWindow)
        setReverseProbability(preset.reverseProbability)
        setStereoSpread(preset.stereoSpread)
        setPitchEnvAmount(preset.pitchEnvAmount)
        setPitchEnvDecayMs(preset.pitchEnvDecayMs)
        setBpm(preset.bpm)
        setTempoSyncEnabled(preset.tempoSyncEnabled)
        setTempoSubdivision(preset.tempoSubdivision)
        setTempoHumanize(preset.tempoHumanize)
        setTempoSwing(preset.tempoSwing)
        setDurationJitter(preset.durationJitter)
        setCustomWindowPoints(preset.customWindowPoints)
        setHeld(preset.isHeld)
        setXMapping(preset.xMapping)
        setYMapping(preset.yMapping)
        _voiceMode.value = preset.voiceMode
        val presetLanes = preset.voiceLanes.ifEmpty { defaultVoiceLanes() }
        if (_sampleBank.value.isEmpty()) {
            // Henüz ses yüklenmedi: preset'in kanal (sample) atamalarını olduğu gibi
            // koru ve ses yüklendiğinde uygulanmak üzere beklet. Boş bankta 1'e
            // çökertilirse "veri" ve "sint" preseti arasındaki farklar kaybolurdu.
            pendingPresetLanes = presetLanes
            val lanes = presetLanes.map { lane ->
                lane.copy(sampleMin = 1, sampleMax = 1, sampleIndex = 1)
            }
            _voiceLanes.value = lanes
            syncVoiceLanesToEngine(lanes)
        } else {
            pendingPresetLanes = null
            val availableSlots = _sampleBank.value.size.coerceAtLeast(1)
            val lanes = presetLanes.map { lane ->
                val minimum = lane.sampleMin.coerceIn(1, availableSlots)
                val maximum = lane.sampleMax.coerceIn(minimum, availableSlots)
                lane.copy(
                    sampleMin = minimum,
                    sampleMax = maximum,
                    sampleIndex = lane.sampleIndex.coerceIn(minimum, maximum)
                )
            }
            _voiceLanes.value = lanes
            syncVoiceLanesToEngine(lanes)
            showSelectedSample()
        }

        // Restoring the pad cursor must not overwrite the parameter values
        // that were just restored from the preset. Mapping is applied only
        // when the user actively moves the pad.
        _xyPadX.value = preset.xyPadX.coerceIn(0f, 1f)
        _xyPadY.value = preset.xyPadY.coerceIn(0f, 1f)
        // Preset'teki FX zincirini yükle: eksik parametreler spec varsayılanıyla
        // tamamlanır, sıra korunur (slot sırası = liste sırası).
        val normalizedEffects = preset.fxEffects.take(FX_MAX_SLOTS).map { effect ->
            effect.copy(params = effect.type.defaultParams() + effect.params)
        }
        updateFxEffects(normalizedEffects)
    }

    fun saveCurrentPreset(name: String) {
        val preset = capturePreset()
        savedPreset = preset
        _hasSavedPreset.value = true
        val entry = presetStore.save(preset, name)
        refreshPresetList()
        _statusMessage.value = str(R.string.status_preset_saved, entry.name)
    }

    fun recallSavedPreset() {
        val preset = presetStore.load() ?: savedPreset
        preset?.let {
            savedPreset = it
            applyPreset(it)
            _statusMessage.value = str(R.string.status_preset_loaded)
        }
    }

    fun setVoiceMode(mode: VoiceMode) {
        _voiceMode.value = mode
        val enabledCount = when (mode) {
            VoiceMode.SINGLE -> 1
            VoiceMode.DUAL -> 2
            VoiceMode.QUAD -> 4
        }
        val lanes = _voiceLanes.value.map { it.copy(isEnabled = it.index <= enabledCount) }
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)
    }

    fun refreshPresetList() {
        _presetList.value = presetStore.list()
    }

    fun loadPresetByName(name: String) {
        val preset = presetStore.loadByName(name) ?: return
        savedPreset = preset
        applyPreset(preset)
        _statusMessage.value = str(R.string.status_preset_loaded_named, name)
    }

    fun deletePreset(name: String) {
        presetStore.deleteByName(name)
        refreshPresetList()
        _statusMessage.value = str(R.string.status_preset_deleted, name)
    }

    fun renamePreset(oldName: String, newName: String) {
        if (newName.isBlank() || oldName == newName) return
        val entry = presetStore.rename(oldName, newName) ?: return
        refreshPresetList()
        _statusMessage.value = str(R.string.status_preset_renamed, oldName, entry.name)
    }

    fun resetToDefault() {
        _isGranularEnabled.value = true
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRANULAR_MODE, 1f)
        setGrainSizeMs(200f)
        setDensity(10f)
        setMaxGrains(8f)
        setPitch(0f)
        setSpray(0f)
        setRandom(1f)
        setPan(0f)
        setAttack(100f)
        setRelease(100f)
        setVolume(0.8f)
        setWaveSpacing(100f)
        setLfoDepth(0f)
        setLfoSpeed(0.5f)
        setLfoTarget(0f)
        setWaveguideResonance(0f)
        setPlayheadsPerVoice(1f)
        setRandomDistribution(RandomDistribution.GAUSSIAN)
        setGrainWindow(GrainWindow.HANN)
        setReverseProbability(0f)
        setStereoSpread(.65f)
        setPitchEnvAmount(0f)
        setPitchEnvDecayMs(50f)
        setBpm(120f)
        setTempoSyncEnabled(false)
        setTempoSubdivision(0f)
        setTempoHumanize(0f)
        setTempoSwing(0f)
        setDurationJitter(.15f)
        setCustomWindowPoints(listOf(EnvelopePoint(0f, 0f), EnvelopePoint(0.5f, 1f), EnvelopePoint(1f, 0f)))
        setHeld(false)
        setXMapping(0)
        setYMapping(1)
        // Reset the visual cursor without remapping and overriding the
        // explicit defaults above.
        _xyPadX.value = 0.5f
        _xyPadY.value = 0.5f
        _voiceMode.value = VoiceMode.SINGLE
        pendingPresetLanes = null
        val lanes = defaultVoiceLanes()
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)
        resetFxRack()
        // Reset playback region
        setPlaybackRegion(0f, 1f)
        _playbackPosition.value = 0f
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, 0f)
        _statusMessage.value = str(R.string.status_reset_defaults)
    }

    /**
     * Share current preset as a .granulab file via Android share sheet.
     */
    fun sharePreset(context: Context, presetName: String) {
        val snapshot = capturePreset()
        val intent = PresetSharing.exportPreset(context, snapshot, presetName)
        if (intent != null) {
            context.startActivity(Intent.createChooser(intent, context.getString(R.string.share_preset_title)))
        } else {
            _errorEvent.value = ErrorEvent(
                str(R.string.error_title_generic),
                str(R.string.error_preset_export_failed)
            )
        }
    }

    /**
     * Import a preset from external .granulab file URI.
     */
    fun importPreset(context: Context, uri: Uri) {
        val result = PresetSharing.importPreset(context, uri)
        if (result != null) {
            val (name, preset) = result
            applyPreset(preset)
            _statusMessage.value = str(R.string.status_preset_imported, name)
        } else {
            _errorEvent.value = ErrorEvent(
                str(R.string.error_title_generic),
                str(R.string.error_preset_import_failed)
            )
        }
    }




    fun setVoiceLane(index: Int, updated: VoiceLane) {
        val newLanes = _voiceLanes.value.map { if (it.index == index) updated else it }
        _voiceLanes.value = newLanes
        syncVoiceLanesToEngine(newLanes)
    }

    private fun syncVoiceLanesToEngine(lanes: List<VoiceLane>) {
        lanes.forEach { lane ->
            NativeAudioEngine.setVoiceLane(
                laneIndex = lane.index - 1, // 0-based index for C++ array
                enabled = lane.isEnabled,
                sampleIndex = lane.sampleIndex, // 1-based, handled in C++
                level = lane.level,
                pan = lane.pan,
                pitch = lane.pitch,
                grainSpread = lane.grainSpread
            )
            NativeAudioEngine.setVoiceLaneSamplePolicy(
                laneIndex = lane.index - 1,
                sampleMin = lane.sampleMin,
                sampleMax = lane.sampleMax,
                randomEnabled = lane.sampleRandomEnabled,
                locked = lane.sampleLocked
            )
        }
    }

    fun setVoiceLaneSampleRange(index: Int, min: Int, max: Int) {
        val newLanes = _voiceLanes.value.map { lane ->
            if (lane.index != index) {
                lane
            } else {
                val availableSlots = _sampleBank.value.size.coerceAtLeast(1)
                val normalizedMin = min.coerceIn(1, availableSlots)
                val normalizedMax = max.coerceIn(normalizedMin, availableSlots)
                lane.copy(
                    sampleMin = normalizedMin,
                    sampleMax = normalizedMax,
                    sampleIndex = lane.sampleIndex.coerceIn(normalizedMin, normalizedMax)
                )
            }
        }
        _voiceLanes.value = newLanes
        syncVoiceLanesToEngine(newLanes)
    }

    fun setVoiceLaneSampleRandomEnabled(index: Int, enabled: Boolean) {
        val newLanes = _voiceLanes.value.map {
            if (it.index == index) it.copy(sampleRandomEnabled = enabled) else it
        }
        _voiceLanes.value = newLanes
        syncVoiceLanesToEngine(newLanes)
    }

    fun setVoiceLaneSampleLocked(index: Int, locked: Boolean) {
        val newLanes = _voiceLanes.value.map {
            if (it.index == index) it.copy(sampleLocked = locked) else it
        }
        _voiceLanes.value = newLanes
        syncVoiceLanesToEngine(newLanes)
    }

    fun randomizeVoiceLaneSample(index: Int) {
        val newLanes = _voiceLanes.value.map { lane ->
            if (lane.index != index || !lane.sampleRandomEnabled || lane.sampleLocked) {
                lane
            } else {
                val minSample = lane.sampleMin.coerceIn(1, 64)
                val maxSample = lane.sampleMax.coerceIn(minSample, 64)

                var newSampleIndex = lane.sampleIndex
                if (maxSample > minSample) {
                    // History Filter (Round-Robin): Ardışık aynı sample'ın gelmesini engelle
                    do {
                        newSampleIndex = Random.nextInt(minSample, maxSample + 1)
                    } while (newSampleIndex == lane.sampleIndex)
                }

                lane.copy(
                    sampleIndex = newSampleIndex,
                    pan = Random.nextFloat() * 2f - 1f,
                    pitch = Random.nextFloat() * 48f - 24f,
                    grainSpread = (0.7f + Random.nextFloat() * 0.8f).coerceIn(0.5f, 1.5f),
                    level = (0.25f + Random.nextFloat() * 0.75f).coerceIn(0.2f, 1f)
                )
            }
        }
        _voiceLanes.value = newLanes
        syncVoiceLanesToEngine(newLanes)
    }

    // ─────────────────────────────────────────────────────────────────────
    // WAV yüklendi
    // ─────────────────────────────────────────────────────────────────────
    fun onMultipleAudioLoaded(results: List<AudioLoadResult>) {
        if (results.isEmpty()) {
            _isLoading.value = false
            _statusMessage.value = str(R.string.status_decode_failed)
            return
        }

        results.take(64).forEachIndexed { index, result ->
            NativeAudioEngine.loadAudioDataToBank(index, result.floatData, result.sampleRate)
        }
        for (index in results.size.coerceAtMost(64) until 64) {
            NativeAudioEngine.loadAudioDataToBank(index, FloatArray(0), 48000)
        }
        val bankSize = results.size.coerceIn(1, 64)
        val pending = pendingPresetLanes
        val lanes = if (pending != null) {
            // Ses yüklenmeden önce bir preset yüklenmişti: preset'in kanal
            // atamalarını gerçek bank boyutuna göre kırparak uygula.
            pendingPresetLanes = null
            pending.map { lane ->
                val minimum = lane.sampleMin.coerceIn(1, bankSize)
                val maximum = lane.sampleMax.coerceIn(minimum, bankSize)
                lane.copy(
                    sampleMin = minimum,
                    sampleMax = maximum,
                    sampleIndex = lane.sampleIndex.coerceIn(minimum, maximum)
                )
            }
        } else {
            _voiceLanes.value.map { lane ->
                lane.copy(sampleMin = 1, sampleMax = bankSize, sampleIndex = lane.sampleIndex.coerceIn(1, bankSize))
            }
        }
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)
        
        val firstResult = results.first()
        _sampleBank.value = results.take(64).mapIndexed { index, result ->
            SampleBankEntry(
                slot = index + 1,
                fileName = result.fileName,
                sampleRate = result.sampleRate,
                durationSeconds = if (result.sampleRate > 0) {
                    result.floatData.size.toFloat() / result.sampleRate.toFloat()
                } else {
                    0f
                },
                sampleCount = result.floatData.size
            )
        }
        sampleWaveformPreviews = results.take(64).map { waveformPeaks(it.floatData) }
        _isAudioLoaded.value  = true
        _isLoading.value = false
        
        if (results.size > 1) {
            _loadedFileName.value = str(R.string.status_bank_loaded, results.size)
        } else {
            _loadedFileName.value = firstResult.fileName
        }

        showSelectedSample()
        resetUndoHistory()
        _statusMessage.value = str(R.string.status_samples_ready, results.size)
    }

    fun selectSampleSlot(slot: Int) {
        val entry = _sampleBank.value.firstOrNull { it.slot == slot } ?: return
        val lanes = _voiceLanes.value.map { lane ->
            if (lane.index == 1) lane.copy(sampleIndex = slot) else lane
        }
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)
        _loadedFileName.value = entry.fileName
        showSelectedSample()
        setPlaybackRegion(0f, 1f)
        _statusMessage.value = str(R.string.status_slot_selected, entry.slot, entry.fileName)
    }

    /** Shows the waveform of the sound the first voice plays. */
    private fun showSelectedSample() {
        val slot = _voiceLanes.value.firstOrNull()?.sampleIndex ?: 1
        val entry = _sampleBank.value.firstOrNull { it.slot == slot } ?: return
        _waveformData.value = sampleWaveformPreviews.getOrNull(slot - 1)
        audioDurationSec = entry.durationSeconds
    }

    fun loadAudioFiles(uris: List<Uri>) {
        if (uris.isEmpty() || _isLoading.value) return
        if (_isPlaying.value) stopPlayback()
        setLoading(true)
        viewModelScope.launch {
            val app = getApplication<Application>()
            val results = withContext(Dispatchers.IO) {
                uris.take(64).mapNotNull { uri ->
                    runCatching {
                        AudioDecoder.decodeAudioToFloatArray(app, uri)?.let { decoded ->
                            AudioLoadResult(decoded.first, decoded.second, displayName(app, uri))
                        }
                    }.getOrNull()
                }
            }
            if (results.isEmpty()) reportLoadFailure() else onMultipleAudioLoaded(results)
        }
    }

    private fun displayName(context: Context, uri: Uri): String {
        context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { cursor ->
            val index = cursor.getColumnIndex(OpenableColumns.DISPLAY_NAME)
            if (index >= 0 && cursor.moveToFirst()) return cursor.getString(index)
        }
        return uri.lastPathSegment?.substringAfterLast('/') ?: "Sample"
    }

    /**
     * Load built-in factory samples (synthesized programmatically).
     * Called on first launch so users can explore immediately.
     */
    fun loadFactorySamples() {
        val app = getApplication<Application>()
        if (FactorySamplePack.isAlreadyLoaded(app) && _isAudioLoaded.value) return
        setLoading(true)
        viewModelScope.launch {
            val samples = FactorySamplePack.load(app)
            val results = samples.map { sample ->
                AudioLoadResult(sample.data, sample.sampleRate, sample.name)
            }
            onMultipleAudioLoaded(results)
            FactorySamplePack.markAsLoaded(app)
            AnalyticsTracker.trackFactorySampleUsed()
        }
    }

    fun setLoading(loading: Boolean) {
        _isLoading.value = loading
        if (loading) _statusMessage.value = str(R.string.status_loading_files)
    }

    fun reportLoadFailure(message: String = str(R.string.status_decode_failed)) {
        _isLoading.value = false
        _statusMessage.value = message
        _errorEvent.value = ErrorEvent(str(R.string.error_decode_title), str(R.string.error_decode_body))
    }

    // ─────────────────────────────────────────────────────────────────────
    // Parametre setter'ları  →  ViewModel state + C++ motor
    // ─────────────────────────────────────────────────────────────────────
    fun setStartPosition(f: Float) {
        val safe = f.coerceIn(0f, (_endPosition.value - MIN_PLAYBACK_REGION).coerceAtLeast(0f))
        _startPosition.value = safe
        _playbackPosition.value = safe
        transportSeekRequest = safe
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, safe * 100f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, safe * 100f)
    }

    fun setEndPosition(f: Float) {
        val minimumEnd = (_startPosition.value + MIN_PLAYBACK_REGION).coerceAtMost(1f)
        val safe = f.coerceIn(minimumEnd, 1f)
        _endPosition.value = safe
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_END_POS_STATIC, safe * 100f)
        if (_playbackPosition.value >= safe) {
            val restart = _startPosition.value
            _playbackPosition.value = restart
            transportSeekRequest = restart
            NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, restart * 100f)
        }
    }

    private fun setPlaybackRegion(start: Float, end: Float) {
        val safeStart = start.coerceIn(0f, 1f - MIN_PLAYBACK_REGION)
        val safeEnd = end.coerceIn(safeStart + MIN_PLAYBACK_REGION, 1f)
        _startPosition.value = safeStart
        _endPosition.value = safeEnd
        _playbackPosition.value = safeStart
        transportSeekRequest = safeStart
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, safeStart * 100f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_END_POS_STATIC, safeEnd * 100f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, safeStart * 100f)
    }

    fun setGrainSizeMs(v: Float) {
        _grainSizeMs.value = v.coerceIn(10f, 2000f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRAIN_SIZE, _grainSizeMs.value)
    }

    fun setDensity(v: Float) {
        _density.value = v.coerceIn(0.5f, 80f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_DENSITY, _density.value)
    }
    
    fun setMaxGrains(v: Float) {
        _maxGrains.value = v.coerceIn(1f, 128f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_MAX_GRAINS, _maxGrains.value)
    }

    fun setPitch(v: Float) {
        _pitch.value = v.coerceIn(-24f, 24f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PITCH, _pitch.value)
    }

    fun setSpray(v: Float) {
        _spray.value = v.coerceIn(0f, 10f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_SPRAY, _spray.value * 10f)
    }

    fun setRandom(v: Float) {
        _random.value = v.coerceIn(0f, 10f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RANDOMIZATION, _random.value * 10f) // 0-100 scale
    }

    fun setPan(v: Float) {
        _pan.value = v.coerceIn(-1f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PAN, _pan.value)
    }

    fun setAttack(v: Float)  { 
        _attack.value  = v.coerceIn(.1f, 5000f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_ATTACK, _attack.value)
    }

    fun setRelease(v: Float) { 
        _release.value = v.coerceIn(.1f, 5000f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_RELEASE, _release.value)
    }

    fun setVolume(v: Float) {
        _volume.value = v.coerceIn(0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_VOLUME, _volume.value)
    }

    fun setWaveSpacing(v: Float) {
        _waveSpacing.value = v.coerceIn(-300f, 300f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_WAVE_SPACING, _waveSpacing.value)
    }

    fun setLfoDepth(v: Float) {
        _lfoDepth.value = v.coerceIn(0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_LFO_DEPTH, _lfoDepth.value)
    }

    fun setLfoSpeed(v: Float) {
        _lfoSpeed.value = v.coerceIn(0.01f, 10f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_LFO_SPEED, _lfoSpeed.value)
    }

    fun setLfoTarget(target: Float) {
        _lfoTarget.value = target.coerceIn(0f, 2f).toInt().toFloat()
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_LFO_TARGET, _lfoTarget.value)
    }

    fun setWaveguideResonance(v: Float) {
        _waveguideResonance.value = v.coerceIn(0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_WAVEGUIDE_RES, _waveguideResonance.value)
    }

    fun setPlayheadsPerVoice(v: Float) {
        _playheadsPerVoice.value = v.coerceIn(1f, 4f)
        _playheadsPerVoice.value = _playheadsPerVoice.value.toInt().toFloat()
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PLAYHEADS, _playheadsPerVoice.value)
    }

    /** HOLD: Transport duraklat (position sabit kalır, ses devam eder) */
    fun setHeld(held: Boolean) {
        _isHeld.value = held
    }

    // ── XY Pad ─────────────────────────────────────────────────────────
    fun setXyPad(x: Float, y: Float) {
        _xyPadX.value = x.coerceIn(0f, 1f)
        _xyPadY.value = y.coerceIn(0f, 1f)
        applyXyMapping(x, y)
    }

    fun setXMapping(idx: Int) { _xMapping.value = idx.coerceIn(0, 4) }
    fun setYMapping(idx: Int) { _yMapping.value = idx.coerceIn(0, 4) }

    private fun applyXyMapping(x: Float, y: Float) {
        applyMappedParam(_xMapping.value, x)
        applyMappedParam(_yMapping.value, y)
    }

    private fun applyMappedParam(mapping: Int, normalized: Float) {
        when (mapping) {
            0 -> setGrainSizeMs(normalized * 1990f + 10f)
            1 -> setDensity(normalized * 79.5f + 0.5f)
            2 -> setPitch(normalized * 48f - 24f)
            3 -> setSpray(normalized * 10f)
            4 -> setRandom(normalized * 10f)
        }
    }

    // ── FX Rack (slot tabanlı modüler zincir) ──────────────────────────
    /**
     * Kotlin listesini native slot zinciriyle eşitler: listedeki sıra = slot
     * sırası. Kullanılmayan slotlar boşaltılır (-1).
     */
    private fun syncFxChainToEngine(effects: List<FxEffect>) {
        for (slot in 0 until FX_MAX_SLOTS) {
            val effect = effects.getOrNull(slot)
            if (effect == null) {
                NativeAudioEngine.setFxSlot(slot, -1, false)
            } else {
                NativeAudioEngine.setFxSlot(slot, effect.type.ordinal, effect.isEnabled)
                effect.type.params.forEachIndexed { paramIndex, spec ->
                    val value = effect.params[spec.key] ?: spec.default
                    NativeAudioEngine.setFxSlotParam(slot, paramIndex, value)
                }
            }
        }
    }

    private fun updateFxEffects(effects: List<FxEffect>) {
        _fxEffects.value = effects
        syncFxChainToEngine(effects)
    }

    fun toggleFxEffect(effectId: String) {
        updateFxEffects(_fxEffects.value.map {
            if (it.id == effectId) it.copy(isEnabled = !it.isEnabled) else it
        })
    }

    fun setAllFxEnabled(enabled: Boolean) {
        updateFxEffects(_fxEffects.value.map { it.copy(isEnabled = enabled) })
    }

    fun addFxEffect(type: FxType) {
        if (_fxEffects.value.size >= FX_MAX_SLOTS) {
            _statusMessage.value = str(R.string.fx_rack_full, FX_MAX_SLOTS)
            return
        }
        updateFxEffects(_fxEffects.value + newFxEffect(type))
    }

    /** Cihazdan seçilen dosyadaki efekt(ler)i rafa ekler. */
    fun importFxEffects(context: Context, uri: Uri) {
        val imported = PresetSharing.importFxEffects(context, uri)
        if (imported.isNullOrEmpty()) {
            _errorEvent.value = ErrorEvent(
                str(R.string.error_title_generic),
                str(R.string.error_fx_import_failed)
            )
            return
        }
        val free = FX_MAX_SLOTS - _fxEffects.value.size
        if (free <= 0) {
            _statusMessage.value = str(R.string.fx_rack_full, FX_MAX_SLOTS)
            return
        }
        val toAdd = imported.take(free)
        updateFxEffects(_fxEffects.value + toAdd)
        _statusMessage.value = str(R.string.fx_import_done, toAdd.size)
    }

    fun removeFxEffect(id: String) {
        updateFxEffects(_fxEffects.value.filter { it.id != id })
    }

    /** Efekti zincir içinde yukarı/aşağı taşır (delta -1 veya +1). */
    fun moveFxEffect(id: String, delta: Int) {
        val effects = _fxEffects.value.toMutableList()
        val from = effects.indexOfFirst { it.id == id }
        val to = from + delta
        if (from < 0 || to < 0 || to >= effects.size) return
        val item = effects.removeAt(from)
        effects.add(to, item)
        updateFxEffects(effects)
    }

    fun resetFxRack() {
        updateFxEffects(defaultFxEffects())
    }

    fun setFxParameter(effectId: String, key: String, value: Float) {
        val effects = _fxEffects.value
        val slot = effects.indexOfFirst { it.id == effectId }
        if (slot < 0) return
        val effect = effects[slot]
        val paramIndex = effect.type.params.indexOfFirst { it.key == key }
        if (paramIndex < 0) return
        val spec = effect.type.params[paramIndex]
        val safe = value.coerceIn(spec.min, spec.max)
        _fxEffects.value = effects.mapIndexed { index, item ->
            if (index == slot) item.copy(params = item.params + (key to safe)) else item
        }
        NativeAudioEngine.setFxSlotParam(slot, paramIndex, safe)
    }

    /**
     * Bir slottaki parametreleri tek state güncellemesiyle ve yalnız hedef JNI
     * atomiklerine yazar. Sürekli gesture/slider akışında tüm rack'i yeniden
     * senkronize etmek UI ve audio thread üzerinde gereksiz yük oluştururdu.
     */
    fun setFxParameters(
        effectId: String,
        firstKey: String,
        firstValue: Float,
        secondKey: String,
        secondValue: Float
    ) {
        val effects = _fxEffects.value
        val slot = effects.indexOfFirst { it.id == effectId }
        if (slot < 0) return
        val effect = effects[slot]
        val firstIndex = effect.type.params.indexOfFirst { it.key == firstKey }
        val secondIndex = effect.type.params.indexOfFirst { it.key == secondKey }
        if (firstIndex < 0 || secondIndex < 0 || firstIndex == secondIndex) return
        val firstSpec = effect.type.params[firstIndex]
        val secondSpec = effect.type.params[secondIndex]
        val safeFirst = firstValue.coerceIn(firstSpec.min, firstSpec.max)
        val safeSecond = secondValue.coerceIn(secondSpec.min, secondSpec.max)
        val updatedParams = effect.params.toMutableMap().apply {
            this[firstKey] = safeFirst
            this[secondKey] = safeSecond
        }

        _fxEffects.value = effects.mapIndexed { index, item ->
            if (index == slot) item.copy(params = updatedParams) else item
        }
        NativeAudioEngine.setFxSlotParam(slot, firstIndex, safeFirst)
        NativeAudioEngine.setFxSlotParam(slot, secondIndex, safeSecond)
    }

    fun setRandomDistribution(distribution: RandomDistribution) {
        _randomDistribution.value = distribution
        NativeAudioEngine.setParameter(
            NativeAudioEngine.PARAM_RANDOM_DISTRIBUTION,
            if (distribution == RandomDistribution.UNIFORM) 0f else 1f
        )
    }

    fun setGrainWindow(window: GrainWindow) {
        _grainWindow.value = window
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRAIN_WINDOW, window.ordinal.toFloat())
    }

    fun setReverseProbability(value: Float) {
        _reverseProbability.value = value.coerceIn(0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_REVERSE_PROBABILITY, _reverseProbability.value)
    }

    fun setStereoSpread(value: Float) {
        _stereoSpread.value = value.coerceIn(0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_STEREO_SPREAD, _stereoSpread.value)
    }

    fun setPitchEnvAmount(v: Float) {
        _pitchEnvAmount.value = v.coerceIn(0f, 24f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PITCH_ENV_AMOUNT, _pitchEnvAmount.value)
    }

    fun setPitchEnvDecayMs(v: Float) {
        _pitchEnvDecayMs.value = v.coerceIn(1f, 500f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_PITCH_ENV_DECAY_MS, _pitchEnvDecayMs.value)
    }

    fun setBpm(v: Float) {
        _bpm.value = v.coerceIn(20f, 300f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_BPM, _bpm.value)
    }

    fun setTempoSyncEnabled(v: Boolean) {
        _tempoSyncEnabled.value = v
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_TEMPO_SYNC, if (v) 1f else 0f)
    }

    fun setTempoSubdivision(v: Float) {
        _tempoSubdivision.value = v.coerceIn(0f, 6f).toInt().toFloat()
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_TEMPO_SUBDIVISION, _tempoSubdivision.value)
    }

    fun setTempoHumanize(v: Float) {
        _tempoHumanize.value = v.coerceIn(0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_TEMPO_HUMANIZE, _tempoHumanize.value)
    }

    fun setTempoSwing(v: Float) {
        _tempoSwing.value = v.coerceIn(0f, 1f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_TEMPO_SWING, _tempoSwing.value)
    }

    fun setDurationJitter(v: Float) {
        _durationJitter.value = v.coerceIn(0f, 0.5f)
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_DURATION_JITTER, _durationJitter.value)
    }

    fun setCustomWindowPoints(points: List<EnvelopePoint>) {
        val clamped = points.map { EnvelopePoint(it.x.coerceIn(0f, 1f), it.y.coerceIn(0f, 1f), it.curveType.coerceIn(0, 3)) }
        _customWindowPoints.value = clamped
        // Sync to native: set all points + curve types FIRST, then set count (triggers rebuild)
        clamped.forEachIndexed { index, pt ->
            NativeAudioEngine.setCustomWindowPoint(index, pt.x, pt.y)
            NativeAudioEngine.setCustomWindowCurveType(index, pt.curveType)
        }
        // setCustomWindowPointCount triggers rebuild with the correct count and fresh points
        NativeAudioEngine.setCustomWindowPointCount(clamped.size)
    }

    // ─────────────────────────────────────────────────────────────────────
    // Transport & Mode Kontrolü
    // ─────────────────────────────────────────────────────────────────────
    fun togglePlay() {
        if (!_isAudioLoaded.value) {
            _statusMessage.value = str(R.string.status_import_first)
            return
        }
        if (_isPlaying.value) stopPlayback() else startPlayback()
    }

    fun toggleGranularEngine() {
        _isGranularEnabled.value = !_isGranularEnabled.value
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRANULAR_MODE, if (_isGranularEnabled.value) 1f else 0f)
    }

    private fun startPlayback() {
        if (!requestAudioFocus()) {
            _statusMessage.value = str(R.string.status_audio_focus_denied)
            _errorEvent.value = ErrorEvent(str(R.string.error_focus_title), str(R.string.error_focus_body))
            return
        }
        NativeAudioEngine.setParameter(
            NativeAudioEngine.PARAM_START_POS_STATIC,
            _startPosition.value * 100f
        )
        NativeAudioEngine.setParameter(
            NativeAudioEngine.PARAM_POSITION,
            _startPosition.value * 100f
        )
        NativeAudioEngine.setParameter(
            NativeAudioEngine.PARAM_END_POS_STATIC,
            _endPosition.value * 100f
        )
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_VOLUME, _volume.value)
        val ok = NativeAudioEngine.startEngine()
        if (!ok) {
            abandonAudioFocus()
            _statusMessage.value = str(R.string.status_engine_failed)
            _errorEvent.value = ErrorEvent(str(R.string.error_engine_title), str(R.string.error_engine_body))
            return
        }
        _isPlaying.value = true
        _statusMessage.value = str(R.string.status_playing)
        AnalyticsTracker.trackGranularPlay()
        // Transport: playback cursor'u startPosition'dan başlat
        _playbackPosition.value = _startPosition.value
        startTransport()
        startNativeVisualSync()
    }

    private fun stopPlayback() {
        val wasRecording = _isRecording.value
        if (wasRecording) stopRecording()
        playbackStartedByMidi = false
        NativeAudioEngine.stopEngine()
        abandonAudioFocus()
        _isPlaying.value = false
        _statusMessage.value = str(if (wasRecording) R.string.status_recording_ready else R.string.status_stopped)
        transportJob?.cancel()
        visualSyncJob?.cancel()
        viewModelScope.launch {
            delay(600L)
            if (!_isPlaying.value) _activeGrains.value = emptyList()
        }
    }

    /**
     * Transport Coroutine
     * startPosition'dan endPosition'a doğru ilerler.
     * Her adımda:
     *  - _playbackPosition güncellenir (UI cursor)
     *  - C++ motoruna mevcut konum iletilir (grain spawn noktası)
     * Sona ulaşınca startPosition'a döner (loop).
     */
    private fun startTransport() {
        transportJob?.cancel()
        transportJob = viewModelScope.launch {
            var virtualPos = _startPosition.value
            var frozenPos  = _startPosition.value
            var lastMs     = System.currentTimeMillis()

            while (_isPlaying.value) {
                val now   = System.currentTimeMillis()
                val dtSec = (now - lastMs) / 1000f
                lastMs    = now

                transportSeekRequest?.let { requested ->
                    virtualPos = requested
                    frozenPos = requested
                    transportSeekRequest = null
                }

                if (audioDurationSec > 0f) {
                    virtualPos += dtSec / audioDurationSec // Background time always moves
                }

                if (virtualPos >= _endPosition.value) {
                    // Loop: başlangıç noktasına dön
                    virtualPos = _startPosition.value
                }

                if (_isHeld.value) {
                    _playbackPosition.value = frozenPos
                    NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, frozenPos * 100f)
                } else {
                    frozenPos = virtualPos // Update frozenPos to current time when not held
                    _playbackPosition.value = virtualPos
                    NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, virtualPos * 100f)
                }

                delay(16L) // ~60 fps
            }
        }
    }

    // Frame interpolation: store previous positions for smoothing
    private val prevGrainPositions = HashMap<Int, Float>(64)

    private fun startNativeVisualSync() {
        visualSyncJob?.cancel()
        visualSyncJob = viewModelScope.launch(Dispatchers.Default) {
            while (_isPlaying.value) {
                val snapshot = NativeAudioEngine.getActiveGrains()
                val grains = ArrayList<GrainState>(snapshot.size / 7)
                var index = 0
                val usedPrevKeys = HashSet<Int>()
                while (index + 6 < snapshot.size) {
                    val rawX = snapshot[index].coerceIn(0f, 1f)
                    val grainId = index / 7
                    // Exponential smoothing: lerp from previous position
                    val smoothedX = prevGrainPositions[grainId]?.let { prev ->
                        prev + (rawX - prev) * 0.45f  // smoothing factor
                    } ?: rawX
                    prevGrainPositions[grainId] = smoothedX
                    usedPrevKeys.add(grainId)

                    grains += GrainState(
                        id = grainId,
                        currentXFraction = smoothedX,
                        progress = snapshot[index + 1].coerceIn(0f, 1f),
                        envelope = snapshot[index + 2].coerceIn(0f, 1f),
                        windowType = snapshot[index + 3].toInt().coerceIn(0, 4),
                        baseIncrement = snapshot[index + 4],
                        laneIndex = snapshot[index + 5].toInt().coerceIn(0, 3),
                        durationFraction = snapshot[index + 6].coerceIn(0f, 1f)
                    )
                    index += 7
                }
                // Remove stale entries
                prevGrainPositions.keys.retainAll(usedPrevKeys)
                _activeGrains.value = grains
                val outputFrame = NativeAudioEngine.getOutputAnalysis()
                if (outputFrame.isNotEmpty()) {
                    val sampleRate = NativeAudioEngine.getOutputSampleRate().coerceAtLeast(8000)
                    if (_outputSampleRate.value != sampleRate) _outputSampleRate.value = sampleRate
                    _outputWaveform.value = outputFrame
                    _outputSpectrum.value = SpectrumAnalyzer.analyze(
                        outputFrame,
                        sampleRate
                    )
                    _outputSpectrumPeaks.value = SpectrumAnalyzer.peaks()
                }
                delay(16L) // ~60 fps for smooth grain animation
            }
            prevGrainPositions.clear()
            _activeGrains.value = emptyList()
            // Profesyonel analizör davranışı: durunca çubuklar donmaz, tabana süzülür.
            SpectrumAnalyzer.reset()
            var bars = _outputSpectrum.value
            var peaks = _outputSpectrumPeaks.value
            while (!_isPlaying.value && (bars.any { it > 0f } || peaks.any { it > 0f })) {
                bars = FloatArray(bars.size) { (bars[it] * .82f - .004f).coerceAtLeast(0f) }
                peaks = FloatArray(peaks.size) { (peaks[it] - .03f).coerceAtLeast(0f) }
                _outputSpectrum.value = bars
                _outputSpectrumPeaks.value = peaks
                delay(16L)
            }
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (_isPlaying.value) stopPlayback()
        midiController.cleanup()
    }

    /** The Record button: starts the sound first if it is not playing yet. */
    fun startRecordingFromUi() {
        if (_isRecording.value) return
        if (!_isPlaying.value) togglePlay()
        if (_isPlaying.value) toggleRecording()
    }

    fun toggleRecording() {
        if (_isRecording.value) {
            stopRecording()
            return
        }
        if (!_isPlaying.value) {
            _statusMessage.value = str(R.string.status_press_play_first)
            return
        }
        val directory = getApplication<Application>().getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: getApplication<Application>().filesDir
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(directory, "Granular_$stamp.wav")
        if (NativeAudioEngine.startRecording(file.absolutePath)) {
            _isRecording.value = true
            _lastRecordingPath.value = file.absolutePath
            _statusMessage.value = str(R.string.status_recording)
            AnalyticsTracker.trackRecordStart()
        } else {
            _statusMessage.value = str(R.string.status_recording_failed)
            _errorEvent.value = ErrorEvent(str(R.string.error_recording_title), str(R.string.error_recording_body))
        }
    }

    private fun stopRecording() {
        NativeAudioEngine.stopRecording()
        _isRecording.value = false
        _statusMessage.value = str(R.string.status_recording_ready)
        AnalyticsTracker.trackRecordStop()
    }

    fun reportExportResult(success: Boolean) {
        _statusMessage.value = str(if (success) R.string.status_wav_exported else R.string.status_wav_export_failed)
    }

    private fun requestAudioFocus(): Boolean {
        val manager = audioManager ?: return true
        val result = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            val request = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                .setAudioAttributes(
                    AudioAttributes.Builder()
                        .setUsage(AudioAttributes.USAGE_MEDIA)
                        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
                        .build()
                )
                .setOnAudioFocusChangeListener(audioFocusListener)
                .setAcceptsDelayedFocusGain(false)
                .build()
            focusRequest = request
            manager.requestAudioFocus(request)
        } else {
            @Suppress("DEPRECATION")
            manager.requestAudioFocus(audioFocusListener, AudioManager.STREAM_MUSIC, AudioManager.AUDIOFOCUS_GAIN)
        }
        return result == AudioManager.AUDIOFOCUS_REQUEST_GRANTED
    }

    private fun abandonAudioFocus() {
        val manager = audioManager ?: return
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.O) {
            focusRequest?.let(manager::abandonAudioFocusRequest)
            focusRequest = null
        } else {
            @Suppress("DEPRECATION")
            manager.abandonAudioFocus(audioFocusListener)
        }
    }

    fun stopForLifecycle() {
        if (_isPlaying.value) stopPlayback()
    }

    // MIDI Control Functions
    fun connectMidiDevice(deviceId: Int) {
        midiController.connectDevice(deviceId)
    }

    fun disconnectMidi() {
        midiController.disconnect()
    }

    fun startMidiLearn(paramId: Int, paramName: String, minValue: Float, maxValue: Float) {
        ensureEffectFor(paramId)
        midiController.startLearn(paramId, paramName, minValue, maxValue)
    }

    fun cancelMidiLearn() {
        midiController.cancelLearn()
    }

    fun removeMidiMapping(ccNumber: Int) {
        midiController.removeMapping(ccNumber)
    }

    fun clearAllMidiMappings() {
        midiController.clearAllMappings()
    }

    // Macro Control Functions
    fun setMacroValue(macroIndex: Int, value: Float) {
        val clamped = value.coerceIn(0f, 1f)
        val current = _macroValues.value.copyOf()
        current[macroIndex] = clamped
        _macroValues.value = current
        // Apply to all bound parameters
        _macroBindings.value.getOrNull(macroIndex)?.forEach { binding ->
            val scaled = binding.minValue + clamped * (binding.maxValue - binding.minValue)
            applyParameter(binding.paramId, scaled)
        }
    }

    fun addMacroBinding(macroIndex: Int, paramId: Int, name: String, min: Float, max: Float) {
        val current = _macroBindings.value.toMutableList()
        val bindings = current[macroIndex].toMutableList()
        // Remove if already bound to this param
        bindings.removeAll { it.paramId == paramId }
        bindings.add(MacroBinding(paramId, name, min, max))
        current[macroIndex] = bindings
        _macroBindings.value = current
        saveMacroBindings()
        ensureEffectFor(paramId)
        // Binding must not change the sound: the first bound setting puts the
        // macro where that setting already is.
        val now = currentParameter(paramId)
        if (bindings.size == 1 && now != null && max > min) {
            _macroValues.value = _macroValues.value.copyOf().also {
                it[macroIndex] = ((now - min) / (max - min)).coerceIn(0f, 1f)
            }
        }
    }

    fun removeMacroBinding(macroIndex: Int, paramId: Int) {
        val current = _macroBindings.value.toMutableList()
        current[macroIndex] = current[macroIndex].filter { it.paramId != paramId }
        _macroBindings.value = current
        saveMacroBindings()
    }

    private fun saveMacroBindings() {
        val prefs = getApplication<Application>().getSharedPreferences("macro_bindings", Context.MODE_PRIVATE)
        val editor = prefs.edit()
        _macroBindings.value.forEachIndexed { macroIdx, bindings ->
            editor.putInt("macro_${macroIdx}_count", bindings.size)
            bindings.forEachIndexed { i, b ->
                editor.putInt("macro_${macroIdx}_${i}_paramId", b.paramId)
                editor.putString("macro_${macroIdx}_${i}_name", b.paramName)
                editor.putFloat("macro_${macroIdx}_${i}_min", b.minValue)
                editor.putFloat("macro_${macroIdx}_${i}_max", b.maxValue)
            }
        }
        editor.apply()
    }

    // A/B Preset Comparison
    fun startComparison(presetName: String) {
        val presetB = presetStore.loadByName(presetName) ?: return
        _snapshotA = capturePreset()
        _snapshotB = presetB
        _showingB = true
        _isComparing.value = true
        _comparisonPresetName.value = presetName
        // Load B preset so user hears it first after entering comparison
        applyPreset(presetB)
        _statusMessage.value = str(R.string.status_ab_started, presetName)
    }

    fun toggleAB() {
        if (!_isComparing.value) return
        if (_showingB) {
            _snapshotA?.let { applyPreset(it) }
            _showingB = false
            _statusMessage.value = str(R.string.status_ab_listening_a)
        } else {
            _snapshotB?.let { applyPreset(it) }
            _showingB = true
            _statusMessage.value = str(R.string.status_ab_listening_b, _comparisonPresetName.value)
        }
    }

    fun stopComparison() {
        if (!_isComparing.value) return
        _snapshotA?.let { applyPreset(it) }
        _snapshotA = null
        _snapshotB = null
        _showingB = false
        _isComparing.value = false
        _comparisonPresetName.value = ""
        _statusMessage.value = str(R.string.status_ab_ended)
    }

    // ── Undo / Redo ─────────────────────────────────────────────────────
    /** Records a change after 500 ms of quiet, so one drag is one step. */
    private fun pushUndoCheckpoint() {
        undoDebounceJob?.cancel()
        undoDebounceJob = viewModelScope.launch {
            delay(500L)
            commitUndoCheckpoint()
        }
    }

    /** The settings only: the moving playhead and pad cursor are not something to undo. */
    private fun undoSnapshot() = capturePreset().copy(sourceName = "", playbackPosition = 0f, xyPadX = .5f, xyPadY = .5f)

    private fun commitUndoCheckpoint() {
        val snapshot = undoSnapshot()
        if (snapshot == undoStack.lastOrNull()) return
        undoStack.add(snapshot)
        if (undoStack.size > MAX_UNDO) undoStack.removeFirst()
        redoStack.clear()
        updateUndoState()
    }

    private fun resetUndoHistory() {
        undoDebounceJob?.cancel()
        undoStack.clear()
        redoStack.clear()
        undoStack.add(undoSnapshot())
        updateUndoState()
    }

    private fun updateUndoState() {
        _canUndo.value = undoStack.size > 1
        _canRedo.value = redoStack.isNotEmpty()
    }

    private fun restore(snapshot: SynthPreset) {
        applyPreset(snapshot.copy(xyPadX = _xyPadX.value, xyPadY = _xyPadY.value))
        updateUndoState()
    }

    fun undo() {
        undoDebounceJob?.cancel()
        commitUndoCheckpoint() // a change made just now is a step too
        if (undoStack.size < 2) {
            _statusMessage.value = str(R.string.status_nothing_to_undo)
            return
        }
        redoStack.add(undoStack.removeLast())
        restore(undoStack.last())
        _statusMessage.value = str(R.string.status_undone)
    }

    fun redo() {
        undoDebounceJob?.cancel()
        commitUndoCheckpoint()
        if (redoStack.isEmpty()) {
            _statusMessage.value = str(R.string.status_nothing_to_redo)
            return
        }
        val next = redoStack.removeLast()
        undoStack.add(next)
        restore(next)
        _statusMessage.value = str(R.string.status_redone)
    }

    private fun loadMacroBindings() {
        val prefs = getApplication<Application>().getSharedPreferences("macro_bindings", Context.MODE_PRIVATE)
        val loaded = MutableList<List<MacroBinding>>(4) { emptyList() }
        for (macroIdx in 0 until 4) {
            val count = prefs.getInt("macro_${macroIdx}_count", 0)
            val bindings = mutableListOf<MacroBinding>()
            for (i in 0 until count) {
                bindings.add(MacroBinding(
                    paramId = prefs.getInt("macro_${macroIdx}_${i}_paramId", 0),
                    paramName = prefs.getString("macro_${macroIdx}_${i}_name", "") ?: "",
                    minValue = prefs.getFloat("macro_${macroIdx}_${i}_min", 0f),
                    maxValue = prefs.getFloat("macro_${macroIdx}_${i}_max", 1f)
                ))
            }
            loaded[macroIdx] = bindings
        }
        _macroBindings.value = loaded
    }
}

/** The loudest point in each of [size] equal slices, so short hits stay visible. */
internal fun waveformPeaks(samples: FloatArray, size: Int = 1000): FloatArray {
    val count = minOf(size, samples.size)
    return FloatArray(count) { slice ->
        val from = (slice.toLong() * samples.size / count).toInt()
        val to = ((slice + 1L) * samples.size / count).toInt()
        var peak = 0f
        for (i in from until to) peak = maxOf(peak, abs(samples[i]))
        peak
    }
}
