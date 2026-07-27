#ifndef FX_CHAIN_H
#define FX_CHAIN_H

// ── Modüler FX Zinciri ──────────────────────────────────────────────────────
// FL Studio tarzı slot tabanlı efekt rafı: 32 slot, her slota 36 efekt
// tipinden herhangi biri atanabilir (aynı tip birden fazla kez eklenebilir).
// Kontrol verisi (tip/enabled/param) UI thread'inden atomiklerle gelir;
// DSP durumu yalnızca audio thread'inde okunur/yazılır (lock-free).
// Slot buffer'ları tembel tahsis edilir: yalnızca kullanılan slot bellek tutar.

#include <vector>
#include <array>
#include <atomic>
#include <cmath>
#include <cstring>
#include <algorithm>

namespace fxchain {

static constexpr int MAX_SLOTS  = 32;
static constexpr int MAX_PARAMS = 8;

// Kotlin FxType enum'u ile birebir aynı sırada olmalı (ordinal eşleşmesi).
enum FxTypeId {
    FX_PARAM_EQ = 0, FX_LOWPASS, FX_HIGHPASS, FX_BANDPASS, FX_NOTCH,
    FX_TILT_EQ, FX_COMB_FILTER, FX_AUTO_WAH, FX_FORMANT,
    FX_DELAY, FX_PING_PONG, FX_REVERB, FX_GATED_REVERB,
    FX_CHORUS, FX_FLANGER, FX_PHASER, FX_VIBRATO, FX_TREMOLO,
    FX_AUTO_PAN, FX_RING_MOD,
    FX_OVERDRIVE, FX_DISTORTION, FX_FUZZ, FX_SATURATOR,
    FX_BITCRUSH, FX_DECIMATOR, FX_WAVEFOLDER, FX_EXCITER, FX_LOFI,
    FX_COMPRESSOR, FX_LIMITER, FX_GATE, FX_TRANCE_GATE,
    FX_STEREO_WIDTH, FX_HAAS, FX_GAIN_PAN,
    FX_TYPE_COUNT
};

// ── Biquad yardımcıları (RBJ cookbook, a0'a normalize) ─────────────────────
struct BqCoeffs { float b0 = 1.f, b1 = 0.f, b2 = 0.f, a1 = 0.f, a2 = 0.f; };
struct BqState {
    float x1 = 0.f, x2 = 0.f, y1 = 0.f, y2 = 0.f;
    inline float process(float in, const BqCoeffs& c) {
        const float out = c.b0 * in + c.b1 * x1 + c.b2 * x2 - c.a1 * y1 - c.a2 * y2;
        x2 = x1; x1 = in;
        y2 = y1; y1 = out;
        return out;
    }
    inline void reset() { x1 = x2 = y1 = y2 = 0.f; }
};

inline float clampHz(float fs, float f) { return fmaxf(10.0f, fminf(fs * 0.49f, f)); }

inline BqCoeffs bqLowPass(float fs, float f0, float q) {
    BqCoeffs c;
    const float w0 = 2.f * (float)M_PI * clampHz(fs, f0) / fs;
    const float cw = cosf(w0), alpha = sinf(w0) / (2.f * fmaxf(0.1f, q));
    const float a0 = 1.f + alpha;
    c.b0 = ((1.f - cw) * .5f) / a0; c.b1 = (1.f - cw) / a0; c.b2 = c.b0;
    c.a1 = (-2.f * cw) / a0; c.a2 = (1.f - alpha) / a0;
    return c;
}
inline BqCoeffs bqHighPass(float fs, float f0, float q) {
    BqCoeffs c;
    const float w0 = 2.f * (float)M_PI * clampHz(fs, f0) / fs;
    const float cw = cosf(w0), alpha = sinf(w0) / (2.f * fmaxf(0.1f, q));
    const float a0 = 1.f + alpha;
    c.b0 = ((1.f + cw) * .5f) / a0; c.b1 = -(1.f + cw) / a0; c.b2 = c.b0;
    c.a1 = (-2.f * cw) / a0; c.a2 = (1.f - alpha) / a0;
    return c;
}
inline BqCoeffs bqBandPass(float fs, float f0, float q) {
    BqCoeffs c; // constant 0dB peak gain
    const float w0 = 2.f * (float)M_PI * clampHz(fs, f0) / fs;
    const float cw = cosf(w0), alpha = sinf(w0) / (2.f * fmaxf(0.1f, q));
    const float a0 = 1.f + alpha;
    c.b0 = alpha / a0; c.b1 = 0.f; c.b2 = -alpha / a0;
    c.a1 = (-2.f * cw) / a0; c.a2 = (1.f - alpha) / a0;
    return c;
}
inline BqCoeffs bqNotch(float fs, float f0, float q) {
    BqCoeffs c;
    const float w0 = 2.f * (float)M_PI * clampHz(fs, f0) / fs;
    const float cw = cosf(w0), alpha = sinf(w0) / (2.f * fmaxf(0.1f, q));
    const float a0 = 1.f + alpha;
    c.b0 = 1.f / a0; c.b1 = (-2.f * cw) / a0; c.b2 = 1.f / a0;
    c.a1 = (-2.f * cw) / a0; c.a2 = (1.f - alpha) / a0;
    return c;
}
inline BqCoeffs bqLowShelf(float fs, float f0, float dbGain) {
    BqCoeffs c;
    const float A = powf(10.f, dbGain / 40.f);
    const float w0 = 2.f * (float)M_PI * clampHz(fs, f0) / fs;
    const float cw = cosf(w0), sw = sinf(w0);
    const float alpha = sw / 2.f * 1.4142135f;
    const float k = 2.f * sqrtf(A) * alpha;
    const float a0 = (A + 1.f) + (A - 1.f) * cw + k;
    c.b0 = A * ((A + 1.f) - (A - 1.f) * cw + k) / a0;
    c.b1 = 2.f * A * ((A - 1.f) - (A + 1.f) * cw) / a0;
    c.b2 = A * ((A + 1.f) - (A - 1.f) * cw - k) / a0;
    c.a1 = -2.f * ((A - 1.f) + (A + 1.f) * cw) / a0;
    c.a2 = ((A + 1.f) + (A - 1.f) * cw - k) / a0;
    return c;
}
inline BqCoeffs bqHighShelf(float fs, float f0, float dbGain) {
    BqCoeffs c;
    const float A = powf(10.f, dbGain / 40.f);
    const float w0 = 2.f * (float)M_PI * clampHz(fs, f0) / fs;
    const float cw = cosf(w0), sw = sinf(w0);
    const float alpha = sw / 2.f * 1.4142135f;
    const float k = 2.f * sqrtf(A) * alpha;
    const float a0 = (A + 1.f) - (A - 1.f) * cw + k;
    c.b0 = A * ((A + 1.f) + (A - 1.f) * cw + k) / a0;
    c.b1 = -2.f * A * ((A - 1.f) + (A + 1.f) * cw) / a0;
    c.b2 = A * ((A + 1.f) + (A - 1.f) * cw - k) / a0;
    c.a1 = 2.f * ((A - 1.f) - (A + 1.f) * cw) / a0;
    c.a2 = ((A + 1.f) - (A - 1.f) * cw - k) / a0;
    return c;
}
inline BqCoeffs bqPeaking(float fs, float f0, float dbGain, float q) {
    BqCoeffs c;
    const float A = powf(10.f, dbGain / 40.f);
    const float w0 = 2.f * (float)M_PI * clampHz(fs, f0) / fs;
    const float cw = cosf(w0), alpha = sinf(w0) / (2.f * fmaxf(0.1f, q));
    const float a0 = 1.f + alpha / A;
    c.b0 = (1.f + alpha * A) / a0; c.b1 = (-2.f * cw) / a0; c.b2 = (1.f - alpha * A) / a0;
    c.a1 = (-2.f * cw) / a0; c.a2 = (1.f - alpha / A) / a0;
    return c;
}

inline float dbToLin(float db) { return powf(10.f, db / 20.f); }
inline float envCoeff(float ms, float fs) {
    return 1.f - expf(-1.f / fmaxf(1.f, ms * 0.001f * fs));
}

// ── Slot kontrolü (UI thread yazar, audio thread okur) ─────────────────────
struct SlotControl {
    std::atomic<int>   type{-1};       // -1 = boş slot
    std::atomic<bool>  enabled{false};
    std::atomic<float> params[MAX_PARAMS]{};
};

// ── Slot DSP durumu (yalnızca audio thread) ────────────────────────────────
struct SlotDsp {
    int   lastType = -1;
    float onMix    = 0.f;              // enable/bypass crossfade zarfı

