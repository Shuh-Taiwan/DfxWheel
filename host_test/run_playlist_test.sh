#!/usr/bin/env bash
# Compiles PlaylistLogic + its host test with any JDK 17 and runs it.
set -euo pipefail
cd "$(dirname "$0")/.."
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if ! command -v "$JAVAC" >/dev/null 2>&1 && [ -x ../.android-toolchain/jdk/bin/javac ]; then
    JAVAC=../.android-toolchain/jdk/bin/javac
    JAVA=../.android-toolchain/jdk/bin/java
fi
mkdir -p build/playlist-test
"$JAVAC" -encoding UTF-8 -d build/playlist-test \
    src/com/js/dfxplay/PlaylistLogic.java host_test/java/PlaylistLogicTest.java
"$JAVA" -cp build/playlist-test PlaylistLogicTest
