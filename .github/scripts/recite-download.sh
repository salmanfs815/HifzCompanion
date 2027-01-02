#!/usr/bin/env bash
# Turning reciting on and off on the release build, on a running emulator, after release-ui.sh,
# which leaves the app set up and the releasetest APK installed.
#
# The engine is a module that Google Play delivers on demand. bundletool's local testing mode
# stands in for Play: it installs the app without the module and puts the module on the device,
# where the Play library fetches it from when the app asks. Everything after that is real,
# including the 42 MB that Tilawa's kit downloads from tilawa.dev.
#   1. A release build doesn't show the setting.
#   2. With the app's test switch on: turn it on, and check that the engine's files arrived.
#   3. After a restart it's still on. Turn it off, and check that the files are gone.
set -uo pipefail
BUNDLE="$1"; BUNDLETOOL="$2"; KEYSTORE="$3"; OUT="$4"
PKG=ca.salmanfs.hifzcompanion
TEST_PKG=$PKG.releasetest
DATA=/data/data/$PKG
FILES=$DATA/no_backup/tilawa
mkdir -p "$OUT"
failed=0
fail() { echo "::error::$1"; failed=1; }

become_root() {
  adb root >/dev/null 2>&1
  adb wait-for-device
  for _ in $(seq 1 30); do adb shell id -u 2>/dev/null | tr -d '\r' | grep -qx 0 && return 0; sleep 1; done
  echo "::warning::adb root didn't take effect"
}

run_test() {
  local name="$1"
  adb logcat -c 2>/dev/null || true
  adb shell am instrument -w -r -e class "$TEST_PKG.ReciteDownloadTest#$name" -e run recite "$RUNNER" | tee "$OUT/$name.txt"
  python3 "$(dirname "$0")/instrument_report.py" "$OUT/$name.txt" "$OUT/$name.xml" || {
    failed=1
    # The artifact isn't always at hand, so say on the run page what the app logged.
    adb logcat -d | grep -E "$PKG|AndroidRuntime|SplitInstall|SplitCompat|PlayCore|WM-Worker|linker|UnsatisfiedLink|dev.tilawa" | grep -v "UiDevice" \
      | tail -60 | cut -c1-300 > "$OUT/log-$name.txt"
    echo "::error title=Log of $name::$(head -c 3500 "$OUT/log-$name.txt" | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}')"
  }
  adb logcat -d > "$OUT/logcat-$name.txt" 2>/dev/null || true
  if grep -A 3 "FATAL EXCEPTION" "$OUT/logcat-$name.txt" | grep -q "Process: $PKG,"; then fail "The app crashed during $name"; fi
}

java -jar "$BUNDLETOOL" build-apks --local-testing --connected-device --bundle="$BUNDLE" --output="$OUT/app.apks" \
  --ks="$KEYSTORE" --ks-pass=pass:android --ks-key-alias=ci --key-pass=pass:android || { fail "bundletool couldn't build the APKs"; exit 1; }
unzip -l "$OUT/app.apks" | tee "$OUT/apks.txt"
java -jar "$BUNDLETOOL" install-apks --apks="$OUT/app.apks" || { fail "bundletool couldn't install the app"; exit 1; }
rm -f "$OUT/app.apks"
adb shell pm path "$PKG" | tee "$OUT/installed.txt"
# ONNX Runtime's reports to Microsoft, which the engine's manifest takes out.
adb shell dumpsys package "$PKG" | grep -i "onnxruntime" && fail "The app has a component of ONNX Runtime's, which could be its telemetry"
grep -q reciteengine "$OUT/installed.txt" && fail "The engine's module was installed with the app"
RUNNER=$(adb shell pm list instrumentation | tr -d '\r' | grep -o "instrumentation:$TEST_PKG/[^ ]*" | head -1 | cut -d: -f2)
[ -n "$RUNNER" ] || { fail "The release UI tests' runner isn't installed"; exit 1; }

run_test releasesDoNotShowItYet

# The test switch (FileTestSwitches in the app), as in release-ui.sh.
become_root
SWITCH=$DATA/files/test-show-reciting
APP_UID=$(adb shell stat -c %u "$DATA" | tr -d '\r')
APP_CONTEXT=$(adb shell ls -Zd "$DATA" | tr -d '\r' | awk '{print $1}')
adb shell "mkdir -p $DATA/files && touch $SWITCH && chown $APP_UID:$APP_UID $DATA/files $SWITCH && chcon $APP_CONTEXT $DATA/files $SWITCH"

run_test turnOn
adb shell "find $FILES -type f -exec ls -l {} +" | tr -d '\r' | tee "$OUT/files.txt"
BYTES=$(adb shell "find $FILES -type f -exec stat -c %s {} +" | tr -d '\r' | awk '{s += $1} END {print s + 0}')
# ReciteFiles.BYTES, which the progress bar counts to.
EXPECTED=$(grep -oE 'BYTES = [0-9_]+' "$(dirname "$0")/../../recite/src/main/kotlin/com/hifzcompanion/recite/ReciteEngine.kt" | grep -oE '[0-9_]+$' | tr -d _)
[ "$BYTES" = "$EXPECTED" ] || fail "The engine's files take $BYTES bytes, and the app expects $EXPECTED"

run_test staysOnAfterARestartAndTurnsOff
sleep 3
LEFT=$(adb shell "ls -d $FILES 2>/dev/null" | tr -d '\r')
[ -z "$LEFT" ] || fail "The engine's files are still there after turning it off"

adb shell rm -f "$SWITCH"
adb pull "/data/data/$TEST_PKG/files/screenshots/recite" "$OUT/screenshots" >/dev/null 2>&1 || true
adb unroot >/dev/null 2>&1 || true
[ "$failed" = 0 ] && echo "::notice::Reciting turned on and off on the release build: $BYTES bytes downloaded and removed"
exit "$failed"
