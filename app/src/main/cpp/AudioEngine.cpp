#include "AudioEngine.h"
#include <android/log.h>
#include <cmath>
#include <cstdlib>
#include <chrono>
#include <algorithm>
#include <cstring>
#include <cstdio>

#define DR_WAV_IMPLEMENTATION
#include "dr_wav.h"

#define LOGE(...) __android_log_print(ANDROID_LOG_ERROR, "AudioEngine", __VA_ARGS__)
#define LOGD(...) __android_log_print(ANDROID_LOG_DEBUG, "AudioEngine", __VA_ARGS__)

AudioEngine::AudioEngine() {
    mMixBuffer.resize(MAX_CALLBACK_FRAMES * 2, 0.0f);
    for (auto& sample : mOutputAnalysis) {
        sample.store(0.0f, std::memory_order_relaxed);
    }
    // FX Buffer'ları constructor'da tahsis et
    // Delay buffer'lar artık start() içinde sample rate'e göre boyutlandırılıyor.
    mDelayBufferL.resize(DELAY_BUFFER_SIZE, 0.0f);
    mDelayBufferR.resize(DELAY_BUFFER_SIZE, 0.0f);
    // Professional reverb: 8 parallel combs + 2 allpass diffusers + pre-delay
    for (int i = 0; i < NUM_REVERB_COMBS; ++i) {
        mCombBuffers[i].resize(COMB_SIZES[i], 0.0f);
        mCombLfoPhases[i] = (float)i * 0.7853981f; // spread initial phases (i * π/4)
    }
    mAllpass1Buffer.resize(ALLPASS1_SIZE, 0.0f);
    mAllpass2Buffer.resize(ALLPASS2_SIZE, 0.0f);
    mPreDelayL.resize(MAX_PREDELAY_SIZE, 0.0f);
    mPreDelayR.resize(MAX_PREDELAY_SIZE, 0.0f);
    mChorusBuffer.resize(CHORUS_BUFFER_SIZE, 0.0f);
    
    for (int i = 0; i < 4; ++i) {
        mWaveguideBuffers[i].resize(WAVEGUIDE_BUFFER_SIZE, 0.0f);
    }
    
    for (int i = 0; i < 64; ++i) {
        mAudioBanks[i].store(nullptr);
        mBankSampleRates[i].store(48000);
    }

    for (int i = 0; i <= WINDOW_TABLE_SIZE; ++i) {
        const float phase = (float)i / (float)WINDOW_TABLE_SIZE;
        mWindowTables[0][i] = 0.5f * (1.0f - cosf(2.0f * (float)M_PI * phase));
        // Narrower sigma (0.125) yields a distinctly peaked bell that is clearly
        // different from the Hann window above, matching the soft, pointillistic
        // Gaussian grain character used by professional granular engines. The old
        // 0.18 sigma was so broad it was nearly identical to Hann.
        const float x = (phase - 0.5f) / 0.125f;
        constexpr float gaussianEdge = 0.00033546f;  // exp(-0.5 * (0.5/0.125)^2)
        mWindowTables[1][i] = fmaxf(0.0f, (expf(-0.5f * x * x) - gaussianEdge) /
                                                  (1.0f - gaussianEdge));
        mWindowTables[2][i] = 1.0f - fabsf(2.0f * phase - 1.0f);
        if (phase < 0.25f) {
            mWindowTables[3][i] = 0.5f * (1.0f + cosf((float)M_PI * (4.0f * phase - 1.0f)));
        } else if (phase > 0.75f) {
            mWindowTables[3][i] = 0.5f * (1.0f + cosf((float)M_PI * (4.0f * phase - 3.0f)));
        } else {
            mWindowTables[3][i] = 1.0f;
        }
    }
    
    // Default custom window: triangle shape (0,0 -> 0.5,1 -> 1,0)
    mCustomWindowPointCount.store(3);
    mCustomWindowX[0].store(0.0f); mCustomWindowY[0].store(0.0f);
    mCustomWindowX[1].store(0.5f); mCustomWindowY[1].store(1.0f);
    mCustomWindowX[2].store(1.0f); mCustomWindowY[2].store(0.0f);
    rebuildCustomWindowTable();
    
    // Recording ring buffer sized at start() using actual output sample rate.
    // Default to 48k × 10s × 2 channels; resized in start() if rate differs.
    mRecordRingBuffer = std::make_unique<RingBuffer>(48000 * 10 * 2);
}

AudioEngine::~AudioEngine() {
    stopRecording();
    if (mStream) {
        mStream->requestStop();
        mStream->close();
        mStream.reset();
    }
    for (auto& bank : mAudioBanks) {
        delete bank.exchange(nullptr);
    }
}

// ── Parametre setter'ları ──────────────────────────────────────────────
void AudioEngine::setGrainSize(float ms)           { mGrainSizeMs    = ms;  }
void AudioEngine::setPosition(float percent)        { mPositionPercent = percent; }
void AudioEngine::setStartPosition(float percent)   {
    mStartPositionPct = fmaxf(0.0f, fminf(100.0f, percent));
    mLoopResetRequested = true;
}
void AudioEngine::setEndPosition(float percent)     {
    mEndPositionPct = fmaxf(0.0f, fminf(100.0f, percent));
    mLoopResetRequested = true;
}
void AudioEngine::setMaxActiveGrains(int count)     { mMaxActiveGrains  = count; }
void AudioEngine::setPitch(float semitones)         { mPitchSemitones  = semitones; }
void AudioEngine::setDensity(float grainsPerSecond) { mDensityHz       = grainsPerSecond; }
void AudioEngine::setRandomization(float amount)    { mRandomAmount    = amount; }
void AudioEngine::setSpray(float amount)            { mSprayAmount     = amount; }
void AudioEngine::setPan(float pan)                 { mPan             = pan; }
void AudioEngine::setWaveSpacing(float pct)         { mWaveSpacing     = pct; }
void AudioEngine::setLfoDepth(float depth)          { mLfoDepth        = depth; }
void AudioEngine::setLfoSpeed(float hz)             { mLfoSpeed        = hz; }
void AudioEngine::setVolume(float vol)              { mVolume          = vol; }
void AudioEngine::setAttack(float ms)               {
    mAttackMs = fmaxf(0.1f, fminf(5000.0f, ms));
}
void AudioEngine::setRelease(float ms)              {
    mReleaseMs = fmaxf(0.1f, fminf(5000.0f, ms));
}
void AudioEngine::setWaveguideResonance(float res)  { mWaveguideResonance = res; }
void AudioEngine::setPlayheadsPerVoice(int count)   { mPlayheadsPerVoice  = count; }
void AudioEngine::setLfoTarget(int target)          { mLfoTarget          = target; }
void AudioEngine::setGranularEnabled(bool enabled)  { mGranularEnabled    = enabled; }
void AudioEngine::setFilterCutoff(float value)      {
    mFilterCutoff = fmaxf(0.0f, fminf(1.0f, value));
    // MIDI/makro köprüsü: zincirdeki ilk LOWPASS efektine yönlendir
    mFxChain.legacyFilterCutoff(value);
}
void AudioEngine::setDelayTime(float seconds)       { mDelayTimeSec = fmaxf(0.05f, fminf(1.5f, seconds)); }
void AudioEngine::setDelayFeedback(float value)     { mDelayFeedback = fmaxf(0.0f, fminf(0.92f, value)); }
void AudioEngine::setReverbDecay(float value)       { mReverbDecay = fmaxf(0.0f, fminf(0.95f, value)); }
void AudioEngine::setChorusRate(float hz)           { mChorusRate = fmaxf(0.1f, fminf(5.0f, hz)); }
void AudioEngine::setChorusDepth(float seconds)     { mChorusDepthSec = fmaxf(0.001f, fminf(0.02f, seconds)); }
void AudioEngine::setRandomDistribution(int value)  { mRandomDistribution = value == 0 ? 0 : 1; }
void AudioEngine::setGrainWindow(int value)         { mGrainWindow = std::max(0, std::min(4, value)); }
void AudioEngine::setReverseProbability(float value){ mReverseProbability = fmaxf(0.0f, fminf(1.0f, value)); }
void AudioEngine::setStereoSpread(float value)      { mStereoSpread = fmaxf(0.0f, fminf(1.0f, value)); }
void AudioEngine::setPitchEnvAmount(float value)    { mPitchEnvAmount = fmaxf(0.0f, fminf(24.0f, value)); }
void AudioEngine::setPitchEnvDecayMs(float value)   { mPitchEnvDecayMs = fmaxf(1.0f, fminf(500.0f, value)); }
void AudioEngine::setBpm(float value)               { mBpm = fmaxf(20.0f, fminf(300.0f, value)); }
void AudioEngine::setTempoSyncEnabled(bool value)   { mTempoSyncEnabled = value; }
void AudioEngine::setTempoSubdivision(int value)    { mTempoSubdivision = std::max(0, std::min(6, value)); }
void AudioEngine::setTempoHumanize(float value)     { mTempoHumanize = fmaxf(0.0f, fminf(1.0f, value)); }
void AudioEngine::setTempoSwing(float value)        { mTempoSwing = fmaxf(0.0f, fminf(1.0f, value)); }
void AudioEngine::setDurationJitter(float value)    { mDurationJitter = fmaxf(0.0f, fminf(0.5f, value)); }
void AudioEngine::setReverbSize(float value)        { mReverbSize = fmaxf(0.05f, fminf(1.0f, value)); }
void AudioEngine::setReverbPreDelay(float value)    { mReverbPreDelay = fmaxf(0.0f, fminf(100.0f, value)); }
void AudioEngine::setReverbWidth(float value)       { mReverbWidth = fmaxf(0.0f, fminf(2.0f, value)); }
void AudioEngine::setCustomWindowPoint(int index, float x, float y) {
    if (index >= 0 && index < MAX_CUSTOM_POINTS) {
        mCustomWindowX[index].store(fmaxf(0.0f, fminf(1.0f, x)));
        mCustomWindowY[index].store(fmaxf(0.0f, fminf(1.0f, y)));
    }
}
void AudioEngine::setCustomWindowPointCount(int count) {
    mCustomWindowPointCount.store(std::max(2, std::min(MAX_CUSTOM_POINTS, count)));
    rebuildCustomWindowTable();
}
void AudioEngine::setCustomWindowCurveType(int index, int curveType) {
    if (index >= 0 && index < MAX_CUSTOM_POINTS) {
        mCustomWindowCurveType[index].store(std::max(0, std::min(3, curveType)));
    }
}
void AudioEngine::rebuildCustomWindowTable() {
    // Collect breakpoints + curve types, sort by X, interpolate into LUT
    int count = mCustomWindowPointCount.load();
    if (count < 2) count = 2;
    float px[MAX_CUSTOM_POINTS], py[MAX_CUSTOM_POINTS];
    int curveTypes[MAX_CUSTOM_POINTS];
    for (int i = 0; i < count; ++i) {
        px[i] = mCustomWindowX[i].load();
        py[i] = mCustomWindowY[i].load();
        curveTypes[i] = mCustomWindowCurveType[i].load();
    }
    // Insertion sort by X (preserving curve type association)
    for (int i = 1; i < count; ++i) {
        for (int j = i; j > 0 && px[j] < px[j - 1]; --j) {
            std::swap(px[j], px[j - 1]);
            std::swap(py[j], py[j - 1]);
            std::swap(curveTypes[j], curveTypes[j - 1]);
        }
    }
    // Force endpoints to zero for click-free envelope
    if (px[0] > 0.001f) { px[0] = 0.0f; py[0] = 0.0f; }
    if (px[count - 1] < 0.999f) { px[count - 1] = 1.0f; py[count - 1] = 0.0f; }
    // Build table with per-segment curve type
    for (int i = 0; i <= WINDOW_TABLE_SIZE; ++i) {
        float phase = (float)i / (float)WINDOW_TABLE_SIZE;
        // Find segment
        int seg = 0;
        for (int s = 0; s < count - 1; ++s) {
            if (phase >= px[s] && phase <= px[s + 1]) { seg = s; break; }
            if (s == count - 2) seg = s;
        }
        float segLen = px[seg + 1] - px[seg];
        float t = (segLen > 0.0001f) ? (phase - px[seg]) / segLen : 0.0f;
        t = fmaxf(0.0f, fminf(1.0f, t));
        // Apply curve type for this segment
        float shaped;
        switch (curveTypes[seg]) {
            case 1:  // Linear
                shaped = t;
                break;
            case 2:  // Exponential (fast attack)
                shaped = t * t;
                break;
            case 3:  // Logarithmic (fast release)
                shaped = 1.0f - (1.0f - t) * (1.0f - t);
                break;
            default: // 0 = Cosine (smooth S-curve)
                shaped = 0.5f * (1.0f - cosf(t * (float)M_PI));
                break;
        }
        mWindowTables[4][i] = py[seg] + shaped * (py[seg + 1] - py[seg]);
    }
}
void AudioEngine::setFxMix(int fxId, float value) {
    const float safe = fmaxf(0.0f, fminf(1.0f, value));
    switch (fxId) {
        case 0: mFilterWet = safe; break;
        case 1: mDelayWet = safe;  mFxChain.legacyDelayMix(safe);  break;
        case 2: mReverbWet = safe; mFxChain.legacyReverbMix(safe); break;
        case 3: mChorusWet = safe; break;
        default: break;
    }
}

