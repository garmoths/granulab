package com.example.granularreport.ui

import android.app.Application
import android.content.Context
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

import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

data class AudioLoadResult(
    val floatData: FloatArray,
    val sampleRate: Int,
    val fileName: String
)

class GranularViewModel(application: Application) : AndroidViewModel(application) {

    // ── Ses dosyası durumu ────────────────────────────────────────────────
    private val _isAudioLoaded   = MutableStateFlow(false)
    val isAudioLoaded: StateFlow<Boolean> = _isAudioLoaded.asStateFlow()

    private val _loadedFileName  = MutableStateFlow("")
    val loadedFileName: StateFlow<String> = _loadedFileName.asStateFlow()

    private val _waveformData    = MutableStateFlow<FloatArray?>(null)
    val waveformData: StateFlow<FloatArray?> = _waveformData.asStateFlow()

    private val _isPlaying       = MutableStateFlow(false)
    val isPlaying: StateFlow<Boolean> = _isPlaying.asStateFlow()

    private val _statusMessage = MutableStateFlow("Bir veya daha fazla ses dosyası yükleyin")
    val statusMessage: StateFlow<String> = _statusMessage.asStateFlow()

    private val _isLoading = MutableStateFlow(false)
    val isLoading: StateFlow<Boolean> = _isLoading.asStateFlow()

    private val _isRecording = MutableStateFlow(false)
    val isRecording: StateFlow<Boolean> = _isRecording.asStateFlow()

    private val _lastRecordingPath = MutableStateFlow<String?>(null)
    val lastRecordingPath: StateFlow<String?> = _lastRecordingPath.asStateFlow()

    private val _isGranularEnabled = MutableStateFlow(false) // Default Loop Mode
    val isGranularEnabled: StateFlow<Boolean> = _isGranularEnabled.asStateFlow()

    // Oynatılan ses dosyasının toplam süresi (saniye)
    private var audioDurationSec = 0f

    // Transport (Hareket eden okuma kafası): startPosition → 1.0
    private val _playbackPosition = MutableStateFlow(0f)
    val playbackPosition: StateFlow<Float> = _playbackPosition.asStateFlow()

    // ── Granüler parametreler ─────────────────────────────────────────────
    private val _startPosition   = MutableStateFlow(0f)   // 0 – 1.0
    val startPosition: StateFlow<Float> = _startPosition.asStateFlow()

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

    // ── Görsel grain animasyonu ───────────────────────────────────────────
    private val _activeGrains    = MutableStateFlow<List<GrainState>>(emptyList())
    val activeGrains: StateFlow<List<GrainState>> = _activeGrains.asStateFlow()

    private var visualSyncJob: Job? = null
    private var transportJob: Job? = null  // İlerleyen okuma kafası
    private var savedPreset: SynthPreset? = null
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
    private var focusRequest: AudioFocusRequest? = null

    private val _hasSavedPreset = MutableStateFlow(false)
    val hasSavedPreset: StateFlow<Boolean> = _hasSavedPreset.asStateFlow()

    private val _presetList = MutableStateFlow<List<PresetEntry>>(emptyList())
    val presetList: StateFlow<List<PresetEntry>> = _presetList.asStateFlow()

    init {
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
        _waveformData.value = null
        _statusMessage.value = "Load your sample · WAV, MP3, FLAC, M4A, AAC, OGG, OPUS"
        _hasSavedPreset.value = presetStore.exists()
    }

    private fun clearAudioBank() {
        for (index in 0 until 64) {
            NativeAudioEngine.loadAudioDataToBank(index, FloatArray(0), 44100)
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
        _loadedFileName.value = preset.sourceName
        _playbackPosition.value = preset.playbackPosition.coerceIn(0f, 1f)
        setStartPosition(preset.startPosition)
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
        setHeld(preset.isHeld)
        setXMapping(preset.xMapping)
        setYMapping(preset.yMapping)
        _voiceMode.value = preset.voiceMode
        val lanes = preset.voiceLanes.ifEmpty { defaultVoiceLanes() }
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)

        // Restoring the pad cursor must not overwrite the parameter values
        // that were just restored from the preset. Mapping is applied only
        // when the user actively moves the pad.
        _xyPadX.value = preset.xyPadX.coerceIn(0f, 1f)
        _xyPadY.value = preset.xyPadY.coerceIn(0f, 1f)
        val normalizedEffects = preset.fxEffects.map { effect ->
            val defaults = defaultFxEffects().first { it.type == effect.type }
            effect.copy(params = defaults.params + effect.params)
        }
        _fxEffects.value = normalizedEffects
        normalizedEffects.forEach { effect ->
            NativeAudioEngine.setFxEnabled(effect.type.ordinal, effect.isEnabled)
            effect.params.forEach { (key, value) -> sendFxParameter(effect.type, key, value) }
        }
    }

