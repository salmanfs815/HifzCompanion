#!/usr/bin/env bash
# Release-build smoke test on a running emulator.
#   1. Install the previous release (the latest release tag), use it with random input.
#   2. Install this branch's release over it without uninstalling (an upgrade).
#   3. Launch it and use it with random input.
#   4. Upgrade with real data: install 1.1.2 (FIXTURE_BASE_APK, the release whose formats
#      .github/scripts/upgrade_fixture.py writes), give it a prepared database and settings,
#      open it, upgrade, open the new version, and compare the data before and after.
#      The upgraded data is left in place, as it was before the last random input, for
#      release-ui.sh.
# Fails if the app crashes (or stops responding) at any point, or if the upgrade loses
# or wrongly changes data. R8-shrunk code isn't covered by the unit or instrumented
# tests, which is why this exists.
set -euo pipefail
BASE_APK="$1"; HEAD_APK="$2"; OUT="$3"; FIXTURE_BASE_APK="${4:-$1}"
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

# --- 4. Upgrade with real data ---------------------------------------------------------
# Release builds aren't debuggable, so run-as can't reach the app's files; the
# google_apis emulator images allow adb root instead.
DATA="/data/data/$PKG"
TODAY=$(adb shell date +%Y-%m-%d | tr -d '\r')
ZONE=$(adb shell getprop persist.sys.timezone | tr -d '\r')
python3 "$(dirname "$0")/upgrade_fixture.py" make "$OUT/fixture" "$TODAY" "${ZONE:-UTC}"

adb uninstall "$PKG" >/dev/null 2>&1 || true
adb install "$FIXTURE_BASE_APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
launch
adb shell am force-stop "$PKG"
adb root >/dev/null
adb wait-for-device
for _ in $(seq 1 30); do adb shell id -u 2>/dev/null | tr -d '\r' | grep -qx 0 && break; sleep 1; done
APP_UID=$(adb shell stat -c %u "$DATA" | tr -d '\r')
APP_CONTEXT=$(adb shell ls -Zd "$DATA" | tr -d '\r' | awk '{print $1}')
echo "App data: uid $APP_UID, SELinux context $APP_CONTEXT"
adb shell "mkdir -p $DATA/databases $DATA/files/datastore && rm -f $DATA/databases/hifz_companion.db* $DATA/files/datastore/user_settings.preferences_pb"
adb push "$OUT/fixture/hifz_companion.db" "$DATA/databases/hifz_companion.db" >/dev/null
adb push "$OUT/fixture/user_settings.preferences_pb" "$DATA/files/datastore/user_settings.preferences_pb" >/dev/null
adb shell "chown -R $APP_UID:$APP_UID $DATA/databases $DATA/files && chcon -R $APP_CONTEXT $DATA/databases $DATA/files"

pull_data() {
  mkdir -p "$1"
  adb shell am force-stop "$PKG"
  sleep 2
  for f in hifz_companion.db hifz_companion.db-wal hifz_companion.db-shm; do
    adb pull "$DATA/databases/$f" "$1/$f" >/dev/null 2>&1 || true
  done
  adb pull "$DATA/files/datastore/user_settings.preferences_pb" "$1/user_settings.preferences_pb" >/dev/null
}

clear_log
launch
check_alive_and_no_crash data-base
pull_data "$OUT/data-before"

clear_log
adb install -r "$HEAD_APK"
adb shell pm grant "$PKG" android.permission.POST_NOTIFICATIONS 2>/dev/null || true
launch
# The schedule upgrade runs in the background after launch.
sleep 10
check_alive_and_no_crash data-upgrade
pull_data "$OUT/data-after"
python3 "$(dirname "$0")/upgrade_fixture.py" check "$OUT/data-before" "$OUT/data-after" "$TODAY" "${ZONE:-UTC}"
launch
monkey 44 data-head
check_alive_and_no_crash data-head

# release-ui.sh runs next on this data. The monkey can press "Not now" or "Use these" on the
# scheduler suggestion, dismiss the weekly summary card or change settings, and the app rightly
# keeps those choices even with the test switch on, so put the upgraded data back as it was
# before the monkey.
adb shell am force-stop "$PKG"
adb shell "rm -f $DATA/databases/hifz_companion.db* $DATA/files/datastore/user_settings.preferences_pb"
for f in hifz_companion.db hifz_companion.db-wal hifz_companion.db-shm; do
  if [ -f "$OUT/data-after/$f" ]; then adb push "$OUT/data-after/$f" "$DATA/databases/$f" >/dev/null; fi
done
adb push "$OUT/data-after/user_settings.preferences_pb" "$DATA/files/datastore/user_settings.preferences_pb" >/dev/null
adb shell "chown -R $APP_UID:$APP_UID $DATA/databases $DATA/files && chcon -R $APP_CONTEXT $DATA/databases $DATA/files"
adb unroot >/dev/null 2>&1 || true
# Leaving root restarts adb on the device, which is offline for a moment. Wait until it is back,
# or release-ui.sh's first command can fail with "device offline".
sleep 2
adb wait-for-device
echo "Upgrade with real data passed"
