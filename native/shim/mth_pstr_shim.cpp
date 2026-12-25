/*
 * DfxPlay porting shim (new code, AGPL-3.0).
 *
 * A handful of helper functions declared in the upstream dsp/
 * headers (mth.h, pstr.h, com.h) are implemented outside dsp/ in
 * the Windows application. This file reimplements the ones the
 * engine actually links against, from their documented behaviour
 * at the call sites:
 *
 *  - mthCalcQuantDelta / mthCalcRoundedValue /
 *    mthCalcClosestNiceValue: "nice number" (1/2/5 x 10^n)
 *    quantization helpers used to build knob response tables.
 *    The exact upstream rounding choices are not observable from
 *    dsp/ alone; these follow the standard nice-number rule and
 *    may differ in edge cases from upstream tables.
 *  - mthMidiOctaveFreqsPara: fills a table with musical-note
 *    frequencies (A440) spanning 20 Hz..20 kHz.
 *  - mthConvertIntBufToRealtype / mthConvertRealtypeBufToIntBuf:
 *    integer PCM <-> float conversion (only used by the engine's
 *    integer-sample path; DfxPlay feeds float samples).
 *  - pstr UTF-8 <-> wide conversion and substring search.
 *  - comHrd* : legacy DSP hardware-board serial access; stubbed to
 *    fail, as there is no such hardware on Android.
 */
#include <cmath>
#include <cstdlib>
#include <cstring>
#include <cwchar>

#include "codedefs.h"
#include "mth.h"
#include "slout.h"
#include "pstr.h"

namespace {

realtype niceStep(realtype raw)
{
    if (raw <= 0)
        return 1;
    double exponent = floor(log10((double)raw));
    double scale = pow(10.0, exponent);
    double mantissa = raw / scale;
    double nice;
    if (mantissa < 1.5)
        nice = 1;
    else if (mantissa < 3.5)
        nice = 2;
    else if (mantissa < 7.5)
        nice = 5;
    else
        nice = 10;
    return (realtype)(nice * scale);
}

} // namespace

void mthCalcQuantDelta(realtype r_min, realtype r_max, int i_num_outputs,
                       realtype *rp_delta)
{
    if (rp_delta == NULL)
        return;
    if (i_num_outputs <= 1) {
        *rp_delta = r_max - r_min;
        return;
    }
    *rp_delta = niceStep((r_max - r_min) / (realtype)(i_num_outputs - 1));
}

realtype mthCalcRoundedValue(realtype r_value, realtype r_delta,
                             realtype r_min, realtype r_max)
{
    if (r_delta <= 0)
        return r_value;
    realtype rounded = r_min + (realtype)floor((r_value - r_min) / r_delta + 0.5) * r_delta;
    if (rounded < r_min)
        rounded = r_min;
    if (rounded > r_max)
        rounded = r_max;
    return rounded;
}

realtype mthCalcClosestNiceValue(realtype r_input_value, realtype r_num_places)
{
    (void)r_num_places;
    if (r_input_value == 0)
        return 0;
    realtype sign = (r_input_value < 0) ? -1 : 1;
    double value = fabs((double)r_input_value);
    double exponent = floor(log10(value));
    double scale = pow(10.0, exponent);
    double mantissa = value / scale;
    const double nice[] = {1, 1.05, 1.1, 1.2, 1.25, 1.5, 2, 2.5, 3, 4, 5, 6, 8, 10};
    double best = nice[0];
    double best_diff = fabs(mantissa - best);
    for (size_t i = 1; i < sizeof(nice) / sizeof(nice[0]); i++) {
        double diff = fabs(mantissa - nice[i]);
        if (diff < best_diff) {
            best_diff = diff;
            best = nice[i];
        }
    }
    return (realtype)(sign * best * scale);
}

int mthMidiOctaveFreqsPara(realtype *freqs, int num_pts)
{
    if (freqs == NULL || num_pts <= 0)
        return NOT_OKAY;
    /* Log-spaced note frequencies from 20 Hz to 20 kHz, snapped to
     * the nearest semitone of A440 tuning. */
    for (int i = 0; i < num_pts; i++) {
        double frac = (num_pts == 1) ? 0 : (double)i / (num_pts - 1);
        double freq = 20.0 * pow(1000.0, frac);
        double semitones = 12.0 * log2(freq / 440.0);
        double snapped = 440.0 * pow(2.0, round(semitones) / 12.0);
        freqs[i] = (realtype)snapped;
    }
    freqs[0] = 20.0f;
    if (num_pts > 1)
        freqs[num_pts - 1] = 20000.0f;
    return OKAY;
}

int mthConvertIntBufToRealtype(int i_num_samples, int i_bps, int i_valid_bits,
                               short int *sip_in, float *rp_out)
{
    (void)i_valid_bits;
    if (sip_in == NULL || rp_out == NULL)
        return NOT_OKAY;
    if (i_bps == 16) {
        for (int i = 0; i < i_num_samples; i++)
            rp_out[i] = (float)sip_in[i] / (float)MTH_16_BIT_REAL_CONVERSION_FACTOR;
    } else if (i_bps == 8) {
        unsigned char *bp_in = (unsigned char *)sip_in;
        for (int i = 0; i < i_num_samples; i++)
            rp_out[i] = ((float)bp_in[i] - 128.0f) / (float)MTH_8_BIT_REAL_CONVERSION_FACTOR;
    } else if (i_bps == 24) {
        unsigned char *bp_in = (unsigned char *)sip_in;
        for (int i = 0; i < i_num_samples; i++) {
            int value = bp_in[i * 3] | (bp_in[i * 3 + 1] << 8) | (bp_in[i * 3 + 2] << 16);
            if (value & 0x800000)
                value |= ~0xffffff;
            rp_out[i] = (float)value / (float)MTH_24_BIT_REAL_CONVERSION_FACTOR;
        }
    } else if (i_bps == 32) {
        int *ip_in = (int *)sip_in;
        for (int i = 0; i < i_num_samples; i++)
            rp_out[i] = (float)((double)ip_in[i] / MTH_32_BIT_REAL_CONVERSION_FACTOR);
    } else {
        return NOT_OKAY;
    }
    return OKAY;
}

