#ifndef AUDIO_ENGINE_H
#define AUDIO_ENGINE_H

#include <oboe/Oboe.h>
#include <vector>
#include <array>
#include <atomic>
#include <cstdlib>
#include <cmath>
#include <random>
#include <thread>
#include <string>
#include <mutex>
#include <condition_variable>
#include "RingBuffer.h"

// ── Voice Lane State ───────────────────────────────────────────────────────
struct VoiceLaneState {
    std::atomic<bool>  isEnabled{false};
    std::atomic<int>   sampleIndex{0}; // 0..63
    std::atomic<float> level{1.0f};
    std::atomic<float> pan{0.0f};
    std::atomic<float> pitch{0.0f};
    std::atomic<float> grainSpread{1.0f};
};

// ── Tek bir granül (tane) durumunu tutan yapı ──────────────────────────────
struct Grain {
    bool  isActive      = false;
    int   sampleIndex   = 0;      // Hangi banktan okunacak?
    float voiceLevel    = 1.0f;   // Sese ait level çarpanı
    float currentPosition = 0.0f; // Kaynak buffer'daki konumu (ondalıklı)
    float increment     = 1.0f;   // Playback hızı (pitch çarpanı × waveSpacing çarpanı)
    int   samplesPlayed = 0;      // Yaşam süresi sayacı
    int   durationSamples = 0;    // Toplam yaşam süresi (sample cinsinden)
    float panLeft       = 1.0f;   // Sol kanal genliği
    float panRight      = 1.0f;   // Sağ kanal genliği
    int   windowType    = 0;
};

