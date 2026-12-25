/*
 * DfxPlay host offline test (new code, AGPL-3.0).
 *
 * Runs the ported FxSound DfxDsp engine on Linux with a synthetic
 * stereo signal and reports RMS / peak / NaN counts for several
 * settings, so the port can be verified without a phone.
 * Signal: 100 Hz + 1 kHz + 8 kHz sines, 48 kHz, 2 seconds,
 * processed in 1024-frame chunks like the Android player.
 */
#include <cmath>
#include <cstdio>
#include <cstring>
#include <vector>

#include "DfxDsp.h"

namespace {

const int kSampleRate = 48000;
const int kFrames = kSampleRate * 2;
const int kChunk = 1024;

std::vector<float> makeSignal()
{
    std::vector<float> buf(kFrames * 2);
    for (int i = 0; i < kFrames; i++) {
        double t = (double)i / kSampleRate;
        double left = 0.20 * sin(2 * M_PI * 100 * t)
                    + 0.20 * sin(2 * M_PI * 1000 * t)
                    + 0.10 * sin(2 * M_PI * 8000 * t);
        double right = 0.20 * sin(2 * M_PI * 100 * t + 0.5)
                     + 0.15 * sin(2 * M_PI * 1000 * t)
                     + 0.10 * sin(2 * M_PI * 8000 * t + 1.0);
        buf[i * 2] = (float)left;
        buf[i * 2 + 1] = (float)right;
    }
    return buf;
}

struct Stats {
    double rms;
    double peak;
    int nan_count;
    double diff_rms;
};

Stats measure(const std::vector<float> &in, const std::vector<float> &out)
{
    Stats s = {0, 0, 0, 0};
    /* Skip the first 0.25 s (engine settling) for RMS/peak. */
    int start = kSampleRate / 4;
    double sum = 0, diff_sum = 0;
    long count = 0;
    for (int i = start; i < kFrames; i++) {
        for (int ch = 0; ch < 2; ch++) {
            float v = out[i * 2 + ch];
            if (std::isnan(v) || std::isinf(v)) {
                s.nan_count++;
                continue;
            }
            sum += (double)v * v;
            double d = (double)v - in[i * 2 + ch];
            diff_sum += d * d;
            if (fabs(v) > s.peak)
                s.peak = fabs(v);
            count++;
        }
    }
    s.rms = sqrt(sum / count);
    s.diff_rms = sqrt(diff_sum / count);
    return s;
}

static const char *g_filter = nullptr;
void runCase(const char *name, const std::vector<float> &in,
             bool power, const float effects[5], const float eq[10],
             float master_gain_db = 0.0f, float balance_db = 0.0f)
{
    if (g_filter && !strstr(name, g_filter)) return;
    DfxDsp dsp;
    dsp.setNumBands(10);
    dsp.eqOn(true);
    dsp.setSignalFormat(32, 2, kSampleRate, 32);
    dsp.powerOn(power);
    for (int i = 0; i < 5; i++)
        dsp.setEffectValue((DfxDsp::Effect)i, effects[i]);
    for (int i = 0; i < 10; i++)
        dsp.setEqBandBoostCut(i, eq[i]);
    dsp.setMasterGain(master_gain_db);
    dsp.setBalance(balance_db);
    printf("  [%s readback eq0=%.2f eq9=%.2f master=%.2f balance=%.2f fx0=%.3f]\n",
           name, dsp.getEqBandBoostCut(0), dsp.getEqBandBoostCut(9),
           dsp.getMasterGain(), dsp.getBalance(), dsp.getEffectValue(DfxDsp::Fidelity));

    std::vector<float> out = in;
    for (int pos = 0; pos < kFrames; pos += kChunk) {
        int frames = kChunk;
        if (pos + frames > kFrames)
            frames = kFrames - pos;
        dsp.processAudio((short int *)&out[pos * 2],
                         (short int *)&out[pos * 2], frames, 0);
    }
    int first_bad = -1;
    for (int i = 0; i < (int)out.size(); i++)
        if (std::isnan(out[i]) || std::isinf(out[i])) { first_bad = i; break; }
    if (first_bad >= 0)
        printf("  [%s first_bad sample index=%d frame=%d ch=%d]\n", name, first_bad, first_bad/2, first_bad%2);
    Stats s = measure(in, out);
    printf("%-12s rms=%.4f peak=%.4f nan=%d diff_rms_vs_input=%.4f\n",
           name, s.rms, s.peak, s.nan_count, s.diff_rms);
}

} // namespace

int main(int argc, char **argv)
{
    if (argc > 1) g_filter = argv[1];
    std::vector<float> in = makeSignal();
    Stats in_stats = measure(in, in);
    printf("input        rms=%.4f peak=%.4f\n", in_stats.rms, in_stats.peak);

    {
        DfxDsp dsp;
        printf("default num EQ bands=%d\n", dsp.getNumEqBands());
        dsp.setNumBands(10);
        printf("after setNumBands(10): %d bands, freqs:", dsp.getNumEqBands());
        for (int i = 0; i < dsp.getNumEqBands(); i++)
            printf(" %.0f", dsp.getEqBandFrequency(i));
        printf(" Hz\n");
        printf("balance=%.2f masterGain=%.2f\n", dsp.getBalance(), dsp.getMasterGain());
    }

    const float zero_fx[5] = {0, 0, 0, 0, 0};
    const float zero_eq[10] = {0, 0, 0, 0, 0, 0, 0, 0, 0, 0};
    const float music_fx[5] = {6.5f, 4.0f, 3.0f, 5.0f, 4.5f};
    const float music_eq[10] = {3, 2, 1, 0, -1, 0, 2, 3, 3, 2};
    const float bass_fx[5] = {5.0f, 3.0f, 2.0f, 6.5f, 9.0f};
    const float bass_eq[10] = {8, 7, 5, 3, 0, -1, -1, -1, -2, -2};
    const float max_fx[5] = {10, 10, 10, 10, 10};
    const float max_eq[10] = {12, 12, 12, 12, 12, 12, 12, 12, 12, 12};

    const float eq_only_eq[10] = {6, 0, 0, 0, 0, 0, 0, 0, 0, 6};
    runCase("eq-only", in, true, zero_fx, eq_only_eq);
    const char *fx_names[5] = {"fidelity", "ambience", "surround", "dynboost", "bass-only"};
    for (int i = 0; i < 5; i++) {
        float fx[5] = {0, 0, 0, 0, 0};
        fx[i] = 5.0f;
        runCase(fx_names[i], in, true, fx, zero_eq);
    }
    runCase("master+6", in, true, zero_fx, zero_eq, 6.0f, 0.0f);
    runCase("balance+6", in, true, zero_fx, zero_eq, 0.0f, 6.0f);
    for (float bv : {0.1f, 1.0f, 2.0f}) {
        float fx[5] = {0,0,0,0,bv};
        char nm[32]; snprintf(nm, sizeof(nm), "bass=%.1f", bv);
        runCase(nm, in, true, fx, zero_eq);
    }
    runCase("bypass-zero", in, false, zero_fx, zero_eq);
    runCase("bypass", in, false, music_fx, music_eq);
    runCase("flat", in, true, zero_fx, zero_eq);
    runCase("music", in, true, music_fx, music_eq);
    runCase("bass", in, true, bass_fx, bass_eq);
    runCase("all-max", in, true, max_fx, max_eq);
    return 0;
}
