# Privacy and data use

Hifz Companion is designed for private, personal use. It has no advertising SDK, behavioral tracking, or analytics upload service.

## Data stored on the device

The app stores memorized-page selections, revision schedules, review history, notes, preferences, and reminder settings in its private Android storage. Other apps cannot normally access this data.

Google OAuth access tokens are encrypted locally with a Tink key protected by Android Keystore. Local database and preference files are excluded from Android cloud backup and device transfer so unusable Keystore ciphertext is not silently restored.

## Optional Google Drive access

Google Drive backup is optional. The app requests only:

`https://www.googleapis.com/auth/drive.appdata`

This permits Hifz Companion to create and manage its own private application data. It does not permit the app to browse or modify ordinary files in the user's Drive.

The uploaded snapshot contains the app data described above as versioned JSON. Hifz Companion does not apply an additional end-to-end encryption layer; access is controlled by the user's Google Account and the private Drive AppData permission.

## Network communication

The app communicates with Google only for OAuth authorization and optional Drive backup/restore. Normal scheduling, statistics, review logging, settings, and notifications work offline.

## Data deletion

You can delete all of your Hifz Companion data yourself at any time; there is nothing to request from the developer. Hifz Companion has no servers and the developer never receives or keeps a copy of your data, so once you complete the steps below nothing is retained anywhere.

**Data on your phone** (memorized pages, revision schedule, review history, notes, settings, and the encrypted Google access token):

1. Open Android **Settings → Apps → Hifz Companion → Storage**.
2. Tap **Clear storage** (or simply uninstall the app).

**Google Drive backup** (a single `hifz_backup.json` snapshot of the same data, if you turned on backup):

1. On a computer, open [Google Drive](https://drive.google.com) and select **Settings (gear icon) → Settings → Manage apps**.
2. Find **Hifz Companion**, open **Options**, and choose **Delete hidden app data**.
3. Optionally, choose **Disconnect from Drive**, or remove Hifz Companion under [Google Account → Security → Your connections to third-party apps & services](https://myaccount.google.com/connections), so the app can no longer access Drive.

Creating a new backup replaces the previous `hifz_backup.json`; older snapshots are not kept.

## Open-source notice

The source code is publicly available under the MIT License. Users can inspect how local data, OAuth authorization, token protection, and backup are implemented.
