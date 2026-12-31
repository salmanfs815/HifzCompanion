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
for attempt in 1 2 3; do
  adb shell am instrument -w -r "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > instrument.txt
  # The Android images with 16 KB pages at times fall over inside Android's own runtime. Only then, and only if no test failed, again.
  grep -q "Process crashed" instrument.txt && ! grep -q "STATUS_CODE: -[12]" instrument.txt || break
  sleep 5; adb logcat -d -b crash > runtime.txt
  tail -n +"$((${seen:-0} + 1))" runtime.txt | grep -A60 "Cmdline: $PKG" | grep "name: Profile Saver\|#00 .*/libart.so" > /dev/null || break
  seen=$(wc -l < runtime.txt)
  echo "::warning title=Android's runtime crashed::Attempt $attempt ended inside libart, not in the trial"
done
python3 .github/scripts/trial_errors.py --instrument instrument.txt; result=$?
# Once more in a new process: starting with everything already downloaded.
adb shell am instrument -w -r -e class ca.salmanfs.hifzcompanion.listeningtrial.TrialTest#followsAPageItWasTold "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > again.txt
python3 .github/scripts/trial_errors.py --instrument again.txt || result=1
# A few takes to a notice: GitHub shows ten notices from a step and 4 KB of each.
adb logcat -d -s TrialReport:I | grep -o 'TrialReport: .*' | sed -E "s/^TrialReport: //; s/ \| Take on [^|]*//; s/ \| Battery.*(\| Memory)/ \1/; s/%/%25/g" \
  | awk '!seen[$0]++ {printf "%s%s%%0A", (n % 4 ? "" : (n ? "\n" : "") "::notice title=Trial::"), $0; n++} END {print ""}'
adb logcat -d -b crash | tee crash.txt | tail -40
if grep -q listeningtrial crash.txt; then echo "::error title=Crash::$(grep -v '^-----' crash.txt | cut -c34- | grep -A40 -e 'listeningtrial' -e 'FATAL EXCEPTION' | head -60 | sed 's/%/%25/g' | awk '{printf "%s%%0A", $0}')"; fi
exit $result
