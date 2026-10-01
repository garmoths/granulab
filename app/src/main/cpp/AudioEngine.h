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
#include "FxChain.h"

#include <cstdint>
#include <climits>

// ── Voice Lane State ───────────────────────────────────────────────────────
struct VoiceLaneState {
    std::atomic<bool>  isEnabled{false};
    std::atomic<int>   sampleIndex{0}; // 0..63
    std::atomic<float> level{1.0f};
    std::atomic<float> pan{0.0f};
    std::atomic<float> pitch{0.0f};
    std::atomic<float> grainSpread{1.0f};
    std::atomic<int>   sampleMin{0};
    std::atomic<int>   sampleMax{0};
    std::atomic<bool>  sampleRandomEnabled{false};
    std::atomic<bool>  sampleLocked{false};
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

    // Per-Grain Pitch Envelope
    // baseIncrement: pitch envelope'sız temel increment (spawn'da hesaplanır)
    // pitchEnvPhase: 1.0 → 0.0 exponential decay
    // pitchEnvDecay: per-sample decay katsayısı (0.999..1.0)
    // pitchEnvAmount: semitones cinsinden başlangıç pitch offset'i
    float baseIncrement   = 1.0f;
    float pitchEnvPhase   = 1.0f;
    float pitchEnvDecay   = 1.0f;
    float pitchEnvAmount  = 0.0f;

    // Voice Stealing: spawn timestamp for age-based priority
    uint32_t spawnTime = 0;

    // Visual metadata (for UI grain rendering)
    int laneIndex = 0;   // Which voice lane spawned this grain (0-3)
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
    void setVoiceLaneSamplePolicy(int laneIndex, int sampleMin, int sampleMax, bool randomEnabled, bool locked);

    // Parametre setter'ları (Kotlin tarafından çağrılır)
    void setGrainSize(float ms);
    void setPosition(float percent);
    void setStartPosition(float percent);
    void setEndPosition(float percent);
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
    void setCustomWindowPoint(int index, float x, float y);
    void setCustomWindowPointCount(int count);
    void setCustomWindowCurveType(int index, int curveType);
    void rebuildCustomWindowTable();  // Public: called from JNI after points are set
    void setReverseProbability(float probability);
    void setStereoSpread(float spread);
    void setFxMix(int fxId, float mix);

    void setFxEnabled(int fxId, bool enabled);

    // ── Modüler FX Zinciri (slot tabanlı, FL Studio tarzı) ────────────────────
    void setFxSlot(int slot, int type, bool enabled) { mFxChain.setSlot(slot, type, enabled); }
    void setFxSlotParam(int slot, int index, float value) { mFxChain.setParam(slot, index, value); }
    int  getOutputSampleRate() const { return mOutputSampleRate.load(); }

    // ── Parametrik EQ (3-band) + Filter rezonans + Reverb damping ─────────────
    void setEqLowFreq(float hz);
    void setEqLowGain(float db);
    void setEqMidFreq(float hz);
    void setEqMidGain(float db);
    void setEqMidQ(float q);
    void setEqHighFreq(float hz);
    void setEqHighGain(float db);
    void setEqWet(float mix);
    void setFilterResonance(float q);
    void setReverbDamping(float d);

    // ── Per-Grain Pitch Envelope ──────────────────────────────────────────────
    void setPitchEnvAmount(float semitones);  // 0..24 st
    void setPitchEnvDecayMs(float ms);        // 1..500 ms

    // Tempo-Synced Granulation
    void setBpm(float bpm);                   // 20..300 BPM
    void setTempoSyncEnabled(bool enabled);
    void setTempoSubdivision(int subdiv);     // 0=1/4, 1=1/8, 2=1/16, 3=1/32, 4=1/4T, 5=1/8T, 6=1/16T
    void setTempoHumanize(float amount);      // 0..1
    void setTempoSwing(float amount);         // 0..1

    // Grain Duration Jitter
    void setDurationJitter(float amount);     // 0..0.5