// ── Ana ses motoru ─────────────────────────────────────────────────────────
class AudioEngine : public oboe::AudioStreamDataCallback,
                    public oboe::AudioStreamErrorCallback {
public:
    AudioEngine();
    ~AudioEngine();

    bool start();
    void stop();

    void loadBufferToBank(int slotIndex, const float* data, int length, int sampleRate);
    void setVoiceLane(int laneIndex, bool enabled, int sampleIndex, float level, float pan, float pitch, float grainSpread);

    // Parametre setter'ları (Kotlin tarafından çağrılır)
    void setGrainSize(float ms);
    void setPosition(float percent);
    void setStartPosition(float percent);
    void setMaxActiveGrains(int count);
    void setPitch(float semitones);
    void setDensity(float grainsPerSecond);
    void setRandomization(float amount);
    void setSpray(float amount);
    void setPan(float pan);           // ← Global Pan
    void setWaveSpacing(float pct);   // ← Wave playback hızı (-300..300, negatif=reverse)
    void setLfoDepth(float depth);    // ← LFO genliği (wave spacing'e uygulanır)
    void setLfoSpeed(float hz);       // ← LFO hızı (Hz)
    void setVolume(float vol);        // ← Master volume
    void setAttack(float ms);
    void setRelease(float ms);
    void setWaveguideResonance(float res);
    void setPlayheadsPerVoice(int count);
    void setLfoTarget(int target);
    void setGranularEnabled(bool enabled);
    void setFilterCutoff(float normalized);
    void setDelayTime(float seconds);
    void setDelayFeedback(float feedback);
    void setReverbDecay(float decay);
    void setChorusRate(float hz);
    void setChorusDepth(float seconds);
    void setRandomDistribution(int distribution);
    void setGrainWindow(int windowType);
    void setReverseProbability(float probability);
    void setStereoSpread(float spread);
    void setFxMix(int fxId, float mix);

    void setFxEnabled(int fxId, bool enabled);

    // Recording (Bounce to WAV)
    bool startRecording(const char* filePath);
    void stopRecording();
    int copyVisualGrains(float* output, int maxGrains) const;

    oboe::DataCallbackResult onAudioReady(
            oboe::AudioStream* audioStream,
            void* audioData,
            int32_t numFrames) override;
    void onErrorAfterClose(oboe::AudioStream* audioStream, oboe::Result error) override;

private:
    std::shared_ptr<oboe::AudioStream> mStream;
    std::mutex mStreamMutex;
    std::atomic<bool> mShouldRun{false};
    std::atomic<bool> mRestartPending{false};
    std::atomic<int> mOutputSampleRate{48000};
    static const int MAX_CALLBACK_FRAMES = 16384;
    std::vector<float> mMixBuffer;
    
    // 64 slotluk Sample Bank (Lock-Free Atomic Pointer Swap)
    std::atomic<std::vector<float>*> mAudioBanks[64];
    std::atomic<int> mBankSampleRates[64];

    // 4 adet Voice Lane (Oi-Grandad style)
    VoiceLaneState mVoiceLanes[4];

    // Granüler Havuz — 256 grain, önceden tahsis edilmiş (Object Pooling)
    static constexpr int MAX_GRAINS = 256;
    Grain mGrains[MAX_GRAINS];
    int   mGrainCounter = 0;  // Çift/tek panlama için sayaç
    int   mActiveGrainCount = 0;
    float mSmoothedGrainNormalization = 1.0f;

    // Grain windows are built once, off the real-time path. Table lookup
    // removes millions of sin/exp calls per second at high polyphony.
    static constexpr int WINDOW_TABLE_SIZE = 2048;
    std::array<std::array<float, WINDOW_TABLE_SIZE + 1>, 4> mWindowTables{};
    float readWindow(const Grain& grain) const;
    static float readCircularHermite(const std::vector<float>& bank, float position);
    void publishVisualGrains();
    std::atomic<float> mVisualGrainData[MAX_GRAINS * 3]{};
    std::atomic<int> mVisualGrainCount{0};

    // ── Atomik parametreler (UI thread → audio thread, lock-free) ──────────
    std::atomic<float> mGrainSizeMs{100.0f};
    std::atomic<float> mPositionPercent{0.0f};
    std::atomic<float> mStartPositionPct{0.0f}; // Static base spawn point
    std::atomic<int>   mMaxActiveGrains{16};    // Grain count limit
    std::atomic<float> mPitchSemitones{0.0f}; // Global Pitch
    std::atomic<float> mDensityHz{5.0f};
    std::atomic<float> mRandomAmount{0.0f};
    std::atomic<float> mSprayAmount{0.0f};
    std::atomic<float> mPan{0.0f};         // -1 (tam sol) .. 0 (center) .. +1 (tam sağ)
    std::atomic<float> mWaveSpacing{100.0f};// -300..300, 100 = normal, negatif = reverse
    std::atomic<bool>  mGranularEnabled{false}; // Default: Loop Mode (Vanilla)
    float mLoopPosition = 0.0f;
    std::atomic<bool> mLoopResetRequested{true};
    std::atomic<float> mLfoDepth{0.0f};    // 0..1 (wave spacing'in ne kadar modulanacağı)
    std::atomic<float> mLfoSpeed{0.5f};    // Hz
    std::atomic<float> mVolume{0.8f};
    std::atomic<float> mAttackMs{50.0f};
    std::atomic<float> mReleaseMs{50.0f};
    std::atomic<bool>  mIsPlaying{false};
    std::atomic<bool>  mIsStopping{false};

    // FX Atomik Toggles: 0=Filter, 1=Delay, 2=Reverb, 3=Chorus
    std::atomic<bool> mFxFilter{false};
    std::atomic<bool> mFxDelay{false};
    std::atomic<bool> mFxReverb{false};
    std::atomic<bool> mFxChorus{false};

    // FX Mix for Equal Power Crossfade / Safe Teardown
    float mFxFilterMix = 0.0f;
    float mFxDelayMix = 0.0f;
    float mFxReverbMix = 0.0f;
    float mFxChorusMix = 0.0f;
    std::atomic<float> mFilterCutoff{0.65f};
    std::atomic<float> mDelayTimeSec{0.30f};
    std::atomic<float> mDelayFeedback{0.45f};
    std::atomic<float> mReverbDecay{0.78f};
    std::atomic<float> mChorusRate{1.0f};
    std::atomic<float> mChorusDepthSec{0.005f};
    std::atomic<float> mFilterWet{1.0f};
    std::atomic<float> mDelayWet{0.35f};
    std::atomic<float> mReverbWet{0.30f};
    std::atomic<float> mChorusWet{0.30f};
    std::atomic<int> mRandomDistribution{1};
    std::atomic<int> mGrainWindow{0};
    std::atomic<float> mReverseProbability{0.0f};
    std::atomic<float> mStereoSpread{0.65f};

    // ── De-zippering: Smoothed Parameters ──────────────────────────────────
    float mSmoothedGrainSizeMs    = 100.0f;
    float mSmoothedPositionPct    = 0.0f;
    float mSmoothedPitchSemitones = 0.0f;
    float mSmoothedDensityHz      = 5.0f;
    float mSmoothedRandomAmount   = 0.0f;
    float mSmoothedSprayAmount    = 0.0f;
    float mSmoothedPan            = 0.0f;
    float mSmoothedWaveSpacing    = 100.0f;
    float mSmoothedLfoDepth       = 0.0f;
    float mSmoothedLfoSpeed       = 0.5f;
    float mSmoothedVolume         = 0.8f;
    float mMasterEnvelope         = 0.0f; // Analog tarzı exponential zarf değeri (0.0..1.0)
    
    // Preset geçişleri ve düğme hareketleri için per-sample slew limiter coefficient (yaklaşık 20ms)
    static constexpr float SMOOTH_COEFF = 0.001f;

    inline void updateSmoothedParams() {
        mSmoothedGrainSizeMs    += SMOOTH_COEFF * (mGrainSizeMs.load()    - mSmoothedGrainSizeMs);
        mSmoothedPositionPct    += SMOOTH_COEFF * (mPositionPercent.load() - mSmoothedPositionPct);
        mSmoothedPitchSemitones += SMOOTH_COEFF * (mPitchSemitones.load() - mSmoothedPitchSemitones);
        mSmoothedDensityHz      += SMOOTH_COEFF * (mDensityHz.load()      - mSmoothedDensityHz);
        mSmoothedRandomAmount   += SMOOTH_COEFF * (mRandomAmount.load()   - mSmoothedRandomAmount);
        mSmoothedSprayAmount    += SMOOTH_COEFF * (mSprayAmount.load()    - mSmoothedSprayAmount);
        mSmoothedPan            += SMOOTH_COEFF * (mPan.load()            - mSmoothedPan);
        mSmoothedWaveSpacing    += SMOOTH_COEFF * (mWaveSpacing.load()    - mSmoothedWaveSpacing);
        mSmoothedLfoDepth       += SMOOTH_COEFF * (mLfoDepth.load()       - mSmoothedLfoDepth);
        mSmoothedLfoSpeed       += SMOOTH_COEFF * (mLfoSpeed.load()       - mSmoothedLfoSpeed);
        mSmoothedVolume         += SMOOTH_COEFF * (mVolume.load()         - mSmoothedVolume);
    }

    // ── Gaussian Rastgele Sayı Üreteci (Box-Muller) ────────────────────────
    std::mt19937 mRng;
    std::uniform_real_distribution<float> mUniform{0.0f, 1.0f};

    float gaussianRandom() {
        float u1;
        do { u1 = mUniform(mRng); } while (u1 <= 1e-10f);
        float u2 = mUniform(mRng);
        return sqrtf(-2.0f * logf(u1)) * cosf(2.0f * (float)M_PI * u2);
    }

    // ── LFO Durumu ────────────────────────────────────────────────────────
    float mLfoPhase = 0.0f;  // 0..2π
    std::atomic<int> mLfoTarget{0}; // 0=WaveSpacing, 1=Pitch, 2=GrainSize, 3=Density

    // ── Waveguide Resonator ────────────────────────────────────────────────
    std::atomic<float> mWaveguideResonance{0.0f}; // 0 = off, 1 = max feedback
    static const int WAVEGUIDE_BUFFER_SIZE = 4096;
    std::vector<float> mWaveguideBuffers[4];
    int mWaveguidePtrs[4] = {0, 0, 0, 0};

    // ── Multi-Playhead Grain spawn yardımcısı ──────────────────────────────
    std::atomic<int> mPlayheadsPerVoice{4}; // 1..4
    double mGrainPhases[4][4] = {{0.0}};
    void spawnGrainForVoice(Grain& grain, int laneIndex, int playheadIndex, float lfoModulatedVal);

    // ── FX (DSP) Değişkenleri ──────────────────────────────────────────────
    float mFilterY1L = 0.0f;
    float mFilterY1R = 0.0f;

    static const int DELAY_BUFFER_SIZE = 88200;
    std::vector<float> mDelayBufferL;
    std::vector<float> mDelayBufferR;
    int mDelayWritePtr = 0;

    static const int COMB1_SIZE = 1557;
    static const int COMB2_SIZE = 1617;
    std::vector<float> mComb1Buffer;
    std::vector<float> mComb2Buffer;
    int mComb1Ptr = 0;
    int mComb2Ptr = 0;

    static const int CHORUS_BUFFER_SIZE = 4096;
    std::vector<float> mChorusBuffer;
    int   mChorusWritePtr = 0;
    float mChorusLfoPhase = 0.0f;

    void processFxStereo(float* outBuffer, int numFrames, int sampleRate);
    void processMasterSafety(float* outBuffer, int numFrames);
    float mDcPrevInputL = 0.0f;
    float mDcPrevInputR = 0.0f;
    float mDcPrevOutputL = 0.0f;
    float mDcPrevOutputR = 0.0f;
    float mLimiterGain = 1.0f;

    // ── Recording State ────────────────────────────────────────────────────
    std::atomic<bool> mIsRecording{false};
    std::unique_ptr<RingBuffer> mRecordRingBuffer;
    std::thread mRecordingThread;
    std::string mRecordFilePath;
    
    // Simple signal to stop recording thread immediately
    std::atomic<bool> mStopRecordingThread{false};
    std::atomic<uint64_t> mDroppedRecordingFrames{0};

    void recordingThreadLoop();
};

#endif // AUDIO_ENGINE_H
