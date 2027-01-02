<p align="center">
  <img src="app/src/main/res/drawable-nodpi/hifz_logo.png" alt="Hifz Companion logo" width="128" />
</p>

<h1 align="center">Hifz Companion</h1>

<p align="center">
  A private, offline-first Android revision scheduler for maintaining Qur'an memorization.
  <br>
  <a href="https://salmanfs815.github.io/HifzCompanion/"><strong>salmanfs815.github.io/HifzCompanion</strong></a>
</p>

<p align="center">
  <a href="https://github.com/salmanfs815/HifzCompanion/actions/workflows/ci.yml"><img src="https://github.com/salmanfs815/HifzCompanion/actions/workflows/ci.yml/badge.svg?branch=main" alt="CI status" /></a>
</p>

<p align="center">
  <img alt="Android 8.0+" src="https://img.shields.io/badge/Android-8.0%2B-3DDC84?logo=android&logoColor=white">
  <img alt="Kotlin" src="https://img.shields.io/badge/Kotlin-2.2-7F52FF?logo=kotlin&logoColor=white">
  <a href="LICENSE"><img alt="MIT License" src="https://img.shields.io/badge/License-MIT-blue.svg"></a>
</p>

Hifz Companion turns memorized pages into a manageable daily revision plan. It prioritizes weak pages, balances new and long-term revision, records how each recitation went, and works fully without an account or internet connection.

## Install

Install [Hifz Companion from Google Play](https://play.google.com/store/apps/details?id=ca.salmanfs.hifzcompanion). It needs Android 8.0 or newer.

## Features

- Recently memorized pages and pages that need practice come up more often, and the rest in a regular review cycle
- A review cycle and daily goal set from how much is memorized, with suggestions as it grows
- Strong, Good, Weak, and Failed recitation ratings
- Hold to peek at a page before reciting it, with the lines of your mushaf
- Same-day activity history with rating correction
- Manual review logging by page, surah or juz
- Pages of the 15-line Madinah mushaf, or the 15-line or 13-line IndoPak ones
- Statistics, streaks, overdue pages, and memorization health
- Morning, evening, and weekly reminders
- Light, dark, and system themes
- No account required
- Optional Google Drive backup and restore

## How scheduling works

Recently memorized pages follow a short schedule until they settle, then join regular review. A page rated Weak or Failed needs practice: it comes up more often, until two Strong ratings in a row return it to regular review. Pages that need practice come first, and each page in regular review is scheduled at least once per review cycle, with reviews spread evenly across the days. See the [user guide](docs/USER_GUIDE.md).

## Privacy

No ads or tracking. Data stays on the phone unless you back up to Google Drive, and the app can only access its own private Drive folder, not your files. See [Privacy and data use](docs/PRIVACY.md).

## Architecture

```mermaid
flowchart LR
    UI["Compose UI"] --> Domain["Domain use cases"]
    Domain --> Scheduler["Pure Kotlin scheduler"]
    Domain --> Data["Repositories"]
    Data --> Room["Room database"]
    Data --> Preferences["DataStore"]
    UI --> Backup["Backup feature"]
    Backup --> Drive["Google Drive AppData"]
    UI --> Alarms["AlarmManager"]
    Alarms --> Notifications["Notifications"]
    UI --> Work["WorkManager"]
    Work --> Backup
```

| Module | Responsibility |
|---|---|
| `app` | Compose screens, navigation, onboarding, and application wiring |
| `core-domain` | Models, repository contracts, and application use cases |
| `core-data` | Room, DataStore, migrations, and repository implementations |
| `scheduler` | Android-independent scheduling and queue policy |
| `backup` | Google authorization, versioned snapshots, Drive storage, and background backup |
| `settings` | Scheduler, notification, appearance, and backup controls |
| `analytics` | Local health and progress calculations |
| `notifications` | Reminder alarms and notification channels |
| `core-ui` | Shared Compose components and memorization selectors |
| `recite` | Turning reciting on and off, and its download ([not in releases yet](docs/RECITING.md)) |
| `reciteengine` | The engine that listens, as an on-demand module |

See [Architecture](docs/ARCHITECTURE.md) for more.

## Technology

- Kotlin and Coroutines/Flow
- Jetpack Compose and Material 3
- Navigation 3 and adaptive layouts
- Room and Preferences DataStore
- Hilt dependency injection
- AlarmManager and WorkManager
- Google Identity Services and Drive API
- Tink/Android Keystore for local secrets

## Build locally

Open the project in Android Studio and run the `app` configuration on an Android 8.0+ emulator or device. Google Drive backup needs a one-time [Google Drive setup](docs/OAUTH_SETUP.md); everything else works without it.

See [Testing](docs/TESTING.md) for the tests and release checklist, and [Releasing](docs/RELEASING.md) for publishing to Google Play.

## Contributing

Issues and focused pull requests are welcome. Please add tests for changes to scheduling, storage, or backup, and keep the app usable offline.

## License

Hifz Companion is available under the [MIT License](LICENSE). The Qur'an text and font are by [DigitalKhatt](https://github.com/DigitalKhatt), under the MIT License and the SIL Open Font License, with line breaks that match the [Quranic Universal Library](https://qul.tarteel.ai) by Tarteel. The IndoPak page layouts and the lines of the 13-line pages are adapted from the same library and from [Open 13-line Mushaf](https://github.com/owaismai/open-13-line-mushaf) by Mikroserv, both under CC BY 4.0. See [Credits](docs/CREDITS.md).
