#!/usr/bin/env bash
# Compiles UpdateLogic + its host test with any JDK 17 and runs it.
set -euo pipefail
cd "$(dirname "$0")/.."
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if ! command -v "$JAVAC" >/dev/null 2>&1 && [ -x ../.android-toolchain/jdk/bin/javac ]; then
    JAVAC=../.android-toolchain/jdk/bin/javac
    JAVA=../.android-toolchain/jdk/bin/java
fi
mkdir -p build/update-test
"$JAVAC" -encoding UTF-8 -d build/update-test \
    src/com/js/dfxplay/UpdateLogic.java host_test/java/UpdateLogicTest.java
"$JAVA" -cp build/update-test UpdateLogicTest
