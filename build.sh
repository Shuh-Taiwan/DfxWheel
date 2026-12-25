#!/usr/bin/env bash
# DfxWheel build script (no Gradle).
#
# Requirements:
#   - JDK 17 (javac, keytool)
#   - Android SDK platform android-33, build-tools 34.0.0
#   - Android NDK r27c (for the arm64-v8a native library)
#
# Toolchain locations are taken from environment variables when set:
#   JAVA_HOME, ANDROID_SDK_ROOT (or ANDROID_HOME), ANDROID_NDK_ROOT
# Otherwise the script looks for a sibling ../.android-toolchain
# directory with jdk/, sdk/ and android-ndk-r27c/ inside, which is
# how the development workspace is laid out. No absolute paths are
# hardcoded.
#
# Signing: without a release keystore this produces a debug-signed
# APK for testing. For a release build, provide:
#   RELEASE_KEYSTORE=/path/to/keystore RELEASE_KEY_ALIAS=alias \
#   RELEASE_STORE_PASS=... RELEASE_KEY_PASS=... ./build.sh
set -euo pipefail

cd "$(dirname "$0")"
ROOT="$PWD"
BUILD="$ROOT/build"
mkdir -p "$BUILD/tmp" "$BUILD/classes" "$BUILD/gen" "$BUILD/lib/arm64-v8a"
export TMPDIR="$BUILD/tmp"

# ---- toolchain discovery -------------------------------------------------
if [ -z "${JAVA_HOME:-}" ] && [ -d "$ROOT/../.android-toolchain/jdk" ]; then
    JAVA_HOME="$ROOT/../.android-toolchain/jdk"
fi
if [ -n "${JAVA_HOME:-}" ]; then
    export PATH="$JAVA_HOME/bin:$PATH"
    JAVAC="$JAVA_HOME/bin/javac"
    KEYTOOL="$JAVA_HOME/bin/keytool"
else
    JAVAC="$(command -v javac)"
    KEYTOOL="$(command -v keytool)"
fi

SDK_ROOT="${ANDROID_SDK_ROOT:-${ANDROID_HOME:-}}"
if [ -z "$SDK_ROOT" ] && [ -d "$ROOT/../.android-toolchain/sdk" ]; then
    SDK_ROOT="$ROOT/../.android-toolchain/sdk"
fi
if [ -z "$SDK_ROOT" ]; then
    echo "error: set ANDROID_SDK_ROOT (or ANDROID_HOME) to your Android SDK" >&2
    exit 1
fi

NDK_ROOT="${ANDROID_NDK_ROOT:-}"
if [ -z "$NDK_ROOT" ] && [ -d "$ROOT/../.android-toolchain/android-ndk-r27c" ]; then
    NDK_ROOT="$ROOT/../.android-toolchain/android-ndk-r27c"
fi
if [ -z "$NDK_ROOT" ]; then
    echo "error: set ANDROID_NDK_ROOT to your Android NDK (r27c tested)" >&2
    exit 1
fi

BUILD_TOOLS="$SDK_ROOT/build-tools/34.0.0"
ANDROID_JAR="$SDK_ROOT/platforms/android-33/android.jar"
NDK_BIN="$NDK_ROOT/toolchains/llvm/prebuilt/linux-x86_64/bin"
CLANG="$NDK_BIN/aarch64-linux-android26-clang"
CLANGXX="$NDK_BIN/aarch64-linux-android26-clang++"
for f in "$JAVAC" "$BUILD_TOOLS/aapt2" "$BUILD_TOOLS/d8" "$BUILD_TOOLS/zipalign" \
         "$BUILD_TOOLS/apksigner" "$ANDROID_JAR" "$CLANG" "$CLANGXX"; do
    if [ ! -e "$f" ]; then
        echo "error: missing required tool/file: $f" >&2
        exit 1
    fi
done

# ---- native library (arm64-v8a) ------------------------------------------
echo "== native: libdfxplay.so (arm64-v8a) =="
NATIVE_OBJ="$BUILD/native-obj"
mkdir -p "$NATIVE_OBJ"
DEFS="-DPT_NON_MFC -DDSPSOFT_TARGET -DPT_DSP_BUILD=PT_DSP_DFX -DNDEBUG"
INCLUDES="-Inative/shim -Inative/dsp/include -Inative/dsp/ptutil/include -Inative/dsp/ptutil/dfxp -Inative/dsp"
CFLAGS="-O2 -fPIC -Wall -Wno-unused-parameter -Wno-unused-variable -Wno-unused-but-set-variable"
CXXFLAGS="$CFLAGS -std=c++17"

