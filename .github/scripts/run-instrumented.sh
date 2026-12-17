#!/usr/bin/env bash
# Runs the app's instrumented tests from prebuilt APKs on a running emulator, without
# Gradle, so the emulator jobs don't build anything. Prints each failure with its stack
# trace, writes the raw output and a JUnit XML report to $3, and fails if any test failed.
set -euo pipefail
APP_APK="$1"; TEST_APK="$2"; OUT="$3"
PKG=ca.salmanfs.hifzcompanion
mkdir -p "$OUT"
adb uninstall "$PKG.test" >/dev/null 2>&1 || true
adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install -t "$APP_APK"
adb install -t "$TEST_APK"
adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" | tee "$OUT/instrument.txt"
python3 "$(dirname "$0")/instrument_report.py" "$OUT/instrument.txt" "$OUT/instrumented-tests.xml"
