#!/usr/bin/env bash
# After :app:assembleWorkContinuity, run desktop checks for the pure benchmark
# state transitions and Android crash label mapping. No phone is simulated.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
SDK="${ANDROID_HOME:-${ANDROID_SDK_ROOT:-}}"
JAR="${ANDROID_PLATFORM_JAR:-$SDK/platforms/android-36/android.jar}"
CLASSES="${RECORDER_CLASSES:-$ROOT/app/build/intermediates/javac/workContinuity/compileWorkContinuityJavaWithJavac/classes}"
test -f "$JAR" || { echo "Set ANDROID_PLATFORM_JAR or ANDROID_HOME" >&2; exit 1; }
test -d "$CLASSES" || { echo "Build :app:assembleWorkContinuity first" >&2; exit 1; }
OUT=$(mktemp -d); trap 'rm -rf "$OUT"' EXIT
CP="$JAR:$CLASSES"
javac -encoding UTF-8 -cp "$CP" -d "$OUT" \
  "$ROOT/tools/benchmark-tests/BenchmarkStateTest.java" "$ROOT/tools/crash-tests/CrashLabels.java"
java -cp "$OUT:$CP" com.hakunaalabs.screenrecorder.prototype.BenchmarkStateTest
java -cp "$OUT:$CP" com.hakunaalabs.screenrecorder.prototype.CrashLabels
