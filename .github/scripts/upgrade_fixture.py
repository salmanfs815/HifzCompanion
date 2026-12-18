#!/usr/bin/env python3
"""Data for the release upgrade test (.github/scripts/release-smoke.sh).

The test always starts from 1.1.2 (CI builds the v1.1.2 tag for it), so these stay in 1.1.2's
formats when later releases come out.

make:  writes a version 1.1.2 database (schema 2) and settings file with memorized pages,
       two months of made-up review history and non-default settings, dated from the
       device's today in the device's time zone.
check: compares the database and settings pulled before the upgrade with the ones
       pulled after it, and fails if anything the user had was lost or changed in a way
       the upgrade shouldn't change it.

Standard library only, so it runs on any CI runner.
"""
import json
import math
import random
import sqlite3
import sys
from datetime import date, datetime, timedelta
from pathlib import Path
from zoneinfo import ZoneInfo

ROOT = Path(__file__).resolve().parents[2]
SCHEMA_2 = ROOT / "core-data/schemas/com.hifzcompanion.core.data.database.AppDatabase/2.json"

# Settings the user changed in 1.1.2. Everything here must survive the upgrade.
KEPT_SETTINGS = {
    "onboarding_completed": True,
    "mushaf_type": "MADINAH",
    "rotation_days": 20,
    "review_order": "PAGE_ORDER",
    "session_sort_order": "PAGE_NUMBER",
    "theme": "DARK",
    "notifications_enabled": True,
    "morning_notification_time": "07:30",
    "evening_notification_time": "21:15",
    "weekly_notification_day": 5,
    "automatic_backup_enabled": False,
    "auto_advance": False,
}
# Settings 1.1.2 had that are no longer used; the upgrade may drop them.
OLD_ONLY_SETTINGS = {
    "daily_target_pages": 25,
    "is_auto_target": True,
    "daily_capacity": 30,
    "minimum_pages": 10,
    "maximum_overload_percent": 150,
    "new_schedule": "0,1,2,3,4,5,6,7,10,14,21,30",
    "weak_schedule": "1,3,7",
    "failed_schedule": "0,1,3,7,14,30",
    "recovery_strong_reviews_required": 2,
}
INT_KEYS = {"rotation_days", "weekly_notification_day", "daily_target_pages", "daily_capacity", "minimum_pages",
            "maximum_overload_percent", "recovery_strong_reviews_required", "scheduler_settings_basis_pages",
            "schedule_version", "daily_goal", "new_pages_per_day"}


# --- DataStore Preferences files: a protobuf PreferenceMap ------------------------------------

def _varint(n):
    out = bytearray()
    n &= (1 << 64) - 1
    while True:
        b = n & 0x7F
        n >>= 7
        if n:
            out.append(b | 0x80)
        else:
            out.append(b)
            return bytes(out)


def _field(number, wire, payload):
    key = _varint((number << 3) | wire)
    if wire == 0:
        return key + _varint(payload)
    return key + _varint(len(payload)) + payload


def encode_preferences(values):
    out = b""
    for key, value in values.items():
        if isinstance(value, bool):
            encoded = _field(1, 0, int(value))
        elif isinstance(value, int):
            encoded = _field(3, 0, value)  # integer (int32)
        elif isinstance(value, str):
            encoded = _field(5, 2, value.encode())
        else:
            raise ValueError(f"unsupported {key}={value!r}")
        entry = _field(1, 2, key.encode()) + _field(2, 2, encoded)
        out += _field(1, 2, entry)
    return out


def _read_varint(data, i):
    shift = result = 0
    while True:
        b = data[i]
        i += 1
        result |= (b & 0x7F) << shift
        shift += 7
        if not b & 0x80:
            return result, i


def _fields(data):
    i = 0
    while i < len(data):
        key, i = _read_varint(data, i)
        number, wire = key >> 3, key & 7
        if wire == 0:
            value, i = _read_varint(data, i)
        elif wire == 2:
            length, i = _read_varint(data, i)
            value, i = data[i:i + length], i + length
        elif wire == 5:
            value, i = data[i:i + 4], i + 4
        elif wire == 1:
            value, i = data[i:i + 8], i + 8
        else:
            raise ValueError(f"wire type {wire}")
        yield number, wire, value


def decode_preferences(data):
    import struct
    values = {}
    for number, _, entry in _fields(data):
        if number != 1:
            continue
        key, value = None, None
        for n, _, v in _fields(entry):
            if n == 1:
                key = v.decode()
            elif n == 2:
                for kind, wire, raw in _fields(v):
                    if kind == 1:
                        value = bool(raw)
                    elif kind in (3, 4):
                        value = raw - (1 << 64) if raw >= 1 << 63 else raw
                    elif kind == 5:
                        value = raw.decode()
                    elif kind == 2:
                        value = struct.unpack("<f", raw)[0]
                    elif kind == 7:
                        value = struct.unpack("<d", raw)[0]
                    else:
                        value = raw
        values[key] = value
    return values


# --- The database ------------------------------------------------------------------------------

def _millis(day, zone):
    return int(datetime(day.year, day.month, day.day, tzinfo=zone).timestamp() * 1000)


