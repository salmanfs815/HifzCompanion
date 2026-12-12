# Testing

## Automated checks (CI)

CI (`.github/workflows/ci.yml`) runs on every pull request, and on `main` after each merge:

- **Unit tests, lint and a release build:** `testDebugUnitTest :scheduler:test lintDebug assembleRelease`. Unit tests cover the scheduler and its sizing, scheduler suggestions from the memorized amount and from review history, next-page suggestions, weekly summaries, onboarding page mapping, manual logging and rating correction, health scores, reminder and backup timing, backup failure counting, and end-to-end offline and backup journeys. The backup tests use in-memory Drive storage, including malformed and missing backups, so no Google account is needed.
- **Scheduler simulation:** `:scheduler:simulateScheduler`, with its summary on the run page. The review-history suggestions are simulated too, as a unit test in `core-domain` (`ReviewHistorySimulationTest`), with their own table on the run page.
- **APKs built once** (the `apks` job): the release build of the latest release tag, and this commit's release, debug and test APKs. The emulator jobs install these instead of building their own, so both Android versions test the same builds.
- **Instrumented tests on Android 8.0 (API 26) and the newest emulator image** (`.github/scripts/run-instrumented.sh`, the same tests as `connectedDebugAndroidTest`), covering the Google Drive onboarding screens, the onboarding plan step, the next page card with Mark as memorized and Undo, the weekly summary card, scheduler suggestions, the Extra pages explanation, upgrading the database from the previous release's version without losing data, backup and restore through the real database and settings store starting from a 1.1.2 backup (backing up twice, restoring on another installation, and broken backups leaving local data unchanged), and keeping the open screen and its input when the activity is recreated.
- **Release upgrade smoke test on both emulators** (`.github/scripts/release-smoke.sh`): installs a release build of the latest release tag, uses it with random input, installs this commit's release build over it without uninstalling, and uses it again. It fails on any crash or "app not responding". This is the only automated check that runs R8-shrunk code.
- **Upgrade with real data on both emulators** (the last part of `release-smoke.sh`, with `.github/scripts/upgrade_fixture.py`): puts a 1.1.2 database and settings file into the latest release's app data (about 300 memorized pages, 2 months of reviews, a page with a note, an inactive page and non-default settings), opens it, upgrades to this commit's release build and compares the data before and after. Pages, review history and settings must be kept; only overdue long-term pages may move, within the review cycle. Needs `adb root`, which the emulator images allow.

To run the same checks locally:

```powershell
.\gradlew.bat testDebugUnitTest :scheduler:test lintDebug assembleRelease
```

With an emulator or device connected:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

## Release checklist

CI covers the unit and instrumented tests on both Android versions, the database upgrade from the previous release, upgrading with real data, backup and restore (apart from Google sign-in), and that the release build installs over the previous release and survives random use without crashing. Don't repeat those by hand.

What CI doesn't cover, so check it by hand on the release build, on Android 8.0 (the oldest supported version) and a current version:

- **Every screen on the release build:** Statistics, each dashboard queue, page details, the guide, the onboarding plan step, Mark as memorized and Undo, the weekly summary card, a scheduler suggestion and the Extra explanation. CI's random input doesn't reliably reach them, and the instrumented tests run the debug build, not R8-shrunk code.
- **Rotation** on each screen, including mid-review and on a half-filled form: it should stay on the same screen and keep what was entered.
- **Dark theme** with large font and display size.
- **Fresh install** with Google Drive skipped, in airplane mode.
- **Background work** with the app closed and the phone idle, and after a reboot: morning, evening and weekly reminders arrive, and changing a reminder's time takes effect even after it has gone off. The automatic backup runs near its set time.
- **On a phone, by the developer:** real Google sign-in and Drive backup, a backup failure notification (for example after revoking the app's Drive access), and the signed build from Google Play.