    fun saveCurrentPreset() {
        savedPreset = capturePreset()
        _hasSavedPreset.value = savedPreset != null
        savedPreset?.let { presetStore.save(it, "Preset ${presetList.value.size + 1}") }
        refreshPresetList()
        _statusMessage.value = "Preset kaydedildi"
    }

    fun recallSavedPreset() {
        val preset = presetStore.load() ?: savedPreset
        preset?.let {
            savedPreset = it
            applyPreset(it)
            _statusMessage.value = "Preset yüklendi"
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

    fun resetToDefault() {
        _isGranularEnabled.value = false
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_GRANULAR_MODE, 0f)
        setGrainSizeMs(200f)
        setDensity(10f)
        setMaxGrains(8f)
        setPitch(0f)
        setSpray(0f)
        setRandom(10f)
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
        setHeld(false)
        // Reset the visual cursor without remapping and overriding the
        // explicit defaults above.
        _xyPadX.value = 0.5f
        _xyPadY.value = 0.5f
        _voiceMode.value = VoiceMode.SINGLE
        val lanes = defaultVoiceLanes()
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)
        resetFxRack()
        // Reset playback and start positions
        setStartPosition(0f)
        _playbackPosition.value = 0f
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, 0f)
        _statusMessage.value = "Ayarlar başlangıç değerlerine döndürüldü"
    }

    fun loadPresetByName(name: String) {
        presetStore.loadByName(name)?.let {
            savedPreset = it
            applyPreset(it)
            _statusMessage.value = "$name yüklendi"
        }
    }

    fun savePresetAs(name: String) {
        val preset = capturePreset()
        savedPreset = preset
        _hasSavedPreset.value = true
        presetStore.save(preset, name)
        refreshPresetList()
    }

    fun deletePreset(name: String) {
        if (presetStore.deleteByName(name)) {
            refreshPresetList()
            _statusMessage.value = "$name silindi"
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
        }
    }

    fun setVoiceLaneSampleRange(index: Int, min: Int, max: Int) {
        val newLanes = _voiceLanes.value.map { lane ->
            if (lane.index != index) {
                lane
            } else {
                val normalizedMin = min.coerceIn(1, 64)
                val normalizedMax = max.coerceIn(normalizedMin, 64)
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
            _statusMessage.value = "Ses dosyası çözümlenemedi"
            return
        }

        results.take(64).forEachIndexed { index, result ->
            NativeAudioEngine.loadAudioDataToBank(index, result.floatData, result.sampleRate)
        }
        for (index in results.size.coerceAtMost(64) until 64) {
            NativeAudioEngine.loadAudioDataToBank(index, FloatArray(0), 44100)
        }
        val bankSize = results.size.coerceIn(1, 64)
        val lanes = _voiceLanes.value.map { lane ->
            lane.copy(sampleMin = 1, sampleMax = bankSize, sampleIndex = lane.sampleIndex.coerceIn(1, bankSize))
        }
        _voiceLanes.value = lanes
        syncVoiceLanesToEngine(lanes)
        
        val firstResult = results.first()
        _isAudioLoaded.value  = true
        _isLoading.value = false
        
        if (results.size > 1) {
            _loadedFileName.value = "Bank: ${results.size} Samples"
        } else {
            _loadedFileName.value = firstResult.fileName
        }

        audioDurationSec = if (firstResult.sampleRate > 0) firstResult.floatData.size.toFloat() / firstResult.sampleRate.toFloat() else 0f

        val step = maxOf(1, firstResult.floatData.size / 1000)
        _waveformData.value = FloatArray(1000) { i ->
            if (i * step < firstResult.floatData.size) firstResult.floatData[i * step] else 0f
        }
        _statusMessage.value = "${results.size} sample hazır"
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

    fun setLoading(loading: Boolean) {
        _isLoading.value = loading
        if (loading) _statusMessage.value = "Ses dosyaları yükleniyor…"
    }

    fun reportLoadFailure(message: String = "Seçilen dosyalar okunamadı") {
        _isLoading.value = false
        _statusMessage.value = message
    }

    // ─────────────────────────────────────────────────────────────────────
    // Parametre setter'ları  →  ViewModel state + C++ motor
    // ─────────────────────────────────────────────────────────────────────
    fun setStartPosition(f: Float) {
        val safe = f.coerceIn(0f, 1f)
        _startPosition.value = safe
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_START_POS_STATIC, safe * 100f)
        if (!_isPlaying.value) {
            _playbackPosition.value = safe
            NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_POSITION, safe * 100f)
        }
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
        _attack.value  = v.coerceIn(1f, 500f) 
        NativeAudioEngine.setParameter(NativeAudioEngine.PARAM_ATTACK, _attack.value)
    }

    fun setRelease(v: Float) { 
        _release.value = v.coerceIn(1f, 500f) 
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

    // ── FX Rack ────────────────────────────────────────────────────────
    fun toggleFxEffect(effectId: String) {
        val updatedEffects = _fxEffects.value.map {
            if (it.id == effectId) {
                val newState = !it.isEnabled
                
                // Map based on the FxType enum ordinal (0=FILTER, 1=DELAY, 2=REVERB, 3=CHORUS)
                val fxIndex = it.type.ordinal
                NativeAudioEngine.setFxEnabled(fxIndex, newState)
                
                it.copy(isEnabled = newState)
            } else {
                it
            }
        }
        _fxEffects.value = updatedEffects
    }

    fun addFxEffect(type: FxType) {
        val effect = defaultFxEffects().first { it.type == type }
        _fxEffects.value = _fxEffects.value + effect
        effect.params.forEach { (key, value) -> sendFxParameter(type, key, value) }
    }

    fun addNextFxEffect() {
        val currentTypes = _fxEffects.value.map { it.type }
        val availableType = FxType.values().firstOrNull { it !in currentTypes }
        if (availableType != null) {
            addFxEffect(availableType)
        }
    }

    fun removeFxEffect(id: String) {
        val effectToRemove = _fxEffects.value.find { it.id == id }
        effectToRemove?.let {
            NativeAudioEngine.setFxEnabled(it.type.ordinal, false)
        }
        _fxEffects.value = _fxEffects.value.filter { it.id != id }
    }

    fun resetFxRack() {
        _fxEffects.value = defaultFxEffects()
        _fxEffects.value.forEach { effect ->
            NativeAudioEngine.setFxEnabled(effect.type.ordinal, effect.isEnabled)
            effect.params.forEach { (key, value) -> sendFxParameter(effect.type, key, value) }
        }
    }

    fun setFxParameter(effectId: String, key: String, value: Float) {
        val effect = _fxEffects.value.firstOrNull { it.id == effectId } ?: return
        val safe = when (effect.type to key) {
            FxType.FILTER to "mix",
            FxType.DELAY to "mix",
            FxType.REVERB to "mix",
            FxType.CHORUS to "mix" -> value.coerceIn(0f, 1f)
            FxType.FILTER to "cutoff" -> value.coerceIn(0f, 1f)
            FxType.DELAY to "time" -> value.coerceIn(.05f, 1.5f)
            FxType.DELAY to "feedback" -> value.coerceIn(0f, .92f)
            FxType.REVERB to "decay" -> value.coerceIn(0f, .95f)
            FxType.CHORUS to "rate" -> value.coerceIn(.1f, 5f)
            FxType.CHORUS to "depth" -> value.coerceIn(.001f, .02f)
            else -> return
        }
        _fxEffects.value = _fxEffects.value.map {
            if (it.id == effectId) it.copy(params = it.params + (key to safe)) else it
        }
        sendFxParameter(effect.type, key, safe)
    }

    private fun sendFxParameter(type: FxType, key: String, value: Float) {
        val id = when (type to key) {
            FxType.FILTER to "mix" -> NativeAudioEngine.PARAM_FILTER_MIX
            FxType.DELAY to "mix" -> NativeAudioEngine.PARAM_DELAY_MIX
            FxType.REVERB to "mix" -> NativeAudioEngine.PARAM_REVERB_MIX
            FxType.CHORUS to "mix" -> NativeAudioEngine.PARAM_CHORUS_MIX
            FxType.FILTER to "cutoff" -> NativeAudioEngine.PARAM_FILTER_CUTOFF
            FxType.DELAY to "time" -> NativeAudioEngine.PARAM_DELAY_TIME
            FxType.DELAY to "feedback" -> NativeAudioEngine.PARAM_DELAY_FEEDBACK
            FxType.REVERB to "decay" -> NativeAudioEngine.PARAM_REVERB_DECAY
            FxType.CHORUS to "rate" -> NativeAudioEngine.PARAM_CHORUS_RATE
            FxType.CHORUS to "depth" -> NativeAudioEngine.PARAM_CHORUS_DEPTH
            else -> return
        }
        NativeAudioEngine.setParameter(id, value)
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

    // ─────────────────────────────────────────────────────────────────────
    // Transport & Mode Kontrolü
    // ─────────────────────────────────────────────────────────────────────
    fun togglePlay() {
        if (!_isAudioLoaded.value) {
            _statusMessage.value = "Önce bir ses içe aktarın"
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
            _statusMessage.value = "Başka bir uygulama ses çıkışını kullanıyor"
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
        val ok = NativeAudioEngine.startEngine()
        if (!ok) {
            abandonAudioFocus()
            _statusMessage.value = "Ses motoru başlatılamadı"
            return
        }
        _isPlaying.value = true
        _statusMessage.value = "Çalıyor"
        // Transport: playback cursor'u startPosition'dan başlat
        _playbackPosition.value = _startPosition.value
        startTransport()
        startNativeVisualSync()
    }

    private fun stopPlayback() {
        if (_isRecording.value) stopRecording()
        NativeAudioEngine.stopEngine()
        abandonAudioFocus()
        _isPlaying.value = false
        _statusMessage.value = "Durduruldu"
        transportJob?.cancel()
        visualSyncJob?.cancel()
        viewModelScope.launch {
            delay(600L)
            if (!_isPlaying.value) _activeGrains.value = emptyList()
        }
    }

    /**
     * Transport Coroutine
     * startPosition'dan 1.0'a (ses sonu) doğru ilerler.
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

                if (audioDurationSec > 0f) {
                    virtualPos += dtSec / audioDurationSec // Background time always moves
                }

                if (virtualPos >= 1f) {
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

    private fun startNativeVisualSync() {
        visualSyncJob?.cancel()
        visualSyncJob = viewModelScope.launch(Dispatchers.Default) {
            while (_isPlaying.value) {
                val snapshot = NativeAudioEngine.getActiveGrains()
                val grains = ArrayList<GrainState>(snapshot.size / 3)
                var index = 0
                while (index + 2 < snapshot.size) {
                    grains += GrainState(
                        id = index / 3,
                        currentXFraction = snapshot[index].coerceIn(0f, 1f),
                        progress = snapshot[index + 1].coerceIn(0f, 1f),
                        envelope = snapshot[index + 2].coerceIn(0f, 1f)
                    )
                    index += 3
                }
                _activeGrains.value = grains
                delay(33L) // Native truth at a stable ~30 fps without burdening audio/UI threads.
            }
            _activeGrains.value = emptyList()
        }
    }

    override fun onCleared() {
        super.onCleared()
        if (_isPlaying.value) stopPlayback()
    }

    fun toggleRecording() {
        if (_isRecording.value) {
            stopRecording()
            return
        }
        if (!_isPlaying.value) {
            _statusMessage.value = "Kayıt için önce PLAY'e basın"
            return
        }
        val directory = getApplication<Application>().getExternalFilesDir(Environment.DIRECTORY_MUSIC)
            ?: getApplication<Application>().filesDir
        val stamp = SimpleDateFormat("yyyyMMdd_HHmmss", Locale.US).format(Date())
        val file = File(directory, "Granular_$stamp.wav")
        if (NativeAudioEngine.startRecording(file.absolutePath)) {
            _isRecording.value = true
            _lastRecordingPath.value = file.absolutePath
            _statusMessage.value = "Kayıt alınıyor"
        } else {
            _statusMessage.value = "Kayıt başlatılamadı"
        }
    }

    private fun stopRecording() {
        NativeAudioEngine.stopRecording()
        _isRecording.value = false
        _statusMessage.value = "Kayıt hazır"
    }

    fun reportExportResult(success: Boolean) {
        _statusMessage.value = if (success) "WAV dışa aktarıldı" else "WAV dışa aktarılamadı"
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
}