void AudioEngine::setFxEnabled(int fxId, bool enabled) {
    switch(fxId) {
        case 0: mFxFilter = enabled; break;
        case 1: mFxDelay  = enabled; break;
        case 2: mFxReverb = enabled; break;
        case 3: mFxChorus = enabled; break;
        case 4: mFxEq     = enabled; break;
    }
}

// ── Parametrik EQ + Filter rezonans + Reverb damping setter'ları ───────────
void AudioEngine::setEqLowFreq(float hz)   { mEqLowFreq  = fmaxf(20.0f,  fminf(500.0f,   hz)); }
void AudioEngine::setEqLowGain(float db)   { mEqLowGain  = fmaxf(-15.0f, fminf(15.0f,    db)); }
void AudioEngine::setEqMidFreq(float hz)   { mEqMidFreq  = fmaxf(200.0f, fminf(8000.0f,  hz)); }
void AudioEngine::setEqMidGain(float db)   { mEqMidGain  = fmaxf(-15.0f, fminf(15.0f,    db)); }
void AudioEngine::setEqMidQ(float q)       { mEqMidQ     = fmaxf(0.3f,   fminf(6.0f,      q)); }
void AudioEngine::setEqHighFreq(float hz)  { mEqHighFreq = fmaxf(1500.0f,fminf(18000.0f, hz)); }
void AudioEngine::setEqHighGain(float db)  { mEqHighGain = fmaxf(-15.0f, fminf(15.0f,    db)); }
void AudioEngine::setEqWet(float mix)      { mEqWet      = fmaxf(0.0f,   fminf(1.0f,     mix)); }
void AudioEngine::setFilterResonance(float q) { mFilterReso = fmaxf(0.0f, fminf(1.0f, q)); }
void AudioEngine::setReverbDamping(float d)   { mReverbDamping = fmaxf(0.0f, fminf(1.0f, d)); }

// ── RBJ Audio EQ Cookbook biquad katsayıları (a0'a normalize) ─────────────
AudioEngine::BiquadCoeffs AudioEngine::calcLowShelf(float fs, float f0, float dbGain) {
    BiquadCoeffs c;
    const float A = powf(10.0f, dbGain / 40.0f);
    const float w0 = 2.0f * (float)M_PI * fmaxf(10.0f, fminf(fs * 0.49f, f0)) / fs;
    const float cw = cosf(w0), sw = sinf(w0);
    const float alpha = sw / 2.0f * 1.4142135f; // S=1 shelf slope
    const float twoSqrtAalpha = 2.0f * sqrtf(A) * alpha;
    const float a0 = (A + 1.0f) + (A - 1.0f) * cw + twoSqrtAalpha;
    c.b0 = A * ((A + 1.0f) - (A - 1.0f) * cw + twoSqrtAalpha) / a0;
    c.b1 = 2.0f * A * ((A - 1.0f) - (A + 1.0f) * cw) / a0;
    c.b2 = A * ((A + 1.0f) - (A - 1.0f) * cw - twoSqrtAalpha) / a0;
    c.a1 = -2.0f * ((A - 1.0f) + (A + 1.0f) * cw) / a0;
    c.a2 = ((A + 1.0f) + (A - 1.0f) * cw - twoSqrtAalpha) / a0;
    return c;
}
AudioEngine::BiquadCoeffs AudioEngine::calcHighShelf(float fs, float f0, float dbGain) {
    BiquadCoeffs c;
    const float A = powf(10.0f, dbGain / 40.0f);
    const float w0 = 2.0f * (float)M_PI * fmaxf(10.0f, fminf(fs * 0.49f, f0)) / fs;
    const float cw = cosf(w0), sw = sinf(w0);
    const float alpha = sw / 2.0f * 1.4142135f;
    const float twoSqrtAalpha = 2.0f * sqrtf(A) * alpha;
    const float a0 = (A + 1.0f) - (A - 1.0f) * cw + twoSqrtAalpha;
    c.b0 = A * ((A + 1.0f) + (A - 1.0f) * cw + twoSqrtAalpha) / a0;
    c.b1 = -2.0f * A * ((A - 1.0f) + (A + 1.0f) * cw) / a0;
    c.b2 = A * ((A + 1.0f) + (A - 1.0f) * cw - twoSqrtAalpha) / a0;
    c.a1 = 2.0f * ((A - 1.0f) - (A + 1.0f) * cw) / a0;
    c.a2 = ((A + 1.0f) - (A - 1.0f) * cw - twoSqrtAalpha) / a0;
    return c;
}
AudioEngine::BiquadCoeffs AudioEngine::calcPeaking(float fs, float f0, float dbGain, float q) {
    BiquadCoeffs c;
    const float A = powf(10.0f, dbGain / 40.0f);
    const float w0 = 2.0f * (float)M_PI * fmaxf(10.0f, fminf(fs * 0.49f, f0)) / fs;
    const float cw = cosf(w0), sw = sinf(w0);
    const float alpha = sw / (2.0f * fmaxf(0.1f, q));
    const float a0 = 1.0f + alpha / A;
    c.b0 = (1.0f + alpha * A) / a0;
    c.b1 = (-2.0f * cw) / a0;
    c.b2 = (1.0f - alpha * A) / a0;
    c.a1 = (-2.0f * cw) / a0;
    c.a2 = (1.0f - alpha / A) / a0;
    return c;
}
AudioEngine::BiquadCoeffs AudioEngine::calcLowPassQ(float fs, float f0, float q) {
    BiquadCoeffs c;
    const float w0 = 2.0f * (float)M_PI * fmaxf(10.0f, fminf(fs * 0.49f, f0)) / fs;
    const float cw = cosf(w0), sw = sinf(w0);
    const float alpha = sw / (2.0f * fmaxf(0.1f, q));
    const float a0 = 1.0f + alpha;
    c.b0 = ((1.0f - cw) * 0.5f) / a0;
    c.b1 = (1.0f - cw) / a0;
    c.b2 = ((1.0f - cw) * 0.5f) / a0;
    c.a1 = (-2.0f * cw) / a0;
    c.a2 = (1.0f - alpha) / a0;
    return c;
}

