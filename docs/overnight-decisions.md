# Overnight roadmap work: decisions and open questions

Branch `roadmap/overnight-2026-12-11`, worked on 10–11 Dec 2026. This file records every non-trivial decision made while building roadmap items 1–4 and the design notes for item 5, with the reasoning and the alternatives considered, so they can be reviewed before merging. Open questions are collected at the end.

## CI

- **Added `.github/workflows/ci.yml` on this branch** (approved by Salman). Two jobs:
  - *Unit tests, lint, release build*: `testDebugUnitTest :scheduler:test lintDebug assembleRelease`, then `:scheduler:simulateScheduler`, with reports and the simulation uploaded as an artifact.
  - *Release matrix* on emulators, API 26 (Android 8.0, the oldest supported) and the newest x86_64 Google APIs image: builds a signed release of `origin/main` and of the branch with a throwaway CI key, runs `connectedDebugAndroidTest`, then `.github/scripts/release-smoke.sh`, which installs main's release and runs a short monkey test on it, upgrades it to the branch's release without uninstalling, and runs the monkey test again, failing on any crash or ANR.
- **Why the throwaway key:** the upgrade test needs both APKs signed with the same key, and the real release key isn't (and shouldn't be) in CI.
- **Concurrency:** a new push cancels the previous run on the branch, so the matrix only reports on the latest commit.
- **Failed instrumented tests are printed in the job log**, because the uploaded reports can't be read from where this work ran.
- **Two changes to tests that were already on main**, both in `NavigationStateTest`. It now waits for the log screen to settle (and scrolls) before checking "3 pages selected", because after typing a page range the keyboard had scrolled that line off a small screen. It also scrolls the dashboard grid to the Overdue tile before tapping it. The log screen itself now closes the keyboard after "Use page range", so the selected count comes back into view for users too.
- **Main already failed one emulator test.** To check, main was run unchanged with this CI on a scratch branch, `ci/main-baseline` (run 48748946351). `NavigationStateTest` failed there on both emulators, at the same "3 pages selected" check. It wasn't caused by this branch. The branch can be deleted; it couldn't be deleted from here.
- **The release smoke test retries clearing the device log.** On Android 8 the emulator sometimes refuses the first `logcat -c`. If clearing keeps failing, it reads the log from the current device time instead.
- **Results on the branch** (run 48751358054, commit `c5ec7d3`): unit tests, lint and the release build passed; on both emulators (Android 8.0 and the newest image) all 11 instrumented tests passed, and the release upgrade over main's release ran the monkey tests with no crash or ANR. The final run after this note is in the pull request's checks.
- **Not covered by CI:** the manual checklist in `docs/TESTING.md` (reminders with the phone idle, Google Drive restore with a real account, rotation on every screen, dark theme with large fonts). CI does cover upgrading over main's release without a crash, but it doesn't check the upgraded data in detail.

## 1. Scheduling engine fix and settings from the memorized amount

### The sizing formula (`SchedulerSizing`)