    // Professional Reverb Parameters
    void setReverbSize(float size);           // 0..1
    void setReverbPreDelay(float ms);         // 0..100
    void setReverbWidth(float width);         // 0..2

    // Recording (Bounce to WAV)
    bool startRecording(const char* filePath);
    void stopRecording();
    int copyVisualGrains(float* output, int maxGrains) const;
    int copyOutputAnalysis(float* output, int maxSamples) const;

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
    uint32_t mGlobalSampleClock = 0;  // Monotonically increasing per-sample counter
    std::atomic<bool> mVoiceStealingEnabled{true};

    // Grain windows are built once, off the real-time path. Table lookup
    // removes millions of sin/exp calls per second at high polyphony.
    // Tables 0..3: Hann, Gaussian, Triangle, Tukey. Table 4: Custom breakpoint envelope.
    static constexpr int WINDOW_TABLE_SIZE = 2048;
    static constexpr int NUM_WINDOW_TABLES = 5;
    static constexpr int MAX_CUSTOM_POINTS = 16;
    std::array<std::array<float, WINDOW_TABLE_SIZE + 1>, NUM_WINDOW_TABLES> mWindowTables{};
    // Custom window breakpoints: x,y pairs (0..1 range each), up to MAX_CUSTOM_POINTS
    // Curve types per segment: 0=Cosine, 1=Linear, 2=Exponential, 3=Logarithmic
    std::atomic<float> mCustomWindowX[MAX_CUSTOM_POINTS];
    std::atomic<float> mCustomWindowY[MAX_CUSTOM_POINTS];
    std::atomic<int>   mCustomWindowCurveType[MAX_CUSTOM_POINTS]; // per-segment curve
    std::atomic<int>   mCustomWindowPointCount{4};  // Default 4 points
    float readWindow(const Grain& grain) const;
    static float readCircularHermite(const std::vector<float>& bank, float position);
    void publishVisualGrains();
    std::atomic<float> mVisualGrainData[MAX_GRAINS * 7]{};
    std::atomic<int> mVisualGrainCount{0};
    static constexpr int ANALYSIS_FRAME_SIZE = 2048;
    std::array<std::atomic<float>, ANALYSIS_FRAME_SIZE> mOutputAnalysis{};
    std::atomic<int> mAnalysisWriteIndex{0};

    // ── Atomik parametreler (UI thread → audio thread, lock-free) ──────────
    std::atomic<float> mGrainSizeMs{100.0f};
    std::atomic<float> mPositionPercent{0.0f};
    std::atomic<float> mStartPositionPct{0.0f}; // Static base spawn point
    std::atomic<float> mEndPositionPct{100.0f}; // Exclusive playback-region end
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

    // FX Atomik Toggles: 0=Filter, 1=Delay, 2=Reverb, 3=Chorus, 4=EQ
    std::atomic<bool> mFxFilter{false};
    std::atomic<bool> mFxDelay{false};
    std::atomic<bool> mFxReverb{false};
    std::atomic<bool> mFxChorus{false};
    std::atomic<bool> mFxEq{false};

    // FX Mix for Equal Power Crossfade / Safe Teardown
    float mFxFilterMix = 0.0f;
    float mFxDelayMix = 0.0f;
    float mFxReverbMix = 0.0f;
    float mFxChorusMix = 0.0f;
    float mFxEqMix = 0.0f;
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

    // ── Parametrik EQ (3-band): Low Shelf / Mid Peaking / High Shelf ─────────
    // Frekanslar Hz, kazançlar dB (-15..+15). Katsayılar her blokta hesaplanır.
    std::atomic<float> mEqLowFreq{120.0f};
    std::atomic<float> mEqLowGain{0.0f};
    std::atomic<float> mEqMidFreq{1000.0f};
    std::atomic<float> mEqMidGain{0.0f};
    std::atomic<float> mEqMidQ{1.0f};
    std::atomic<float> mEqHighFreq{6000.0f};
    std::atomic<float> mEqHighGain{0.0f};
    std::atomic<float> mEqWet{1.0f};

