# Architecture

Hifz Companion is a modular, local-first Android app. UI code depends on domain contracts, with persistence and Google services behind implementations. The scheduler is a pure Kotlin module with no Android dependency, so it is tested on the JVM.

## Module boundaries

```mermaid
flowchart TD
    App["app"] --> CoreUI["core-ui"]
    App --> Domain["core-domain"]
    App --> Data["core-data"]
    App --> Scheduler["scheduler"]
    App --> Backup["backup"]
    App --> Settings["settings"]
    App --> Analytics["analytics"]
    App --> Notifications["notifications"]
    Settings --> Backup
    Settings --> Domain
    Backup --> Domain
    Backup --> Data
    Data --> Domain
    Data --> Scheduler
    Domain --> Scheduler
```

Hilt wires repositories, Drive storage, local cryptography, ViewModels, the backup worker, and the reminder receivers.

## Local data

Compose observes ViewModel state through Kotlin Flow. Use cases read repositories and pass scheduling decisions to `HifzScheduler`. Progress, review history, and scheduler state are stored in Room; settings in DataStore.

Correcting a rating replays the page's review history, so its queue, strength, stage, and next date always follow from its reviews.

## Reminders

Reminders are AlarmManager alarms allowed while the device is idle: exact when the user allows "Alarms & reminders", otherwise within an hour. Each alarm schedules the next one when it fires. Alarms are set again after a reboot, an app update, or a change to the time, time zone, or alarm permission.

## Backup flow

```mermaid
sequenceDiagram
    participant UI
    participant Auth as Google Authorization
    participant Repo as Backup Repository
    participant Drive as Drive AppData
    UI->>Auth: Request drive.appdata access
    Auth-->>UI: Short-lived access token
    UI->>Repo: Create versioned snapshot
    Repo-->>UI: Serializable app state
    UI->>Drive: Upload versioned hifz_backup.json
```

Backups are versioned JSON snapshots in the user's private Drive AppData area. A backup is fully decoded and its version checked before anything is restored, so a malformed or unsupported file can't partially overwrite local data. Automatic daily backup runs as a WorkManager job.

OAuth access tokens are encrypted with a Tink key protected by Android Keystore, and are excluded from Android system backup.

## Page text

The Qur'an text behind **Hold to peek** is one file, `app/src/main/assets/quran/madinah-1405.txt`, with a row for each printed line, in the app's own pages. `tools/page_text.py` writes it from its sources and stops if a letter, mark or line differs from a second source; `PageTextTest` checks it against the page map and fails if the file changes by itself. The review session reads one page of it at a time, off the main thread, and draws each line to the page's full width (`PageLines`). [Credits](CREDITS.md) lists the sources and licences.

## Offline

The network is used only for Google Drive backup and restore. If Google authorization fails, onboarding can still be skipped and every revision feature still works.