// ── Kayıt (Bounce) Fonksiyonları ──────────────────────────────────────────
bool AudioEngine::startRecording(const char* filePath) {
    if (mIsRecording.load() || filePath == nullptr || filePath[0] == '\0') return false;

    FILE* probe = fopen(filePath, "wb");
    if (probe == nullptr) return false;
    fclose(probe);
    remove(filePath);
    
    mRecordFilePath = filePath;
    mRecordRingBuffer->reset();
    mDroppedRecordingFrames.store(0);
    mStopRecordingThread.store(false);
    
    mIsRecording.store(true);
    mRecordingThread = std::thread(&AudioEngine::recordingThreadLoop, this);
    LOGD("Started recording to: %s", filePath);
    return true;
}

void AudioEngine::stopRecording() {
    if (!mIsRecording.load()) return;
    
    mIsRecording.store(false); // Stop writing to ring buffer
    mStopRecordingThread.store(true); // Signal thread to finish
    
    if (mRecordingThread.joinable()) {
        mRecordingThread.join();
    }
    LOGD("Stopped recording; dropped frames: %llu",
         (unsigned long long)mDroppedRecordingFrames.load());
}

void AudioEngine::recordingThreadLoop() {
    drwav wav;
    drwav_data_format format;
    format.container = drwav_container_riff;
    format.format = DR_WAVE_FORMAT_IEEE_FLOAT;
    format.channels = 2;
    format.sampleRate = mOutputSampleRate.load();
    format.bitsPerSample = 32;
    
    if (!drwav_init_file_write(&wav, mRecordFilePath.c_str(), &format, NULL)) {
        LOGE("Failed to open WAV file for writing: %s", mRecordFilePath.c_str());
        return;
    }
    
    std::vector<float> readBuffer(8192);
    
    while (!mStopRecordingThread.load()) {
        int framesRead = mRecordRingBuffer->read(readBuffer.data(), 4096);
        if (framesRead > 0) {
            drwav_write_pcm_frames(&wav, framesRead, readBuffer.data());
        } else {
            std::this_thread::sleep_for(std::chrono::milliseconds(10));
        }
    }
    
    // Flush remaining
    while (true) {
        int framesRead = mRecordRingBuffer->read(readBuffer.data(), 4096);
        if (framesRead > 0) {
            drwav_write_pcm_frames(&wav, framesRead, readBuffer.data());
        } else {
            break;
        }
    }
    
    drwav_uninit(&wav);
    LOGD("WAV file finalized");
}

// ── Bank ve Lane Setter'ları ───────────────────────────────────────────
void AudioEngine::loadBufferToBank(int slotIndex, const float* data, int length, int sampleRate) {
    if (slotIndex >= 0 && slotIndex < 64) {
        // Buffer ownership must never change while the real-time callback can
        // still read it. Closing the stream waits for the callback to leave.
        std::lock_guard<std::mutex> lock(mStreamMutex);
        if (mStream) {
            mShouldRun.store(false);
            mStream->requestStop();
            mStream->close();
            mStream.reset();
            mIsPlaying.store(false);
            mIsStopping.store(false);
        }
        for (auto& grain : mGrains) grain.isActive = false;
        mActiveGrainCount = 0;
        mSmoothedGrainNormalization = 1.0f;
        mVisualGrainCount.store(0, std::memory_order_release);
        memset(mGrainPhases, 0, sizeof(mGrainPhases));
        auto* newBank = length > 0 ? new std::vector<float>(data, data + length) : nullptr;
        auto* oldBank = mAudioBanks[slotIndex].exchange(newBank);
        
        mBankSampleRates[slotIndex].store(sampleRate > 0 ? sampleRate : 48000);
        LOGD("Buffer yuklendi (Slot %d): %d samples", slotIndex, length);

        delete oldBank;
    }
}

void AudioEngine::setVoiceLane(int laneIndex, bool enabled, int sampleIndex, float level, float pan, float pitch, float grainSpread) {
    if (laneIndex >= 0 && laneIndex < 4) {
        mVoiceLanes[laneIndex].isEnabled   = enabled;
        // Gelen sampleIndex genelde UI'da 1-tabanlıdır, burada 0-tabanlıya dönüştürüyoruz
        mVoiceLanes[laneIndex].sampleIndex = (sampleIndex > 0) ? sampleIndex - 1 : 0;
        mVoiceLanes[laneIndex].level       = level;
        mVoiceLanes[laneIndex].pan         = pan;
        mVoiceLanes[laneIndex].pitch       = pitch;
        mVoiceLanes[laneIndex].grainSpread = grainSpread;
    }
}

void AudioEngine::setVoiceLaneSamplePolicy(
        int laneIndex, int sampleMin, int sampleMax, bool randomEnabled, bool locked) {
    if (laneIndex < 0 || laneIndex >= 4) return;
    const int minimum = std::max(0, std::min(63, sampleMin - 1));
    const int maximum = std::max(minimum, std::min(63, sampleMax - 1));
    mVoiceLanes[laneIndex].sampleMin = minimum;
    mVoiceLanes[laneIndex].sampleMax = maximum;
    mVoiceLanes[laneIndex].sampleRandomEnabled = randomEnabled;
    mVoiceLanes[laneIndex].sampleLocked = locked;
}

// ── Oboe Lifecycle ─────────────────────────────────────────────────────
bool AudioEngine::start() {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mStream) {
        mStream->requestStop();
        mStream->close();
        mStream.reset();
    }

    // PLAY is a fresh gate trigger. Resetting here makes Attack deterministic
    // even when playback is restarted before a previous Release reaches zero.
    mMasterEnvelope = 0.0f;

    oboe::AudioStreamBuilder builder;
    builder.setDirection(oboe::Direction::Output)
           ->setFormat(oboe::AudioFormat::Float)
           ->setChannelCount(oboe::ChannelCount::Stereo)
           ->setDataCallback(this)
           ->setErrorCallback(this)
           ->setPerformanceMode(oboe::PerformanceMode::LowLatency)
           ->setSharingMode(oboe::SharingMode::Shared)
           ->setUsage(oboe::Usage::Media)
           ->setContentType(oboe::ContentType::Music);

    oboe::Result result = builder.openStream(mStream);
    if (result != oboe::Result::OK) {
        LOGE("Stream acilamadi: %s", oboe::convertToText(result));
        return false;
    }

    const int32_t framesPerBurst = mStream->getFramesPerBurst();
    if (framesPerBurst > 0) {
        // Two bursts is still low latency, but gives Android enough headroom
        // for short UI/scheduler spikes without producing audible underruns.
        auto bufferResult = mStream->setBufferSizeInFrames(framesPerBurst * 2);
        if (!bufferResult) {
            LOGE("Buffer size ayarlanamadi: %s", oboe::convertToText(bufferResult.error()));
        }
    }

    mIsPlaying = true;
    mShouldRun = true;
    mIsStopping = false;
    result = mStream->requestStart();
    if (result != oboe::Result::OK) {
        LOGE("Stream baslatılamadi: %s", oboe::convertToText(result));
        mIsPlaying = false;
        mStream->close();
        mStream.reset();
        return false;
    }

    LOGD("Ses motoru baslatildi (STEREO), sample rate: %d, burst: %d, buffer: %d",
         mStream->getSampleRate(), framesPerBurst, mStream->getBufferSizeInFrames());
    mOutputSampleRate.store(mStream->getSampleRate());

    // Resize recording ring buffer to actual sample rate (10s stereo)
    {
        const int recCapacity = mStream->getSampleRate() * 10 * 2;
        if (recCapacity > 0) {
            mRecordRingBuffer = std::make_unique<RingBuffer>(recCapacity);
        }
    }

    // Delay buffer'ları gerçek sample rate'e göre yeniden boyutlandır (2 sn maksimum)
    {
        const int newDelaySize = mStream->getSampleRate() * 2;  // 2 saniye
        if (newDelaySize > DELAY_BUFFER_SIZE) {
            DELAY_BUFFER_SIZE = newDelaySize;
            mDelayBufferL.resize(DELAY_BUFFER_SIZE, 0.0f);
            mDelayBufferR.resize(DELAY_BUFFER_SIZE, 0.0f);
        }
        mDelayWritePtr = 0;  // Pointer'ı sıfırla
    }

    // Modüler FX zinciri buffer'larını gerçek sample rate ile tahsis et
    mFxChain.prepare(mStream->getSampleRate());
    return true;
}

float AudioEngine::readWindow(const Grain& grain) const {
    if (grain.durationSamples <= 1) return 0.0f;
    const float phase = fmaxf(0.0f, fminf(1.0f,
        (float)grain.samplesPlayed / (float)(grain.durationSamples - 1)));
    const float tablePosition = phase * (float)WINDOW_TABLE_SIZE;
    const int index = std::min(WINDOW_TABLE_SIZE - 1, (int)tablePosition);
    const float fraction = tablePosition - (float)index;
    const int window = std::max(0, std::min(NUM_WINDOW_TABLES - 1, grain.windowType));
    return mWindowTables[window][index] +
           (mWindowTables[window][index + 1] - mWindowTables[window][index]) * fraction;
}

float AudioEngine::readCircularHermite(const std::vector<float>& bank, float position) {
    const int size = (int)bank.size();
    if (size == 0) return 0.0f;
    if (size < 4) return bank[std::max(0, std::min(size - 1, (int)position))];
    const int index = (int)position;
    const float fraction = position - (float)index;
    const int i0 = (index - 1 + size) % size;
    const int i1 = index % size;
    const int i2 = (index + 1) % size;
    const int i3 = (index + 2) % size;
    const float y0 = bank[i0];
    const float y1 = bank[i1];
    const float y2 = bank[i2];
    const float y3 = bank[i3];
    const float c0 = y1;
    const float c1 = 0.5f * (y2 - y0);
    const float c2 = y0 - 2.5f * y1 + 2.0f * y2 - 0.5f * y3;
    const float c3 = 0.5f * (y3 - y0) + 1.5f * (y1 - y2);
    return ((c3 * fraction + c2) * fraction + c1) * fraction + c0;
}

