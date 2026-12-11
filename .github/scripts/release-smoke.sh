#!/usr/bin/env bash
# Release-build smoke test on a running emulator.
#   1. Install the previous release (main), use it with random input.
#   2. Install this branch's release over it without uninstalling (an upgrade).
#   3. Launch it and use it with random input.
# Fails if the app crashes (or stops responding) at any point. R8-shrunk code
# isn't covered by the unit or instrumented tests, which is why this exists.
set -euo pipefail
BASE_APK="$1"; HEAD_APK="$2"; OUT="$3"
PKG=ca.salmanfs.hifzcompanion
mkdir -p "$OUT"

# Clearing the log sometimes fails on older emulators ("failed to clear the 'main' log").
# Retry, and if it still fails, read only what was logged from now on.
SINCE=""
clear_log() {
  for _ in 1 2 3 4 5; do
    if adb logcat -c; then SINCE=""; return; fi
    sleep 2
  done
  SINCE=$(adb shell date +%s.000 | tr -d '\r')
  echo "::warning::Couldn't clear the log, so reading it from $SINCE (device time) instead"
}

check_alive_and_no_crash() {
  local stage="$1"
  adb logcat -d ${SINCE:+-T "$SINCE"} > "$OUT/logcat-$stage.txt" || true
  if grep -E "FATAL EXCEPTION|ANR in $PKG" "$OUT/logcat-$stage.txt" | grep -q .; then
    echo "::error::Crash or ANR during $stage"
    grep -A 40 -E "FATAL EXCEPTION|ANR in $PKG" "$OUT/logcat-$stage.txt" | head -120
    exit 1
  fi
}

launch() {
  adb shell am start -W -n "$PKG/.MainActivity"
  sleep 5
  adb shell pidof "$PKG" > /dev/null || { echo "::error::$PKG is not running after launch"; adb logcat -d | tail -200; exit 1; }
}

monkey() {
  # -p keeps the monkey inside the app. A fixed seed makes failures repeatable.
  adb shell monkey -p "$PKG" -s "$1" --throttle 150 --pct-syskeys 0 --pct-appswitch 0 \
    --ignore-security-exceptions -v 600 > "$OUT/monkey-$2.txt" 2>&1 || {
      echo "::error::monkey reported a failure during $2"; tail -60 "$OUT/monkey-$2.txt"; check_alive_and_no_crash "$2"; exit 1; }
}

adb uninstall "$PKG" >/dev/null 2>&1 || true
clear_log
adb install "$BASE_APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
launch
monkey 11 base
check_alive_and_no_crash base

clear_log
adb install -r "$HEAD_APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
launch
check_alive_and_no_crash upgrade-launch
monkey 22 head
monkey 33 head-2
check_alive_and_no_crash head
echo "Release smoke test passed"
