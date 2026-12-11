# Testing

## Automated checks

```powershell
.\gradlew.bat testDebugUnitTest lintDebug assembleRelease
```

Unit tests cover the scheduler, onboarding page mapping, manual logging and rating correction, health scores, reminder timing, and end-to-end offline and backup journeys. The backup tests use in-memory Drive storage, including malformed and missing backups, so no Google account is needed.

With an emulator or device connected:

```powershell
.\gradlew.bat connectedDebugAndroidTest
```

These cover the Google Drive onboarding screens and keeping the open screen and its input when the activity is recreated.

## Release checklist

Release builds are shrunk and obfuscated by R8, and the automated tests don't run that code, so test the release build on Android 8.0 (the oldest supported version) and a current Android version:

- Upgrade over the previous release without uninstalling, and confirm progress, history and settings are kept
- Fresh install with Google Drive skipped, in airplane mode
- Open every screen, including Statistics, each dashboard queue, page details and the guide
- Rotate the phone on each screen, including mid-review and on a half-filled form: it should stay on the same screen and keep what was entered
- Dark theme with large font and display size
- Restore a backup made by the previous release, then back up twice
- A malformed backup fails without changing local data
- Morning, evening and weekly reminders arrive with the app closed and the phone idle, and after a reboot; changing a reminder's time takes effect even after it has gone off