void AudioEngine::publishVisualGrains() {
    if (!mGranularEnabled.load() || (!mIsPlaying.load() && !mIsStopping.load())) {
        mVisualGrainCount.store(0, std::memory_order_release);
        return;
    }
    // Find max duration across all active grains for normalization
    int maxDuration = 1;
    for (int i = 0; i < MAX_GRAINS; ++i) {
        if (mGrains[i].isActive && mGrains[i].durationSamples > maxDuration)
            maxDuration = mGrains[i].durationSamples;
    }
    int count = 0;
    for (int i = 0; i < MAX_GRAINS; ++i) {
        const Grain& grain = mGrains[i];
        if (!grain.isActive || grain.sampleIndex < 0 || grain.sampleIndex >= 64) continue;
        auto* bank = mAudioBanks[grain.sampleIndex].load(std::memory_order_relaxed);
        if (bank == nullptr || bank->empty()) continue;
        const float position = grain.currentPosition / (float)bank->size();
        const float progress = grain.durationSamples > 1
            ? (float)grain.samplesPlayed / (float)(grain.durationSamples - 1)
            : 1.0f;
        const int base = count * 7;
        mVisualGrainData[base].store(
            fmaxf(0.0f, fminf(1.0f, position)), std::memory_order_relaxed);
        mVisualGrainData[base + 1].store(
            fmaxf(0.0f, fminf(1.0f, progress)), std::memory_order_relaxed);
        mVisualGrainData[base + 2].store(readWindow(grain), std::memory_order_relaxed);
        mVisualGrainData[base + 3].store(
            (float)grain.windowType, std::memory_order_relaxed);
        mVisualGrainData[base + 4].store(
            grain.baseIncrement, std::memory_order_relaxed);
        mVisualGrainData[base + 5].store(
            (float)grain.laneIndex, std::memory_order_relaxed);
        mVisualGrainData[base + 6].store(
            (float)grain.durationSamples / (float)maxDuration, std::memory_order_relaxed);
        ++count;
    }
    mVisualGrainCount.store(count, std::memory_order_release);
}

int AudioEngine::copyVisualGrains(float* output, int maxGrains) const {
    if (output == nullptr || maxGrains <= 0) return 0;
    const int count = std::min(maxGrains,
        mVisualGrainCount.load(std::memory_order_acquire));
    for (int i = 0; i < count * 7; ++i) {
        output[i] = mVisualGrainData[i].load(std::memory_order_relaxed);
    }
    return count;
}

int AudioEngine::copyOutputAnalysis(float* output, int maxSamples) const {
    if (output == nullptr || maxSamples <= 0) return 0;
    const int count = std::min(maxSamples, ANALYSIS_FRAME_SIZE);
    const int writeIndex = mAnalysisWriteIndex.load(std::memory_order_acquire);
    const int oldestIndex = (writeIndex - count + ANALYSIS_FRAME_SIZE) % ANALYSIS_FRAME_SIZE;
    for (int i = 0; i < count; ++i) {
        output[i] = mOutputAnalysis[(oldestIndex + i) % ANALYSIS_FRAME_SIZE]
            .load(std::memory_order_relaxed);
    }
    return count;
}

void AudioEngine::stop() {
    mShouldRun.store(false);
    if (mStream && mIsPlaying) {
        mIsStopping = true; // Fade-out başlasın
    }
}

void AudioEngine::onErrorAfterClose(oboe::AudioStream*, oboe::Result error) {
    LOGE("Audio stream closed with error: %s", oboe::convertToText(error));
    mStream.reset();
    mIsPlaying.store(false);
    if (!mShouldRun.load() || mRestartPending.exchange(true)) return;
    std::thread([this]() {
        std::this_thread::sleep_for(std::chrono::milliseconds(100));
        mRestartPending.store(false);
        if (mShouldRun.load()) start();
    }).detach();
}

// ── Grain Spawn (Per Voice & Playhead) ───────────────────────────────────
void AudioEngine::spawnGrainForVoice(Grain& grain, int laneIndex, int playheadIndex, float lfoModulatedVal, int burstIndex, int burstCount) {
    int sampleIdx = mVoiceLanes[laneIndex].sampleIndex.load();
    if (mVoiceLanes[laneIndex].sampleRandomEnabled.load() &&
        !mVoiceLanes[laneIndex].sampleLocked.load()) {
        const int minimum = mVoiceLanes[laneIndex].sampleMin.load();
        const int maximum = mVoiceLanes[laneIndex].sampleMax.load();
        if (maximum > minimum) {
            const int range = maximum - minimum + 1;
            int candidate = minimum + std::min(range - 1, (int)(mUniform(mRng) * range));
            if (candidate == sampleIdx) {
                candidate = minimum + ((candidate - minimum + 1) % range);
            }
            auto* candidateBank = mAudioBanks[candidate].load();
            if (candidateBank != nullptr && !candidateBank->empty()) {
                sampleIdx = candidate;
            }
        }
    }
    if (sampleIdx < 0 || sampleIdx >= 64) return;

    auto* bankPtr = mAudioBanks[sampleIdx].load();
    if (bankPtr == nullptr || bankPtr->empty()) return;

    const auto& bank = *bankPtr;
    int   bufferSize  = (int)bank.size();
    if (bufferSize < 8) return;
    int   streamRate  = mStream ? mStream->getSampleRate() : mOutputSampleRate.load();
    float totalSamples = (float)bufferSize;

    grain.isActive      = true;
    grain.samplesPlayed = 0;
    grain.sampleIndex   = sampleIdx;
    grain.spawnTime     = mGlobalSampleClock;
    grain.laneIndex     = laneIndex;
    
    // Playhead index'ine göre hacim düşüşü (çoklu playhead'de patlamayı önlemek için)
    grain.voiceLevel    = mVoiceLanes[laneIndex].level.load();

    float spread = mVoiceLanes[laneIndex].grainSpread.load();
    
    // Mavi çubuk (playhead) konumu - Sabit Spawn Noktası (StartPosition)
    // Position is driven sample-accurately by the transport. FREEZE simply
    // stops transport updates, leaving this value fixed.
    const float regionStart = fmaxf(
        1.0f,
        fminf(totalSamples - 3.0f, (mStartPositionPct.load() / 100.0f) * totalSamples)
    );
    const float regionEnd = fmaxf(
        regionStart + 1.0f,
        fminf(totalSamples - 1.0f, (mEndPositionPct.load() / 100.0f) * totalSamples)
    );
    float basePosition = fmaxf(
        regionStart,
        fminf(regionEnd - 1.0f, (mSmoothedPositionPct / 100.0f) * totalSamples)
    );
    
    // Random is a bipolar radius around the live transport. The old forward-
    // only mapping centered every Gaussian draw halfway to the end of the file,
    // which made grains pile up visually and audibly in the same region.
    float bipolarUnit = mUniform(mRng) * 2.0f - 1.0f;
    if (mRandomDistribution.load() == 1) {
        bipolarUnit = fmaxf(-1.0f, fminf(1.0f, gaussianRandom() / 2.5f));
    }
    const float regionLength = fmaxf(1.0f, regionEnd - regionStart - 1.0f);
    const float randomRadius = (mSmoothedRandomAmount / 100.0f) * regionLength * 0.5f;
    const float randOffset = bipolarUnit * randomRadius;

    // Spray gets an independent micro-jitter so it does not collapse onto the
    // same trajectory as the main random control.
    const float sprayBipolar = mUniform(mRng) * 2.0f - 1.0f;
    const float sprayOffset = sprayBipolar * (mSmoothedSprayAmount / 100.0f) *
                              regionLength * 0.05f * spread;

    // Her playhead için zaman gecikmesi (Delay) oluşturarak Chorus etkisi yarat
    const int playheadStep = (playheadIndex + 1) / 2;
    const float playheadDirection = (playheadIndex % 2 == 0) ? 1.0f : -1.0f;
    float playheadTimeOffset = playheadStep * 0.02f * streamRate * playheadDirection;

    grain.currentPosition = basePosition + randOffset + sprayOffset + playheadTimeOffset;

    // LFO Modulation Yönlendirmesi
    float lfoSpacing = mSmoothedWaveSpacing;
    float lfoPitch = 0.0f;
    float lfoGrainSize = mSmoothedGrainSizeMs;
    
    int lfoTarget = mLfoTarget.load();
    if (lfoTarget == 0) lfoSpacing = lfoModulatedVal; // WaveSpacing
    else if (lfoTarget == 1) lfoPitch = (lfoModulatedVal - mSmoothedWaveSpacing) * 0.1f; // Pitch (st)
    else if (lfoTarget == 2) lfoGrainSize = fmaxf(1.0f, lfoGrainSize + (lfoModulatedVal - mSmoothedWaveSpacing)); // Grain Size

    float targetGrainMs = lfoGrainSize * spread;
    int durationSamples = (int)((targetGrainMs / 1000.0f) * streamRate);
    if (durationSamples < 1) durationSamples = 1;
    // Per-grain duration jitter: user-adjustable via mDurationJitter parameter.
    // Prevents synchronous grain death for natural staggered decay.
    float jitterAmount = mDurationJitter.load();
    float durationJitter = (1.0f - jitterAmount) + mUniform(mRng) * (2.0f * jitterAmount);
    durationSamples = std::max(1, (int)((float)durationSamples * durationJitter));
    grain.durationSamples = durationSamples;

    // Pitch: Global + Voice Pitch + Playhead Detune + LFO Pitch
    float voicePitch = mVoiceLanes[laneIndex].pitch.load();
    float playheadDetune = (playheadIndex == 0) ? 0.0f : ((playheadIndex % 2 == 0) ? 0.05f : -0.05f) * playheadIndex; // Hafif detune
    float combinedPitch = mSmoothedPitchSemitones + voicePitch + playheadDetune + lfoPitch;
    float pitchIncrement  = powf(2.0f, combinedPitch / 12.0f);
    float spacingFactor   = lfoSpacing / 100.0f;
    float sourceRateRatio = (float)mBankSampleRates[sampleIdx].load() / (float)streamRate;
    float direction = spacingFactor < 0.0f ? -1.0f : 1.0f;
    if (mUniform(mRng) < mReverseProbability.load()) direction *= -1.0f;
    grain.increment       = pitchIncrement * fabsf(spacingFactor) * sourceRateRatio * direction;
    grain.windowType      = mGrainWindow.load();

    // ── Per-Grain Pitch Envelope initialization ─────────────────────────────
    grain.baseIncrement  = grain.increment;
    grain.pitchEnvAmount = mPitchEnvAmount.load();
    grain.pitchEnvPhase  = 1.0f;  // Start at full envelope
    // Decay coefficient: exp(-1 / (decayMs * sampleRate / 1000))
    float decayMs = mPitchEnvDecayMs.load();
    grain.pitchEnvDecay  = expf(-1.0f / (decayMs * 0.001f * (float)streamRate));

    // The marker defines the hard lower edge of the playable region. Random,
    // spray, playhead spread and reverse playback must all remain between the
    // start/end markers. This also prevents non-cyclic grains
    // from wrapping around into audio that the user excluded.
    const float absoluteIncrement = fmaxf(0.0001f, fabsf(grain.increment));
    const float availableSourceSamples = fmaxf(1.0f, regionEnd - regionStart - 2.0f);
    const int maximumSafeDuration = std::max(
        1,
        (int)(availableSourceSamples / absoluteIncrement) + 1
    );
    grain.durationSamples = std::min(grain.durationSamples, maximumSafeDuration);
    const float sourceSpan = absoluteIncrement * (float)(grain.durationSamples - 1);
    if (grain.increment >= 0.0f) {
        const float lastSafeStart = fmaxf(regionStart, regionEnd - sourceSpan - 2.0f);
        grain.currentPosition = fmaxf(regionStart, fminf(lastSafeStart, grain.currentPosition));
    } else {
        const float firstSafeStart = fminf(
            regionEnd - 1.0f,
            regionStart + sourceSpan
        );
        grain.currentPosition = fmaxf(
            firstSafeStart,
            fminf(regionEnd - 1.0f, grain.currentPosition)
        );
    }

    // Pan: Global + Voice Pan + Playhead Spread
    float voicePan = mVoiceLanes[laneIndex].pan.load();
    float spreadAmount = mStereoSpread.load();
    float playheadPanSpread = (playheadIndex == 0) ? 0.0f : ((playheadIndex % 2 == 0) ? 0.45f : -0.45f) * spreadAmount;
    float finalPan = mSmoothedPan + voicePan + playheadPanSpread;
    finalPan = fmaxf(-1.0f, fminf(1.0f, finalPan));
    
    float pan01 = (finalPan + 1.0f) * 0.5f;
    grain.panLeft  = cosf(pan01 * (float)M_PI_2);
    grain.panRight = sinf(pan01 * (float)M_PI_2);

    // Phase scatter for burst grains: each burst grain starts at a slightly
    // different envelope phase offset, creating lush staggered attacks
    // rather than all grains peaking simultaneously.
    if (burstIndex > 0 && burstCount > 1) {
        float scatter = (float)burstIndex / (float)std::max(1, burstCount);
        int phaseOffsetSamples = (int)(scatter * grain.durationSamples * 0.2f);
        grain.samplesPlayed = phaseOffsetSamples;
    }
}

