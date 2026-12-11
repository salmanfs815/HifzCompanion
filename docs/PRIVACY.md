# Privacy and data use

Hifz Companion has no ads, no tracking, and no analytics. The developer has no servers and never receives your data.

## Data on your phone

The app stores your memorized pages, revision schedule, review history, notes, and settings in its private storage on your phone. If you connect Google Drive, it also stores a Google access token, encrypted with a key held in Android Keystore. This data is excluded from Android's own cloud backup and device transfer; use the app's Google Drive backup to move to a new phone.

## Optional Google Drive backup

Backup is off unless you turn it on. The app requests only this permission:

`https://www.googleapis.com/auth/drive.appdata`

It lets Hifz Companion store its own backup file in a private area of your Google Drive. It can't see or change any of your other Drive files.

The backup is a single file, `hifz_backup.json`, containing the data listed above (except the access token). It is protected by your Google account but isn't separately encrypted by Hifz Companion. Each backup replaces the previous one.

## Network use

The app connects to the internet only to sign in to Google and to back up or restore with Google Drive. Everything else works offline.

## Deleting your data

You can delete all your data yourself at any time; there is nothing to request from the developer.

**On your phone:** open Android **Settings → Apps → Hifz Companion → Storage** and tap **Clear storage**, or uninstall the app.

**In Google Drive:**

1. On a computer, open [Google Drive](https://drive.google.com) and go to **Settings → Manage apps**.
2. Find **Hifz Companion**, open **Options**, and choose **Delete hidden app data**.
3. Optionally, choose **Disconnect from Drive**, or remove Hifz Companion under [Google Account → Your connections to third-party apps & services](https://myaccount.google.com/connections).

## Source code

Hifz Companion is open source under the MIT License, so anyone can check how it handles data: https://github.com/salmanfs815/HifzCompanion
