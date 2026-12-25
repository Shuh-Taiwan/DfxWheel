import com.js.dfxplay.CrossfadeLogic;

/** Host test for crossfade gains, mixing and resampling maths. */
public class CrossfadeLogicTest {
    private static int passed = 0;
    private static int failed = 0;

    private static void check(String name, boolean ok) {
        if (ok) {
            passed++;
        } else {
            failed++;
            System.out.println("FAIL: " + name);
        }
    }

    private static boolean close(float a, float b) {
        return Math.abs(a - b) < 1e-4f;
    }

    public static void main(String[] args) {
        // Endpoints: start = old only, end = new only.
        check("oldGain(0)=1", close(CrossfadeLogic.oldGain(0f), 1f));
        check("newGain(0)=0", close(CrossfadeLogic.newGain(0f), 0f));
        check("oldGain(1)=0", close(CrossfadeLogic.oldGain(1f), 0f));
        check("newGain(1)=1", close(CrossfadeLogic.newGain(1f), 1f));
        // Midpoint: equal power, both ~0.7071, squares sum to 1.
        float om = CrossfadeLogic.oldGain(0.5f);
        float nm = CrossfadeLogic.newGain(0.5f);
        check("mid gains ~0.7071", close(om, 0.7071f) && close(nm, 0.7071f));
        check("equal power", close(om * om + nm * nm, 1f));
        // Clamping outside 0..1.
        check("clamp low", close(CrossfadeLogic.oldGain(-1f), 1f));
        check("clamp high", close(CrossfadeLogic.newGain(2f), 1f));

        // Mixing: constant old=1, new=0 at t 0->1 ends near 0;
        // old=0,new=1 ends near 1; midpoint chunk ~0.7071 each side.
        float[] oldBuf = {1f, 1f, 1f, 1f};
        float[] newBuf = {0f, 0f, 0f, 0f};
        float[] out = new float[4];
        CrossfadeLogic.mix(oldBuf, newBuf, out, 2, 0f, 1f);
        check("mix fade-out end ~0", Math.abs(out[2]) < 1e-4f);
        check("mix fade-out decreasing", out[0] > out[2] && out[0] < 1f);
        float[] zero = {0f, 0f};
        float[] one = {1f, -1f};
        float[] out1 = new float[2];
        CrossfadeLogic.mix(zero, one, out1, 1, 0.5f, 0.5f);
        check("mix midpoint L", close(out1[0], 0.7071f));
        check("mix midpoint R", close(out1[1], -0.7071f));

        // Resampled frame counts.
        check("44100->48000 1s", CrossfadeLogic.resampledFrameCount(44100L, 44100, 48000) == 48000L);
        check("48000->44100 1s", CrossfadeLogic.resampledFrameCount(48000L, 48000, 44100) == 44100L);
        check("same rate", CrossfadeLogic.resampledFrameCount(12345L, 44100, 44100) == 12345L);
        check("zero frames", CrossfadeLogic.resampledFrameCount(0L, 44100, 48000) == 0L);
        check("rounding", CrossfadeLogic.resampledFrameCount(1L, 48000, 44100) == 1L);

        // Cubic: endpoints exact, constant signal stays constant.
        check("cubic frac0=p1", close(CrossfadeLogic.cubic(0f, 1f, 2f, 3f, 0f), 1f));
        check("cubic frac1=p2", close(CrossfadeLogic.cubic(0f, 1f, 2f, 3f, 1f), 2f));
        check("cubic constant", close(CrossfadeLogic.cubic(0.5f, 0.5f, 0.5f, 0.5f, 0.37f), 0.5f));
        check("cubic linear mid", close(CrossfadeLogic.cubic(0f, 1f, 2f, 3f, 0.5f), 1.5f));

        System.out.println("CrossfadeLogicTest: " + passed + " passed, " + failed + " failed");
        if (failed > 0) {
            System.exit(1);
        }
    }
}