// ── FX Zinciri ─────────────────────────────────────────────────────────
void AudioEngine::processFxStereo(float* outBuffer, int numFrames, int sampleRate) {
    const float fs = (float)sampleRate;
    float cutoffHz = 80.0f * powf(200.0f, mFilterCutoff.load());
    // Filter Q: rezonans 0..1 → Q 0.707..8.0 (Butterworth → belirgin tepe)
    float filterQ = 0.707f + mFilterReso.load() * 7.293f;
    BiquadCoeffs filterCoeffs = calcLowPassQ(fs, cutoffHz, filterQ);

    // EQ katsayıları blok başına bir kez (parametre tearing'i önler)
    BiquadCoeffs eqLow  = calcLowShelf(fs, mEqLowFreq.load(),  mEqLowGain.load());
    BiquadCoeffs eqMid  = calcPeaking(fs,  mEqMidFreq.load(),  mEqMidGain.load(), mEqMidQ.load());
    BiquadCoeffs eqHigh = calcHighShelf(fs, mEqHighFreq.load(), mEqHighGain.load());
    const float eqWet = mEqWet.load();

    int delayTimeSamples = (int)(sampleRate * mDelayTimeSec.load());
    delayTimeSamples = std::max(1, std::min(DELAY_BUFFER_SIZE - 1, delayTimeSamples));
    float delayFeedback = mDelayFeedback.load();
    float combFeedback = mReverbDecay.load();
    float reverbDamp = mReverbDamping.load(); // 0..1 feedback lowpass katsayısı
    float reverbSize = mReverbSize.load();
    float reverbWidth = mReverbWidth.load();
    int preDelaySamples = (int)(mReverbPreDelay.load() * 0.001f * fs);
    preDelaySamples = std::min(preDelaySamples, MAX_PREDELAY_SIZE - 1);
    float chorusSpeed = mChorusRate.load();
    float chorusDepth = mChorusDepthSec.load();

    for (int i = 0; i < numFrames; ++i) {
        float sampleL = outBuffer[i * 2];
        float sampleR = outBuffer[i * 2 + 1];

        // Update Equal Power Crossfade Envelopes (approx 20ms transition at 44.1/48kHz)
        mFxEqMix     += ((mFxEq.load()     ? 1.0f : 0.0f) - mFxEqMix)     * 0.001f;
        mFxChorusMix += ((mFxChorus.load() ? 1.0f : 0.0f) - mFxChorusMix) * 0.001f;
        mFxFilterMix += ((mFxFilter.load() ? 1.0f : 0.0f) - mFxFilterMix) * 0.001f;
        mFxDelayMix  += ((mFxDelay.load()  ? 1.0f : 0.0f) - mFxDelayMix)  * 0.001f;
        mFxReverbMix += ((mFxReverb.load() ? 1.0f : 0.0f) - mFxReverbMix) * 0.001f;
        const float eqMix     = mFxEqMix * eqWet;
        const float chorusMix = mFxChorusMix * mChorusWet.load();
        const float filterMix = mFxFilterMix * mFilterWet.load();
        const float delayMix = mFxDelayMix * mDelayWet.load();
        const float reverbMix = mFxReverbMix * mReverbWet.load();

        // PARAMETRIK EQ (Low Shelf → Mid Peak → High Shelf, seri bağlı)
        if (eqMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;
            float wetL = mEqHighL.process(mEqMidL.process(mEqLowL.process(sampleL, eqLow), eqMid), eqHigh);
            float wetR = mEqHighR.process(mEqMidR.process(mEqLowR.process(sampleR, eqLow), eqMid), eqHigh);
            sampleL = dryL + (wetL - dryL) * eqMix;
            sampleR = dryR + (wetR - dryR) * eqMix;
        }

        // CHORUS (gerçek stereo: quadrature LFO, ayrı L/R gecikme tap'i)
        if (chorusMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;

            mChorusLfoPhase += (2.0f * (float)M_PI * chorusSpeed) / sampleRate;
            if (mChorusLfoPhase > 2.0f * (float)M_PI) mChorusLfoPhase -= 2.0f * (float)M_PI;
            float lfoL = (sinf(mChorusLfoPhase) + 1.0f) * 0.5f;
            float lfoR = (sinf(mChorusLfoPhase + (float)M_PI_2) + 1.0f) * 0.5f; // +90° faz
            int chorusDelayL = (int)(lfoL * chorusDepth * sampleRate) + 10;
            int chorusDelayR = (int)(lfoR * chorusDepth * sampleRate) + 10;
            int readPtrL = mChorusWritePtr - chorusDelayL;
            if (readPtrL < 0) readPtrL += CHORUS_BUFFER_SIZE;
            int readPtrR = mChorusWritePtr - chorusDelayR;
            if (readPtrR < 0) readPtrR += CHORUS_BUFFER_SIZE;
            float wetL = mChorusBuffer[readPtrL];
            float wetR = mChorusBuffer[readPtrR];
            mChorusBuffer[mChorusWritePtr] = (sampleL + sampleR) * 0.5f;
            mChorusWritePtr = (mChorusWritePtr + 1) % CHORUS_BUFFER_SIZE;

            float dryCoef = cosf(chorusMix * (float)M_PI_2);
            float wetCoef = sinf(chorusMix * (float)M_PI_2);
            sampleL = dryL * dryCoef + wetL * wetCoef;
            sampleR = dryR * dryCoef + wetR * wetCoef;
        }

        // FILTER (rezonanslı 2-pole low-pass)
        if (filterMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;
            float wetL = mFilterBqL.process(sampleL, filterCoeffs);
            float wetR = mFilterBqR.process(sampleR, filterCoeffs);
            float dryCoef = cosf(filterMix * (float)M_PI_2);
            float wetCoef = sinf(filterMix * (float)M_PI_2);
            sampleL = dryL * dryCoef + wetL * wetCoef;
            sampleR = dryR * dryCoef + wetR * wetCoef;
        }

        // DELAY
        if (delayMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;
            int readPtr = mDelayWritePtr - delayTimeSamples;
            if (readPtr < 0) readPtr += DELAY_BUFFER_SIZE;
            float delayedL = mDelayBufferL[readPtr];
            float delayedR = mDelayBufferR[readPtr];
            mDelayBufferL[mDelayWritePtr] = sampleL + delayedL * delayFeedback;
            mDelayBufferR[mDelayWritePtr] = sampleR + delayedR * delayFeedback;
            mDelayWritePtr = (mDelayWritePtr + 1) % DELAY_BUFFER_SIZE;
            float wetL = delayedL;
            float wetR = delayedR;
            float dryCoef = cosf(delayMix * (float)M_PI_2);
            float wetCoef = sinf(delayMix * (float)M_PI_2);
            sampleL = dryL * dryCoef + wetL * wetCoef;
            sampleR = dryR * dryCoef + wetR * wetCoef;
        }

        // REVERB: Professional 8-comb Schroeder-Moorer + 2 allpass diffusers
        if (reverbMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;

            // Pre-delay: write input to buffer, read from preDelaySamples ago
            mPreDelayL[mPreDelayWritePtr] = sampleL;
            mPreDelayR[mPreDelayWritePtr] = sampleR;
            int pdReadPtr = mPreDelayWritePtr - preDelaySamples;
            if (pdReadPtr < 0) pdReadPtr += MAX_PREDELAY_SIZE;
            float pdL = mPreDelayL[pdReadPtr];
            float pdR = mPreDelayR[pdReadPtr];
            mPreDelayWritePtr = (mPreDelayWritePtr + 1) % MAX_PREDELAY_SIZE;

            // 8 parallel combs: 0-3 = L channel, 4-7 = R channel
            float sumL = 0.0f, sumR = 0.0f;
            for (int c = 0; c < NUM_REVERB_COMBS; ++c) {
                int combSize = COMB_SIZES[c];
                // Size parameter scales effective read offset (min 10% to avoid metallic ringing)
                int effectiveSize = std::max(combSize / 10, (int)(combSize * reverbSize));

                // Micro-LFO modulation: ±2 sample wobble prevents metallic ringing
                mCombLfoPhases[c] += (0.5f + (float)c * 0.14f) / fs; // 0.5-1.5 Hz spread
                if (mCombLfoPhases[c] > 1.0f) mCombLfoPhases[c] -= 1.0f;
                int lfoOffset = (int)(sinf(mCombLfoPhases[c] * 2.0f * (float)M_PI) * 2.0f);
                int readPos = mCombPtrs[c] - effectiveSize + lfoOffset;
                while (readPos < 0) readPos += combSize;
                readPos = readPos % combSize;

                float combOut = mCombBuffers[c][readPos];
                // One-pole damping in feedback
                mCombDampStates[c] = combOut * (1.0f - reverbDamp) + mCombDampStates[c] * reverbDamp;
                float input = (c < 4) ? pdL : pdR;
                mCombBuffers[c][mCombPtrs[c]] = input + mCombDampStates[c] * combFeedback;
                mCombPtrs[c] = (mCombPtrs[c] + 1) % combSize;

                if (c < 4) sumL += combOut;
                else       sumR += combOut;
            }
            sumL *= 0.25f;  // normalize 4 combs
            sumR *= 0.25f;

            // Stereo width control: mid/side processing
            float mid = (sumL + sumR) * 0.5f;
            float side = (sumL - sumR) * 0.5f;
            float outL = mid + side * reverbWidth;
            float outR = mid - side * reverbWidth;

            // 2 series allpass diffusers for echo density
            constexpr float apGain = 0.5f;
            // Allpass 1
            float ap1In = (outL + outR) * 0.5f;
            float ap1Buf = mAllpass1Buffer[mAllpass1Ptr];
            float ap1Out = ap1Buf - apGain * ap1In;
            mAllpass1Buffer[mAllpass1Ptr] = ap1In + apGain * ap1Buf;
            mAllpass1Ptr = (mAllpass1Ptr + 1) % ALLPASS1_SIZE;
            // Allpass 2
            float ap2Buf = mAllpass2Buffer[mAllpass2Ptr];
            float ap2Out = ap2Buf - apGain * ap1Out;
            mAllpass2Buffer[mAllpass2Ptr] = ap1Out + apGain * ap2Buf;
            mAllpass2Ptr = (mAllpass2Ptr + 1) % ALLPASS2_SIZE;

            // Diffused output back to L/R
            float diffusedL = outL + (ap2Out - outL) * 0.3f;
            float diffusedR = outR + (ap2Out - outR) * 0.3f;

            // Equal-power crossfade with dry signal
            float dryCoef = cosf(reverbMix * (float)M_PI_2);
            float wetCoef = sinf(reverbMix * (float)M_PI_2);
            sampleL = dryL * dryCoef + diffusedL * wetCoef;
            sampleR = dryR * dryCoef + diffusedR * wetCoef;
        }

        outBuffer[i * 2]     = sampleL;
        outBuffer[i * 2 + 1] = sampleR;
    }
}

