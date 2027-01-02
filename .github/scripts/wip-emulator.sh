set -uo pipefail
A=$RUNNER_TEMP/apks; PKG=ca.salmanfs.hifzcompanion; rc=0
adb install -t $A/debug.apk && adb install -t $A/debug-androidTest.apk
adb shell am instrument -w -r -e class $PKG.ReciteSettingTest "$PKG.test/androidx.test.runner.AndroidJUnitRunner" > inst.txt
python3 .github/scripts/wip_errors.py --instrument inst.txt || rc=1
adb uninstall $PKG.test; adb uninstall $PKG
adb install $A/head-release.apk; adb install -t $A/releasetest.apk
R=$(adb shell pm list instrumentation | tr -d '\r' | grep -o "instrumentation:$PKG.releasetest/[^ ]*" | head -1 | cut -d: -f2)
adb shell am instrument -w -r -e class $PKG.releasetest.FreshInstallOfflineTest -e run fresh "$R" > fresh.txt
python3 .github/scripts/wip_errors.py --instrument fresh.txt || rc=1
bash .github/scripts/recite-download.sh $A/head-release.aab $A/bundletool.jar $A/ci.keystore $RUNNER_TEMP/recite > recite.txt 2>&1 || rc=1
cat recite.txt
echo "::notice title=Recite output::$(grep -v "INSTRUMENTATION\|UiDevice\|Archive\|\.apk" recite.txt | tail -c 3500 | sed 's/%/%25/g' | tr -d '\r' | awk '{printf "%s%%0A", $0}')"
exit $rc
