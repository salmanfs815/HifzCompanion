# Testing

## Automated checks (CI)

CI (`.github/workflows/ci.yml`) runs on every pull request, and on `main` after each merge:

- **Unit tests, lint and a release build:** `testDebugUnitTest :scheduler:test lintDebug assembleRelease`. Unit tests cover the scheduler and its sizing, scheduler suggestions from the memorized amount and from review history, next-page suggestions, weekly summaries, onboarding page mapping, manual logging and rating correction, health scores, reminder and backup timing, backup failure counting, and end-to-end offline and backup journeys. The backup tests use in-memory Drive storage, including malformed and missing backups, so no Google account is needed.
- **Scheduler simulation:** `:scheduler:simulateScheduler`, with its summary on the run page. The review-history suggestions are simulated too, as a unit test in `core-domain` (`ReviewHistorySimulationTest`), with their own table on the run page.
- **Instrumented tests on Android 8.0 (API 26) and the newest emulator image:** `connectedDebugAndroidTest`, covering the Google Drive onboarding screens, the onboarding plan step, the next page card with Mark as memorized and Undo, the weekly summary card, scheduler suggestions, the Extra pages explanation, upgrading the database from the previous release's version without losing data, and keeping the open screen and its input when the activity is recreated.
- **Release upgrade smoke test on both emulators** (`.github/scripts/release-smoke.sh`): installs a release build of `main`, uses it with random input, installs this branch's release build over it without uninstalling, and uses it again. It fails on any crash or "app not responding". This is the only automated check that runs R8-shrunk code. On `main` after a merge, both builds are the same commit, so the upgrade part only means something on pull requests.

To run the same checks locally:

```powershell
.\gradlew.bat testDebugUnitTest :scheduler:test lintDebug assembleRelease
```

With an emulator or device connected:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

## Release checklist

CI covers the unit and instrumented tests on both Android versions, the database upgrade from the previous release, and that the release build installs over the previous release and survives random use without crashing. Don't repeat those by hand.

What CI doesn't cover, so check it by hand on the release build, on Android 8.0 (the oldest supported version) and a current version:

- **Upgrade with real data:** install the previous release, set it up with memorized pages and some review history, then upgrade without uninstalling. Progress, history and settings must be kept. CI's upgrade test uses an app with little or no data and doesn't compare it.
- **Every screen on the release build:** Statistics, each dashboard queue, page details, the guide, the onboarding plan step, Mark as memorized and Undo, the weekly summary card, a scheduler suggestion and the Extra explanation. CI's random input doesn't reliably reach them, and the instrumented tests run the debug build, not R8-shrunk code.
- **Rotation** on each screen, including mid-review and on a half-filled form: it should stay on the same screen and keep what was entered.
- **Dark theme** with large font and display size.
- **Fresh install** with Google Drive skipped, in airplane mode.
- **Backup and restore:** restore a backup made by the previous release, then back up twice. A malformed backup fails without changing local data.
- **Background work** with the app closed and the phone idle, and after a reboot: morning, evening and weekly reminders arrive, and changing a reminder's time takes effect even after it has gone off. The automatic backup runs near its set time.
- **On a phone, by the developer:** real Google sign-in and Drive backup, a backup failure notification (for example after revoking the app's Drive access), and the signed build from Google Play.
