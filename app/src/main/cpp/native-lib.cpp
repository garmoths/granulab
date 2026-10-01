#include <jni.h>
#include <array>
#include "AudioEngine.h"

// Global motor instance
static AudioEngine engine;

// ── Motor kontrolü ──────────────────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_granularreport_NativeAudioEngine_startEngineNative(
        JNIEnv* env, jclass /* clazz */) {
    return engine.start() ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_stopEngineNative(
        JNIEnv* env, jclass /* clazz */) {
    engine.stop();
}

// ── WAV verisini C++ Sample Bank'ına aktar ─────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_loadAudioDataToBankNative(
        JNIEnv* env, jclass /* clazz */, jint slotIndex, jfloatArray data, jint sampleRate) {
    jsize len  = env->GetArrayLength(data);
    jfloat* body = env->GetFloatArrayElements(data, nullptr);
    engine.loadBufferToBank((int)slotIndex, body, (int)len, (int)sampleRate);
    env->ReleaseFloatArrayElements(data, body, JNI_ABORT);
}

// ── Voice Lane Konfigürasyonunu Aktar ──────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setVoiceLaneNative(
        JNIEnv* env, jclass /* clazz */,
        jint laneIndex, jboolean enabled, jint sampleIndex,
        jfloat level, jfloat pan, jfloat pitch, jfloat grainSpread) {
    engine.setVoiceLane((int)laneIndex, (bool)enabled, (int)sampleIndex, (float)level, (float)pan, (float)pitch, (float)grainSpread);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setVoiceLaneSamplePolicyNative(
        JNIEnv* env, jclass /* clazz */, jint laneIndex, jint sampleMin, jint sampleMax,
        jboolean randomEnabled, jboolean locked) {
    engine.setVoiceLaneSamplePolicy(
        (int)laneIndex,
        (int)sampleMin,
        (int)sampleMax,
        (bool)randomEnabled,
        (bool)locked
    );
}

// ── Parametre güncelleme (genişletilmiş ID tabanlı) ───────────────────────
// 0: GrainSize(ms)   1: Density(Hz)    2: Position(%)    3: Pitch(st)
// 4: Random(%)       5: Pan(-1..1)     6: WaveSpacing(-300..300)
// 7: LfoDepth(0..1)  8: LfoSpeed(Hz)   9: Volume(0..1)    10: Spray(%)
extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setParameterNative(
        JNIEnv* env, jclass /* clazz */, jint paramId, jfloat value) {
    switch (paramId) {
        case 0: engine.setGrainSize(value);     break;
        case 1: engine.setDensity(value);       break;
        case 2: engine.setPosition(value);      break;
        case 3: engine.setPitch(value);         break;
        case 4: engine.setRandomization(value); break;
        case 5: engine.setPan(value);           break;
        case 6: engine.setWaveSpacing(value);   break;
        case 7: engine.setLfoDepth(value);      break;
        case 8: engine.setLfoSpeed(value);      break;
        case 9: engine.setVolume(value);        break;
        case 10: engine.setSpray(value);        break;
        case 11: engine.setAttack(value);       break;
        case 12: engine.setRelease(value);      break;
        case 13: engine.setWaveguideResonance(value); break;
        case 14: engine.setPlayheadsPerVoice((int)value); break;
        case 15: engine.setLfoTarget((int)value); break;
        case 16: engine.setGranularEnabled(value > 0.5f); break;
        case 17: engine.setStartPosition(value); break;
        case 18: engine.setMaxActiveGrains((int)value); break;
        case 19: engine.setFilterCutoff(value); break;
        case 20: engine.setDelayTime(value); break;
        case 21: engine.setDelayFeedback(value); break;
        case 22: engine.setReverbDecay(value); break;
        case 23: engine.setChorusRate(value); break;
        case 24: engine.setChorusDepth(value); break;
        case 25: engine.setRandomDistribution((int)value); break;
        case 26: engine.setGrainWindow((int)value); break;
        case 27: engine.setReverseProbability(value); break;
        case 28: engine.setStereoSpread(value); break;
        case 29: engine.setFxMix(0, value); break;
        case 30: engine.setFxMix(1, value); break;
        case 31: engine.setFxMix(2, value); break;
        case 32: engine.setFxMix(3, value); break;
        case 33: engine.setPitchEnvAmount(value); break;
        case 34: engine.setPitchEnvDecayMs(value); break;
        case 35: engine.setBpm(value); break;
        case 36: engine.setTempoSyncEnabled(value > 0.5f); break;
        case 37: engine.setTempoSubdivision((int)value); break;
        case 38: engine.setEqLowFreq(value); break;
        case 39: engine.setEqLowGain(value); break;
        case 40: engine.setEqMidFreq(value); break;
        case 41: engine.setEqMidGain(value); break;
        case 42: engine.setEqMidQ(value); break;
        case 43: engine.setEqHighFreq(value); break;
        case 44: engine.setEqHighGain(value); break;
        case 45: engine.setEqWet(value); break;
        case 46: engine.setFilterResonance(value); break;
        case 47: engine.setReverbDamping(value); break;
        case 48: engine.setTempoHumanize(value); break;
        case 49: engine.setTempoSwing(value); break;
        case 50: engine.setDurationJitter(value); break;
        case 51: engine.setReverbSize(value); break;
        case 52: engine.setReverbPreDelay(value); break;
        case 53: engine.setReverbWidth(value); break;
        case 54: engine.setEndPosition(value); break;
        default: break;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setFxEnabledNative(
        JNIEnv* env, jclass /* clazz */, jint fxId, jboolean enabled) {
    engine.setFxEnabled((int)fxId, (bool)enabled);
}

// ── Modüler FX Zinciri (slot tabanlı) ──────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setFxSlotNative(
        JNIEnv* env, jclass /* clazz */, jint slot, jint type, jboolean enabled) {
    engine.setFxSlot((int)slot, (int)type, (bool)enabled);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setFxSlotParamNative(
        JNIEnv* env, jclass /* clazz */, jint slot, jint paramIndex, jfloat value) {
    engine.setFxSlotParam((int)slot, (int)paramIndex, (float)value);
}

extern "C" JNIEXPORT jint JNICALL
Java_com_example_granularreport_NativeAudioEngine_getOutputSampleRateNative(
        JNIEnv* env, jclass /* clazz */) {
    return (jint)engine.getOutputSampleRate();
}

// ── Recording (Bounce) ───────────────────────────────────────────────────
extern "C" JNIEXPORT jboolean JNICALL
Java_com_example_granularreport_NativeAudioEngine_startRecordingNative(
        JNIEnv* env, jclass /* clazz */, jstring filePath) {
    const char *nativeString = env->GetStringUTFChars(filePath, 0);
    bool success = engine.startRecording(nativeString);
    env->ReleaseStringUTFChars(filePath, nativeString);
    return success ? JNI_TRUE : JNI_FALSE;
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_stopRecordingNative(
        JNIEnv* env, jclass /* clazz */) {
    engine.stopRecording();
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_granularreport_NativeAudioEngine_getActiveGrainsNative(
        JNIEnv* env, jclass /* clazz */) {
    constexpr int maxVisualGrains = 256;
    std::array<float, maxVisualGrains * 7> snapshot{};
    const int count = engine.copyVisualGrains(snapshot.data(), maxVisualGrains);
    jfloatArray result = env->NewFloatArray(count * 7);
    if (result != nullptr && count > 0) {
        env->SetFloatArrayRegion(result, 0, count * 7, snapshot.data());
    }
    return result;
}

extern "C" JNIEXPORT jfloatArray JNICALL
Java_com_example_granularreport_NativeAudioEngine_getOutputAnalysisNative(
        JNIEnv* env, jclass /* clazz */) {
    constexpr int analysisSize = 2048;
    std::array<float, analysisSize> snapshot{};
    const int count = engine.copyOutputAnalysis(snapshot.data(), analysisSize);
    jfloatArray result = env->NewFloatArray(count);
    if (result != nullptr && count > 0) {
        env->SetFloatArrayRegion(result, 0, count, snapshot.data());
    }
    return result;
}

// ── Custom Window Envelope ─────────────────────────────────────────────
extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setCustomWindowPointNative(
        JNIEnv* env, jclass /* clazz */, jint index, jfloat x, jfloat y) {
    engine.setCustomWindowPoint((int)index, (float)x, (float)y);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setCustomWindowPointCountNative(
        JNIEnv* env, jclass /* clazz */, jint count) {
    engine.setCustomWindowPointCount((int)count);
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_rebuildCustomWindowNative(
        JNIEnv* env, jclass /* clazz */) {
    engine.rebuildCustomWindowTable();
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setCustomWindowCurveTypeNative(
        JNIEnv* env, jclass /* clazz */, jint index, jint curveType) {
    engine.setCustomWindowCurveType((int)index, (int)curveType);
}
