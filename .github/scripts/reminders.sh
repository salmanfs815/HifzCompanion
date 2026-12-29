#!/usr/bin/env bash
# Reminder alarms on the installed release build, with the upgraded 1.1.2 data that
# release-smoke.sh leaves behind (reminders on). Needs adb root, which emulator images allow.
#   1. The alarms are set for the next morning, evening and weekly reminder.
#   2. Changing the morning reminder's time moves its alarm (the settings file is changed
#      while the app is stopped, then the app is opened).
#   3. With the device forced into deep idle, the morning reminder still arrives.
#   4. After a reboot, the alarms are set again without opening the app.
set -euo pipefail
OUT="$1"
PKG=ca.salmanfs.hifzcompanion
HERE="$(dirname "$0")"
PREFS="/data/data/$PKG/files/datastore/user_settings.preferences_pb"
mkdir -p "$OUT"

# An adb command can hang for good when the emulator goes away under it, as while rebooting. Fail
# instead, so the job reports it rather than running into its time limit.
adb() { timeout 120 adb "$@"; }

become_root() {
  adb root >/dev/null 2>&1 || true
  adb wait-for-device
  for _ in $(seq 1 30); do adb shell id -u 2>/dev/null | tr -d '\r' | grep -qx 0 && return; sleep 1; done
  echo "::error::adb root didn't take effect"; exit 1
}
device_now_ms() { echo $(( $(adb shell date +%s | tr -d '\r') * 1000 )); }
pull_settings() { adb pull "$PREFS" "$OUT/settings.preferences_pb" >/dev/null; }
setting() {
  python3 -c 'import sys; sys.path.insert(0, sys.argv[1]); from upgrade_fixture import decode_preferences as d
print(d(open(sys.argv[2], "rb").read()).get(sys.argv[3], sys.argv[4]))' "$HERE" "$OUT/settings.preferences_pb" "$1" "$2"
}
open_app() {
  adb shell am force-stop "$PKG"
  adb shell am start -W -n "$PKG/.MainActivity" >/dev/null
  sleep 5
  adb shell input keyevent KEYCODE_HOME
}
alarms_ok() {
  local now; now=$(device_now_ms)
  adb shell dumpsys alarm > "$OUT/alarms-$1.txt"
  python3 "$HERE/reminder_check.py" alarms "$OUT/alarms-$1.txt" "$now" "$ZONE" "$MORNING" "$EVENING" "$WEEKDAY"
}

become_root
ZONE=$(adb shell getprop persist.sys.timezone | tr -d '\r'); ZONE=${ZONE:-UTC}
API=$(adb shell getprop ro.build.version.sdk | tr -d '\r')
# On the minute, as on a phone where the user allowed exact reminders.
if [ "$API" -ge 31 ]; then adb shell appops set "$PKG" SCHEDULE_EXACT_ALARM allow; fi
open_app
pull_settings
[ "$(setting notifications_enabled True)" = True ] || { echo "::error::Reminders are off in the test data"; exit 1; }
MORNING=$(setting morning_notification_time 08:00)
EVENING=$(setting evening_notification_time 20:00)
WEEKDAY=$(setting weekly_notification_day 7)
echo "Reminders: $MORNING, $EVENING, weekly on day $WEEKDAY, time zone $ZONE"

echo "--- 1. Alarms as set, also after a force-stop (opening the app always force-stops it first)"
alarms_ok set