- **Rotation from memorized pages**, linear between these points: 0–20 pages → 5 days, 40 → 7, 80 → 10, 140 (7 juz) and more → 14. Above that the rotation grows only when the long-term load would pass the cap: `max(curve, ceil(pages / 41))`. The whole Quran (604) gets 15 days at 41 pages a day, matching the roadmap's reference points.
- **The cap is 41, not 40.** 604 / 15 = 40.3, so a 40 cap would push the whole Quran to 16 days. 41 keeps the roadmap's "15 days, about 40 a day" exactly.
- **Daily long-term target** = `max(dailyGoal, ceil(pages / rotationDays))`. The goal can raise the target but never drop it below what the rotation needs.
- **Minimum pages** (below this, pages are pulled forward as Extra) = half the target, clamped to 3–20 and to the number of memorized pages. That gives 3 for a small hifz and 20 for the whole Quran.
- **Daily maximum** = target + `max(10, target / 2)`: 61 for the whole Quran (the roadmap's "about 60, 3 juz"), 13–16 for a small hifz.
- **Alternatives considered:** a smooth formula (for example a square root of the page count). It fit the reference points less well at the small end, and a table of points is easier to adjust after review.

### Scheduling

- **Strong and Good windows.** A Strong long-term review goes in the second half of the rotation (`ceil(R/2)..R`, 7–14 days for R=14). Good goes slightly earlier (`round(0.35R)..R − ceil(R/4)`, 5–10 for R=14).
- **Which day in the window:** the *latest* day that still has room under the daily target, otherwise the least busy day. The roadmap says "least busy day". Always choosing the least busy day pulls reviews earlier than they need to be and shortens intervals for pages the user knows well. Choosing the latest day with room keeps intervals long and still never fills a day past the target. Both stay within the rotation.
- **Never past the rotation.** Pages already at their rotation deadline always come up, even above the daily cap. Other overdue pages beyond the target wait for the next day, closest to their deadline first.
- **Extra only on light days.** Pages are pulled forward only when nothing due was held back by the cap.
- **Early reviews don't push pages out:** reviewing an Extra page early never schedules it later than it was already due.
- **Spreading new pages.** Pages selected at onboarding, or added in the memorization status screen, get first due dates spread across the rotation, in page order, filling each day up to the daily target. Onboarding the whole Quran gives 41 pages a day for 15 days.
- **Upgrade.** Runs once (tracked by `scheduleVersion`), moving pages scheduled beyond the rotation back inside it. It also runs after restoring a backup from an older version, since those settings carry the old version.
- **Simulation results** (`gradlew :scheduler:simulateScheduler`, 180 days). Reviews past the rotation were 52–89% for 15 and 30 juz on the old scheduler. They are now 0% for every mostly-Strong scenario, 11–36% with 15% missed days, and 76–83% for 15 and 30 juz with mixed ratings. No scenario has Extra-only days.
- **Mixed ratings with a large hifz still run at the daily maximum.** With many Weak and Failed ratings, recovery and new reviews take the room above the target, so long-term pages slip past the rotation by a few days (median gap 17–19 days on a 14–15 day rotation). I left this alone. Fixing it means either a higher maximum (more work a day) or a longer rotation, and that is exactly what item 5's review-history suggestions are for. See the open questions.

### Settings

- **Settings shown:** review cycle (rotation days, 3–60) and daily goal. The daily goal slider starts at the minimum the cycle needs. When the goal and cycle don't match, a hint names the matching cycle ("At 60 pages a day, everything is reviewed in about 10 days"), with a button that applies it.
- **Removed as settings:** daily target, auto target, daily capacity, minimum pages, maximum overload and the three step lists. The step lists keep their standard values in the scheduler. Old keys are deleted from DataStore on the next settings write, and old backups that contain them still restore (tested in `BackupEndToEndTest`).
- **Daily goal 0 means "use what the cycle needs".** That is what onboarding saves and what accepting a suggestion saves, so the goal follows the memorized pages. Changing the cycle by hand also resets the goal to 0, so the two never disagree. Alternative: store the computed number. Rejected, because it would go stale as pages are memorized.
- **Kept as settings:** review order and auto-advance. "Strong reviews to exit recovery" was removed after review (open question 2): the scheduler always needs 2.
- **Suggestions** appear on the dashboard and at the top of the scheduler settings. They show what would change and why, with "Use these" and "Not now". A dismissal is remembered by the suggested values, so the same values aren't suggested again until the memorized pages change significantly.
- **Significant change:** `max(20 pages, 10%)` since the values were last set or suggested.
- **Monthly check:** computed on the fly from the date the settings were last checked, with no background job. Once 30 days have passed, the suggestion is recalculated and shown only if it differs. Hand-set values get one monthly suggestion; once it is dismissed, the same values aren't suggested again, so another suggestion only comes after the memorized pages change (confirmed in review).
- **Existing users** get one suggestion after upgrading (their basis is unknown), rather than their settings being changed silently.

### Extra explanation

- The first time Extra pages appear, a dialog says nothing is due today, these pages are being reviewed ahead of time, and when the next page is due. Tapping the "Extra · due in N days ⓘ" label shows it again. Existing users see it once after upgrading.

## 2. Backup at a set time, and failures

- **Backup time** setting under the automatic backup switch, default 2:00 AM, with a note that Android may run it somewhat later.
- **Rescheduling.** The job is replaced (`CANCEL_AND_REENQUEUE`) only when the time changes. Scheduling again with the same time keeps the existing job (`KEEP`), so opening the app doesn't push the next backup back a day. The time in use is stored alongside the job to tell the two apart.
- **DST drift.** A 24-hour periodic job can be off by an hour after a daylight saving change until the time is next changed. Accepted: WorkManager has no wall-clock periodic jobs, and an hour's drift at night doesn't matter for a backup. The alternative, a one-off job that schedules the next one, is more moving parts for little gain.
- **Constraints unchanged:** any network, battery not low, no charging requirement.
- **Failures.** Only automatic backups record failures. A failed manual backup already shows its error on screen. A successful backup of either kind clears the failure state. Sign-in failures don't retry within the day, since retrying can't help. Other failures retry up to 3 times as before.
- **Notification** after 3 consecutive failed days, or straight away when Google Drive needs the user to sign in again. It is posted once per run of failures, not every day. Tapping it opens Settings scrolled to the backup section. It has its own channel ("Backup problems"), so it can be muted separately from reminders.
- **Note in Settings:** "Last backup failed", with the time, the reason and a "Sign in again" or "Back up now" button.

## 3. Simpler onboarding and the next page to memorize

- **Onboarding is now 3 steps:** Google Drive (unchanged), memorized pages, and the plan. The mushaf step is gone and Madinah is saved. The "no mushaf built in" note is now a short line with the Quran for Android link under the page selector.
- **The plan step** shows the review plan line and the inferred memorization settings ("Direction: Backward from An-Nas", "Memorize: Surah by surah", "New pages a day: 1"), each a tap-to-change menu, plus the first suggested page. Nothing has to be answered: Finish works straight away. If the user goes back and changes their pages, the inferred settings follow, unless they already changed one by hand.
- **Inference** as in the roadmap: backward if most memorized pages are past the halfway page (302), otherwise forward. Juz if the pages are whole juz, otherwise surah. With nothing selected: backward, surah by surah, 1 page a day.
- **Suggestions follow the roadmap rules:** fill gaps first, direction applies to units, and pages within a unit go front to back. Shared pages count for every surah with lines on them, and the label names every surah on the page. Units where the only memorized pages are ones shared with a fully memorized neighbour don't count as "started". Without that rule, finishing An-Naba would make An-Nazi'at look half-done.
- **The unit in progress** is the one holding the most recently memorized page, when several are partly done.
- **Pages per day:** 1–5. Half a page isn't offered, since tracking is per page.
- **Mark as memorized** logs the page as newly memorized with a **Good** rating, which puts it in the new-page schedule. Good rather than Strong, because a page memorized today isn't yet solid. The snackbar offers Undo for 10 seconds. **Undo** deletes the page's progress and history and restores what was there before, which for a suggested page is nothing. A suggested page is never already memorized, so the only history it has is the review just logged.
- **"Memorized today"** counts only pages in the new-page queue with today's memorized date. Pages added at onboarding or in the memorization status screen also get today's date, but they skip the new-page queue, so they don't count.
- **Existing users** have no memorization settings. The one-time upgrade infers them from their memorized pages, the same way onboarding does, rather than defaulting everyone to backward by surah.
- **The old `memorization_order` key** is still just deleted on write, as before. Its old values weren't used to seed the new direction, because the inference from memorized pages is better evidence than a setting nobody could see working.
- **Other text shortened or updated:** the guide's routine page now describes the next-page card, its "Adjust to your pace" tip no longer mentions daily capacity, and the Memorization settings description is shorter.
- **`dailyTargetPages` and `isAutoTarget`** were removed with item 1. Old backups containing them restore.

## 4. Weekly summary

- **The week** is the 7 days ending on the weekly summary day (the weekly reminder setting). The card shows only on that day, unless it was dismissed. It is computed live during the day, so it includes the day's reviews.
- **Saved** to a new `weekly_summary` Room table (database version 3, migration `MIGRATION_2_3`, tested in `MigrationTest`). The week is saved when the weekly reminder fires, and while the app is open on summary day each time the week changes, so it is saved even with reminders turned off. Saving is its own job started by the app (`keepSaved`); reading the card never writes. A week is replaced by its end date, so the latest save wins.
- **Arrows** compare against last week, the 7 days before this one, worked out again from the review history. So the Strong, Weak and Failed arrows and last week's page count show even if last week was never saved. Only the health score arrow needs last week's saved summary (one that ended in the 7 days before this week started), because past health scores can't be recomputed from history. The first week, with no history before it, shows no arrows. Health score and Strong % show green when up; Weak % and Failed % show green when down.
- **Health score** is the score at the time of saving, the same number the dashboard shows.
- **Pages reviewed** counts different pages: a page reviewed twice counts once. The Strong, Good, Weak and Failed shares are out of those same pages (roadmap item A, decided 2026-12-12): each page counts once, split across its ratings that week, so a page rated Failed, Good, Good, Strong is a quarter Failed, half Good and a quarter Strong. The saved week stores the four shares as whole percentages in the columns that held counts, so no migration was needed.
- **Rounding.** Each share is rounded on its own, so the four can add up to 99 or 101. Forcing them to 100 would sometimes move a share by a point that didn't change, which would flip an arrow for no reason.
- **Newly memorized** counts pages with a manual review on the day they were memorized. That matches Mark as memorized and logging a page as newly memorized. It excludes onboarding and the memorization status screen, which add pages without a review.
- **Days with no reviews** doesn't count the summary day itself, since it isn't over when the summary is made.
- **Backed up** (open question 6, changed after review). Backups now include saved weeks as a new `weeklySummaries` list, without changing the backup version: older backups restore with none, and older app versions ignore the list. A restore replaces the saved weeks with the backup's. After restoring an older backup, the rating arrows still show (they come from the history), but the first health arrow doesn't.
- **Statistics** shows the latest saved week, with the same heading and arrows, below the health card.
- **Notification text:** "Week of 1–7 Dec: 120 pages reviewed, health score 82%." Tapping it opens the dashboard on the card, and shows the card again if it was dismissed that day. It uses its own PendingIntent request code, so it doesn't replace the daily reminders' intent.
- **Dashboard layout.** The weekly card and scheduler suggestions now scroll with the queue tiles, instead of sitting above them. Otherwise, on a small phone they could squeeze the tiles off the screen. The next-page card sits under the six queue tiles, not above them, because it shows every day and would otherwise push the queues below the fold on a small phone (the emulator test caught this).

## 5. Suggestions from review history

Design notes only, in [review-history-suggestions.md](review-history-suggestions.md).

## Open questions, answered in review (2026-12-11)

1. **Mixed ratings with a large hifz:** left to item 5's suggestions.
2. **"Strong reviews to exit recovery":** removed as a setting; always 2. The saved value is deleted on the next settings write.
3. **Latest day with room** rather than least busy: kept.
4. **41-page whole-Quran cap:** kept.
5. **Half a page a day:** not offered.
6. **Weekly summaries in backups:** added (see Weekly summary above).
7. **Mark as memorized rates Good:** kept.
8. **Monthly check without a background job:** enough. Hand-set values get one monthly suggestion, then only when the memorized pages change. Decided later: a higher goal set by hand gets no suggestion to lower it (built with item B, below).

# Second round: roadmap items A–D (2026-12-12)

Built on the same branch after the roadmap was rewritten around the remaining work. Item A is recorded under Weekly summary above.

## B. The recommended review plan in Settings

- **`SchedulerSuggestions.recommendation`** returns the recommended values whenever they differ from the current ones, ignoring the monthly timing and any dismissal. `suggestion()` now builds on it, so there is one comparison.
- **The line** sits under the linked-setting hint, below the two sliders: "Recommended for 604 pages: 15-day cycle, 41 pages a day", in small secondary text with a **Use these** button that goes through the same accept as the card. It is hidden while the suggestion card shows (same values), when the values match, and when nothing is memorized.
- **A higher goal set by hand** (`higherGoalSetByHand`): the settings give more long-term pages a day, at the page count they were set for (`schedulerSettingsBasisPages`), than the recommendation for that count. A higher goal or a shorter cycle both qualify. Then the card never offers a *lower* goal, at the monthly check or after memorizing more. A suggestion that raises the goal still shows, and so does the quiet line.
- **Edge case accepted.** A dismissal also records the current page count as the basis. Someone who set 60 a day by hand at 300 pages and later dismissed a suggestion at 400 is still judged at 400, where 60 is still above the recommendation, so nothing changes in practice. Settings from before the basis was recorded (basis unknown) are never treated as set by hand.
- **`SchedulerSettingsSection` is now public**, so the app's instrumented tests can show it on its own.

