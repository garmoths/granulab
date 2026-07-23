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
        default: break;
    }
}

extern "C" JNIEXPORT void JNICALL
Java_com_example_granularreport_NativeAudioEngine_setFxEnabledNative(
        JNIEnv* env, jclass /* clazz */, jint fxId, jboolean enabled) {
    engine.setFxEnabled((int)fxId, (bool)enabled);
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
    std::array<float, maxVisualGrains * 3> snapshot{};
    const int count = engine.copyVisualGrains(snapshot.data(), maxVisualGrains);
    jfloatArray result = env->NewFloatArray(count * 3);
    if (result != nullptr && count > 0) {
        env->SetFloatArrayRegion(result, 0, count * 3, snapshot.data());
    }
    return result;
}
