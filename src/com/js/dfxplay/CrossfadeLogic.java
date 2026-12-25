package com.js.dfxplay;

/**
 * Pure crossfade maths (no Android dependencies, host-testable):
 * equal-power gain curves, stereo mixing, and the cubic
 * interpolation used when the incoming track's sample rate differs
 * from the output rate during a manual track switch.
 */
public final class CrossfadeLogic {
    private CrossfadeLogic() {
    }

    /** Old-track gain at fade position t (0..1): 1 -> 0. */
    public static float oldGain(float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        return (float) Math.cos(clamped * Math.PI / 2.0);
    }

    /** New-track gain at fade position t (0..1): 0 -> 1. */
    public static float newGain(float t) {
        float clamped = Math.max(0f, Math.min(1f, t));
        return (float) Math.sin(clamped * Math.PI / 2.0);
    }

    /**
     * Mixes interleaved stereo {@code oldBuf} and {@code newBuf}
     * into {@code out} for {@code frames} frames, ramping the fade
     * position from {@code tStart} to {@code tEnd} across the chunk
     * so consecutive chunks join without a gain step.
     */
    public static void mix(float[] oldBuf, float[] newBuf, float[] out,
                    int frames, float tStart, float tEnd) {
        for (int i = 0; i < frames; i++) {
            float t = frames <= 1 ? tEnd
                    : tStart + (tEnd - tStart) * (i + 1) / frames;
            float og = oldGain(t);
            float ng = newGain(t);
            out[i * 2] = oldBuf[i * 2] * og + newBuf[i * 2] * ng;
            out[i * 2 + 1] = oldBuf[i * 2 + 1] * og + newBuf[i * 2 + 1] * ng;
        }
    }

    /**
     * Output frame count when resampling {@code inFrames} frames
     * from {@code inRate} to {@code outRate} (rounded to nearest).
     */
    public static long resampledFrameCount(long inFrames, int inRate, int outRate) {
        if (inFrames <= 0 || inRate <= 0 || outRate <= 0) {
            return 0;
        }
        return Math.round(inFrames * (double) outRate / inRate);
    }

    /** Catmull-Rom cubic interpolation between p1 and p2. */
    public static float cubic(float p0, float p1, float p2, float p3, float frac) {
        float f2 = frac * frac;
        float f3 = f2 * frac;
        return 0.5f * ((2f * p1)
                + (-p0 + p2) * frac
                + (2f * p0 - 5f * p1 + 4f * p2 - p3) * f2
                + (-p0 + 3f * p1 - 3f * p2 + p3) * f3);
    }
}
