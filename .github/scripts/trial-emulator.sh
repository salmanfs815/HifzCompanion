#!/usr/bin/env bash
# Installs the listening trial and runs its tests; prints each report as a notice.
set -uo pipefail
PKG=ca.salmanfs.hifzcompanion.listeningtrial
echo "Page size: $(adb shell getconf PAGE_SIZE)"
# Android's own profile saver aborts the process now and then in these long test runs ("Check failed: copied_methods_start").
adb root; adb wait-for-device; adb shell setprop dalvik.vm.usejitprofiles false
echo "Saves profiles: $(adb shell getprop dalvik.vm.usejitprofiles)"
adb logcat -G 16M; adb logcat -c
adb install -t "$1/debug/listeningtrial-debug.apk" || exit 1
adb install -t "$1/androidTest/debug/listeningtrial-debug-androidTest.apk" || exit 1
adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > instrument.txt
python3 .github/scripts/trial_errors.py --instrument instrument.txt; result=$?
# Once more in a new process: starting with everything already downloaded.
adb shell am instrument -w -r -e class ca.salmanfs.hifzcompanion.listeningtrial.TrialTest#followsAPageItWasTold "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > again.txt
python3 .github/scripts/trial_errors.py --instrument again.txt || result=1
# All in one notice, because GitHub shows no more than ten from a step.
echo "::notice title=Trial::$(adb logcat -d -s TrialReport:I | grep -o 'TrialReport: .*' | sed 's/^TrialReport: //; s/%/%25/g' | awk '!seen[$0]++ {printf "%s%%0A", $0}')"
adb logcat -d -b crash | tee crash.txt | tail -40
if grep -q listeningtrial crash.txt; then echo "::error title=Crash::$(grep -v '^-----' crash.txt | cut -c34- | grep -A40 -e 'listeningtrial' -e 'FATAL EXCEPTION' | head -60 | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}')"; fi
exit $result