    BqCoeffs c0, c1, c2;
    BqState  b[6];

    std::vector<float> dL, dR;         // genel amaçlı gecikme hatları (2 sn)
    int dPtr = 0;

    // Reverb: 8 paralel comb + 2 seri allpass + predelay (dL/dR predelay olur)
    std::vector<float> combs[8];
    int   combPtr[8]  = {};
    float combDamp[8] = {};
    float combLfo[8]  = {};
    std::vector<float> ap1, ap2;
    int ap1Ptr = 0, ap2Ptr = 0;

    float lfo = 0.f;                   // birincil LFO fazı (0..1)
    float env = 0.f, env2 = 0.f;       // zarf takipçileri / gate durumu
    float grDb = 0.f;                  // kompresör gain reduction (dB, smooth)
    float holdL = 0.f, holdR = 0.f;    // decimator sample&hold
    int   holdCount = 0;
    float ph[16] = {};                 // phaser allpass durumları vb.
    float svf[8] = {};                 // SVF durumları (lp/bp, L/R)

    void resetState() {
        for (auto& s : b) s.reset();
        std::fill(dL.begin(), dL.end(), 0.f);
        std::fill(dR.begin(), dR.end(), 0.f);
        dPtr = 0;
        for (int c = 0; c < 8; ++c) {
            std::fill(combs[c].begin(), combs[c].end(), 0.f);
            combPtr[c] = 0; combDamp[c] = 0.f; combLfo[c] = 0.f;
        }
        std::fill(ap1.begin(), ap1.end(), 0.f);
        std::fill(ap2.begin(), ap2.end(), 0.f);
        ap1Ptr = ap2Ptr = 0;
        lfo = 0.f; env = env2 = 0.f; grDb = 0.f;
        holdL = holdR = 0.f; holdCount = 0;
        memset(ph, 0, sizeof(ph));
        memset(svf, 0, sizeof(svf));
    }
};

class FxChain {
public:
    void prepare(int sampleRate) {
        if (sampleRate == mSampleRate && mPrepared) return;
        mSampleRate = sampleRate;
        for (int slot = 0; slot < MAX_SLOTS; ++slot) {
            SlotDsp& dsp = mDsp[slot];
            // Sample rate değişmiş olabilir: eski buffer'ları bırak, kullanılan
            // slotlar yeni oranla yeniden tahsis edilir (boş slotlar bellek tutmaz).
            std::vector<float>().swap(dsp.dL);
            std::vector<float>().swap(dsp.dR);
            for (int c = 0; c < 8; ++c) std::vector<float>().swap(dsp.combs[c]);
            std::vector<float>().swap(dsp.ap1);
            std::vector<float>().swap(dsp.ap2);
            if (mCtrl[slot].type.load() >= 0) allocSlotBuffers(dsp);
            dsp.resetState();
            dsp.lastType = -1;
        }
        mPrepared = true;
    }