def _day(millis, zone):
    return datetime.fromtimestamp(millis / 1000, zone).date()


def make(out_dir, today_iso, zone_name):
    zone = ZoneInfo(zone_name or "UTC")
    today = date.fromisoformat(today_iso)
    out = Path(out_dir)
    out.mkdir(parents=True, exist_ok=True)
    db_path = out / "hifz_companion.db"
    for suffix in ("", "-wal", "-shm", "-journal"):
        Path(str(db_path) + suffix).unlink(missing_ok=True)

    schema = json.loads(SCHEMA_2.read_text())["database"]
    db = sqlite3.connect(db_path)
    for entity in schema["entities"]:
        db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        for index in entity.get("indices", []):
            db.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    for query in schema["setupQueries"]:
        db.execute(query)
    db.execute(f"PRAGMA user_version = {schema['version']}")

    rng = random.Random(1122)
    rotation = KEPT_SETTINGS["rotation_days"]
    # Juz 16-30 memorized four months ago, as onboarding in 1.1.2 would record them.
    memorized = list(range(302, 605))
    onboarded = today - timedelta(days=120)
    pages = {p: {"memorized": onboarded, "last": None, "result": None, "reviews": 0} for p in memorized}
    events = []
    # Two months of reviews, about 22 pages a day, one missed day a week.
    cursor = 0
    for back in range(60, 0, -1):
        day = today - timedelta(days=back)
        if back % 7 == 3:
            continue
        for _ in range(22):
            page = memorized[cursor % len(memorized)]
            cursor += 1
            roll = rng.random()
            result = "STRONG" if roll < 0.70 else "GOOD" if roll < 0.90 else "WEAK" if roll < 0.97 else "FAILED"
            state = pages[page]
            kind = "RECOVERY" if state["result"] in ("WEAK", "FAILED") else "SCHEDULED"
            note = "mutashabihat with p. %d" % (page - 1) if rng.random() < 0.03 else None
            events.append((page, _millis(day, zone) + rng.randint(6, 21) * 3_600_000, result, kind, rng.randint(40, 400), note))
            state.update(last=day, result=result)
            state["reviews"] += 1
    # Three pages memorized last week, still in the new-page queue.
    new_pages = [299, 300, 301]
    for i, page in enumerate(new_pages):
        day = today - timedelta(days=7 - i)
        pages[page] = {"memorized": day, "last": today - timedelta(days=1), "result": "GOOD", "reviews": 1, "new": True}
        events.append((page, _millis(day, zone) + 3_600_000 * 8, "GOOD", "MANUAL", 0, None))
        events.append((page, _millis(today - timedelta(days=1), zone) + 3_600_000 * 9, "GOOD", "NEW", 120, None))

    rows = []
    for page, state in sorted(pages.items()):
        last, result = state["last"], state["result"]
        if state.get("new"):
            queue, stage, step, nxt = "NEW", "NEW", 3, today + timedelta(days=1)
        elif last is None:
            # Not reviewed yet in these two months: due soon, as 1.1.2 spread them.
            queue, stage, step, nxt = "LONG_TERM", "ROTATING", 0, today + timedelta(days=page % 5)
        elif result == "WEAK":
            queue, stage, step, nxt = "RECOVERY_WEAK", "WEAK", 0, last + timedelta(days=1)
        elif result == "FAILED":
            queue, stage, step, nxt = "RECOVERY_FAILED", "RECOVERY", 0, last
        elif result == "STRONG":
            # 1.1.2 put Strong pages twice the review cycle out; the upgrade moves them back.
            queue, stage, step, nxt = "LONG_TERM", "ROTATING", 0, last + timedelta(days=2 * rotation)
        else:
            queue, stage, step, nxt = "LONG_TERM", "ROTATING", 0, last + timedelta(days=rotation)
        strength = {"STRONG": 85, "GOOD": 65, "WEAK": 35, "FAILED": 15, None: 50}[result]
        rows.append((page, strength, queue, step, _millis(nxt, zone), _millis(last, zone) if last else None, result,
                     stage, _millis(state["memorized"], zone), 1 if result == "STRONG" else 0, 1, None))
    # A page taken off the memorized list, with a note: kept, but inactive.
    rows.append((1, 50, "LONG_TERM", 0, _millis(today, zone), None, None, "ROTATING", None, 0, 0, "Al-Fatihah, revisit"))

    db.executemany("INSERT INTO user_pages VALUES (?,?,?,?,?,?,?,?,?,?,?,?)", rows)
    db.executemany(
        "INSERT INTO review_events (pageId, timestamp, result, difficulty, reviewType, durationSeconds, notes) "
        "VALUES (?,?,?,0,?,?,?)", events)
    db.execute("INSERT INTO scheduler_state VALUES (1, ?, 30)", (_millis(today - timedelta(days=1), zone),))
    db.commit()
    db.close()

    (out / "user_settings.preferences_pb").write_bytes(encode_preferences({**KEPT_SETTINGS, **OLD_ONLY_SETTINGS}))
    print(f"Made {len(rows)} pages and {len(events)} reviews for {today} ({zone.key})")


