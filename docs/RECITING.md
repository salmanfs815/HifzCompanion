# Reciting

Someone turns on **Recite aloud** in Settings and recites a page from memory; the app follows, then shows places to check before they rate the page. It is being built in steps, and **releases don't show it until it can be used**: `ReciteAvailability.IN_RELEASES` is `false`, so only debug builds offer it.

| Step | State |
|---|---|
| The switch and the download | Built |
| Reciting a page | Not started |
| What it heard, before the rating | Not started. The first version worth releasing |
| The page itself, with the places marked | Not started |

## How it's delivered

The engine is [Tilawa](https://tilawa.dev)'s own Android kit, unchanged. It is off by default, and nobody who leaves it off downloads any of it. The app itself grows by less than 0.1 MB.

| Part | Size on a phone | From | When |
|---|---|---|---|
| The engine's code: the `reciteengine` module, with the kit and ONNX Runtime | About 14 MB | Google Play, as an on-demand module | When it's turned on |
| The engine's files: two models and the Qur'an text they compare with | 42 MB | tilawa.dev, by the kit, which checks each file's SHA-256 | Right after |

- `recite` is always in the app and small. `ReciteDownload` has the whole flow: what the user chose, the two downloads, trying again, and removing both. It knows the engine only as `ReciteEngine`.
- `reciteengine` implements `ReciteEngine` in `TilawaEngine`. Hilt can't reach into an on-demand module, so `InstalledEngine` starts that class by name, and `app/src/main/keepRules/rules.keep` keeps the name.
- The download runs as a WorkManager job, so it goes on when the user leaves the app, and waits for a connection if there is none. Files that are finished are kept when it starts again.
- Turning it off deletes the engine's files at once. Google Play removes the module itself when it next tidies up, which can take a day. If someone turns it on again before that, Play may still remove it later, so starting a recitation has to check that the module is there and download it again if not.
- The user's choice stays on the phone and isn't in the Google Drive backup, so a restore never starts a download.
- Two libraries report home unless told not to, and the app turns both off. Tilawa has anonymous usage counts (`telemetry = false`). ONNX Runtime 1.32 reports to Microsoft when it starts, with the phone's maker, model and an ID: the module's manifest removes the component that sends it, and `TilawaEngine` also sets `ORT_DISABLE_TELEMETRY`, ONNX Runtime's own switch. CI fails if the component comes back.

**To change Tilawa's version**, change `tilawa` in `gradle/libs.versions.toml`. If its files change, `ReciteFiles.BYTES` has to as well; CI compares them.

## Testing

CI turns it on and off on a release build, on Android 8.0 and the newest version (`.github/scripts/recite-download.sh`). bundletool's local testing mode stands in for Google Play, and the 42 MB really come from tilawa.dev.

**From Android Studio**, Run installs the `reciteengine` module along with the app, so only the 42 MB are downloaded. If the module is unticked in the run configuration, the download fails, because Google Play has no module for a debug build.

**Google Play itself** is the one part that CI can't cover: Play delivering the module, its own question before a large download on mobile data, and removing the module later. To check it, build a signed bundle from a branch where `IN_RELEASES` is `true`, and upload it to [internal app sharing](https://play.google.com/console/about/internalappsharing/), which only people with its link can install and isn't a release.

## Before releases show it

Change these along with `IN_RELEASES`:

- [ ] [PRIVACY.md](PRIVACY.md), which is also the website's privacy policy. **Network use:** "If you turn on Recite aloud, the app downloads what it needs to listen once, from Google Play and from tilawa.dev. Like any website, tilawa.dev sees your IP address when that happens. Nothing about you or your recitation is sent." **Data on your phone:** what happens to the sound of a recitation, once that's built.
- [ ] The Play listing, the website and the README, which say that only Google Drive backup uses the internet.
- [ ] The app guide, the [user guide](USER_GUIDE.md), the changelog, and Play's data safety answers.
- [ ] The Google Play check above.
