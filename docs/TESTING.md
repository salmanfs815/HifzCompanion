# Testing

## Automated checks (CI)

CI (`.github/workflows/ci.yml`) runs on every pull request, and on `main` after each merge:

- **Unit tests, lint and a release build:** `testDebugUnitTest :scheduler:test lintDebug assembleRelease`. Unit tests cover the scheduler and its sizing, scheduler suggestions from the memorized amount and from review history, next-page suggestions, weekly summaries, the page layouts (every ayah on a page once and in order, and surah and juz starts against a printed index), carrying progress from one layout to another, manual logging and rating correction, rating a whole surah, what the app says each rating does (`RatingInfoTest`), health scores, reminder and backup timing, backup failure counting, and end-to-end offline and backup journeys. The backup tests use in-memory Drive storage, including malformed and missing backups, so no Google account is needed.
- **Scheduler simulation:** `:scheduler:simulateScheduler`, with its summary on the run page. The review-history suggestions are simulated too, as a unit test in `core-domain` (`ReviewHistorySimulationTest`), with their own table on the run page.
- **APKs built once** (the `apks` job): the release build of the latest release tag, and this commit's release, debug and test APKs. The emulator jobs install these instead of building their own, so both Android versions test the same builds.
- **Instrumented tests on Android 8.0 (API 26) and the newest emulator image** (`.github/scripts/run-instrumented.sh`, the same tests as `connectedDebugAndroidTest`), covering the Google Drive onboarding screens, the onboarding plan step, the next page card with Mark as memorized and Undo, the weekly summary card, Select all and Clear all on the Surahs and Juz tabs (and none on the Pages tab or the manual log), logging pages by typing their numbers through the real database (`ManualLogTest`), typed numbers leaving setup and Current memorization alone until **Use page range** is tapped, confirming before Current memorization removes pages, scheduler suggestions, the Extra pages explanation, upgrading the database from the previous release's version without losing data, backup and restore through the real database and settings store starting from a 1.1.2 backup (backing up twice, restoring on another installation, and broken backups leaving local data unchanged), the automatic backup's failure handling (`BackupWorkerTest`: a sign-in failure notifies at once, only the third failed day notifies, and a backup that works clears the notice), the longest surah and ayah labels in the review lists fitting on one line, rating a whole surah in a review session through the real database (`WholeSurahReviewTest`, including a save that fails partway), the info button that explains the ratings, choosing a mushaf layout at setup and in Settings (`MushafLayoutUiTest`), switching layouts and backing them up through the real database (`LayoutSwitchTest`), and keeping the open screen and its input when the activity is recreated.
- **Release upgrade smoke test on both emulators** (`.github/scripts/release-smoke.sh`): installs a release build of the latest release tag, uses it with random input, installs this commit's release build over it without uninstalling, and uses it again. It fails on any crash or "app not responding". This is the only automated check that runs R8-shrunk code.
- **Upgrade with real data on both emulators** (the last part of `release-smoke.sh`, with `.github/scripts/upgrade_fixture.py`): puts a 1.1.2 database and settings file into a release build of 1.1.2 (always the `v1.1.2` tag, since the data is in its formats) (about 300 memorized pages, 2 months of reviews, a page with a note, an inactive page and non-default settings), opens it, upgrades to this commit's release build and compares the data before and after. Pages, review history and settings must be kept; only overdue long-term pages may move, within the review cycle. Needs `adb root`, which the emulator images allow.
- **Every screen on the release build, on both emulators** (`.github/scripts/release-ui.sh`, the `releasetest` module, UI Automator on the R8-shrunk app with the upgraded data from the step above): the dashboard and each queue, page details, Statistics, the guide, Today's activity, Settings and current memorization, switching to the 13-line IndoPak layout and back, a manual log, and a review session with the explanation of the ratings. Each screen is turned to landscape and back and must stay on the same screen, including mid-review and on a half-filled manual log. The weekly summary card, a scheduler suggestion and the Extra pages explanation depend on the day, so the script first turns on a test switch that shows them on any day, and the test fails if one is missing. The switch (`FileTestSwitches`) is a file in the app's private storage that only `adb root` can create, so users can't reach it. Mark as memorized is checked when there is a next page to memorize. Screenshots of every screen are uploaded with the run.
- **Large text and dark theme** (same script): the same pass again at font scale 1.3 and display size ×1.25, in dark theme. The screenshots are in the `screenshots/large` folder of the job's artifact, for a person to glance at.
- **Reminders** (`.github/scripts/reminders.sh`): after opening the app (which force-stops it first), the morning, evening and weekly alarms are set for the right times; a changed morning time takes effect; a reminder is delivered with the screen off and the device forced into Doze; and the alarms are set again after a reboot.
- **Fresh install offline** (same script): with Wi-Fi and mobile data off, skip the guide and Google Drive, finish setup, mark a page memorized and undo it, and complete a review, rating both pages of An-Nazi'at at once.

To run the same checks locally:

```powershell
.\gradlew.bat testDebugUnitTest :scheduler:test lintDebug assembleRelease
```

With an emulator or device connected:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

## Release checklist

CI covers everything above on Android 8.0 and the newest Android version: the unit and instrumented tests, the database upgrade, upgrading with real data, backup and restore (apart from Google sign-in), every screen on the release build with rotation, large text and dark theme, a fresh install offline, and reminders on an idle and a rebooted emulator. Don't repeat those by hand.

What CI doesn't cover, so check it by hand on the release build, on Android 8.0 (the oldest supported version) and a current version:

- **Day-dependent cards on the release build:** the weekly summary card, a scheduler suggestion and the Extra explanation, if CI's screen pass didn't show them (the emulator job's log lists the ones it saw). They only appear on certain days, and the instrumented tests cover them on the debug build.
- **Dark theme and large text, by eye:** look through the screenshots in the `screenshots/large` folder of each emulator job's uploaded artifact. CI checks that every screen opens and its buttons can be reached, not that it looks right.
- **On a phone, by the developer:** reminders arriving on a phone left idle for some hours, with the manufacturer's battery saver on (emulators don't have them), the automatic backup running near its set time, real Google sign-in and Drive backup, a backup failure notification (for example after revoking the app's Drive access), and the signed build from Google Play.
