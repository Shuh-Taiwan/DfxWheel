package com.js.dfxplay;

/**
 * Java side of the JNI bridge to the ported FxSound DfxDsp engine.
 * Effect indices match DfxDsp::Effect in the native code.
 */
public final class DspEngine {
    public static final int EFFECT_FIDELITY = 0;
    public static final int EFFECT_AMBIENCE = 1;
    public static final int EFFECT_SURROUND = 2;
    public static final int EFFECT_DYNAMIC_BOOST = 3;
    public static final int EFFECT_BASS = 4;
    public static final int NUM_EFFECTS = 5;
    public static final int NUM_EQ_BANDS = 10;

    static {
        System.loadLibrary("dfxplay");
    }

    private DspEngine() {
    }

    public static native void nativeInit();

    public static native void nativeSetSampleRate(int sampleRate);

    /** Processes interleaved float stereo samples in place. */
    public static native void nativeProcess(float[] buffer, int frames);

    public static native void nativeSetEffect(int effect, float value);

    public static native void nativeSetEqBand(int band, float boostDb);

    public static native float nativeEqBandFrequency(int band);

    /** Power on = processing; power off = engine bypass (original sound). */
    public static native void nativeSetPower(boolean on);

    public static native void nativeDestroy();
}