int mthConvertRealtypeBufToIntBuf(int i_num_samples, int i_bps, int i_valid_bits,
                                  float *rp_in, short int *sip_out)
{
    (void)i_valid_bits;
    if (rp_in == NULL || sip_out == NULL)
        return NOT_OKAY;
    if (i_bps == 16) {
        for (int i = 0; i < i_num_samples; i++) {
            double v = (double)rp_in[i] * MTH_16_BIT_REAL_CONVERSION_FACTOR;
            if (v > 32767) v = 32767;
            if (v < -32768) v = -32768;
            sip_out[i] = (short int)v;
        }
    } else if (i_bps == 8) {
        unsigned char *bp_out = (unsigned char *)sip_out;
        for (int i = 0; i < i_num_samples; i++) {
            double v = (double)rp_in[i] * MTH_8_BIT_REAL_CONVERSION_FACTOR + 128.0;
            if (v > 255) v = 255;
            if (v < 0) v = 0;
            bp_out[i] = (unsigned char)v;
        }
    } else if (i_bps == 24) {
        unsigned char *bp_out = (unsigned char *)sip_out;
        for (int i = 0; i < i_num_samples; i++) {
            double v = (double)rp_in[i] * MTH_24_BIT_REAL_CONVERSION_FACTOR;
            if (v > 8388607) v = 8388607;
            if (v < -8388608) v = -8388608;
            int value = (int)v;
            bp_out[i * 3] = value & 0xff;
            bp_out[i * 3 + 1] = (value >> 8) & 0xff;
            bp_out[i * 3 + 2] = (value >> 16) & 0xff;
        }
    } else if (i_bps == 32) {
        int *ip_out = (int *)sip_out;
        for (int i = 0; i < i_num_samples; i++) {
            double v = (double)rp_in[i] * MTH_32_BIT_REAL_CONVERSION_FACTOR;
            if (v > 2147483647.0) v = 2147483647.0;
            if (v < -2147483648.0) v = -2147483648.0;
            ip_out[i] = (int)v;
        }
    } else {
        return NOT_OKAY;
    }
    return OKAY;
}

int pstrCalcLocationOfStrInStr_Wide(wchar_t *wcp_str, wchar_t *wcp_substr,
                                    int i_start_location, int *ip_location,
                                    int *ip_found)
{
    if (wcp_str == NULL || wcp_substr == NULL || ip_location == NULL || ip_found == NULL)
        return NOT_OKAY;
    *ip_found = IS_FALSE;
    *ip_location = -1;
    if (i_start_location < 0)
        i_start_location = 0;
    if ((size_t)i_start_location > wcslen(wcp_str))
        return OKAY;
    const wchar_t *found = wcsstr(wcp_str + i_start_location, wcp_substr);
    if (found != NULL) {
        *ip_found = IS_TRUE;
        *ip_location = (int)(found - wcp_str);
    }
    return OKAY;
}

int pstrCovertWideCharStringToUTF8String_WithAlloc(wchar_t *wcp_in,
                                                   char **cpp_out,
                                                   int *ip_out_len)
{
    if (wcp_in == NULL || cpp_out == NULL)
        return NOT_OKAY;
    size_t needed = wcstombs(NULL, wcp_in, 0);
    if (needed == (size_t)-1)
        return NOT_OKAY;
    *cpp_out = (char *)malloc(needed + 1);
    if (*cpp_out == NULL)
        return NOT_OKAY;
    wcstombs(*cpp_out, wcp_in, needed + 1);
    if (ip_out_len != NULL)
        *ip_out_len = (int)needed;
    return OKAY;
}

int pstrCovertUTF8StringToWideCharString_WithAlloc(char *cp_in,
                                                   wchar_t **wcpp_out,
                                                   int *ip_out_len)
{
    if (cp_in == NULL || wcpp_out == NULL)
        return NOT_OKAY;
    size_t needed = mbstowcs(NULL, cp_in, 0);
    if (needed == (size_t)-1)
        return NOT_OKAY;
    *wcpp_out = (wchar_t *)malloc((needed + 1) * sizeof(wchar_t));
    if (*wcpp_out == NULL)
        return NOT_OKAY;
    mbstowcs(*wcpp_out, cp_in, needed + 1);
    if (ip_out_len != NULL)
        *ip_out_len = (int)needed;
    return OKAY;
}

/* Legacy DSP hardware-board access (hrdwr.h): no such hardware here. */
/* hrdwr.h declares these with C++ linkage, but callers declare
 * them extern "C"; match the callers. */
extern "C" {
int comHrdwrGetChar(int, long *) { return NOT_OKAY; }
int comHrdwrPutChar(int, long) { return NOT_OKAY; }
int comHrdwrProcessWaveBuffer(int, long *, long, int, int) { return NOT_OKAY; }
int hrdwrReadXferRegIfFullAndNotBusy(unsigned short, short *, long *, short *)
{ return NOT_OKAY; }
int comHrdEepromReadUlong(int, unsigned short, unsigned long *) { return NOT_OKAY; }
int comHrdEepromWriteUlong(int, unsigned int, unsigned long) { return NOT_OKAY; }
}