# --- Comparing before and after --------------------------------------------------------------

def _read_db(path):
    # Work on a copy: a database left in WAL mode can't be opened read-only without its -shm file.
    import shutil
    import tempfile
    copy = Path(tempfile.mkdtemp()) / "copy.db"
    for suffix in ("", "-wal", "-shm"):
        if Path(str(path) + suffix).exists():
            shutil.copy(str(path) + suffix, str(copy) + suffix)
    db = sqlite3.connect(copy)
    db.row_factory = sqlite3.Row
    pages = {r["pageId"]: dict(r) for r in db.execute("SELECT * FROM user_pages")}
    events = sorted(tuple(r) for r in db.execute(
        "SELECT id, pageId, timestamp, result, reviewType, durationSeconds, notes FROM review_events"))
    version = db.execute("PRAGMA user_version").fetchone()[0]
    db.close()
    return pages, events, version


def check(before_dir, after_dir, today_iso, zone_name):
    zone = ZoneInfo(zone_name or "UTC")
    today = date.fromisoformat(today_iso)
    problems = []
    before_pages, before_events, before_version = _read_db(Path(before_dir) / "hifz_companion.db")
    after_pages, after_events, after_version = _read_db(Path(after_dir) / "hifz_companion.db")

    if before_version != 2:
        problems.append(f"the 1.1.2 database should be version 2, was {before_version}")
    if after_version < 3:
        problems.append(f"the upgraded database is still version {after_version}")
    if before_events != after_events:
        lost = set(before_events) - set(after_events)
        added = set(after_events) - set(before_events)
        problems.append(f"review history changed: {len(lost)} reviews lost or changed, {len(added)} added")
    if set(before_pages) != set(after_pages):
        problems.append(f"pages differ: lost {sorted(set(before_pages) - set(after_pages))[:10]}, "
                        f"added {sorted(set(after_pages) - set(before_pages))[:10]}")

    rotation = KEPT_SETTINGS["rotation_days"]
    moved = 0
    unchanged_fields = ("queueType", "currentStep", "lastReviewDate", "lastResult", "stage", "dateMemorized",
                        "consecutiveStrongReviews", "active", "notes", "strength")
    for page, old in before_pages.items():
        new = after_pages.get(page)
        if new is None:
            continue
        for field in unchanged_fields:
            if old[field] != new[field]:
                problems.append(f"page {page}: {field} changed from {old[field]!r} to {new[field]!r}")
        if old["nextReviewDate"] == new["nextReviewDate"]:
            continue
        # Only long-term pages scheduled past their review cycle may move, and only earlier.
        start = old["lastReviewDate"] if old["lastReviewDate"] is not None else old["dateMemorized"]
        deadline = _day(start, zone) + timedelta(days=rotation) if start is not None else None
        old_next, new_next = _day(old["nextReviewDate"], zone), _day(new["nextReviewDate"], zone)
        latest = max(deadline, today + timedelta(days=math.ceil(rotation / 2) - 1)) if deadline else None
        if old["queueType"] != "LONG_TERM" or deadline is None or old_next <= deadline:
            problems.append(f"page {page}: next review moved from {old_next} to {new_next}, but it was inside its cycle")
        elif not (today <= new_next <= latest):
            problems.append(f"page {page}: next review moved from {old_next} to {new_next}, outside {today}..{latest}")
        moved += 1
    beyond = sum(1 for p in before_pages.values() if p["queueType"] == "LONG_TERM" and p["lastReviewDate"] is not None
                 and _day(p["nextReviewDate"], zone) > max(today, _day(p["lastReviewDate"], zone) + timedelta(days=rotation)))
    if moved < beyond:
        problems.append(f"only {moved} of the {beyond} pages scheduled past their review cycle were moved back")

    before_settings = decode_preferences((Path(before_dir) / "user_settings.preferences_pb").read_bytes())
    after_settings = decode_preferences((Path(after_dir) / "user_settings.preferences_pb").read_bytes())
    for key, value in KEPT_SETTINGS.items():
        if before_settings.get(key) != value:
            problems.append(f"setting {key} was {before_settings.get(key)!r} before the upgrade, expected {value!r}")
        if after_settings.get(key, before_settings.get(key)) != value:
            problems.append(f"setting {key} changed from {value!r} to {after_settings.get(key)!r}")
    if after_settings.get("schedule_version") != 2:
        problems.append(f"the saved schedule wasn't upgraded (schedule_version {after_settings.get('schedule_version')!r})")
    if not after_settings.get("memorization_direction"):
        problems.append("no memorization direction was inferred")

    print(f"{len(before_pages)} pages, {len(before_events)} reviews; {moved} pages moved back inside the cycle; "
          f"database version {before_version} → {after_version}")
    print("Settings after the upgrade: " + json.dumps(after_settings, sort_keys=True))
    if problems:
        for problem in problems[:50]:
            print(f"::error::{problem}")
        sys.exit(1)
    print("Upgrade with real data: nothing lost")


if __name__ == "__main__":
    command, *args = sys.argv[1:]
    {"make": make, "check": check}[command](*args)
