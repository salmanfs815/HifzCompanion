#!/usr/bin/env bash
# UI Automator tests on the installed release build (the releasetest module), run after
# release-smoke.sh, which leaves the upgraded 1.1.2 data in place:
#   1. Every screen, each also in landscape, with screenshots. The app's test switch is on for
#      this and step 2, so the weekly summary card, the scheduler suggestion and an Extra page
#      show whatever the day.
#   2. Every screen again with large text and display size, with screenshots.
#   3. Reminder alarms, delivery in deep idle and after a reboot (reminders.sh).
#   4. A fresh install with Wi-Fi and mobile data off (clears the app's data, so it runs last).
# Runs them all even if one fails, saves the screenshots to $2/screenshots, and fails if
# any test failed or the app crashed.
set -uo pipefail
TEST_APK="$1"; OUT="$2"
PKG=ca.salmanfs.hifzcompanion
TEST_PKG=$PKG.releasetest
REPORT="$(dirname "$0")/instrument_report.py"
mkdir -p "$OUT"
failed=0

become_root() {
  adb root >/dev/null 2>&1
  adb wait-for-device
  for _ in $(seq 1 30); do adb shell id -u 2>/dev/null | tr -d '\r' | grep -qx 0 && return 0; sleep 1; done
  echo "::warning::adb root didn't take effect"
}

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
  # Only the app's own crashes: a shell command such as svc can crash in its own process too.
  if grep -A 3 "FATAL EXCEPTION" "$OUT/logcat-$name.txt" | grep -q "Process: $PKG," || grep -qE "ANR in $PKG( |\$)" "$OUT/logcat-$name.txt"; then
    echo "::error::The app crashed or stopped responding during $name"
    grep -A 40 -E "Process: $PKG,|ANR in $PKG" "$OUT/logcat-$name.txt" | head -80
    failed=1
  fi
}

# The test switch (FileTestSwitches in the app): a file in the app's private storage, which only
# root can create. It takes the app's owner and SELinux label, as release-smoke.sh does.
SWITCH_DATA=/data/data/$PKG/files
SWITCH="$SWITCH_DATA/test-show-day-specific-items"
become_root
APP_UID=$(adb shell stat -c %u "/data/data/$PKG" | tr -d '\r')
APP_CONTEXT=$(adb shell ls -Zd "/data/data/$PKG" | tr -d '\r' | awk '{print $1}')
adb shell "mkdir -p $SWITCH_DATA && touch $SWITCH && chown $APP_UID:$APP_UID $SWITCH_DATA $SWITCH && chcon $APP_CONTEXT $SWITCH_DATA $SWITCH"
adb shell ls -lZ "$SWITCH" || echo "::error::Couldn't turn on the test switch"

CLASS=ca.salmanfs.hifzcompanion.releasetest
# The suggestion is left for the large-text run, which dismisses it.
run_tests ui-every-screen -e class "$CLASS.EveryScreenTest" -e run default -e day_items on -e dismiss_suggestion false

DENSITY=$(adb shell wm density | tr -d '\r' | grep -oE 'Physical density: [0-9]+' | grep -oE '[0-9]+')
adb shell settings put system font_scale 1.3
adb shell wm density $((${DENSITY:-420} * 5 / 4))
sleep 3
run_tests ui-every-screen-large -e class "$CLASS.EveryScreenTest" -e run large -e rotate false -e day_items on
adb shell rm -f "$SWITCH"
adb shell settings put system font_scale 1.0
adb shell wm density reset
sleep 3

# Reminder alarms, idle delivery and a reboot, with the same data.
bash "$(dirname "$0")/reminders.sh" "$OUT/reminders" || { echo "::error::Reminder checks failed"; failed=1; }

# Network off for the fresh install. svc needs root on older Android versions, which reminders.sh
# left on; check that it took effect rather than trust it.
become_root
adb shell svc wifi disable; adb shell svc data disable
sleep 5
WIFI=$(adb shell dumpsys wifi | tr -d '\r' | grep -m1 -o "Wi-Fi is [a-z]*")
DATA=$(adb shell settings get global mobile_data | tr -d '\r')
echo "Network for the fresh install: $WIFI, mobile data ${DATA}"
if [ "$WIFI" = "Wi-Fi is disabled" ] && [ "$DATA" != 1 ]; then
  run_tests ui-fresh-install-offline -e class "$CLASS.FreshInstallOfflineTest" -e run fresh-install
else
  echo "::error::Couldn't turn the network off for the fresh install test"; failed=1
fi
adb shell svc wifi enable; adb shell svc data enable

# The screenshots are in the test app's own files; adb root reaches them on emulator images.
become_root
adb pull "/data/data/$TEST_PKG/files/screenshots" "$OUT/" >/dev/null || echo "::warning::Couldn't copy the screenshots"
adb unroot >/dev/null 2>&1 || true
for f in "$OUT"/screenshots/*/*.txt; do [ -f "$f" ] && { echo "$f:"; cat "$f"; }; done

[ "$failed" = 0 ] && echo "Release UI tests passed"
exit "$failed"
