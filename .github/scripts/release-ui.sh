#!/usr/bin/env bash
# UI Automator tests on the installed release build (the releasetest module), run after
# release-smoke.sh, which leaves the upgraded 1.1.2 data in place:
#   1. Every screen, each also in landscape, with screenshots.
#   2. Every screen again with large text and display size, with screenshots.
#   3. Reminder alarms, delivery in deep idle and after a reboot (reminders.sh).
#   4. A fresh install with the network off (clears the app's data, so it runs last).
# Runs them all even if one fails, saves the screenshots to $2/screenshots, and fails if
# any test failed or the app crashed.
set -uo pipefail
TEST_APK="$1"; OUT="$2"
PKG=ca.salmanfs.hifzcompanion
TEST_PKG=$PKG.releasetest
REPORT="$(dirname "$0")/instrument_report.py"
mkdir -p "$OUT"
failed=0

adb uninstall "$TEST_PKG" >/dev/null 2>&1 || true
adb install -t "$TEST_APK" || exit 1
RUNNER=$(adb shell pm list instrumentation | tr -d '\r' | grep -o "instrumentation:$TEST_PKG/[^ ]*" | head -1 | cut -d: -f2)
[ -n "$RUNNER" ] || { echo "::error::The release UI tests' runner isn't installed"; exit 1; }

run_tests() {
  local name="$1"; shift
  adb logcat -c 2>/dev/null || true
  adb shell am instrument -w -r "$@" "$RUNNER" | tee "$OUT/$name.txt"
  python3 "$REPORT" "$OUT/$name.txt" "$OUT/$name.xml" || failed=1
  adb logcat -d > "$OUT/logcat-$name.txt" 2>/dev/null || true
  if grep -A 40 -E "FATAL EXCEPTION|ANR in $PKG" "$OUT/logcat-$name.txt" | grep -q "$PKG"; then
    echo "::error::The app crashed or stopped responding during $name"
    grep -A 40 -E "FATAL EXCEPTION|ANR in $PKG" "$OUT/logcat-$name.txt" | head -80
    failed=1
  fi
}

CLASS=ca.salmanfs.hifzcompanion.releasetest
run_tests ui-every-screen -e class "$CLASS.EveryScreenTest" -e run default

DENSITY=$(adb shell wm density | tr -d '\r' | grep -oE 'Physical density: [0-9]+' | grep -oE '[0-9]+')
adb shell settings put system font_scale 1.3
adb shell wm density $((${DENSITY:-420} * 5 / 4))
sleep 3
run_tests ui-every-screen-large -e class "$CLASS.EveryScreenTest" -e run large -e rotate false
adb shell settings put system font_scale 1.0
adb shell wm density reset
sleep 3

# Reminder alarms, idle delivery and a reboot, with the same data.
bash "$(dirname "$0")/reminders.sh" "$OUT/reminders" || { echo "::error::Reminder checks failed"; failed=1; }

run_tests ui-fresh-install-offline -e class "$CLASS.FreshInstallOfflineTest" -e run fresh-install

# The screenshots are in the test app's own files; adb root reaches them on emulator images.
adb root >/dev/null 2>&1
adb wait-for-device
for _ in $(seq 1 30); do adb shell id -u 2>/dev/null | tr -d '\r' | grep -qx 0 && break; sleep 1; done
adb pull "/data/data/$TEST_PKG/files/screenshots" "$OUT/" >/dev/null || echo "::warning::Couldn't copy the screenshots"
adb unroot >/dev/null 2>&1 || true
for f in "$OUT"/screenshots/*/*.txt; do [ -f "$f" ] && { echo "$f:"; cat "$f"; }; done

[ "$failed" = 0 ] && echo "Release UI tests passed"
exit "$failed"