void AudioEngine::processMasterSafety(float* outBuffer, int numFrames) {
    constexpr float dcPole = 0.995f;
    constexpr float ceiling = 0.95f;
    constexpr float kneeThreshold = 0.7f;  // Soft-knee starts here
    constexpr float kneeRange = ceiling - kneeThreshold; // 0.25
    constexpr float limiterAttack = 0.15f;   // Fast attack for transients
    constexpr float limiterRelease = 0.0008f; // Smooth release (~130ms at 48k)
    for (int i = 0; i < numFrames; ++i) {
        const float inputL = outBuffer[i * 2];
        const float inputR = outBuffer[i * 2 + 1];
        // DC blocker
        const float dcL = inputL - mDcPrevInputL + dcPole * mDcPrevOutputL;
        const float dcR = inputR - mDcPrevInputR + dcPole * mDcPrevOutputR;
        mDcPrevInputL = inputL;
        mDcPrevInputR = inputR;
        mDcPrevOutputL = dcL;
        mDcPrevOutputR = dcR;

        // Soft-knee saturation: smoothly compress between kneeThreshold and ceiling
        auto softSaturate = [](float x, float knee, float ceil) -> float {
            float ax = fabsf(x);
            if (ax <= knee) return x;
            float sign = x > 0 ? 1.0f : -1.0f;
            // Quadratic soft knee
            float excess = ax - knee;
            float range = ceil - knee;
            float compressed = knee + range * (1.0f - expf(-excess / range));
            return sign * fminf(compressed, ceil);
        };

        float satL = softSaturate(dcL, kneeThreshold, ceiling);
        float satR = softSaturate(dcR, kneeThreshold, ceiling);

        // Peak detection with fast attack / slow release for limiter gain
        const float peak = fmaxf(fabsf(satL), fabsf(satR));
        const float targetGain = peak > ceiling ? ceiling / peak : 1.0f;
        if (targetGain < mLimiterGain) {
            mLimiterGain += (targetGain - mLimiterGain) * limiterAttack;
        } else {
            mLimiterGain += (targetGain - mLimiterGain) * limiterRelease;
        }

        float safeL = std::isfinite(satL) ? satL * mLimiterGain : 0.0f;
        float safeR = std::isfinite(satR) ? satR * mLimiterGain : 0.0f;
        outBuffer[i * 2] = fmaxf(-ceiling, fminf(ceiling, safeL));
        outBuffer[i * 2 + 1] = fmaxf(-ceiling, fminf(ceiling, safeR));
    }
}

// ── Anti-Aliasing (4-pole cascaded Butterworth LP, pitch-adaptive) ────
void AudioEngine::updateAntiAliasFilter(float pitchSemitones, int sampleRate) {
    const float nyquist = (float)sampleRate * 0.5f;
    float pitchRatio = powf(2.0f, pitchSemitones / 12.0f);
    if (pitchRatio <= 1.0f) {
        // Pitch down or unity: no aliasing risk, bypass both stages
        mAntiAliasBypass = true;
        mAntiAliasCutoff = nyquist;
        return;
    }
    mAntiAliasBypass = false;
    // Cutoff = Nyquist / pitchRatio, safety margin 0.92 for 4-pole steepness
    float targetCutoff = fminf(nyquist * 0.92f, nyquist / pitchRatio);
    // Cutoff smoothing to prevent zipper noise
    mAntiAliasCutoff += 0.0005f * (targetCutoff - mAntiAliasCutoff);
    mAntiAliasCutoff = fmaxf(80.0f, fminf(nyquist * 0.92f, mAntiAliasCutoff));

    // 2-pole Butterworth biquad coefficients (RBJ cookbook)
    // Cascaded twice = 4th-order (24dB/oct) Linkwitz-Riley alignment
    float w0 = 2.0f * (float)M_PI * mAntiAliasCutoff / (float)sampleRate;
    float cosw0 = cosf(w0);
    float sinw0 = sinf(w0);
    float alpha = sinw0 / (2.0f * 0.7071f);  // Q = 1/sqrt(2) (Butterworth)
    float a0 = 1.0f + alpha;
    mAntiAliasB0 = ((1.0f - cosw0) * 0.5f) / a0;
    mAntiAliasB1 = (1.0f - cosw0) / a0;
    mAntiAliasB2 = mAntiAliasB0;
    mAntiAliasA1 = (-2.0f * cosw0) / a0;
    mAntiAliasA2 = (1.0f - alpha) / a0;
}