OBJECTS=()
compile_native() {
    local src="$1"
    local obj="$NATIVE_OBJ/$(echo "$src" | tr '/' '_').o"
    OBJECTS+=("$obj")
    if [ -f "$obj" ] && [ "$obj" -nt "$src" ] && [ "$obj" -nt native/shim/windows.h ]; then
        return
    fi
    case "$src" in
        *.c)
            "$CLANG" $DEFS $INCLUDES $CFLAGS -std=c11 \
                -include native/shim/windows.h -c "$src" -o "$obj"
            ;;
        *)
            "$CLANGXX" $DEFS $INCLUDES $CXXFLAGS \
                -include native/shim/windows.h -c "$src" -o "$obj"
            ;;
    esac
}

while IFS= read -r src; do
    [ -n "$src" ] && compile_native "native/dsp/$src"
done < native/dsp_sources.txt
compile_native native/shim/win_shim.cpp
compile_native native/shim/mth_pstr_shim.cpp
compile_native native/jni/dfxplay_jni.cpp

# -static-libstdc++: link libc++ statically. Without it the .so
# depends on libc++_shared.so, which is not packaged in the APK and
# is not a system library, so System.loadLibrary fails on device
# with UnsatisfiedLinkError at startup.
"$CLANGXX" -shared -static-libstdc++ \
    -o "$BUILD/lib/arm64-v8a/libdfxplay.so" \
    "${OBJECTS[@]}" -llog -lm
echo "libdfxplay.so: $(stat -c%s "$BUILD/lib/arm64-v8a/libdfxplay.so") bytes"

# ---- resources + manifest -------------------------------------------------
echo "== resources =="
"$BUILD_TOOLS/aapt2" compile --dir res -o "$BUILD/compiled_res.zip"
"$BUILD_TOOLS/aapt2" link \
    -I "$ANDROID_JAR" \
    --manifest AndroidManifest.xml \
    --java "$BUILD/gen" \
    -o "$BUILD/unsigned.apk" \
    "$BUILD/compiled_res.zip"

# ---- Java -----------------------------------------------------------------
echo "== java =="
find src "$BUILD/gen" -name '*.java' > "$BUILD/sources.txt"
"$JAVAC" -encoding UTF-8 -source 17 -target 17 \
    -cp "$ANDROID_JAR" -d "$BUILD/classes" @"$BUILD/sources.txt"
"$BUILD_TOOLS/d8" --lib "$ANDROID_JAR" --min-api 26 \
    --output "$BUILD" $(find "$BUILD/classes" -name '*.class')

# ---- package ---------------------------------------------------------------
echo "== package =="
cp "$BUILD/unsigned.apk" "$BUILD/packaged.apk"
(cd "$BUILD" && zip -q packaged.apk classes.dex)
(cd "$BUILD" && zip -q packaged.apk lib/arm64-v8a/libdfxplay.so)
"$BUILD_TOOLS/zipalign" -f -p 4 "$BUILD/packaged.apk" "$BUILD/aligned.apk"

if [ -n "${RELEASE_KEYSTORE:-}" ]; then
    "$BUILD_TOOLS/apksigner" sign \
        --ks "$RELEASE_KEYSTORE" \
        --ks-key-alias "${RELEASE_KEY_ALIAS:?set RELEASE_KEY_ALIAS}" \
        --ks-pass "pass:${RELEASE_STORE_PASS:?set RELEASE_STORE_PASS}" \
        --key-pass "pass:${RELEASE_KEY_PASS:?set RELEASE_KEY_PASS}" \
        --out "$ROOT/DfxWheel.apk" "$BUILD/aligned.apk"
    echo "signed with release keystore"
else
    KEYSTORE="$BUILD/debug.keystore"
    if [ ! -f "$KEYSTORE" ]; then
        "$KEYTOOL" -genkeypair -keystore "$KEYSTORE" \
            -storepass android -keypass android \
            -alias androiddebugkey -keyalg RSA -keysize 2048 \
            -validity 10000 -dname "CN=Android Debug,O=Android,C=US" >/dev/null 2>&1
    fi
    "$BUILD_TOOLS/apksigner" sign \
        --ks "$KEYSTORE" --ks-key-alias androiddebugkey \
        --ks-pass pass:android --key-pass pass:android \
        --out "$ROOT/DfxWheel.apk" "$BUILD/aligned.apk"
    echo "signed with debug keystore (testing only, not for release)"
fi

"$BUILD_TOOLS/apksigner" verify "$ROOT/DfxWheel.apk"
echo "APK: $ROOT/DfxWheel.apk ($(stat -c%s "$ROOT/DfxWheel.apk") bytes)"
sha256sum "$ROOT/DfxWheel.apk"
