#!/bin/bash
# DfxWheel host offline DSP test (new code, AGPL-3.0).
# Builds the ported DfxDsp engine for Linux x86_64 with
# AddressSanitizer and runs host_test/test_dsp.cpp.
# Usage: ./host_test/run_host_test.sh [asan|plain]
set -euo pipefail
cd "$(dirname "$0")/.."
MODE="${1:-asan}"
export TMPDIR="$PWD/build/tmp"
mkdir -p build/tmp "build/host_${MODE}_obj"
OBJ="build/host_${MODE}_obj"
if [ "$MODE" = "asan" ]; then
    SAN="-fsanitize=address -g -O1 -U_FORTIFY_SOURCE -D_FORTIFY_SOURCE=0"
else
    SAN="-O2 -g"
fi
DEFS="-D__ANDROID__ -DPT_NON_MFC -DDSPSOFT_TARGET -DPT_DSP_BUILD=PT_DSP_DFX -DNDEBUG"
INCS="-Ihost_test/shim -Inative/shim -Inative/dsp/include -Inative/dsp/ptutil/include -Inative/dsp"
while read -r f; do
    out="$OBJ/$(echo "$f" | tr '/' '_').o"
    case "$f" in
        *.c) cc="gcc -std=gnu11" ;;
        *) cc="g++ -std=gnu++17" ;;
    esac
    $cc $SAN -w $DEFS $INCS -include windows.h -c "native/dsp/$f" -o "$out"
done < native/dsp_sources.txt
for f in native/shim/win_shim.cpp native/shim/mth_pstr_shim.cpp; do
    g++ $SAN -w -std=gnu++17 $DEFS $INCS -include windows.h \
        -c "$f" -o "$OBJ/$(basename "$f").o"
done
g++ $SAN -w -std=gnu++17 $DEFS $INCS -include windows.h \
    host_test/test_dsp.cpp "$OBJ"/*.o -lm -o "build/host_test_${MODE}"
"./build/host_test_${MODE}"