    void setSlot(int slot, int type, bool enabled) {
        if (slot < 0 || slot >= MAX_SLOTS) return;
        const int newType = (type >= 0 && type < FX_TYPE_COUNT) ? type : -1;
        // Tembel tahsis UI thread'inde yapılır: audio thread type -1 iken bu
        // slotun DSP durumuna hiç dokunmadığı için yarış oluşmaz (store publish eder).
        if (newType >= 0 && mPrepared && mDsp[slot].dL.empty()) allocSlotBuffers(mDsp[slot]);
        mCtrl[slot].type.store(newType);
        mCtrl[slot].enabled.store(enabled);
    }

    void setParam(int slot, int index, float value) {
        if (slot < 0 || slot >= MAX_SLOTS || index < 0 || index >= MAX_PARAMS) return;
        mCtrl[slot].params[index].store(value);
    }

    // Legacy makro/MIDI köprüleri: zincirdeki ilk uygun efekt hedeflenir.
    void legacyFilterCutoff(float normalized) {
        const float hz = 80.f * powf(200.f, fmaxf(0.f, fminf(1.f, normalized)));
        setFirstOfType(FX_LOWPASS, 0, hz);
    }
    void legacyDelayMix(float mix)  { setFirstOfType(FX_DELAY, 2, mix); }
    void legacyReverbMix(float mix) { setFirstOfType(FX_REVERB, 5, mix); }

    void process(float* buffer, int numFrames, int sampleRate) {
        if (!mPrepared || sampleRate != mSampleRate) return;
        for (int slot = 0; slot < MAX_SLOTS; ++slot) {
            const int type = mCtrl[slot].type.load();
            SlotDsp& dsp = mDsp[slot];
            if (type != dsp.lastType) {
                dsp.resetState();
                dsp.lastType = type;
                dsp.onMix = 0.f;
            }
            if (type < 0) continue;
            // Buffer'lar henüz tahsis edilmediyse (prepare öncesi setSlot) atla:
            // dSize=0 ile mod alma sıfıra bölme olurdu.
            if (dsp.dL.empty()) continue;
            const bool enabled = mCtrl[slot].enabled.load();
            if (!enabled && dsp.onMix < 0.0005f) { dsp.onMix = 0.f; continue; }
            processSlot(dsp, mCtrl[slot], type, enabled, buffer, numFrames, (float)sampleRate);
        }
    }

private:
    SlotControl mCtrl[MAX_SLOTS];
    SlotDsp     mDsp[MAX_SLOTS];
    int  mSampleRate = 0;
    bool mPrepared = false;

    // Bir slotun gecikme/reverb buffer'larını mevcut sample rate ile tahsis eder.
    // Yalnızca UI thread'inden (setSlot/prepare) çağrılır; audio thread bu slota
    // ancak tip atomiği yayınlandıktan sonra dokunur.
    void allocSlotBuffers(SlotDsp& dsp) {
        const float scale = (float)mSampleRate / 48000.f;
        static const int COMB_SIZES[8] = {1557, 1847, 2213, 2647, 1693, 1993, 2371, 2791};
        dsp.dL.assign((size_t)mSampleRate * 2, 0.f);
        dsp.dR.assign((size_t)mSampleRate * 2, 0.f);
        for (int c = 0; c < 8; ++c)
            dsp.combs[c].assign((size_t)fmaxf(8.f, COMB_SIZES[c] * scale), 0.f);
        dsp.ap1.assign((size_t)fmaxf(8.f, 347.f * scale), 0.f);
        dsp.ap2.assign((size_t)fmaxf(8.f, 113.f * scale), 0.f);
    }

    void setFirstOfType(int type, int paramIndex, float value) {
        for (int slot = 0; slot < MAX_SLOTS; ++slot) {
            if (mCtrl[slot].type.load() == type) { setParam(slot, paramIndex, value); return; }
        }
    }

