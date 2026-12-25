#!/usr/bin/env bash
# Compiles ImportPlacementLogic + its host test with any JDK 17 and runs it.
set -euo pipefail
cd "$(dirname "$0")/.."
JAVAC="${JAVA_HOME:+$JAVA_HOME/bin/}javac"
JAVA="${JAVA_HOME:+$JAVA_HOME/bin/}java"
if ! command -v "$JAVAC" >/dev/null 2>&1 && [ -x ../.android-toolchain/jdk/bin/javac ]; then
    JAVAC=../.android-toolchain/jdk/bin/javac
    JAVA=../.android-toolchain/jdk/bin/java
fi
mkdir -p build/placement-test
"$JAVAC" -encoding UTF-8 -d build/placement-test \
    src/com/js/dfxplay/ImportPlacementLogic.java host_test/java/ImportPlacementLogicTest.java
"$JAVA" -cp build/placement-test ImportPlacementLogicTest