    // Filter rezonansı (0..1 → Q 0.707..8) ve Reverb damping (0..1)
    std::atomic<float> mFilterReso{0.15f};
    std::atomic<float> mReverbDamping{0.35f};

    // Per-Grain Pitch Envelope atomik parametreler
    std::atomic<float> mPitchEnvAmount{0.0f};    // 0..24 semitones
    std::atomic<float> mPitchEnvDecayMs{50.0f};   // 1..500 ms

    // Tempo-Synced Granulation atomik parametreler
    std::atomic<float> mBpm{120.0f};              // 20..300 BPM
    std::atomic<bool>  mTempoSyncEnabled{false};
    std::atomic<int>   mTempoSubdivision{0};      // 0=1/4, 1=1/8, 2=1/16, 3=1/32, 4=1/4T, 5=1/8T, 6=1/16T
    double mBeatPhase = 0.0;                      // Beat accumulator (0..inf, wraps on integer part)
    std::atomic<float> mTempoHumanize{0.0f};      // 0..1 (0=grid-locked, 1=max jitter)
    std::atomic<float> mTempoSwing{0.0f};         // 0..1 (0=straight, 1=full triplet shuffle)
    int mSwingCounter = 0;                        // Alternates 0/1 for even/odd subdivisions
    int mPendingSpawnCountdown = 0;               // Samples until deferred spawn fires
    bool mPendingSpawnTriggered = false;          // Whether a deferred spawn is queued
    int mPendingBurstCount = 0;                   // Burst count for deferred spawn
    float mPendingLfoModVal = 0.0f;               // Stored LFO val for deferred spawn

    // Grain Duration Jitter (user-adjustable, replaces hardcoded 0.15)
    std::atomic<float> mDurationJitter{0.15f};    // 0..0.5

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
    
    // ── Anti-Aliasing (4-pole cascaded Butterworth LP, pitch-adaptive) ──────
    // Pitch shift sırasında Nyquist üstü frekansların fold-back yapmasını
    // önlemek için grain spawn'da ve loop modunda kullanılır.
    // Two cascaded 2-pole Butterworth biquads = 24dB/octave rolloff.
    // Stage 1 state
    float mAntiAliasY1L = 0.0f, mAntiAliasY2L = 0.0f;
    float mAntiAliasX1L = 0.0f, mAntiAliasX2L = 0.0f;
    float mAntiAliasY1R = 0.0f, mAntiAliasY2R = 0.0f;
    float mAntiAliasX1R = 0.0f, mAntiAliasX2R = 0.0f;
    // Stage 2 state (cascaded for 4th-order = 24dB/oct)
    float mAntiAlias2Y1L = 0.0f, mAntiAlias2Y2L = 0.0f;
    float mAntiAlias2X1L = 0.0f, mAntiAlias2X2L = 0.0f;
    float mAntiAlias2Y1R = 0.0f, mAntiAlias2Y2R = 0.0f;
    float mAntiAlias2X1R = 0.0f, mAntiAlias2X2R = 0.0f;
    // Shared coefficients (both stages use same cutoff)
    float mAntiAliasB0 = 1.0f, mAntiAliasB1 = 0.0f, mAntiAliasB2 = 0.0f;
    float mAntiAliasA1 = 0.0f, mAntiAliasA2 = 0.0f;
    float mAntiAliasCutoff = 20000.0f;  // Hz — pitch'e göre dinamik güncellenir
    bool  mAntiAliasBypass = true;  // true when pitch <= unity (no aliasing risk)
    void updateAntiAliasFilter(float pitchSemitones, int sampleRate);
    inline float applyAntiAliasL(float input) {
        if (mAntiAliasBypass) return input;
        // Stage 1
        float s1 = mAntiAliasB0 * input + mAntiAliasB1 * mAntiAliasX1L + mAntiAliasB2 * mAntiAliasX2L
                 - mAntiAliasA1 * mAntiAliasY1L - mAntiAliasA2 * mAntiAliasY2L;
        mAntiAliasX2L = mAntiAliasX1L; mAntiAliasX1L = input;
        mAntiAliasY2L = mAntiAliasY1L; mAntiAliasY1L = s1;
        // Stage 2 (cascaded)
        float s2 = mAntiAliasB0 * s1 + mAntiAliasB1 * mAntiAlias2X1L + mAntiAliasB2 * mAntiAlias2X2L
                 - mAntiAliasA1 * mAntiAlias2Y1L - mAntiAliasA2 * mAntiAlias2Y2L;
        mAntiAlias2X2L = mAntiAlias2X1L; mAntiAlias2X1L = s1;
        mAntiAlias2Y2L = mAntiAlias2Y1L; mAntiAlias2Y1L = s2;
        return s2;
    }
    inline float applyAntiAliasR(float input) {
        if (mAntiAliasBypass) return input;
        // Stage 1
        float s1 = mAntiAliasB0 * input + mAntiAliasB1 * mAntiAliasX1R + mAntiAliasB2 * mAntiAliasX2R
                 - mAntiAliasA1 * mAntiAliasY1R - mAntiAliasA2 * mAntiAliasY2R;
        mAntiAliasX2R = mAntiAliasX1R; mAntiAliasX1R = input;
        mAntiAliasY2R = mAntiAliasY1R; mAntiAliasY1R = s1;
        // Stage 2 (cascaded)
        float s2 = mAntiAliasB0 * s1 + mAntiAliasB1 * mAntiAlias2X1R + mAntiAliasB2 * mAntiAlias2X2R
                 - mAntiAliasA1 * mAntiAlias2Y1R - mAntiAliasA2 * mAntiAlias2Y2R;
        mAntiAlias2X2R = mAntiAlias2X1R; mAntiAlias2X1R = s1;
        mAntiAlias2Y2R = mAntiAlias2Y1R; mAntiAlias2Y1R = s2;
        return s2;
    }

