# Listening trial

A bare test app that listens to a recitation with [Tilawa](https://github.com/yazinsai/tilawa) 3.1.0. It answers four questions before anything goes into Hifz Companion: does it keep your place at your own speed, does it mark words you said correctly, how long does it take to start, and what does it cost in battery.

**This branch is never merged.** The trial is an app of its own ("Listening trial"), so it installs beside Hifz Companion and can't see or change your pages and reviews. Uninstall it when you're done.

## Run it

1. `git fetch`, then `git switch trial/listening`.
2. Open the project in Android Studio and let Gradle sync.
3. Pick **listeningtrial** in the run configuration list next to the Run button, pick your phone, and press Run.
4. Stay on Wi-Fi for the first start. It downloads about 42 MB from tilawa.dev, once.
5. Unplug the phone before you recite, or the battery numbers mean nothing.

If **listeningtrial** isn't in the list, sync Gradle again (**File > Sync Project with Gradle Files**).

## Recite

Put the phone where you'd have it in a real revision. Each take starts from a page number and ends with **Stop**. Leaving the screen or turning it off also stops and saves it.

1. **One page you know well**, at your normal speed and without mistakes.
2. **The same page with three planned slips:** leave out a word, swap a word, and skip an ayah. Read on for at least two ayahs after each, because Tilawa waits that long before it marks something as left out.
3. **About 20 pages at your normal revision speed**, in one take or a few. Stay in one surah for a while, and also read from the end of one surah into the next.
4. **One page with "Tell Tilawa the page" off**, starting in the middle of a surah.

Close the app from the recent apps list and open it again two or three times, so the start-up time without the download is recorded too.

## Staying on your page

Say a phrase from a similar ayah and Tilawa looks through the whole Quran, moves to that surah, stops checking your page and marks nothing, even when it was told the page. When **Tell Tilawa the page** is on, the trial takes that as the sign of a slip: it marks the place you were at and starts listening again on the same page, with nothing you say in between lost (`PageKeeper` and `Listening`). Reading on into the next surah is not a slip. Tilawa itself is used as it ships.

**Heard other words around here** is that mark. It points to where the words changed, not to what you said, and can be an ayah off. Going wrong there again when you repeat adds to the same mark ("2 times"). A phrase you read more than a page earlier counts as a jump too, so start a new take to go somewhere else. A few words that you put right straight away can go unmarked, because Tilawa takes its own mark down when you correct yourself.

## Watch for

- **Your place:** does the page and ayah on the screen stay with you? Note where it says "Lost your place", and whether it finds you again without help.
- **Marks:** answer each one with **My slip** or **I said it right**. If you slip and it says nothing, tap **+** next to "Slips it missed".
- **Delay:** does the screen fall further behind the longer you recite?
- **The phone:** does it get warm?

Then tap **Copy all results** and paste them wherever you want to keep them. They hold places, counts and times.

## What it keeps

The audio goes from the microphone to the model on the phone and is never saved or sent. Tilawa's usage counts are switched off. The one download is the only time the app uses the internet.

## Checks

`.github/workflows/listening-trial.yml` builds the app on every push to this branch and recites Tilawa's own test clip into it on two emulators. The clip is fetched when the workflow runs and isn't in this repository.
