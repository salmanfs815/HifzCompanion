# Releasing

Hifz Companion is released only through Google Play. Keep signing keys and passwords out of the repository.

## Each release

1. Review the changelog and set `versionCode` (must increase) and `versionName` in `app/build.gradle.kts`.
2. Run the automated checks and the manual release checklist in [Testing](TESTING.md).
3. In Android Studio, select **Build → Generate Signed Bundle / APK → Android App Bundle**, choose the release build type, and sign with the upload key.
4. Upload the `.aab` to **Internal testing** and install it from Play on a real device. Back up to Google Drive, clear the app's data, and restore.
5. Check the pre-launch report for crashes and accessibility warnings.
6. Write the release notes (500 characters max) in [`play-store/LISTING.md`](../play-store/LISTING.md), then promote the release to **Closed testing** or **Production** with them. Roll out to production gradually (for example 20%) and watch Android vitals before going to 100%. Play offers a gradual rollout only for updates, so the first production release goes to everyone at once.
7. Tag the released source:

   ```powershell
   git tag -a v1.1.2 -m "Hifz Companion v1.1.2"
   git push origin main v1.1.2
   ```

   A GitHub release for the tag is optional; if you make one, include the changelog entry and a link to the Play listing, and no APK.

## One-time Google Play setup

- **Developer account:** a new personal account must run a closed test with at least 12 testers for 14 days before it can publish to production.
- **App signing:** Play signs installs with its app signing key; you sign uploads with a separate upload key. Both certificates are under **Test and release → App integrity**. Register the app signing certificate for Google Drive as described in [Google Drive setup](OAUTH_SETUP.md).
- **Store listing:** a 512×512 icon, a 1024×500 feature graphic, at least two phone screenshots, and short and full descriptions. The copy and images are in [`play-store/`](../play-store/).
- **App content:**
  - *Privacy policy:* https://salmanfs815.github.io/HifzCompanion/privacy/
  - *Data safety:* app activity and user-generated content (progress, review history, notes) collected only for the optional Drive backup; encrypted in transit, not shared, deletable by the user. No ads, analytics, location, or contacts.
  - *App access:* everything works without signing in.
  - *Target audience:* 13 and over.
  - *Content rating:* Everyone.
  - *Account deletion:* not applicable; the app has no accounts of its own.