    // Preset geçişleri ve düğme hareketleri için per-sample slew limiter coefficient
    // ~20ms at 48 kHz (tau = 1/coeff ≈ 1000 samples ≈ 20.8ms). Sample rate değişirse
    // updateSmoothedParams() içinde yeniden hesaplanır.
    static constexpr float SMOOTH_COEFF_BASE = 0.001f;

    inline void updateSmoothedParams(float sampleRate) {
        // SMOOTH_COEFF: 48 kHz referansında ~20ms zaman sabiti.
        // Farklı sample rate'lerde aynı zamanlama için ölçeklenir.
        const float coeff = SMOOTH_COEFF_BASE * (48000.0f / std::max(1.0f, (float)sampleRate));
        mSmoothedGrainSizeMs    += coeff * (mGrainSizeMs.load()    - mSmoothedGrainSizeMs);
        mSmoothedPositionPct    += coeff * (mPositionPercent.load() - mSmoothedPositionPct);
        mSmoothedPitchSemitones += coeff * (mPitchSemitones.load() - mSmoothedPitchSemitones);
        mSmoothedDensityHz      += coeff * (mDensityHz.load()      - mSmoothedDensityHz);
        mSmoothedRandomAmount   += coeff * (mRandomAmount.load()   - mSmoothedRandomAmount);
        mSmoothedSprayAmount    += coeff * (mSprayAmount.load()    - mSmoothedSprayAmount);
        mSmoothedPan            += coeff * (mPan.load()            - mSmoothedPan);
        mSmoothedWaveSpacing    += coeff * (mWaveSpacing.load()    - mSmoothedWaveSpacing);
        mSmoothedLfoDepth       += coeff * (mLfoDepth.load()       - mSmoothedLfoDepth);
        mSmoothedLfoSpeed       += coeff * (mLfoSpeed.load()       - mSmoothedLfoSpeed);
        mSmoothedVolume         += coeff * (mVolume.load()         - mSmoothedVolume);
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
    void spawnGrainForVoice(Grain& grain, int laneIndex, int playheadIndex, float lfoModulatedVal, int burstIndex = 0, int burstCount = 1);

    // ── Biquad yardımcıları (RBJ cookbook) ─────────────────────────────────
    struct BiquadCoeffs { float b0 = 1.f, b1 = 0.f, b2 = 0.f, a1 = 0.f, a2 = 0.f; };
    struct BiquadState {
        float x1 = 0.f, x2 = 0.f, y1 = 0.f, y2 = 0.f;
        inline float process(float in, const BiquadCoeffs& c) {
            const float out = c.b0 * in + c.b1 * x1 + c.b2 * x2 - c.a1 * y1 - c.a2 * y2;
            x2 = x1; x1 = in;
            y2 = y1; y1 = out;
            return out;
        }
    };
    static BiquadCoeffs calcLowShelf(float fs, float f0, float dbGain);
    static BiquadCoeffs calcPeaking(float fs, float f0, float dbGain, float q);
    static BiquadCoeffs calcHighShelf(float fs, float f0, float dbGain);
    static BiquadCoeffs calcLowPassQ(float fs, float f0, float q);

    // EQ biquad state (per kanal, per bant) — Direct Form I
    BiquadState mEqLowL, mEqLowR, mEqMidL, mEqMidR, mEqHighL, mEqHighR;

    // ── FX (DSP) Değişkenleri ──────────────────────────────────────────────
    float mFilterY1L = 0.0f;
    float mFilterY1R = 0.0f;
    // Rezonanslı filtre biquad state (one-pole yerine 2-pole LP)
    BiquadState mFilterBqL, mFilterBqR;

    // Delay buffer: 2 saniyelik maksimum gecikme (96kHz'e kadar destekli)
    // DELAY_BUFFER_SIZE artık start() sırasında gerçek sample rate'e göre hesaplanır.
    int DELAY_BUFFER_SIZE = 96000;  // Varsayılan: 48kHz × 2sn
    std::vector<float> mDelayBufferL;
    std::vector<float> mDelayBufferR;
    int mDelayWritePtr = 0;

    // Professional Reverb: 8 parallel combs (4L + 4R) + 2 series allpass diffusers
    // Sizes are coprime primes spread across 20-60ms for maximum decorrelation.
    static constexpr int NUM_REVERB_COMBS = 8;
    static constexpr int COMB_SIZES[8] = {
        1557, 1847, 2213, 2647,   // L channel combs (~32, 38, 46, 55 ms @ 48kHz)
        1693, 1993, 2371, 2791    // R channel combs (~35, 41, 49, 58 ms @ 48kHz)
    };
    static constexpr int ALLPASS1_SIZE = 347;
    static constexpr int ALLPASS2_SIZE = 113;

    std::vector<float> mCombBuffers[NUM_REVERB_COMBS];
    int mCombPtrs[NUM_REVERB_COMBS] = {};
    float mCombDampStates[NUM_REVERB_COMBS] = {};
    // Per-comb LFO phase for modulation (prevents metallic resonances)
    float mCombLfoPhases[NUM_REVERB_COMBS] = {};

    std::vector<float> mAllpass1Buffer, mAllpass2Buffer;
    int mAllpass1Ptr = 0, mAllpass2Ptr = 0;

    // Pre-delay buffer (max 100ms @ 96kHz)
    static constexpr int MAX_PREDELAY_SIZE = 9600;
    std::vector<float> mPreDelayL, mPreDelayR;
    int mPreDelayWritePtr = 0;

    // New reverb parameters
    std::atomic<float> mReverbSize{0.7f};      // 0..1 (scales comb lengths)
    std::atomic<float> mReverbPreDelay{0.0f};  // 0..100 ms
    std::atomic<float> mReverbWidth{1.0f};     // 0..2 (0=mono, 1=normal, 2=wide)

    static const int CHORUS_BUFFER_SIZE = 4096;
    std::vector<float> mChorusBuffer;
    int   mChorusWritePtr = 0;
    float mChorusLfoPhase = 0.0f;

    void processFxStereo(float* outBuffer, int numFrames, int sampleRate);
    void processMasterSafety(float* outBuffer, int numFrames);
    fxchain::FxChain mFxChain;   // Slot tabanlı modüler efekt zinciri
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