// ── Ana ses callback döngüsü ───────────────────────────────────────────
oboe::DataCallbackResult AudioEngine::onAudioReady(
        oboe::AudioStream* audioStream,
        void* audioData,
        int32_t numFrames) {

    int sampleRate = audioStream->getSampleRate();
    bool isFloat = (audioStream->getFormat() == oboe::AudioFormat::Float);

    if (numFrames <= 0 || numFrames > MAX_CALLBACK_FRAMES) {
        size_t sampleBytes = isFloat ? sizeof(float) : sizeof(int16_t);
        memset(audioData, 0, (size_t)std::max(0, numFrames) * 2 * sampleBytes);
        return oboe::DataCallbackResult::Continue;
    }
    std::fill_n(mMixBuffer.data(), numFrames * 2, 0.0f);
    float* out = mMixBuffer.data();

    // Master Envelope (Attack / Release - Exponential RC Curve)
    float attackMs  = fmaxf(0.1f, mAttackMs.load());
    float releaseMs = fmaxf(0.1f, mReleaseMs.load());
    
    // Etiketlenen süre, geçişin ~%99'unu kapsayan zaman sabiti (~4.6 τ) üzerinden
    // hesaplanır; böylece Attack/Release değeri kulakta duyulan süreyle örtüşür.
    // Eski hâlde etiketlenen süre yalnızca %63'e ulaşıyordu, bu yüzden örn.
    // "100 ms release" gerçekte ~690 ms sürüyor ve yumuşak/algılanamaz geliyordu.
    constexpr float kEnvReachConstants = 4.6f;  // (1 - e^-4.6) ≈ 0.99
    float attackCoef  = 1.0f - expf(-kEnvReachConstants / (attackMs * 0.001f * sampleRate));
    float releaseCoef = 1.0f - expf(-kEnvReachConstants / (releaseMs * 0.001f * sampleRate));

    // Anti-alias filter'ı pitch miktarına göre dinamik güncelle
    // Pitch up yapıldığında kaynak sinyalin Nyquist üstü bantları fold-back yapar.
    // Butterworth 2-pole LP ile bunu bastırırız.
    updateAntiAliasFilter(mSmoothedPitchSemitones, sampleRate);

    // Density
    for (int i = 0; i < numFrames; ++i) {
        updateSmoothedParams(sampleRate);
        ++mGlobalSampleClock;
        
        // Per-sample LFO
        mLfoPhase += (2.0f * (float)M_PI * mSmoothedLfoSpeed) / (float)sampleRate;
        if (mLfoPhase > 2.0f * (float)M_PI) mLfoPhase -= 2.0f * (float)M_PI;
        float lfoValue = sinf(mLfoPhase);
        
        float outL = 0.0f;
        float outR = 0.0f;

        if (mIsStopping) {
            // STOP tetiklendiyse Release süresinde 0'a in
            mMasterEnvelope += (0.0f - mMasterEnvelope) * releaseCoef;
            if (mMasterEnvelope < 0.001f) {
                mMasterEnvelope = 0.0f;
                mIsPlaying = false;
                mIsStopping = false;
                if (mStream) mStream->requestStop();
            }
        } else if (mIsPlaying) {
            // PLAY durumu, Attack süresinde 1'e çık
            mMasterEnvelope += (1.0f - mMasterEnvelope) * attackCoef;
        }

        if (!mIsPlaying && !mIsStopping) {
            out[i * 2]     = 0.0f;
            out[i * 2 + 1] = 0.0f;
            continue;
        }

        if (!mGranularEnabled.load()) {
            // NORMAL LOOP MODE (Vanilla playback)
            auto* bankPtr = mAudioBanks[0].load();
            if (bankPtr != nullptr && !bankPtr->empty()) {
                const auto& bank = *bankPtr;
                int bufferSize = (int)bank.size();
                const float loopStart = fmaxf(
                    0.0f,
                    fminf((float)bufferSize - 1.0f,
                          (mStartPositionPct.load() / 100.0f) * (float)(bufferSize - 1))
                );
                const float loopEnd = fmaxf(
                    loopStart + 1.0f,
                    fminf((float)bufferSize,
                          (mEndPositionPct.load() / 100.0f) * (float)bufferSize)
                );

                if (mLoopResetRequested.exchange(false)) {
                    mLoopPosition = loopStart;
                }
                
                float sample = readCircularHermite(bank, mLoopPosition);
                // Anti-alias: Loop modunda pitch shift varsa uygula
                sample = applyAntiAliasL(sample);  // Mono olduğu için L kanalını kullan
                // A short smooth crossfade turns arbitrary files into
                // click-free loops even when their endpoints do not match.
                const int loopLength = std::max(1, (int)(loopEnd - loopStart));
                const int crossfadeFrames = std::max(
                    1,
                    std::min(loopLength / 4, std::max(8, sampleRate / 200))
                );
                const float crossfadeStart = loopEnd - (float)crossfadeFrames;
                if (mLoopPosition >= crossfadeStart) {
                    float blend = (mLoopPosition - crossfadeStart) / (float)crossfadeFrames;
                    blend = blend * blend * (3.0f - 2.0f * blend);
                    const float startSample = readCircularHermite(
                        bank,
                        loopStart + (mLoopPosition - crossfadeStart)
                    );
                    sample = sample * (1.0f - blend) + startSample * blend;
                }
                
                const float pan01 = (mSmoothedPan + 1.0f) * 0.5f;
                outL += sample * cosf(pan01 * (float)M_PI_2);
                outR += sample * sinf(pan01 * (float)M_PI_2);
                
                float sourceRateRatio = (float)mBankSampleRates[0].load() / (float)sampleRate;
                float pitchMult = powf(2.0f, mSmoothedPitchSemitones / 12.0f) * sourceRateRatio;
                mLoopPosition += pitchMult;
                if (mLoopPosition >= loopEnd) {
                    // The first crossfade section has already been mixed into
                    // the tail, so resume after it instead of replaying it.
                    mLoopPosition = loopStart + (mLoopPosition - loopEnd) +
                                    (float)crossfadeFrames;
                    if (mLoopPosition >= loopEnd) mLoopPosition = loopStart;
                }
            }
        } else {
            int totalPlayheads = std::max(1, std::min(4, mPlayheadsPerVoice.load()));
            int maxGrains = std::max(1, std::min(MAX_GRAINS, mMaxActiveGrains.load()));
            float lfoModulatedVal = mSmoothedWaveSpacing + lfoValue * mSmoothedLfoDepth * 100.0f;

            // Tempo-Synced Grain Spawn: beat boundary detection + humanize/swing
            bool tempoSync = mTempoSyncEnabled.load();
            bool beatBoundary = false;
            double intervalSamples = 0.0;

            // Count active lanes early (needed for burst count calculation)
            int activeLaneCount = 0;
            for (int l = 0; l < 4; ++l) {
                if (mVoiceLanes[l].isEnabled.load()) ++activeLaneCount;
            }
            if (activeLaneCount < 1) activeLaneCount = 1;

            if (tempoSync) {
                float bpm = mBpm.load();
                double beatIncrement = (double)bpm / (60.0 * (double)sampleRate);
                double prevBeatPhase = mBeatPhase;
                mBeatPhase += beatIncrement;
                static constexpr double subdivIntervals[7] = {
                    1.0, 0.5, 0.25, 0.125, 2.0/3.0, 1.0/3.0, 1.0/6.0
                };
                int subdiv = std::max(0, std::min(6, mTempoSubdivision.load()));
                double interval = subdivIntervals[subdiv];
                intervalSamples = (60.0 / (double)bpm) * interval * (double)sampleRate;
                if (floor(mBeatPhase / interval) > floor(prevBeatPhase / interval)) {
                    beatBoundary = true;
                }
            }

            // Humanize + Swing: deferred spawn mechanism
            if (beatBoundary && tempoSync) {
                float humanize = mTempoHumanize.load();
                float swing = mTempoSwing.load();
                int totalOffset = 0;

                // Swing: delay odd subdivision hits by swing * halfInterval
                if (swing > 0.001f && (mSwingCounter & 1)) {
                    totalOffset += (int)(swing * intervalSamples * 0.5);
                }
                ++mSwingCounter;

                // Humanize: random offset ±humanize * intervalSamples * 15%
                if (humanize > 0.001f) {
                    totalOffset += (int)(gaussianRandom() * humanize * intervalSamples * 0.15f);
                }

                if (totalOffset > 1) {
                    // Defer the spawn
                    mPendingSpawnCountdown = std::max(1, totalOffset);
                    mPendingSpawnTriggered = true;
                    mPendingBurstCount = std::max(1, maxGrains / (activeLaneCount * totalPlayheads));
                    mPendingLfoModVal = lfoModulatedVal;
                    beatBoundary = false;  // Don't spawn immediately
                } else {
                    // Spawn immediately (offset ≤ 1 sample)
                    mPendingSpawnTriggered = false;
                }
            }

            // Process pending deferred spawn countdown
            if (mPendingSpawnTriggered) {
                --mPendingSpawnCountdown;
                if (mPendingSpawnCountdown <= 0) {
                    beatBoundary = true;  // Trigger the deferred spawn now
                    mPendingSpawnTriggered = false;
                }
            }

            // ── Voice ve Playhead bazlı Grain Spawn ─────────────────────────────
            for (int lane = 0; lane < 4; ++lane) {
                if (!mVoiceLanes[lane].isEnabled.load()) continue;

                for (int p = 0; p < totalPlayheads; ++p) {
                    // Tempo-synced or free-running density
                    bool shouldSpawn = false;
                    int burstCount = 1;  // free-running: 1 grain per trigger
                    if (mTempoSyncEnabled.load()) {
                        // On a beat boundary, spawn a BURST of grains proportional
                        // to maxGrains. This makes the grain-count knob effective
                        // in tempo mode (previously only acted as an inert ceiling).
                        if (beatBoundary && mActiveGrainCount < maxGrains) {
                            shouldSpawn = true;
                            burstCount = mPendingBurstCount > 0 ? mPendingBurstCount
                                : std::max(1, maxGrains / (activeLaneCount * totalPlayheads));
                        }
                    } else {
                        mGrainPhases[lane][p] += (double)mSmoothedDensityHz / (double)sampleRate;
                        if (mGrainPhases[lane][p] >= 1.0 && mActiveGrainCount < maxGrains) {
                            mGrainPhases[lane][p] -= floor(mGrainPhases[lane][p]);
                            shouldSpawn = true;
                        }
                    }
                    if (shouldSpawn) {
                      for (int burst = 0; burst < burstCount && mActiveGrainCount < maxGrains; ++burst) {
                        // Try to find a free slot
                        int spawnSlot = -1;
                        for (int j = 0; j < MAX_GRAINS; ++j) {
                            if (!mGrains[j].isActive) {
                                spawnSlot = j;
                                break;
                            }
                        }
                        // Voice stealing: if no free slot, kill the oldest grain
                        // (but let it fade out naturally — find a DIFFERENT near-death slot)
                        if (spawnSlot < 0 && mVoiceStealingEnabled.load()) {
                            uint32_t oldest = UINT32_MAX;
                            int stealSlot = -1;
                            for (int j = 0; j < MAX_GRAINS; ++j) {
                                if (mGrains[j].isActive && mGrains[j].spawnTime < oldest) {
                                    oldest = mGrains[j].spawnTime;
                                    stealSlot = j;
                                }
                            }
                            if (stealSlot >= 0) {
                                // Shorten the old grain's life so it fades out via window
                                int fadeSamples = sampleRate / 200; // ~5ms
                                mGrains[stealSlot].durationSamples =
                                    mGrains[stealSlot].samplesPlayed + fadeSamples;
                                // Find the 2nd-oldest grain to steal immediately
                                uint32_t secondOldest = UINT32_MAX;
                                int secondSlot = -1;
                                for (int j = 0; j < MAX_GRAINS; ++j) {
                                    if (j == stealSlot) continue;
                                    if (mGrains[j].isActive && mGrains[j].spawnTime < secondOldest) {
                                        secondOldest = mGrains[j].spawnTime;
                                        secondSlot = j;
                                    }
                                }
                                if (secondSlot >= 0) {
                                    // Kill the 2nd-oldest outright (it's been alive longest after the fading one)
                                    mGrains[secondSlot].isActive = false;
                                    mActiveGrainCount = std::max(0, mActiveGrainCount - 1);
                                    spawnSlot = secondSlot;
                                } else {
                                    // Only one grain exists — must steal it directly
                                    mGrains[stealSlot].isActive = false;
                                    mActiveGrainCount = std::max(0, mActiveGrainCount - 1);
                                    spawnSlot = stealSlot;
                                }
                            }
                        }
                        if (spawnSlot >= 0) {
                            spawnGrainForVoice(mGrains[spawnSlot], lane, p, lfoModulatedVal, burst, burstCount);
                            if (mGrains[spawnSlot].isActive) ++mActiveGrainCount;
                        }
                      } // end burst loop
                    }
                }
            }

            for (int j = 0; j < MAX_GRAINS; ++j) {
                if (!mGrains[j].isActive) continue;

                int sampleIdx = mGrains[j].sampleIndex;
                auto* bankPtr = mAudioBanks[sampleIdx].load();
                if (bankPtr == nullptr || bankPtr->empty()) {
                    mGrains[j].isActive = false;
                    mActiveGrainCount = std::max(0, mActiveGrainCount - 1);
                    continue;
                }

                const auto& bank = *bankPtr;
                int bufferSize = (int)bank.size();

                const float rawSample = readCircularHermite(bank, mGrains[j].currentPosition);
                const float windowEnv = readWindow(mGrains[j]);

                // ── Per-Grain Attack/Release envelope ────────────────────────
                // Attack: linear fade-in over attackMs at grain start
                // Release: linear fade-out over releaseMs at grain end
                // This is MULTIPLIED with the window function for hybrid shaping.
                float grainAR = 1.0f;
                int attackSamples = (int)(attackMs * 0.001f * sampleRate);
                int releaseSamples = (int)(releaseMs * 0.001f * sampleRate);
                if (attackSamples > 0 && mGrains[j].samplesPlayed < attackSamples) {
                    grainAR = (float)mGrains[j].samplesPlayed / (float)attackSamples;
                }
                int samplesRemaining = mGrains[j].durationSamples - mGrains[j].samplesPlayed;
                if (releaseSamples > 0 && samplesRemaining < releaseSamples) {
                    float relFade = (float)samplesRemaining / (float)releaseSamples;
                    grainAR = fminf(grainAR, relFade);
                }
                const float env = windowEnv * grainAR;
                const float sample = rawSample;

                // Voice'u bulmak için basit bir hack: mVoiceLanes ile grain.sampleIndex'i eşleştirebiliriz
                // Fakat grain doğduğu lane'i bilmiyor, o yüzden şimdilik Global Mix yapalım
                float grainL = sample * env * mGrains[j].panLeft * mGrains[j].voiceLevel;
                float grainR = sample * env * mGrains[j].panRight * mGrains[j].voiceLevel;

                outL += grainL;
                outR += grainR;

                // ── Per-Grain Pitch Envelope: Her sample'da exp decay pitch offset ─────────
                // envPitchSemitones, grain doğduğundaki amount'tan 0'a doğru decay olur.
                // baseIncrement zaten temel pitch'i içerir, sadece env multiplier uygulanır.
                if (mGrains[j].pitchEnvAmount > 0.001f && mGrains[j].pitchEnvPhase > 0.001f) {
                    float envPitchSt = mGrains[j].pitchEnvAmount * mGrains[j].pitchEnvPhase;
                    float pitchMul = powf(2.0f, envPitchSt / 12.0f);
                    mGrains[j].increment = mGrains[j].baseIncrement * pitchMul;
                    mGrains[j].pitchEnvPhase *= mGrains[j].pitchEnvDecay;
                } else {
                    mGrains[j].increment = mGrains[j].baseIncrement;
                }

                mGrains[j].currentPosition += mGrains[j].increment;
                
                // Buffer taşmalarında (wrap around) grain'in devam etmesini sağla
                while (mGrains[j].currentPosition >= bufferSize) {
                    mGrains[j].currentPosition -= bufferSize;
                }
                while (mGrains[j].currentPosition < 0.0f) {
                    mGrains[j].currentPosition += bufferSize;
                }

                mGrains[j].samplesPlayed++;

                bool exceeded = mGrains[j].samplesPlayed >= mGrains[j].durationSamples;
                if (exceeded) {
                    mGrains[j].isActive = false;
                    mActiveGrainCount = std::max(0, mActiveGrainCount - 1);
                }
            }
            const float targetNormalization =
                1.0f / sqrtf((float)std::max(1, mActiveGrainCount));
            // Fast-attack, slow-release slew for gain normalization:
            // When grains increase (target drops), track quickly to prevent clipping.
            // When grains decrease (target rises), release slowly for smooth tail.
            const float normDelta = targetNormalization - mSmoothedGrainNormalization;
            const float normSlew = (normDelta < 0.0f) ? 0.012f : 0.002f;
            mSmoothedGrainNormalization += normDelta * normSlew;
            outL *= mSmoothedGrainNormalization;
            outR *= mSmoothedGrainNormalization;

            // Anti-alias: Post-mix pitch-adaptive Butterworth LP
            // Tüm grain'ler toplandıktan sonra tek sefer uygulanır.
            // Bu, filter state'in grain'ler arasında sıçramasını önler.
            outL = applyAntiAliasL(outL);
            outR = applyAntiAliasR(outR);
        }

        // ── Waveguide Resonator (Fiziksel Modelleme) ────────────────────────
        float res = mWaveguideResonance.load();
        if (res > 0.01f) {
            // Rezonans periyodu (örneğin ~100Hz frekansında sabit bir tüp)
            int delaySamples = (int)(sampleRate * 0.01f);
            
            // L Channel
            int ptrL = mWaveguidePtrs[0];
            float delayedL = mWaveguideBuffers[0][ptrL];
            // Basic lowpass feedback
            mWaveguideBuffers[0][ptrL] = outL + delayedL * res * 0.95f;
            outL = (outL + delayedL * res) * 0.7f; // Gain staging
            mWaveguidePtrs[0] = (ptrL + 1) % delaySamples;
            
            // R Channel
            int ptrR = mWaveguidePtrs[1];
            float delayedR = mWaveguideBuffers[1][ptrR];
            mWaveguideBuffers[1][ptrR] = outR + delayedR * res * 0.95f;
            outR = (outR + delayedR * res) * 0.7f;
            mWaveguidePtrs[1] = (ptrR + 1) % delaySamples;
        }

        float vol = mSmoothedVolume * mMasterEnvelope; // Master Zarf ve Volume Normalize
        out[i * 2]     = outL * vol;
        out[i * 2 + 1] = outR * vol;
    }

    if (mIsPlaying) {
        // Eski sabit FX yolu yerine slot tabanlı modüler zincir çalışır
        mFxChain.process(out, numFrames, sampleRate);
    }
    processMasterSafety(out, numFrames);
    publishVisualGrains();

    // Publish the real post-FX/post-limiter mono output to the analysis UI.
    // Atomics keep the audio callback lock-free; the UI receives a coherent
    // rolling snapshot without ever blocking the real-time thread.
    int analysisIndex = mAnalysisWriteIndex.load(std::memory_order_relaxed);
    for (int i = 0; i < numFrames; ++i) {
        const float mono = (out[i * 2] + out[i * 2 + 1]) * 0.5f;
        mOutputAnalysis[analysisIndex].store(mono, std::memory_order_relaxed);
        analysisIndex = (analysisIndex + 1) % ANALYSIS_FRAME_SIZE;
    }
    mAnalysisWriteIndex.store(analysisIndex, std::memory_order_release);

    // Record the final post-FX stereo signal so the exported WAV matches
    // exactly what the user hears.
    if (mIsRecording.load()) {
        if (!mRecordRingBuffer->write(out, numFrames)) {
            mDroppedRecordingFrames.fetch_add((uint64_t)numFrames, std::memory_order_relaxed);
        }
    }

    // ── Cihazın formatına göre çıkışa kopyala ──────────────────────────
    if (isFloat) {
        float* actualOut = static_cast<float*>(audioData);
        for (int i = 0; i < numFrames * 2; ++i) {
            actualOut[i] = out[i];
        }
    } else {
        int16_t* actualOut = static_cast<int16_t*>(audioData);
        for (int i = 0; i < numFrames * 2; ++i) {
            float clamped = fmaxf(-1.0f, fminf(1.0f, out[i]));
            actualOut[i] = (int16_t)(clamped * 32767.0f);
        }
    }

    return oboe::DataCallbackResult::Continue;
}
