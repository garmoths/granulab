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
    // FX Buffer'ları constructor'da tahsis et
    mDelayBufferL.resize(DELAY_BUFFER_SIZE, 0.0f);
    mDelayBufferR.resize(DELAY_BUFFER_SIZE, 0.0f);
    mComb1Buffer.resize(COMB1_SIZE, 0.0f);
    mComb2Buffer.resize(COMB2_SIZE, 0.0f);
    mChorusBuffer.resize(CHORUS_BUFFER_SIZE, 0.0f);
    
    for (int i = 0; i < 4; ++i) {
        mWaveguideBuffers[i].resize(WAVEGUIDE_BUFFER_SIZE, 0.0f);
    }
    
    for (int i = 0; i < 64; ++i) {
        mAudioBanks[i].store(nullptr);
        mBankSampleRates[i].store(44100);
    }

    for (int i = 0; i <= WINDOW_TABLE_SIZE; ++i) {
        const float phase = (float)i / (float)WINDOW_TABLE_SIZE;
        mWindowTables[0][i] = 0.5f * (1.0f - cosf(2.0f * (float)M_PI * phase));
        const float x = (phase - 0.5f) / 0.18f;
        constexpr float gaussianEdge = 0.02110966f;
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
    
    // Ten seconds of stereo float samples. RingBuffer capacity is measured in
    // individual samples, not frames.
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
void AudioEngine::setAttack(float ms)               { mAttackMs        = ms; }
void AudioEngine::setRelease(float ms)              { mReleaseMs       = ms; }
void AudioEngine::setWaveguideResonance(float res)  { mWaveguideResonance = res; }
void AudioEngine::setPlayheadsPerVoice(int count)   { mPlayheadsPerVoice  = count; }
void AudioEngine::setLfoTarget(int target)          { mLfoTarget          = target; }
void AudioEngine::setGranularEnabled(bool enabled)  { mGranularEnabled    = enabled; }
void AudioEngine::setFilterCutoff(float value)      { mFilterCutoff = fmaxf(0.0f, fminf(1.0f, value)); }
void AudioEngine::setDelayTime(float seconds)       { mDelayTimeSec = fmaxf(0.05f, fminf(1.5f, seconds)); }
void AudioEngine::setDelayFeedback(float value)     { mDelayFeedback = fmaxf(0.0f, fminf(0.92f, value)); }
void AudioEngine::setReverbDecay(float value)       { mReverbDecay = fmaxf(0.0f, fminf(0.95f, value)); }
void AudioEngine::setChorusRate(float hz)           { mChorusRate = fmaxf(0.1f, fminf(5.0f, hz)); }
void AudioEngine::setChorusDepth(float seconds)     { mChorusDepthSec = fmaxf(0.001f, fminf(0.02f, seconds)); }
void AudioEngine::setRandomDistribution(int value)  { mRandomDistribution = value == 0 ? 0 : 1; }
void AudioEngine::setGrainWindow(int value)         { mGrainWindow = std::max(0, std::min(3, value)); }
void AudioEngine::setReverseProbability(float value){ mReverseProbability = fmaxf(0.0f, fminf(1.0f, value)); }
void AudioEngine::setStereoSpread(float value)      { mStereoSpread = fmaxf(0.0f, fminf(1.0f, value)); }
void AudioEngine::setFxMix(int fxId, float value) {
    const float safe = fmaxf(0.0f, fminf(1.0f, value));
    switch (fxId) {
        case 0: mFilterWet = safe; break;
        case 1: mDelayWet = safe; break;
        case 2: mReverbWet = safe; break;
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
    }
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
        
        mBankSampleRates[slotIndex].store(sampleRate > 0 ? sampleRate : 44100);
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

// ── Oboe Lifecycle ─────────────────────────────────────────────────────
bool AudioEngine::start() {
    std::lock_guard<std::mutex> lock(mStreamMutex);
    if (mStream) {
        mStream->requestStop();
        mStream->close();
        mStream.reset();
    }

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
    return true;
}

float AudioEngine::readWindow(const Grain& grain) const {
    if (grain.durationSamples <= 1) return 0.0f;
    const float phase = fmaxf(0.0f, fminf(1.0f,
        (float)grain.samplesPlayed / (float)(grain.durationSamples - 1)));
    const float tablePosition = phase * (float)WINDOW_TABLE_SIZE;
    const int index = std::min(WINDOW_TABLE_SIZE - 1, (int)tablePosition);
    const float fraction = tablePosition - (float)index;
    const int window = std::max(0, std::min(3, grain.windowType));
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
        mVisualGrainData[count * 3].store(
            fmaxf(0.0f, fminf(1.0f, position)), std::memory_order_relaxed);
        mVisualGrainData[count * 3 + 1].store(
            fmaxf(0.0f, fminf(1.0f, progress)), std::memory_order_relaxed);
        mVisualGrainData[count * 3 + 2].store(readWindow(grain), std::memory_order_relaxed);
        ++count;
    }
    mVisualGrainCount.store(count, std::memory_order_release);
}

int AudioEngine::copyVisualGrains(float* output, int maxGrains) const {
    if (output == nullptr || maxGrains <= 0) return 0;
    const int count = std::min(maxGrains,
        mVisualGrainCount.load(std::memory_order_acquire));
    for (int i = 0; i < count * 3; ++i) {
        output[i] = mVisualGrainData[i].load(std::memory_order_relaxed);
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
void AudioEngine::spawnGrainForVoice(Grain& grain, int laneIndex, int playheadIndex, float lfoModulatedVal) {
    int sampleIdx = mVoiceLanes[laneIndex].sampleIndex.load();
    if (sampleIdx < 0 || sampleIdx >= 64) return;

    auto* bankPtr = mAudioBanks[sampleIdx].load();
    if (bankPtr == nullptr || bankPtr->empty()) return;

    const auto& bank = *bankPtr;
    int   bufferSize  = (int)bank.size();
    if (bufferSize < 8) return;
    int   streamRate  = mStream ? mStream->getSampleRate() : 44100;
    float totalSamples = (float)bufferSize;

    grain.isActive      = true;
    grain.samplesPlayed = 0;
    grain.sampleIndex   = sampleIdx;
    
    // Playhead index'ine göre hacim düşüşü (çoklu playhead'de patlamayı önlemek için)
    grain.voiceLevel    = mVoiceLanes[laneIndex].level.load();

    float spread = mVoiceLanes[laneIndex].grainSpread.load();
    
    // Mavi çubuk (playhead) konumu - Sabit Spawn Noktası (StartPosition)
    // Position is driven sample-accurately by the transport. FREEZE simply
    // stops transport updates, leaving this value fixed.
    float basePosition = (mSmoothedPositionPct / 100.0f) * totalSamples;
    
    // Random is a bipolar radius around the live transport. The old forward-
    // only mapping centered every Gaussian draw halfway to the end of the file,
    // which made grains pile up visually and audibly in the same region.
    float bipolarUnit = mUniform(mRng) * 2.0f - 1.0f;
    if (mRandomDistribution.load() == 1) {
        bipolarUnit = fmaxf(-1.0f, fminf(1.0f, gaussianRandom() / 2.5f));
    }
    const float randomRadius = (mSmoothedRandomAmount / 100.0f) * totalSamples * 0.5f;
    const float randOffset = bipolarUnit * randomRadius;

    // Spray gets an independent micro-jitter so it does not collapse onto the
    // same trajectory as the main random control.
    const float sprayBipolar = mUniform(mRng) * 2.0f - 1.0f;
    const float sprayOffset = sprayBipolar * (mSmoothedSprayAmount / 100.0f) *
                              totalSamples * 0.05f * spread;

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

    // A grain must not jump from the end of a non-cyclic sample to its start.
    // Keep its complete read span inside the source; this removes the most
    // common single-sample click in granular playback.
    const float absoluteIncrement = fmaxf(0.0001f, fabsf(grain.increment));
    const int maximumSafeDuration = std::max(2, (int)(((float)bufferSize - 4.0f) / absoluteIncrement));
    grain.durationSamples = std::min(grain.durationSamples, maximumSafeDuration);
    const float sourceSpan = absoluteIncrement * (float)(grain.durationSamples - 1);
    auto wrapToSafeRange = [](float value, float minimum, float maximum) {
        const float range = maximum - minimum;
        if (range <= 0.0001f) return minimum;
        float wrapped = fmodf(value - minimum, range);
        if (wrapped < 0.0f) wrapped += range;
        return minimum + wrapped;
    };
    if (grain.increment >= 0.0f) {
        const float lastSafeStart = fmaxf(1.0f, (float)bufferSize - sourceSpan - 3.0f);
        grain.currentPosition = wrapToSafeRange(grain.currentPosition, 1.0f, lastSafeStart);
    } else {
        const float firstSafeStart = fminf((float)bufferSize - 2.0f, sourceSpan + 2.0f);
        grain.currentPosition = wrapToSafeRange(
            grain.currentPosition, firstSafeStart, (float)bufferSize - 2.0f);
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
}

// ── FX Zinciri ─────────────────────────────────────────────────────────
void AudioEngine::processFxStereo(float* outBuffer, int numFrames, int sampleRate) {
    float cutoffHz = 80.0f * powf(200.0f, mFilterCutoff.load());
    float filterAlpha = 1.0f - expf(-2.0f * (float)M_PI * cutoffHz / (float)sampleRate);
    int delayTimeSamples = (int)(sampleRate * mDelayTimeSec.load());
    delayTimeSamples = std::max(1, std::min(DELAY_BUFFER_SIZE - 1, delayTimeSamples));
    float delayFeedback = mDelayFeedback.load();
    float combFeedback = mReverbDecay.load();
    float chorusSpeed = mChorusRate.load();
    float chorusDepth = mChorusDepthSec.load();

    for (int i = 0; i < numFrames; ++i) {
        float sampleL = outBuffer[i * 2];
        float sampleR = outBuffer[i * 2 + 1];

        // Update Equal Power Crossfade Envelopes (approx 20ms transition at 44.1/48kHz)
        mFxChorusMix += ((mFxChorus.load() ? 1.0f : 0.0f) - mFxChorusMix) * 0.001f;
        mFxFilterMix += ((mFxFilter.load() ? 1.0f : 0.0f) - mFxFilterMix) * 0.001f;
        mFxDelayMix  += ((mFxDelay.load()  ? 1.0f : 0.0f) - mFxDelayMix)  * 0.001f;
        mFxReverbMix += ((mFxReverb.load() ? 1.0f : 0.0f) - mFxReverbMix) * 0.001f;
        const float chorusMix = mFxChorusMix * mChorusWet.load();
        const float filterMix = mFxFilterMix * mFilterWet.load();
        const float delayMix = mFxDelayMix * mDelayWet.load();
        const float reverbMix = mFxReverbMix * mReverbWet.load();

        // CHORUS
        if (chorusMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;
            
            mChorusLfoPhase += (2.0f * (float)M_PI * chorusSpeed) / sampleRate;
            if (mChorusLfoPhase > 2.0f * (float)M_PI) mChorusLfoPhase -= 2.0f * (float)M_PI;
            float lfoVal = (sinf(mChorusLfoPhase) + 1.0f) * 0.5f;
            int chorusDelaySamples = (int)(lfoVal * chorusDepth * sampleRate) + 10;
            int readPtr = mChorusWritePtr - chorusDelaySamples;
            if (readPtr < 0) readPtr += CHORUS_BUFFER_SIZE;
            float delayed = mChorusBuffer[readPtr];
            mChorusBuffer[mChorusWritePtr] = (sampleL + sampleR) * 0.5f;
            mChorusWritePtr = (mChorusWritePtr + 1) % CHORUS_BUFFER_SIZE;
            float wetL = (sampleL + delayed) * 0.7f;
            float wetR = (sampleR + delayed) * 0.7f;
            
            float dryCoef = cosf(chorusMix * (float)M_PI_2);
            float wetCoef = sinf(chorusMix * (float)M_PI_2);
            sampleL = dryL * dryCoef + wetL * wetCoef;
            sampleR = dryR * dryCoef + wetR * wetCoef;
        }

        // FILTER
        if (filterMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;
            mFilterY1L += filterAlpha * (sampleL - mFilterY1L);
            mFilterY1R += filterAlpha * (sampleR - mFilterY1R);
            float wetL = mFilterY1L; float wetR = mFilterY1R;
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
            float wetL = sampleL * 0.7f + delayedL * 0.5f;
            float wetR = sampleR * 0.7f + delayedR * 0.5f;
            float dryCoef = cosf(delayMix * (float)M_PI_2);
            float wetCoef = sinf(delayMix * (float)M_PI_2);
            sampleL = dryL * dryCoef + wetL * wetCoef;
            sampleR = dryR * dryCoef + wetR * wetCoef;
        }

        // REVERB
        if (reverbMix > 0.001f) {
            float dryL = sampleL; float dryR = sampleR;
            float c1 = mComb1Buffer[mComb1Ptr];
            mComb1Buffer[mComb1Ptr] = sampleL + c1 * combFeedback;
            mComb1Ptr = (mComb1Ptr + 1) % COMB1_SIZE;
            float c2 = mComb2Buffer[mComb2Ptr];
            mComb2Buffer[mComb2Ptr] = sampleR + c2 * combFeedback;
            mComb2Ptr = (mComb2Ptr + 1) % COMB2_SIZE;
            float wetL = sampleL * 0.7f + c1 * 0.3f;
            float wetR = sampleR * 0.7f + c2 * 0.3f;
            float dryCoef = cosf(reverbMix * (float)M_PI_2);
            float wetCoef = sinf(reverbMix * (float)M_PI_2);
            sampleL = dryL * dryCoef + wetL * wetCoef;
            sampleR = dryR * dryCoef + wetR * wetCoef;
        }

        outBuffer[i * 2]     = sampleL;
        outBuffer[i * 2 + 1] = sampleR;
    }
}

void AudioEngine::processMasterSafety(float* outBuffer, int numFrames) {
    constexpr float dcPole = 0.995f;
    constexpr float ceiling = 0.97f;
    for (int i = 0; i < numFrames; ++i) {
        const float inputL = outBuffer[i * 2];
        const float inputR = outBuffer[i * 2 + 1];
        const float dcL = inputL - mDcPrevInputL + dcPole * mDcPrevOutputL;
        const float dcR = inputR - mDcPrevInputR + dcPole * mDcPrevOutputR;
        mDcPrevInputL = inputL;
        mDcPrevInputR = inputR;
        mDcPrevOutputL = dcL;
        mDcPrevOutputR = dcR;
        const float peak = fmaxf(fabsf(dcL), fabsf(dcR));
        const float targetGain = peak > ceiling ? ceiling / peak : 1.0f;
        // Immediate peak protection, slow transparent release. Unlike a
        // permanently driven tanh stage this does not add audible distortion.
        if (targetGain < mLimiterGain) mLimiterGain = targetGain;
        else mLimiterGain += (targetGain - mLimiterGain) * 0.0005f;
        float safeL = std::isfinite(dcL) ? dcL * mLimiterGain : 0.0f;
        float safeR = std::isfinite(dcR) ? dcR * mLimiterGain : 0.0f;
        outBuffer[i * 2] = fmaxf(-ceiling, fminf(ceiling, safeL));
        outBuffer[i * 2 + 1] = fmaxf(-ceiling, fminf(ceiling, safeR));
    }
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
    float attackMs  = fmaxf(1.0f, mAttackMs.load());
    float releaseMs = fmaxf(1.0f, mReleaseMs.load());
    
    // Yüzde 63'üne (1 - 1/e) ulaşma süresi üzerinden zaman sabiti (tau) hesabı
    float attackCoef  = 1.0f - expf(-1.0f / (attackMs * 0.001f * sampleRate));
    float releaseCoef = 1.0f - expf(-1.0f / (releaseMs * 0.001f * sampleRate));

    // Density
    for (int i = 0; i < numFrames; ++i) {
        updateSmoothedParams();
        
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

                if (mLoopResetRequested.exchange(false)) {
                    mLoopPosition = (mStartPositionPct.load() / 100.0f) * (float)(bufferSize - 1);
                }
                
                float sample = readCircularHermite(bank, mLoopPosition);
                // A short smooth crossfade turns arbitrary files into
                // click-free loops even when their endpoints do not match.
                const int crossfadeFrames = std::min(bufferSize / 4, std::max(8, sampleRate / 200));
                const float crossfadeStart = (float)(bufferSize - crossfadeFrames);
                if (mLoopPosition >= crossfadeStart) {
                    float blend = (mLoopPosition - crossfadeStart) / (float)crossfadeFrames;
                    blend = blend * blend * (3.0f - 2.0f * blend);
                    const float startSample = readCircularHermite(bank, mLoopPosition - crossfadeStart);
                    sample = sample * (1.0f - blend) + startSample * blend;
                }
                
                const float pan01 = (mSmoothedPan + 1.0f) * 0.5f;
                outL += sample * cosf(pan01 * (float)M_PI_2);
                outR += sample * sinf(pan01 * (float)M_PI_2);
                
                float sourceRateRatio = (float)mBankSampleRates[0].load() / (float)sampleRate;
                float pitchMult = powf(2.0f, mSmoothedPitchSemitones / 12.0f) * sourceRateRatio;
                mLoopPosition += pitchMult;
                if (mLoopPosition >= bufferSize) {
                    // The first crossfade section has already been mixed into
                    // the tail, so resume after it instead of replaying it.
                    mLoopPosition = mLoopPosition - (float)bufferSize +
                                    (float)crossfadeFrames;
                }
            }
        } else {
            int totalPlayheads = std::max(1, std::min(4, mPlayheadsPerVoice.load()));
            int maxGrains = std::max(1, std::min(MAX_GRAINS, mMaxActiveGrains.load()));
            float lfoModulatedVal = mSmoothedWaveSpacing + lfoValue * mSmoothedLfoDepth * 100.0f;

            // ── Voice ve Playhead bazlı Grain Spawn ─────────────────────────────
            for (int lane = 0; lane < 4; ++lane) {
                if (!mVoiceLanes[lane].isEnabled.load()) continue;

                for (int p = 0; p < totalPlayheads; ++p) {
                    mGrainPhases[lane][p] += (double)mSmoothedDensityHz / (double)sampleRate;
                    if (mGrainPhases[lane][p] >= 1.0 && mActiveGrainCount < maxGrains) {
                        mGrainPhases[lane][p] -= floor(mGrainPhases[lane][p]);
                        for (int j = 0; j < MAX_GRAINS; ++j) {
                            if (!mGrains[j].isActive) {
                                spawnGrainForVoice(mGrains[j], lane, p, lfoModulatedVal);
                                if (mGrains[j].isActive) ++mActiveGrainCount;
                                break;
                            }
                        }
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

                const float sample = readCircularHermite(bank, mGrains[j].currentPosition);
                const float env = readWindow(mGrains[j]);

                // Voice'u bulmak için basit bir hack: mVoiceLanes ile grain.sampleIndex'i eşleştirebiliriz
                // Fakat grain doğduğu lane'i bilmiyor, o yüzden şimdilik Global Mix yapalım
                float grainL = sample * env * mGrains[j].panLeft * mGrains[j].voiceLevel;
                float grainR = sample * env * mGrains[j].panRight * mGrains[j].voiceLevel;

                outL += grainL;
                outR += grainR;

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
            // Changing the grain count used to rescale every active voice in a
            // single sample. Slew it to prevent those gain discontinuities.
            mSmoothedGrainNormalization +=
                (targetNormalization - mSmoothedGrainNormalization) * 0.0015f;
            outL *= mSmoothedGrainNormalization;
            outR *= mSmoothedGrainNormalization;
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
        processFxStereo(out, numFrames, sampleRate);
    }
    processMasterSafety(out, numFrames);
    publishVisualGrains();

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