echo "--- 2. A new morning reminder time"
adb shell am force-stop "$PKG"
OWNER=$(adb shell stat -c %u:%g "$PREFS" | tr -d '\r')
LABEL=$(adb shell ls -Z "$PREFS" | tr -d '\r' | awk '{print $1}')
# A few minutes from now, so step 3 can wait for it.
MORNING=$(python3 -c 'import sys, datetime, zoneinfo
now = datetime.datetime.fromtimestamp(int(sys.argv[1]), zoneinfo.ZoneInfo(sys.argv[2]))
print((now + datetime.timedelta(seconds=240)).strftime("%H:%M"))' "$(adb shell date +%s | tr -d '\r')" "$ZONE")
python3 "$HERE/reminder_check.py" set-string "$OUT/settings.preferences_pb" morning_notification_time "$MORNING"
adb push "$OUT/settings.preferences_pb" "$PREFS" >/dev/null
adb shell "chown $OWNER $PREFS && chcon $LABEL $PREFS"
open_app
echo "Morning reminder now $MORNING"
alarms_ok changed

echo "--- 3. The morning reminder arrives in deep idle"
adb shell dumpsys battery unplug
adb shell dumpsys deviceidle force-idle
adb shell input keyevent KEYCODE_SLEEP 2>/dev/null || adb shell input keyevent KEYCODE_POWER
due=$(python3 -c 'import sys, datetime, zoneinfo
z = zoneinfo.ZoneInfo(sys.argv[3]); now = datetime.datetime.fromtimestamp(int(sys.argv[1]), z)
h, m = map(int, sys.argv[2].split(":")); t = now.replace(hour=h, minute=m, second=0, microsecond=0)
print(int((t if t > now else t + datetime.timedelta(days=1)).timestamp()))' "$(adb shell date +%s | tr -d '\r')" "$MORNING" "$ZONE")
delivered=""
while [ "$(adb shell date +%s | tr -d '\r')" -lt $(( due + 120 )) ]; do
  sleep 10
  adb shell dumpsys notification --noredact > "$OUT/notifications.txt" 2>/dev/null || adb shell dumpsys notification > "$OUT/notifications.txt"
  if grep -q "pkg=$PKG" "$OUT/notifications.txt"; then delivered=yes; break; fi
done
adb shell dumpsys deviceidle get deep | tr -d '\r' | sed 's/^/Deep idle state while waiting: /'
adb shell dumpsys deviceidle unforce
adb shell dumpsys battery reset
adb shell input keyevent KEYCODE_WAKEUP 2>/dev/null || adb shell input keyevent KEYCODE_POWER
adb shell wm dismiss-keyguard 2>/dev/null || adb shell input keyevent 82
if [ -z "$delivered" ]; then
  echo "::error::The morning reminder due at $MORNING didn't arrive while the device was idle"
  grep -B2 -A6 "$PKG" "$OUT/notifications.txt" | head -40 || true
  exit 1
fi
grep -A12 "pkg=$PKG" "$OUT/notifications.txt" | grep -E "android.title|android.text" | head -4 || true
echo "Delivered in deep idle"
# The next one is tomorrow's.
alarms_ok delivered

echo "--- 4. After a reboot"
adb reboot || true
# Let the old boot end first: until then it still answers as booted, and a command sent to it can hang.
timeout 30 adb wait-for-disconnect || true
booted=""
give_up=$((SECONDS + 300))
while [ "$SECONDS" -lt "$give_up" ]; do
  if [ "$(timeout 10 adb shell getprop sys.boot_completed 2>/dev/null | tr -d '\r')" = 1 ]; then booted=yes; break; fi
  # The emulator can be back while adb still lists it as offline.
  timeout 10 adb reconnect offline >/dev/null 2>&1 || true
  sleep 3
done
if [ -z "$booted" ]; then
  echo "::error::The emulator didn't come back within 5 minutes of its reboot"
  timeout 10 adb devices || true
  exit 1
fi
become_root
adb shell input keyevent 82 || true
adb shell wm dismiss-keyguard 2>/dev/null || true
# The app's boot receiver runs a little after boot completes.
for attempt in $(seq 1 12); do
  if alarms_ok rebooted > "$OUT/after-reboot.txt"; then cat "$OUT/after-reboot.txt"; break; fi
  if [ "$attempt" = 12 ]; then cat "$OUT/after-reboot.txt"; exit 1; fi
  sleep 10
done
adb unroot >/dev/null 2>&1 || true
echo "Reminder checks passed"