    // Efekt tamamen ıslak (l,r) üretir; onMix zarfı dry ile çapraz geçiş yapar.
    void processSlot(SlotDsp& d, SlotControl& ctrl, int type, bool enabled,
                     float* buf, int numFrames, float fs) {
        float p[MAX_PARAMS];
        for (int i = 0; i < MAX_PARAMS; ++i) p[i] = ctrl.params[i].load();
        const float onTarget = enabled ? 1.f : 0.f;
        const float onCoeff  = 0.001f * (48000.f / fs);
        const int   dSize    = (int)d.dL.size();

        switch (type) {
        // ── EQ & FİLTRE ─────────────────────────────────────────────────
        case FX_PARAM_EQ: {
            // p: lowFreq, lowGain, midFreq, midGain, midQ, highFreq, highGain, mix
            d.c0 = bqLowShelf(fs, p[0], p[1]);
            d.c1 = bqPeaking(fs, p[2], p[3], p[4]);
            d.c2 = bqHighShelf(fs, p[5], p[6]);
            const float mix = p[7];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl = d.b[4].process(d.b[2].process(d.b[0].process(l, d.c0), d.c1), d.c2);
                float wr = d.b[5].process(d.b[3].process(d.b[1].process(r, d.c0), d.c1), d.c2);
                wl = l + (wl - l) * mix; wr = r + (wr - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_LOWPASS: case FX_HIGHPASS: case FX_BANDPASS: case FX_NOTCH: {
            // p: freq(Hz), reso/q, mix
            const float q = (type == FX_LOWPASS || type == FX_HIGHPASS)
                          ? 0.707f + fmaxf(0.f, fminf(1.f, p[1])) * 7.293f
                          : fmaxf(0.3f, p[1]);
            switch (type) {
                case FX_LOWPASS:  d.c0 = bqLowPass(fs, p[0], q);  break;
                case FX_HIGHPASS: d.c0 = bqHighPass(fs, p[0], q); break;
                case FX_BANDPASS: d.c0 = bqBandPass(fs, p[0], q); break;
                default:          d.c0 = bqNotch(fs, p[0], q);    break;
            }
            stereoBiquadMix(d, buf, numFrames, p[2], onTarget, onCoeff);
            break;
        }
        case FX_TILT_EQ: {
            // p: center(Hz), tilt(dB), mix — düşükleri kısıp yüksekleri açar (veya tersi)
            d.c0 = bqLowShelf(fs, p[0], -p[1]);
            d.c1 = bqHighShelf(fs, p[0], p[1]);
            const float mix = p[2];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl = d.b[2].process(d.b[0].process(l, d.c0), d.c1);
                float wr = d.b[3].process(d.b[1].process(r, d.c0), d.c1);
                wl = l + (wl - l) * mix; wr = r + (wr - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_COMB_FILTER: {
            // p: freq(Hz), feedback, mix
            const int combLen = std::max(2, std::min(dSize - 1, (int)(fs / fmaxf(25.f, p[0]))));
            const float fb = fminf(0.95f, p[1]), mix = p[2];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                int rp = d.dPtr - combLen; if (rp < 0) rp += dSize;
                float tl = d.dL[rp], tr = d.dR[rp];
                d.dL[d.dPtr] = l + tl * fb;
                d.dR[d.dPtr] = r + tr * fb;
                d.dPtr = (d.dPtr + 1) % dSize;
                float wl = l + (tl - l) * mix, wr = r + (tr - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_AUTO_WAH: {
            // p: sens, base(Hz), range(Hz), reso, mix — SVF bandpass, zarf sürer
            const float sens = p[0], base = p[1], range = p[2];
            const float res = 1.f - fmaxf(0.f, fminf(0.95f, p[3])) * 0.9f; // SVF q damping
            const float mix = p[4];
            const float atk = envCoeff(5.f, fs), rel = envCoeff(120.f, fs);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                const float mag = fmaxf(fabsf(l), fabsf(r));
                d.env += (mag > d.env ? atk : rel) * (mag - d.env);
                const float fc = fminf(fs * 0.16f, base + d.env * sens * range * 4.f);
                const float f = 2.f * sinf((float)M_PI * fc / fs);
                // L kanal SVF
                d.svf[0] += f * d.svf[1];
                float hpL = l - d.svf[0] - res * d.svf[1];
                d.svf[1] += f * hpL;
                // R kanal SVF
                d.svf[2] += f * d.svf[3];
                float hpR = r - d.svf[2] - res * d.svf[3];
                d.svf[3] += f * hpR;
                float wl = l + (d.svf[1] - l) * mix, wr = r + (d.svf[3] - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_FORMANT: {
            // p: vowel(0..4 A-E-I-O-U morph), reso, mix — 3 paralel bandpass
            static const float F1[5] = {800, 400, 350, 450, 325};
            static const float F2[5] = {1150, 1600, 1700, 800, 700};
            static const float F3[5] = {2900, 2700, 2700, 2830, 2700};
            const float v = fmaxf(0.f, fminf(4.f, p[0]));
            const int vi = std::min(3, (int)v);
            const float vf = v - (float)vi;
            const float q = 4.f + fmaxf(0.f, fminf(1.f, p[1])) * 8.f;
            const float mix = p[2];
            d.c0 = bqBandPass(fs, F1[vi] + (F1[vi + 1] - F1[vi]) * vf, q);
            d.c1 = bqBandPass(fs, F2[vi] + (F2[vi + 1] - F2[vi]) * vf, q);
            d.c2 = bqBandPass(fs, F3[vi] + (F3[vi + 1] - F3[vi]) * vf, q * 1.2f);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl = d.b[0].process(l, d.c0) + d.b[2].process(l, d.c1) * 0.8f + d.b[4].process(l, d.c2) * 0.4f;
                float wr = d.b[1].process(r, d.c0) + d.b[3].process(r, d.c1) * 0.8f + d.b[5].process(r, d.c2) * 0.4f;
                wl = l + (wl * 1.4f - l) * mix; wr = r + (wr * 1.4f - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }

        // ── ZAMAN TABANLI ───────────────────────────────────────────────
        case FX_DELAY: {
            // p: time(ms), feedback, mix
            const int dt = std::max(1, std::min(dSize - 1, (int)(p[0] * 0.001f * fs)));
            const float fb = fminf(0.95f, p[1]), mix = p[2];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                int rp = d.dPtr - dt; if (rp < 0) rp += dSize;
                float tl = d.dL[rp], tr = d.dR[rp];
                d.dL[d.dPtr] = l + tl * fb;
                d.dR[d.dPtr] = r + tr * fb;
                d.dPtr = (d.dPtr + 1) % dSize;
                float wl = l + (tl - l) * mix, wr = r + (tr - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_PING_PONG: {
            // p: time(ms), feedback, width, mix — L↔R çapraz beslemeli eko
            const int dt = std::max(1, std::min(dSize - 1, (int)(p[0] * 0.001f * fs)));
            const float fb = fminf(0.95f, p[1]), width = p[2], mix = p[3];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                int rp = d.dPtr - dt; if (rp < 0) rp += dSize;
                float tl = d.dL[rp], tr = d.dR[rp];
                const float mono = (l + r) * 0.5f;
                d.dL[d.dPtr] = mono + tr * fb;   // çapraz besleme
                d.dR[d.dPtr] = tl * fb;
                d.dPtr = (d.dPtr + 1) % dSize;
                // width: 0 = mono eko, 1 = tam ping-pong
                const float mid = (tl + tr) * 0.5f;
                float el = mid + (tl - mid) * width;
                float er = mid + (tr - mid) * width;
                float wl = l + (el - l) * mix, wr = r + (er - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_REVERB: case FX_GATED_REVERB: {
            // REVERB p: decay, damping, size, predelay(ms), width, mix
            // GATED  p: decay, damping, hold(ms), mix
            const bool gated = type == FX_GATED_REVERB;
            const float decay = fminf(0.95f, p[0]);
            const float damp  = fmaxf(0.f, fminf(1.f, p[1]));
            const float size  = gated ? 0.85f : fmaxf(0.f, fminf(1.f, p[2]));
            const int preDelay = gated ? 0
                : std::max(0, std::min(dSize - 1, (int)(p[3] * 0.001f * fs)));
            const float width = gated ? 1.f : p[4];
            const float mix   = gated ? p[3] : p[5];
            const int holdSamples = gated ? std::max(1, (int)(p[2] * 0.001f * fs)) : 0;
            const float gateRel = envCoeff(15.f, fs);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                // Predelay (dL/dR hatları burada predelay olarak kullanılır)
                float pdL = l, pdR = r;
                if (preDelay > 0) {
                    d.dL[d.dPtr] = l; d.dR[d.dPtr] = r;
                    int rp = d.dPtr - preDelay; if (rp < 0) rp += dSize;
                    pdL = d.dL[rp]; pdR = d.dR[rp];
                    d.dPtr = (d.dPtr + 1) % dSize;
                }
                float sumL = 0.f, sumR = 0.f;
                for (int c = 0; c < 8; ++c) {
                    const int combSize = (int)d.combs[c].size();
                    const int effSize = std::max(combSize / 10, (int)(combSize * size));
                    d.combLfo[c] += (0.5f + (float)c * 0.14f) / fs;
                    if (d.combLfo[c] > 1.f) d.combLfo[c] -= 1.f;
                    const int lfoOff = (int)(sinf(d.combLfo[c] * 2.f * (float)M_PI) * 2.f);
                    int rp = d.combPtr[c] - effSize + lfoOff;
                    while (rp < 0) rp += combSize;
                    rp %= combSize;
                    const float combOut = d.combs[c][rp];
                    d.combDamp[c] = combOut * (1.f - damp) + d.combDamp[c] * damp;
                    d.combs[c][d.combPtr[c]] = ((c < 4) ? pdL : pdR) + d.combDamp[c] * decay;
                    d.combPtr[c] = (d.combPtr[c] + 1) % combSize;
                    if (c < 4) sumL += combOut; else sumR += combOut;
                }
                sumL *= 0.25f; sumR *= 0.25f;
                const float mid = (sumL + sumR) * 0.5f, side = (sumL - sumR) * 0.5f;
                float outL = mid + side * width, outR = mid - side * width;
                // 2 seri allpass difüzör
                constexpr float apG = 0.5f;
                const int ap1Size = (int)d.ap1.size(), ap2Size = (int)d.ap2.size();
                const float ap1In = (outL + outR) * 0.5f;
                const float ap1Buf = d.ap1[d.ap1Ptr];
                const float ap1Out = ap1Buf - apG * ap1In;
                d.ap1[d.ap1Ptr] = ap1In + apG * ap1Buf;
                d.ap1Ptr = (d.ap1Ptr + 1) % ap1Size;
                const float ap2Buf = d.ap2[d.ap2Ptr];
                const float ap2Out = ap2Buf - apG * ap1Out;
                d.ap2[d.ap2Ptr] = ap1Out + apG * ap2Buf;
                d.ap2Ptr = (d.ap2Ptr + 1) % ap2Size;
                float wetL = outL + (ap2Out - outL) * 0.3f;
                float wetR = outR + (ap2Out - outR) * 0.3f;
                if (gated) {
                    // Kuru sinyal eşiği aşınca gate açılır, hold süresi sonunda kapanır
                    const float magIn = fmaxf(fabsf(l), fabsf(r));
                    if (magIn > 0.02f) d.holdCount = holdSamples;
                    float target = d.holdCount > 0 ? 1.f : 0.f;
                    if (d.holdCount > 0) d.holdCount--;
                    d.env2 += (target - d.env2) * (target > d.env2 ? 0.05f : gateRel);
                    wetL *= d.env2; wetR *= d.env2;
                }
                const float dryC = cosf(mix * (float)M_PI_2), wetC = sinf(mix * (float)M_PI_2);
                float wl = l * dryC + wetL * wetC, wr = r * dryC + wetR * wetC;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }

        // ── MODÜLASYON ──────────────────────────────────────────────────
        case FX_CHORUS: case FX_FLANGER: case FX_VIBRATO: {
            // CHORUS p: rate(Hz), depth(ms), mix | FLANGER p: rate, depth, feedback, mix
            // VIBRATO p: rate, depth(ms) — %100 ıslak
            const float rate = p[0];
            const float depthSamples = p[1] * 0.001f * fs;
            const float fb  = type == FX_FLANGER ? fminf(0.9f, p[2]) : 0.f;
            const float mix = type == FX_CHORUS ? p[2] : (type == FX_FLANGER ? p[3] : 1.f);
            const float baseDelay = type == FX_FLANGER ? 2.f * 0.001f * fs : 10.f * 0.001f * fs;
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                d.lfo += rate / fs;
                if (d.lfo > 1.f) d.lfo -= 1.f;
                const float lfoL = (sinf(d.lfo * 2.f * (float)M_PI) + 1.f) * 0.5f;
                const float lfoR = (sinf(d.lfo * 2.f * (float)M_PI + (float)M_PI_2) + 1.f) * 0.5f;
                const float delL = baseDelay + lfoL * depthSamples;
                const float delR = baseDelay + lfoR * depthSamples;
                // Kesirli okuma (lineer interpolasyon)
                auto readFrac = [&](std::vector<float>& line, float delaySm) {
                    float rpos = (float)d.dPtr - delaySm;
                    while (rpos < 0.f) rpos += (float)dSize;
                    const int i0 = (int)rpos % dSize;
                    const int i1 = (i0 + 1) % dSize;
                    const float fr = rpos - floorf(rpos);
                    return line[i0] + (line[i1] - line[i0]) * fr;
                };
                const float tl = readFrac(d.dL, delL);
                const float tr = readFrac(d.dR, delR);
                d.dL[d.dPtr] = l + tl * fb;
                d.dR[d.dPtr] = r + tr * fb;
                d.dPtr = (d.dPtr + 1) % dSize;
                const float dryC = cosf(mix * (float)M_PI_2), wetC = sinf(mix * (float)M_PI_2);
                float wl = l * dryC + tl * wetC, wr = r * dryC + tr * wetC;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_PHASER: {
            // p: rate(Hz), depth, feedback, mix — 4 kademeli birinci derece allpass
            const float rate = p[0], depth = fmaxf(0.f, fminf(1.f, p[1]));
            const float fb = fminf(0.9f, p[2]), mix = p[3];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                d.lfo += rate / fs;
                if (d.lfo > 1.f) d.lfo -= 1.f;
                const float sweep = (sinf(d.lfo * 2.f * (float)M_PI) + 1.f) * 0.5f;
                const float fc = 300.f + sweep * depth * 2500.f;
                const float w = (float)M_PI * fc / fs;
                const float a = (1.f - w) / (1.f + w);
                float xl = l + d.ph[8] * fb;
                float xr = r + d.ph[9] * fb;
                for (int s = 0; s < 4; ++s) {
                    const float yl = -a * xl + d.ph[s];
                    d.ph[s] = xl + a * yl;
                    xl = yl;
                    const float yr = -a * xr + d.ph[s + 4];
                    d.ph[s + 4] = xr + a * yr;
                    xr = yr;
                }
                d.ph[8] = xl; d.ph[9] = xr;
                // Kuru + allpass karışımı klasik phaser çentiklerini üretir
                const float wl = l + ((l + xl) * 0.5f - l) * mix;
                const float wr = r + ((r + xr) * 0.5f - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_TREMOLO: {
            // p: rate(Hz), depth, shape(0=sinüs..1=kare)
            const float rate = p[0], depth = fmaxf(0.f, fminf(1.f, p[1]));
            const float shape = fmaxf(0.f, fminf(1.f, p[2]));
            const float k = 1.f + shape * 20.f;
            const float norm = tanhf(k);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                d.lfo += rate / fs;
                if (d.lfo > 1.f) d.lfo -= 1.f;
                const float s = tanhf(k * sinf(d.lfo * 2.f * (float)M_PI)) / norm;
                const float g = 1.f - depth * (0.5f + 0.5f * s);
                float wl = l * g, wr = r * g;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_AUTO_PAN: {
            // p: rate(Hz), depth
            const float rate = p[0], depth = fmaxf(0.f, fminf(1.f, p[1]));
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                d.lfo += rate / fs;
                if (d.lfo > 1.f) d.lfo -= 1.f;
                const float s = sinf(d.lfo * 2.f * (float)M_PI) * depth;
                // Eşit güçte pan salınımı
                const float pan = s * 0.5f + 0.5f; // 0..1
                const float gl = cosf(pan * (float)M_PI_2) * 1.41421f;
                const float gr = sinf(pan * (float)M_PI_2) * 1.41421f;
                float wl = l * gl, wr = r * gr;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_RING_MOD: {
            // p: freq(Hz), mix
            const float freq = p[0], mix = p[1];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                d.lfo += freq / fs;
                if (d.lfo > 1.f) d.lfo -= 1.f;
                const float carrier = sinf(d.lfo * 2.f * (float)M_PI);
                float wl = l + (l * carrier - l) * mix;
                float wr = r + (r * carrier - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }

        // ── DISTORTION / LO-FI ──────────────────────────────────────────
        case FX_OVERDRIVE: case FX_DISTORTION: case FX_FUZZ: case FX_SATURATOR: {
            // OD/DIST p: drive, tone(Hz), mix | FUZZ p: drive, mix | SAT p: amount, mix
            float drive, toneHz, mix;
            if (type == FX_FUZZ)            { drive = p[0]; toneHz = 0.f;  mix = p[1]; }
            else if (type == FX_SATURATOR)  { drive = 1.f + p[0] * 4.f; toneHz = 0.f; mix = p[1]; }
            else                            { drive = p[0]; toneHz = p[1]; mix = p[2]; }
            drive = fmaxf(1.f, drive);
            const bool useTone = toneHz > 100.f;
            if (useTone) d.c0 = bqLowPass(fs, toneHz, 0.707f);
            const float comp = 1.f / sqrtf(drive);   // çıkış seviyesi dengeleme
            const float satNorm = tanhf(drive);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl, wr;
                switch (type) {
                    case FX_OVERDRIVE:
                        wl = tanhf(l * drive) * comp; wr = tanhf(r * drive) * comp; break;
                    case FX_DISTORTION: {
                        auto hard = [&](float x) {
                            x *= drive;
                            x = x / (1.f + fabsf(x) * 0.5f);
                            return fmaxf(-1.f, fminf(1.f, x)) * comp;
                        };
                        wl = hard(l); wr = hard(r); break;
                    }
                    case FX_FUZZ: {
                        auto fuzz = [&](float x) {
                            const float s = x >= 0.f ? 1.f : -1.f;
                            return s * (1.f - expf(-fabsf(x * drive))) * comp;
                        };
                        wl = fuzz(l); wr = fuzz(r); break;
                    }
                    default: // SATURATOR: yumuşak bant içi doygunluk
                        wl = tanhf(l * drive) / satNorm; wr = tanhf(r * drive) / satNorm; break;
                }
                if (useTone) {
                    wl = d.b[0].process(wl, d.c0);
                    wr = d.b[1].process(wr, d.c0);
                }
                wl = l + (wl - l) * mix; wr = r + (wr - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_BITCRUSH: {
            // p: bits(2..16), mix
            const float bits = fmaxf(2.f, fminf(16.f, p[0]));
            const float steps = powf(2.f, bits - 1.f);
            const float mix = p[1];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl = roundf(l * steps) / steps;
                float wr = roundf(r * steps) / steps;
                wl = l + (wl - l) * mix; wr = r + (wr - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_DECIMATOR: {
            // p: factor(1..50), mix — sample & hold ile örnekleme düşürme
            const int factor = std::max(1, (int)p[0]);
            const float mix = p[1];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                if (--d.holdCount <= 0) {
                    d.holdL = l; d.holdR = r;
                    d.holdCount = factor;
                }
                float wl = l + (d.holdL - l) * mix, wr = r + (d.holdR - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_WAVEFOLDER: {
            // p: amount, mix — sinüs katlama shaper'ı
            const float amt = 1.f + fmaxf(0.f, fminf(1.f, p[0])) * 6.f;
            const float mix = p[1];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl = sinf(l * amt * (float)M_PI_2);
                float wr = sinf(r * amt * (float)M_PI_2);
                wl = l + (wl - l) * mix; wr = r + (wr - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_EXCITER: {
            // p: amount, freq(Hz), mix — yüksek frekans harmonik zenginleştirme
            const float amt = fmaxf(0.f, fminf(1.f, p[0]));
            d.c0 = bqHighPass(fs, p[1], 0.707f);
            const float mix = p[2];
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                const float hl = tanhf(d.b[0].process(l, d.c0) * (1.f + amt * 6.f));
                const float hr = tanhf(d.b[1].process(r, d.c0) * (1.f + amt * 6.f));
                float wl = l + hl * amt * mix;
                float wr = r + hr * amt * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_LOFI: {
            // p: amount, mix — telefon bandı + bit kırma kombinasyonu
            const float amt = fmaxf(0.f, fminf(1.f, p[0]));
            const float mix = p[1];
            d.c0 = bqHighPass(fs, 300.f + amt * 400.f, 0.707f);
            d.c1 = bqLowPass(fs, 4000.f - amt * 1500.f, 1.2f);
            const float steps = powf(2.f, 12.f - amt * 7.f);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl = d.b[2].process(d.b[0].process(l, d.c0), d.c1);
                float wr = d.b[3].process(d.b[1].process(r, d.c0), d.c1);
                wl = roundf(wl * steps) / steps;
                wr = roundf(wr * steps) / steps;
                wl = l + (wl * 1.5f - l) * mix; wr = r + (wr * 1.5f - r) * mix;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }

        // ── DİNAMİK ─────────────────────────────────────────────────────
        case FX_COMPRESSOR: {
            // p: threshold(dB), ratio, attack(ms), release(ms), makeup(dB)
            const float thr = p[0], ratio = fmaxf(1.f, p[1]);
            const float atk = envCoeff(fmaxf(0.1f, p[2]), fs);
            const float rel = envCoeff(fmaxf(1.f, p[3]), fs);
            const float makeup = dbToLin(p[4]);
            const float slope = 1.f - 1.f / ratio;
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                const float mag = fmaxf(fabsf(l), fabsf(r));
                d.env += (mag > d.env ? atk : rel) * (mag - d.env);
                const float envDb = 20.f * log10f(d.env + 1e-9f);
                const float over = envDb - thr;
                const float targetGr = over > 0.f ? -over * slope : 0.f;
                d.grDb += (targetGr - d.grDb) * (targetGr < d.grDb ? atk : rel);
                const float g = dbToLin(d.grDb) * makeup;
                float wl = l * g, wr = r * g;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_LIMITER: {
            // p: ceiling(dB), release(ms)
            const float ceiling = dbToLin(fminf(0.f, p[0]));
            const float rel = envCoeff(fmaxf(1.f, p[1]), fs);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                const float peak = fmaxf(fabsf(l), fabsf(r));
                const float targetG = peak > ceiling ? ceiling / peak : 1.f;
                if (d.env2 <= 0.f) d.env2 = 1.f;   // reset sonrası birim kazanç
                if (targetG < d.env2) d.env2 += (targetG - d.env2) * 0.4f;   // hızlı atak
                else                  d.env2 += (targetG - d.env2) * rel;
                float wl = fmaxf(-ceiling, fminf(ceiling, l * d.env2));
                float wr = fmaxf(-ceiling, fminf(ceiling, r * d.env2));
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_GATE: {
            // p: threshold(dB), attack(ms), release(ms)
            const float thrLin = dbToLin(p[0]);
            const float atk = envCoeff(fmaxf(0.1f, p[1]), fs);
            const float rel = envCoeff(fmaxf(1.f, p[2]), fs);
            const float detCoeff = envCoeff(3.f, fs);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                const float mag = fmaxf(fabsf(l), fabsf(r));
                d.env += detCoeff * (mag - d.env);
                const float target = d.env > thrLin ? 1.f : 0.f;
                d.env2 += (target - d.env2) * (target > d.env2 ? atk : rel);
                float wl = l * d.env2, wr = r * d.env2;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_TRANCE_GATE: {
            // p: rate(Hz), depth, smooth
            const float rate = p[0], depth = fmaxf(0.f, fminf(1.f, p[1]));
            const float smooth = fmaxf(0.f, fminf(1.f, p[2]));
            const float slew = envCoeff(0.5f + smooth * 30.f, fs);
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                d.lfo += rate / fs;
                if (d.lfo > 1.f) d.lfo -= 1.f;
                const float target = d.lfo < 0.5f ? 1.f : 1.f - depth;
                d.env2 += (target - d.env2) * slew;
                float wl = l * d.env2, wr = r * d.env2;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }

        // ── STEREO / YARDIMCI ───────────────────────────────────────────
        case FX_STEREO_WIDTH: {
            // p: width(0..2) — mid/side genişletme
            const float width = fmaxf(0.f, fminf(2.f, p[0]));
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                const float mid = (l + r) * 0.5f, side = (l - r) * 0.5f;
                float wl = mid + side * width, wr = mid - side * width;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_HAAS: {
            // p: delay(ms 1..40), amount — psikoakustik genişlik (R kanala gecikme)
            const int dt = std::max(1, std::min(dSize - 1, (int)(p[0] * 0.001f * fs)));
            const float amount = fmaxf(0.f, fminf(1.f, p[1]));
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                d.dR[d.dPtr] = r;
                int rp = d.dPtr - dt; if (rp < 0) rp += dSize;
                const float delayed = d.dR[rp];
                d.dPtr = (d.dPtr + 1) % dSize;
                float wr = r + (delayed - r) * amount;
                buf[i * 2]     = l;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        case FX_GAIN_PAN: {
            // p: gain(dB -24..24), pan(-1..1)
            const float g = dbToLin(p[0]);
            const float pan = fmaxf(-1.f, fminf(1.f, p[1]));
            const float pl = cosf((pan + 1.f) * 0.25f * (float)M_PI) * 1.41421f;
            const float pr = sinf((pan + 1.f) * 0.25f * (float)M_PI) * 1.41421f;
            for (int i = 0; i < numFrames; ++i) {
                d.onMix += (onTarget - d.onMix) * onCoeff;
                float l = buf[i * 2], r = buf[i * 2 + 1];
                float wl = l * g * pl, wr = r * g * pr;
                buf[i * 2]     = l + (wl - l) * d.onMix;
                buf[i * 2 + 1] = r + (wr - r) * d.onMix;
            }
            break;
        }
        default: break;
        }
    }

    // Tek biquad'lı filtre tipleri için ortak stereo işleme (c0 kullanır).
    void stereoBiquadMix(SlotDsp& d, float* buf, int numFrames,
                         float mix, float onTarget, float onCoeff) {
        for (int i = 0; i < numFrames; ++i) {
            d.onMix += (onTarget - d.onMix) * onCoeff;
            float l = buf[i * 2], r = buf[i * 2 + 1];
            float wl = d.b[0].process(l, d.c0);
            float wr = d.b[1].process(r, d.c0);
            const float dryC = cosf(mix * (float)M_PI_2), wetC = sinf(mix * (float)M_PI_2);
            wl = l * dryC + wl * wetC; wr = r * dryC + wr * wetC;
            buf[i * 2]     = l + (wl - l) * d.onMix;
            buf[i * 2 + 1] = r + (wr - r) * d.onMix;
        }
    }
};

} // namespace fxchain

#endif // FX_CHAIN_H
