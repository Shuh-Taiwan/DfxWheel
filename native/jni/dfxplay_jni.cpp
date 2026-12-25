/*
 * DfxPlay JNI bridge (new code, AGPL-3.0).
 *
 * Wraps the ported FxSound DfxDsp engine for the Java player.
 * All calls are serialized with a mutex: UI sliders and the audio
 * decode thread call in concurrently. Audio is interleaved float
 * stereo, processed in place.
 */
#include <jni.h>
#include <mutex>

#include "DfxDsp.h"

namespace {

std::mutex g_mutex;
DfxDsp *g_engine = nullptr;
int g_sample_rate = 0;

DfxDsp *engineLocked()
{
    if (g_engine == nullptr) {
        g_engine = new DfxDsp();
        g_engine->setNumBands(10);
        g_engine->eqOn(true);
        g_sample_rate = 48000;
        g_engine->setSignalFormat(32, 2, g_sample_rate, 32);
        g_engine->powerOn(true);
    }
    return g_engine;
}

} // namespace

extern "C" {

JNIEXPORT void JNICALL
Java_com_js_dfxplay_DspEngine_nativeInit(JNIEnv *, jclass)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    engineLocked();
}

JNIEXPORT void JNICALL
Java_com_js_dfxplay_DspEngine_nativeSetSampleRate(JNIEnv *, jclass, jint sample_rate)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    DfxDsp *engine = engineLocked();
    if (sample_rate > 0 && sample_rate != g_sample_rate) {
        g_sample_rate = sample_rate;
        engine->setSignalFormat(32, 2, g_sample_rate, 32);
    }
}

JNIEXPORT void JNICALL
Java_com_js_dfxplay_DspEngine_nativeProcess(JNIEnv *env, jclass,
                                            jfloatArray buffer, jint frames)
{
    if (buffer == nullptr || frames <= 0)
        return;
    jfloat *samples = env->GetFloatArrayElements(buffer, nullptr);
    if (samples == nullptr)
        return;
    {
        std::lock_guard<std::mutex> lock(g_mutex);
        DfxDsp *engine = engineLocked();
        /* Engine format is 32-bit float interleaved despite the
         * short int* signature (see DfxDspPrivate::processAudio). */
        engine->processAudio(reinterpret_cast<short int *>(samples),
                             reinterpret_cast<short int *>(samples),
                             frames, 0);
    }
    env->ReleaseFloatArrayElements(buffer, samples, 0);
}

JNIEXPORT void JNICALL
Java_com_js_dfxplay_DspEngine_nativeSetEffect(JNIEnv *, jclass, jint effect, jfloat value)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    if (effect >= 0 && effect < DfxDsp::NumEffects)
        engineLocked()->setEffectValue(static_cast<DfxDsp::Effect>(effect), value);
}

JNIEXPORT void JNICALL
Java_com_js_dfxplay_DspEngine_nativeSetEqBand(JNIEnv *, jclass, jint band, jfloat boost_db)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    if (band >= 0 && band < 10)
        engineLocked()->setEqBandBoostCut(band, boost_db);
}

JNIEXPORT jfloat JNICALL
Java_com_js_dfxplay_DspEngine_nativeEqBandFrequency(JNIEnv *, jclass, jint band)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    if (band < 0 || band >= 10)
        return 0.0f;
    return engineLocked()->getEqBandFrequency(band);
}

JNIEXPORT void JNICALL
Java_com_js_dfxplay_DspEngine_nativeSetPower(JNIEnv *, jclass, jboolean on)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    engineLocked()->powerOn(on == JNI_TRUE);
}

JNIEXPORT void JNICALL
Java_com_js_dfxplay_DspEngine_nativeDestroy(JNIEnv *, jclass)
{
    std::lock_guard<std::mutex> lock(g_mutex);
    delete g_engine;
    g_engine = nullptr;
    g_sample_rate = 0;
}

} // extern "C"
