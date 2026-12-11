# Google Drive setup

Google Drive backup is optional; the app works fully without it. For backup and restore to work, each signing certificate the app is installed with must be registered in a Google Cloud project. This is a one-time setup.

1. In the [Google Cloud Console](https://console.cloud.google.com/), create a project and enable the **Google Drive API**.
2. Under **Google Auth Platform**:
   - **Branding:** enter the app name, a support email, and the homepage and privacy policy links.
   - **Audience:** choose **External**, then **Publish app** so it is **In production**. In Testing, only listed test users can sign in, and their access expires after seven days.
   - **Data access:** add the scope `https://www.googleapis.com/auth/drive.appdata`. It is non-sensitive, so Google doesn't need to verify the app.
3. Under **Clients**, create an **Android** client for each certificate, with package name `ca.salmanfs.hifzcompanion` and that certificate's SHA-1:
   - **Google Play:** the app signing key certificate from Play Console → **Test and release → App integrity**. This is the one users need.
   - **Debug builds:** run `.\gradlew.bat :app:signingReport` and use the SHA-1 listed for the `debug` variant.
4. Wait a few minutes for the changes to take effect.

No Web client or client secret is needed.

If connecting to Google Drive fails with a configuration error, the installed app's signing certificate isn't registered: add an Android client for its SHA-1.
