#!/usr/bin/env python3
"""Helpers for reminders.sh.

  set-string PREFS KEY VALUE
      Changes one string setting in a DataStore preferences file, leaving the rest as is.
  alarms DUMPSYS NOW_MS ZONE MORNING EVENING WEEKDAY
      Checks that the app's reminder alarms in `dumpsys alarm` output are exactly the next
      morning, evening and weekly reminder after NOW_MS (device time) in ZONE, as
      ReminderTimes works them out. WEEKDAY is 1 (Monday) to 7 (Sunday).
"""
import re
import sys
from datetime import datetime, timedelta, time
from zoneinfo import ZoneInfo

sys.path.insert(0, __import__("os").path.dirname(__file__))
from upgrade_fixture import _field, _fields  # noqa: E402

PKG = "ca.salmanfs.hifzcompanion"
ACTION = "com.hifzcompanion.notifications.REMINDER"


def set_string(path, key, value):
    data = open(path, "rb").read()
    out, found = b"", False
    for number, wire, entry in _fields(data):
        if number == 1:
            name = next((v.decode() for n, _, v in _fields(entry) if n == 1), None)
            if name == key:
                entry = _field(1, 2, key.encode()) + _field(2, 2, _field(5, 2, value.encode()))
                found = True
        out += _field(number, wire, entry)
    if not found:
        out += _field(1, 2, _field(1, 2, key.encode()) + _field(2, 2, _field(5, 2, value.encode())))
    open(path, "wb").write(out)


def reminder_alarms(text):
    """Times (epoch millis) of the app's pending reminder alarms."""
    lines = text.splitlines()
    found = []
    pattern = re.compile(r"Alarm\{\S+ type \d+ (?:origWhen|when) (-?\d+)[^}]* " + re.escape(PKG) + r"\}")
    for i, line in enumerate(lines):
        match = pattern.search(line)
        if match and any(ACTION in following for following in lines[i + 1:i + 4]):
            found.append(int(match.group(1)))
    return sorted(found)


def expected(now_ms, zone, morning, evening, weekday):
    zone = ZoneInfo(zone)
    now = datetime.fromtimestamp(now_ms / 1000, zone)

    def at(day, hhmm):
        h, m = map(int, hhmm.split(":"))
        return datetime.combine(day, time(h, m), zone)

    def daily(hhmm):
        today = at(now.date(), hhmm)
        return today if today > now else at(now.date() + timedelta(days=1), hhmm)

    days_ahead = (int(weekday) - now.isoweekday()) % 7
    weekly = at(now.date() + timedelta(days=days_ahead), evening)
    if weekly <= now:
        weekly = at(now.date() + timedelta(days=days_ahead + 7), evening)
    return sorted(int(t.timestamp() * 1000) for t in (daily(morning), daily(evening), weekly))


def show(millis, zone):
    return [datetime.fromtimestamp(m / 1000, ZoneInfo(zone)).strftime("%a %Y-%m-%d %H:%M") for m in millis]


def alarms(dump, now_ms, zone, morning, evening, weekday):
    actual = reminder_alarms(open(dump, encoding="utf-8", errors="replace").read())
    wanted = expected(int(now_ms), zone, morning, evening, weekday)
    print("Reminder alarms:", show(actual, zone))
    print("Expected:       ", show(wanted, zone))
    if actual != wanted:
        print("::error::The reminder alarms aren't the next morning, evening and weekly reminders")
        sys.exit(1)


if __name__ == "__main__":
    command, *args = sys.argv[1:]
    {"set-string": set_string, "alarms": alarms}[command](*args)
