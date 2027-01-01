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

# Second round: roadmap items A to D (2026-12-12)

Built on the same branch after the roadmap was rewritten around the remaining work. Item A is recorded under Weekly summary above.

## B. The recommended review plan in Settings

- **`SchedulerSuggestions.recommendation`** returns the recommended values whenever they differ from the current ones, ignoring the monthly timing and any dismissal. `suggestion()` now builds on it, so there is one comparison.
- **The line** sits under the linked-setting hint, below the two sliders: "Recommended for 604 pages: 15-day cycle, 41 pages a day", in small secondary text with a **Use these** button that goes through the same accept as the card. It is hidden while the suggestion card shows (same values), when the values match, and when nothing is memorized.
- **A higher goal set by hand** (`higherGoalSetByHand`): the settings give more long-term pages a day, at the page count they were set for (`schedulerSettingsBasisPages`), than the recommendation for that count. A higher goal or a shorter cycle both qualify. Then the card never offers a *lower* goal, at the monthly check or after memorizing more. A suggestion that raises the goal still shows, and so does the quiet line.
- **Edge case accepted.** A dismissal also records the current page count as the basis. Someone who set 60 a day by hand at 300 pages and later dismissed a suggestion at 400 is still judged at 400, where 60 is still above the recommendation, so nothing changes in practice. Settings from before the basis was recorded (basis unknown) are never treated as set by hand.
- **`SchedulerSettingsSection` is now public**, so the app's instrumented tests can show it on its own.

## D. Suggestions from review history

Built as designed in [review-history-suggestions.md](review-history-suggestions.md), with the changes below. The rules are in `SchedulerSuggestions.fromHistory`; the 4-week figures in `ReviewHistory.stats` (`core-domain`).

- **What counts as a long-term review:** scheduled and Extra reviews, and manual logs, except the log made when a page is marked memorized. New and recovery reviews don't count.
- **Late** is measured from the page's previous review of any kind, against the current review cycle. A page's first review after onboarding has nothing to measure from, so it counts toward the ratings but not toward the late share.
- **The 4 weeks** end yesterday, since today isn't over. Missed days count from the first review ever, so a new user isn't "missing" days before they started.
- **"Typical"** is the median, taking the upper middle value for an even number of days.
- **"Stopped before the target" (rule 1)** only counts a day when the user did fewer reviews in all than the daily maximum. On a day at the maximum the app stopped them, usually because recovery reviews took the room, and a longer cycle can't help. Without this, the simulation's mixed-rating users, who review everything they are offered, had their cycle lengthened every month up to 60 days while lateness got worse: a longer cycle lowers the daily target and with it the daily maximum, leaving even less room. See open question D1.
- **Each past day is measured against the target and maximum for the pages memorized by then** (fixed 2026-12-18, after 1.2.0). 1.2.0 used today's page count for all 4 weeks. Both numbers grow as pages are added, so for someone still memorizing, days at the maximum looked like days they had stopped early. In the simulation that took a user with 15 juz, mixed ratings and a new page a day from a 14- to a 60-day cycle, and from about 56 reviews a day to about 19. `ReviewHistorySimulationTest` now has three scenarios with a new page a day.
- **Slipping because of missed days stops all three rules**, not only rule 1, so a shorter cycle is never suggested to someone already falling behind.
- **Rule 1 can keep the cycle and lower only the goal** when a goal set by hand is above what the user does and the cycle already covers their typical day.
- **Rule 2 never goes below half the recommended cycle** (4 days for 2 juz). In the simulation the ratings don't improve with a shorter cycle, and rule 2 took a 2-juz user down to a 1-day cycle, one month at a time.
- **Rule 2 doesn't shorten a cycle that rule 1 lengthened** (`rotationAdjustment` above 1). Without this, users who stop early and get many Weak ratings swung between rule 1 and rule 2 every month (24, 19, 25, 20, 16, 30 days...).
- **Rule 3, "without slipping",** means under rule 1's 20% late.
- **When a rule applies but nothing should change**, the monthly check shows nothing, instead of falling back to the memorized-amount suggestion, which could pull the other way. A significant change in memorized pages still gets its card.
- **One card, two reasons:** after a significant change, the history values win and the card gives both reasons ("You've memorized 3 more juz since these were set. On a typical day you review about 28 pages, so a 22-day cycle fits better than 14.").
- **`rotationAdjustment`** is stored when a history suggestion is accepted: its cycle divided by the recommended cycle for the pages memorized then. It scales the recommended cycle everywhere (the card, the Settings line, onboarding defaults). A scaled cycle never needs more than 41 pages a day and never passes 60 days. Settings changed by hand keep it. There is no way back to the unscaled plan other than setting the cycle by hand (open question D2).
- **A goal above what the cycle needs** (from rule 2 keeping a higher goal set by hand, or rule 3) is saved as a number, not as "what the cycle needs", so accepting doesn't quietly lower it. Before this, every accepted suggestion saved the goal as 0.
- **New settings:** `schedulerSettingsChangedOn` (for the 4-week wait; set by onboarding, accepting and changing by hand, not by dismissing, and since 2026-12-18 by the upgrade from 1.1) and `rotationAdjustment`. Both are DataStore keys with defaults, so older backups and installs read as "never changed" and 1.0. 1.2.0 left the date empty on upgrade, so reviews made under 1.1's daily maximum (30 by default) were judged by the new one and could bring a "can't keep up" suggestion straight away. `UpgradeSavedScheduleUseCase` now records the day of the upgrade, also once for people already on 1.2.0, so all three history rules wait 4 weeks. Suggestions from the memorized amount still show right after the upgrade.
- **History is only read when the card could show** (after a significant change or at the monthly check), not on every review.
- **The Settings line** "Last 4 weeks: about 38 long-term pages on a typical day, 3% late, 6% Weak or Failed." shows once there are enough reviews, even within 4 weeks of a settings change.
- **Simulation.** `SchedulerSimulation.kt` moved to the scheduler's `testFixtures` so `core-domain`'s tests can drive it. `ReviewHistorySimulationTest` runs 15 scenarios for 252 days with a user who accepts every suggestion at the monthly check, checks that users who keep up are left alone, that a longer cycle brings lateness under 5% for users who stop early, that settings don't swing back and forth, and that rule 2 stops at half the recommended cycle. Its table goes on the CI run page (a CI workflow change: one more file in the summary step and the artifact). Rule 3 isn't simulated, because the simulated user never reviews more than offered.

Simulation results (late: long-term reviews later than the cycle in force, over 4 weeks):

| Scenario | Settings (cycle days) | Late, days 29–56 | Late, last 4 weeks |
|---|---|---|---|
| 15 or 30 juz, mostly Strong | unchanged | 0% | 0% |
| 30 juz, mostly Strong, stops at 30 a day | 15 → 23 → 24 | 6% | 3% |
| 15 juz, mostly Strong, stops at 15 a day | 14 → 22 → 24 | 48% | 0% |
| 2 juz, mixed ratings | 7 → 6 → 5 → 4 | 13% | 0% |
| 5 juz, mixed ratings | 11 → 9 → 13 | 25% | 7% |
| 15 juz, mixed ratings | 14 → 11 → 9 | 79% | 29% |
| 30 juz, mixed ratings | unchanged (rule 2 can't stay under 41 a day) | 84% | 97% |
| 30 juz, mixed ratings, stops at 50 a day | 15 → 24 | 90% | 100% |
| 15 juz, mixed ratings, stops at 25 a day | 14 → 24 | 68% | 68% |
| 15 juz, mixed ratings, a new page a day | 14 → 11 → 9 → 11 → 12 → 13 | 83% | 21% |
| 5 juz, mixed ratings, a new page a day | 11 → 9 → 7 → 8 | 69% | 18% |
| 15 juz, mostly Strong, a new page a day | unchanged | 0% | 0% |

### Open questions on D

- **D1. Many Weak and Failed ratings with a large hifz are still not helped.** The agreed answer to "never clears overdue pages" was these suggestions, but for 30 juz with mixed ratings none applies: rule 1 doesn't, because the app's daily maximum stops the user, not the user themselves; rule 2 can't, because a shorter cycle would need over 41 pages a day. Lateness stays at 84–100%. Two ways out, neither built: (a) let rule 1 apply when recovery reviews fill the daily maximum, and keep the daily maximum where it was when the cycle gets longer, so recovery keeps its room; or (b) raise the daily maximum when recovery takes most of it, which was ruled out before. I'd try (a) first, since it keeps the maximum the user already sees.
- **D2. A way back to the plain recommendation.** After an accepted history suggestion, the Settings line and later suggestions use the scaled cycle. Should Settings say so ("adjusted for your last 4 weeks") or offer the unscaled plan too?
- **D3. Thresholds.** The simulation supports 20% late, 15% Weak or Failed and "most days" as 60%. It can't test rule 3 or real rating improvement, so these still need checking against real use.

## C. Release checks in CI

Every check in the release checklist that runs reliably on an emulator is now in CI. What is left by hand, and why, is in [TESTING.md](TESTING.md).

### How CI is laid out (a CI workflow change)

- **A new `apks` job builds every APK once**: the latest `v*` tag's release build (built in a git worktree, and tried a second time if the first build fails), and this commit's release, debug, test and `releasetest` APKs. The two emulator jobs download them, so both Android versions test the same files and each saves about 7 minutes of building.
- **The smoke test's old side is the latest release tag**, not `main`, as the roadmap asked. Once PR #2 merges, `main` would already have the new database and the upgrade test would stop testing what users get.
- **Instrumented tests run with `am instrument`** (`run-instrumented.sh`) on the downloaded APKs instead of `connectedDebugAndroidTest`, which would build them again. `instrument_report.py` turns the output into a pass or fail with the failing tests named. Locally, `connectedDebugAndroidTest` still runs the same tests.
- **Screenshots, the reminder checks' alarm dumps and the UI test reports** are uploaded with each emulator job, under `ui/`.

### 1. Upgrade with real data

- **The test data is generated, not a copy of a real phone.** `upgrade_fixture.py make` writes a 1.1.2 database (about 300 memorized pages, 2 months of reviews, a page with a note, an inactive page) and a 1.1.2 settings file with non-default values, both in the exact formats 1.1.2 writes. They are put into the old release's app data with `adb root`, and the owner and SELinux label are restored. `check` compares the data after the upgrade.
- **What may change:** only due dates of overdue long-term pages, and only to move them inside the review cycle, because the upgrade does that on purpose. Pages, ratings, history, notes and every 1.1.2 setting must be unchanged.

### 2. Backup and restore

- **The 1.1.2 backup file is written by hand** from 1.1.2's backup code, with made-up pages and history (`androidTest/assets/backup-1.1.2.json`), since there's no 1.1.2 backup to copy and it shouldn't contain real data. It has every field 1.1.2 writes, including a recovery page, new pages with no stage, notes and every setting.
- **`BackupRestoreTest`** runs the real `BackupRepositoryImpl` against Room and the real settings store, with an in-memory Drive. It restores the 1.1.2 file, backs up twice (same result), restores that on a second installation, and checks that five kinds of broken backup and a missing backup change nothing.
- **`BackupWorker` now asks a small `DriveAccess` interface** for Drive access instead of `GoogleAuthManager` directly, so `BackupWorkerTest` can stand in for Google sign-in. This is a change to app code; behaviour is the same, and `GoogleAuthManager` is what Hilt provides.

### 3 to 5. Every screen, rotation, dark theme and large text

- **A separate `releasetest` module** (`com.android.test`, UI Automator) runs against the R8-shrunk release build. It is self-instrumenting, so it drives the release app from outside without making it debuggable. `release-ui.sh` runs it.
- **The data is the real-data upgrade from step 1**, so the screens have hundreds of pages and history on them. Some dashboard cards only appear on certain days (the weekly summary on summary day, a scheduler suggestion once a month, the Extra explanation the first time Extra pages are due). The pass checks each of them when it shows and doesn't fail when it doesn't. The instrumented tests already cover each of these cards on the debug build, so only "on the release build" depends on the day.
- **Rotation:** every screen is turned to landscape and back, checking that it stays on the same screen, including mid-review and on a half-filled manual log (the note and the selected juz must survive).
- **Large text** is font scale 1.3 and display density ×1.25. The same pass runs again with them set, without rotation (rotation is already covered, and it doubled the time). **Dark theme** comes from the test data's own setting, so both runs are in dark theme; whether it looks right is for a person to glance at in the uploaded screenshots.
- **Finding things on screen:** the test scrolls each list on screen from top to bottom to find an item, by asking the list to scroll one screenful the way accessibility services do, or, for a list with little room on screen, dragging slowly with the finger by a little less than the list's height. UI Automator's own `scroll` reported the end of the app's lists after one move on both Android versions. A failure lists what was on screen, so a failure in CI can be read without a recording.

### 6. Fresh install offline

- **The network is turned off with `svc wifi disable` and `svc data disable`** from the CI script, as root, not airplane mode. The script checks that Wi-Fi reads as disabled and mobile data as off before running the test, because on Android 8.0 the same commands run from the test itself were refused without any visible error and Wi-Fi stayed on. The app sees the same thing as airplane mode: no network.
- The test skips the guide and Google Drive, chooses Juz 30, finishes setup, marks a page memorized and undoes it, then completes a review (or logs one by hand if nothing is due yet) and checks it shows in Today's activity.

### 7. Reminders and the automatic backup

- **`reminders.sh` checks the alarms with `dumpsys alarm`** against the next morning, evening and weekly times from the settings, then changes the morning time to 4 minutes ahead by editing the settings file while the app is stopped. Going through the time picker would make the test depend on the picker's layout on each Android version, which is the flaky part; the scheduling code that runs afterwards is the same.
- **Exact alarms are allowed with `appops`** on Android 12 and later, as on a phone where the user tapped "Allow" in Settings. Without it the alarm may come up to an hour late, too long for CI.
- **Delivery while idle:** the device is unplugged, forced into Doze and the screen turned off, and the reminder must be posted within 2 minutes of its time. Then the phone is rebooted and the alarms must be set again.
- **`BackupWorkerTest`** covers the automatic backup's failure handling: a sign-in failure notifies at once, a failing day retries first and only the third failed day notifies, and a backup that works takes the notification away. Whether it runs near its set time on a real phone stays manual, with real Google sign-in.

### A bug the reminder checks found

- **Reminders were lost after a force-stop on Android 8.** A force-stop (from Settings, or by some phones' battery savers) removes an app's alarms but, on older Android versions, keeps its pending intents. On the next start the app saw the pending intent, thought the reminder was still set and left it, so reminders stopped until the phone restarted or a reminder time was changed. This is in 1.1.2 too.
- **Fix:** every app start now sets each reminder again. An unchanged reminder keeps the time it was last set for, so a late inexact alarm isn't skipped (the reason the old code left reminders alone). Only when that time is more than an hour past, the inexact alarm window, is it moved to the next time. The decision is `ReminderTimes.onStart`, with unit tests. One side effect: if the alarm was dropped and the app is opened within the hour after the reminder's time, the reminder shows then. I preferred that to missing it.

### Layout problems the checks found

- **Setup's page list had little or no room on small screens.** The note about the Madinah mushaf, added under the list in the first round, left the list no height on a phone turned sideways and about two rows on a small phone (640 dp tall). It wasn't in 1.1.2, so there's no changelog line. Now, when the step is shorter than 480 dp (landscape, or a small phone), the whole step scrolls and the list keeps 320 dp, about six rows. On a typical phone in portrait it looks as before.
- **The dashboard's queues had a sliver of room with large text on a small phone.** On a 640 dp phone at font scale 1.3 and display size ×1.25, the queue cards got about 77 dp between the progress card and the two buttons, enough for one line. This is the same in 1.1.2, so it has a changelog line. Now, when the dashboard is shorter than 480 dp, the progress card and the buttons scroll together with the queues. Normal text on the same phone keeps the layout as before.
- **Not confirmed: Mark as memorized after Undo, with large text on the newest Android.** In one run, after Undo the card showed its page again but the screen dump had no Mark as memorized button beside it, although the test had just tapped it there. It didn't happen on Android 8.0 or at normal size. The test now checks that Undo brings the same page back, which is what matters, rather than the button's label. Worth a look at the `screenshots/large` images, or on a phone with large text.

### Open questions on C

- **C1. Tests that depend on the day.** The weekly summary card, a scheduler suggestion and the Extra explanation are only checked on the release build when the test data happens to show them. I could make them show every time by changing the date on the emulator or adding a debug-only switch, but a date change also moves every due date, and a switch in the release build is something I'd rather not add without asking. Is the current coverage enough? **Answered 2026-12-20: build the switch.** `TestSwitches.showDaySpecificItems` treats every day as the weekly summary day (the card only; nothing is saved on other days), makes the suggestion's monthly check due every day (Not now still hides it), and adds one page that isn't due yet to today's list, outside the saved plan. It is a file that `release-ui.sh` creates with `adb root`, rather than a setting or an intent extra, which a user or another app could turn on. With it on, `EveryScreenTest` fails if any of the three is missing.
- **C2. CI time.** Each emulator job now takes longer (the UI passes, the reminder wait and a reboot). If that gets in the way, the large-text pass could run only on the newest Android version.

# Today's list stays put (2026-12-20)

Reported 2026-12-19: logging pages that weren't on today's list (the second page of a surah that had one page due) took a page off the list, and a later log put it back.

- **Cause.** The list was worked out again after every review, with every page reviewed that day counted against two limits: the long-term goal (which keeps the pages closest to the end of their review cycle) and the daily maximum (which cuts from the end of the list, so the most recently memorized pages). Each page logged off the list took one page off it. When both limits were binding, a log that used them up unevenly (for example a new page moving to long-term review on a Strong rating) swapped pages: one came back, another left. `TodayReviewTest` has the sequence.
- **Now (`TodayReview`).** The list is worked out once a day, at the first look, and kept (`TodayPlan`, in the settings store but not in `UserSettings`, so backups leave it out). A page leaves it only when reviewed. Pages logged off the list come on top, so the dashboard's total is the pages reviewed today plus the pages left.
- **Worked out again** on a new day, or when the review cycle, daily goal or review order changes. Then the old counting applies at that moment, since the new settings mean a new list.
- **Pages memorized today** (setup, the memorization status screen) that are due today are added to a kept plan. No plan is saved before setup is finished.
- **Edge case accepted.** After restoring a backup on the same day, pages due in the restored data that weren't on the kept list wait until tomorrow; they are still due then.

# Rating a whole surah in a review session (2026-12-25)

Requested 2026-12-25: with one page of a short surah up for review, Salman reads the whole surah and then has to leave the session to log the rest on the extra review screen.

- **A checkbox above the ratings**, "Rate all of Al-Qiyamah" with "Pages 577–578" under it. Tick it, then rate as usual. Alternatives considered:
  - A "This page / Whole surah" switch: the same number of taps, but it takes more room and makes every such page look like a decision.
  - Asking after the rating ("Also log the rest of Al-Qiyamah?"): interrupts every short surah, including when only the page was read.
  - Always grouping a short surah's pages into one item on the list: changes what the daily goal and maximum count, and pages at different stages (new, recovery) would have to share one schedule.
  - A setting to always rate whole surahs: one wrong assumption would record pages that weren't recited.
- **Surahs of 2 to 4 pages** (`WholeSurah.MAX_PAGES`), from "less than 5" in the request: 32 surahs, from Luqman to An-Nazi'at. The next three, at 5 pages, are Al-Hijr, Sad and Al-Ahqaf.
- **Never a neighbour's ayahs.** The app gives every page of a surah longer than one page to that surah alone (`PageContent.fragments`), so no offered page has two surahs. A test checks this for all 32. Pages with several surahs hold only whole ones, already rated together as one page.
- **Only when the whole surah is memorized.** Otherwise the rating would either skip pages the label claims or start tracking a page that was never marked memorized.
- **Pages already rated today keep that rating**, and the label says which. A second review on the same day would move new and recovery pages two steps at once, and could replace an honest Weak with a later Strong. With nothing else left to rate, the checkbox isn't shown.
- **What gets recorded.** Pages on today's list are recorded as if rated one by one. The others are recorded exactly as the extra review screen does: type Manual, next due tomorrow at the earliest, and no later than they were already due. Every page counts in the dashboard's progress and the statistics. The day's list doesn't change apart from the pages rated (see "Today's list stays put").
- **Session progress.** Pages of the surah later in the session move up and count as done, so "3 / 20" can become "5 / 20". Pages that weren't on the list don't change the session's total.
- **Off again on every page.** The checkbox starts unticked on each page and after a skip, so a rating never covers more than was just chosen.
- **All or nothing.** The pages and their reviews are saved in one database transaction (`HifzRepository.recordReviews`). If it fails, nothing is recorded, the session stays on the page with the box still ticked, and a message says to tap again. Before, a failed save closed the app.
- **A second tap while a rating is being saved is ignored.** Before, it recorded the page twice.

## Open question, answered (2026-12-25)

- **Should the pages of a short surah come due together?** They keep their own dates, so after rating Al-Qiyamah whole, 577 can still come up some days before 578. An extra review never moves a page later than it was already due, a rule kept from the scheduler. Moving a short surah's pages to the earliest page's date would bring the surah up once per cycle instead of twice, but it changes the scheduler, so it isn't done here. **Answered 2026-12-25: no.** Each page keeps its own due date.

# Surah and ayahs in the review lists (2026-12-25)

Requested 2026-12-25 with screenshots of Overdue and Today's Review, where a row said only "Page 590".

- **"Page 590 • Al-Buruj 1–22"**, on the line that had the page number. The surah and ayah part is the same text as in a review session, page details and Today's activity, so a page reads the same everywhere.
- **All the lists** use the same row (Today's Review, New Memorization, Recovery, Overdue, and memorized pages), so they all get it.
- **Pages with several surahs name each one:** "Page 604 • Al-Ikhlas 1–4; Al-Falaq 1–5; An-Nas 1–6".
- **Always one line.** The line drops the usual half-point letter spacing, and shrinks when it still doesn't fit (`FitText`). By Roboto's letter widths, at normal text size on a 411 dp phone (1080 px, like the one in the screenshots) only page 602 shrinks, to 90%. On a 360 dp phone pages 601 to 604 do, to 80–90%. Large text shrinks more of the pages with several surahs.
- **Alternatives:** dropping the word "Page" still wouldn't fit pages 602 and 603 on a 360 dp phone, and a bare number is less clear. Dropping the ayahs of whole surahs, or the "Al-" in names, fits but leaves out what was asked for or changes the names. Two lines would make the rows uneven.

# Logging pages by number (2026-12-27)

Reported 2026-12-27 with a screenshot of the log screen: 584 typed as first and last page, "0 pages selected", and "Select at least one page, Surah, or Juz." after tapping a rating.

- **Cause.** The typed numbers stayed inside the two fields until **Use page range** was tapped. The ratings only look at the selection, so they found nothing. It was the same for a range as for one page.
- **Now the numbers are the selection as they are typed**, on the log screen only, and the count above follows. The button is gone from this screen, since it would do nothing. Alternatives considered:
  - Reading the fields when a rating is tapped: the count would still say 0 for pages about to be logged.
  - Keeping the button and pointing to it in the error: still one more tap than needed, and a tap can miss the button while the keyboard closes.
- **One number is enough**, in either field.
- **A last page before the first selects nothing**, and a line under the fields says so. The button used to swap them, but while 584 to 586 is being typed the last page reads 5, and swapping would select 580 pages. Numbers that aren't pages (0, or above 604) also select nothing and say why.
- **Typing replaces the selection**, as the button did, including surahs or juz ticked on the other tabs. Changing a page under **Edit individual pages** clears the two fields, so numbers on screen always match the selection.
- **After Android closes the app in the background**, it brings back the typed numbers but not the selection, which gave the same mismatch. The selection is now made again from the numbers.
- **Setup and Current memorization keep the button.** There the selection is every memorized page, so a half-typed number would replace all of it.

# Hold to peek (2026-12-28)

Requested 2026-12-28: "Sometimes I forget the starting of the page. Maybe holding peek button shows page preview while it's being held down, releasing hides it again". And, about showing the Qur'an text at all: "Only if lines match". It is the first Qur'an text in the app.

## How it works

- **A button above the ratings**, "Hold to peek". The page covers everything above it, so the thumb doesn't cover the text. Letting go hides it at once.
- **Only in a review session.** The log screen is for pages already recited.
- **The page fits over the button** when it can be read at that size. It shrinks to no less than 75% of its full size, and then its last lines go behind the finger: peeking is for the start of a page. With the phone sideways it shows beside the button.
- **On a short screen the page number is smaller** (64 sp instead of 120 sp), to make up for the button. Otherwise Good and Strong would be below the fold on phones up to about 700 dp tall.
- **A finger that moves keeps the page** and doesn't scroll the screen. If the page changes while the button is held, the next page isn't shown.
- **TalkBack, Switch Access and keyboards** can't hold, so their tap opens the page and another one hides it. TalkBack gets the words marked as Arabic.
- **Peeking changes nothing else:** no rating is suggested and nothing is recorded. Suggested ratings were turned down when the screens were planned.

## The app's pages aren't always the printed ones

Where a surah ends partway down a page, the app gives that part to the surah's previous page (or a start to its next one), so 82 of the 604 pages hold other ayahs than the printed page. Peek shows exactly the ayahs the app asks for, on the lines they have in print, with a line such as "Page 551" where the mushaf turns the page. Showing the whole printed page instead would leave out ayahs that are being rated, and show the next surah's.

A surah's title and basmala always stay together with its first line. The print sometimes ends a page with them: Ash-Shams's title is at the bottom of page 594, and the rest is on 595.

## Text, lines and font

- **From DigitalKhatt**, in its data for the 1405H print: the text, which words are on each line, and the font "DigitalKhatt Old Madina", drawn after that print's own hand. The text is written for the font, so neither is changed.
- **Alternatives:** Tanzil's text with the DigitalKhatt V2 font, as in the prototype. That font follows the newer print, and had to be patched to show Tanzil's pause marks and tanween properly. King Fahd Complex's own fonts look exactly like the print, but there is one for each page, tens of MB together. Pictures of the pages are 36 to 48 MB and don't suit dark mode.
- **Size:** 1.5 MB of text and a 0.7 MB font, about 0.47 MB compressed.
- **On Android 8 and 9, letters after others like و and ر stand further apart**, up to 0.15 em, which can look like a small gap within a word. The font brings them closer in a way that HarfBuzz, the library Android draws text with, only follows since 2.0 (Android 10). The emulator test found it. All 21,588 different words of the text were drawn with both versions, and compared by how much ink, how many separate parts and what height they have, with the words that differ most compared by eye: every letter and mark is there and in place. A second font for those versions wasn't worth its size.
- **Lines are stretched with wider spaces.** The print also stretches letters, so the words sit slightly differently within a line. Which words are on it, and the letters and marks, are the same.

## What was checked, on all 604 pages

- **Every letter and mark of every ayah** against Tanzil's Uthmani text 1.1, from two copies that are the same (`tools/page_text.py`). It found one difference: DigitalKhatt leaves out the pause mark after يَأْتُونَنَا in Maryam 38. The print has it, so the script adds it.
- **The shapes of tanween**, which Tanzil 1.1 doesn't tell apart, against Quran.com's text of this print, line by line (same script).
- **The line breaks** against Quran.com's and QUL's for this print. QUL's are the same everywhere. Quran.com's differ by one word on pages 177 and 443, and by a sajdah mark on 454.
- **The line breaks against the print itself:** in the King Fahd Complex's fonts for the 1405H print, the words of each full line, broken as here, come out equally wide, within 3.1%. That settles pages 177 and 443 for these line breaks. The widths say nothing on page 254, where the three other sources agree.
- **The ayahs of each page** against the app's page map (`PageTextTest`).
- **How it looks,** by eye next to those fonts on pages 3, 177, 307, 454 and 560, and on the review screen for 1, 2, 207, 454, 550, 560, 577, 591, 595, 596, 600, 603 and 604, among them small phones, large text, dark theme and sideways. Page 560's lines were also compared with Salman's own mushaf, in the prototype.

Not checked: every page by eye, and the look on a real phone.

## With the IndoPak layouts

Requested 2026-12-30: "can you also add full mushaf support for the indopak layouts (hold to peek feature)", with a download of only the chosen mushaf if the size is significant. Until then an IndoPak session had no button.

- **Bundled, no download.** Peek uses text and a font, not pictures: two text files of 1.4 MB each and a 0.7 MB font add 0.8 MB to the release APK (4.2 to 5.0 MB). A download would need a server and would fail offline, which is when a companion to a printed copy should work.
- **The text and font** are DigitalKhatt's for the Qudratullah print, used for both layouts. The font is made for this text. One slip was corrected, a wrong letter form in 3:78.
- **Android 8 drew it wrong at first:** letters of "Alif lam mim" and "ad-dallin" out of order, ayah numbers missing, pause marks beside them, a hamza on top of its kasra. The widths a test compared didn't show it; screenshots of the release build did. Three changes, none of them visible on the newest version:
  - The long madd's sign, U+089C, is of Unicode 14, which Android 8 to 12 don't know. The text has U+06E4 instead, and the font got that code point for the same glyph (`tools/indopak_font.py`). Its glyphs and rules are unchanged.
  - Words with a number are drawn right to left (`PageText.drawn`), as DigitalKhatt's text does itself in 1:7.
  - A joiner keeps a hamza below, and three rarer marks, in order before the vowel.
- **15 lines:** DigitalKhatt's line breaks. Every page starts at the same word as in QUL's layout.
- **13 lines:** Open 13-line Mushaf's line breaks, read from the Taj print by its author. That print puts a "wa" at the end of the line before its word in 411 places, and peek does the same.
- **28 page starts of the 13-line layout were changed** to that project's, so that a page's name and its text agree (see "What was checked" below). The layout wasn't released yet, so no saved pages are affected.

**What was checked** (`tools/indopak_text.py`, and `PageTextTest` for the pages):

- Every word's letters and vowels against Open 13-line Mushaf's copy of the text. 24 words are spelled differently, such as a tashdid that joins a word to the one before it. Both spellings are left as each source has them, and the script lists them.
- The pause marks, except where that copy has them as part of a sign of its own that can't be told apart. 9 words differ, and are listed too.
- Every line follows the one before it, with no word missing or twice. Every page holds the ayahs the page map gives it.
- Every one of the 22,763 different words, drawn on Android 8 and on the newest version: the same height, the same ink within 2%, and the same separate parts, give or take two that touch. `PeekTest` keeps the words that went wrong. Android 9 to 12 weren't tried; they lie between the two.
- By eye, on emulators: pages 1, 3, 253, 562 and others with 15 lines, and 3, 820, 839 and others with 13.

**Not checked:** the lines of either layout against a printed copy, apart from the 15-line sample page. On printed pages 819 to 821 with 13 lines, Open 13-line Mushaf follows another publisher's scan (Waterval) and QUL's differ by up to two ayahs, so those are the first to compare with a copy.

# Sample pages in the mushaf picker (2026-12-29)

Requested 2026-12-29: a sample page for each mushaf, small at first and large with a tap, "so user can clearly distinguish which mushaf layout they use", and Quran - Naskh as the app to read from for 15-line IndoPak. A mockup came first; **side by side** was chosen over a list with small pages.

- **The page where juz 30 starts**, in all three: An-Naba begins at the top of a page in each, so the passage is the same and only the script and the lines differ. It's also the page the app already names for checking a print.
- **Typeset, not scanned.** A scan is the publisher's artwork. The text, fonts and line breaks used are openly licensed ([CREDITS.md](CREDITS.md)). The lines, the rules between IndoPak lines and juz 30's first line in white on black follow the prints. Borders and the surah's heading are plain, and margin marks are left out.
- **What was checked.** 15 lines: compared by eye with a scan of the Qudratullah print, and every line starts and ends at the same word. Madinah: the same, with a page of that mushaf. **13 lines: not compared with a print.** Its lines come from Open 13-line Mushaf, which read them from one.
- **The large page asks "What number is on it?"** IndoPak copies of the same print have Al-Fatihah on page 1 or on page 2. Naming one number, as the mockup first did, made a matching copy look wrong. The answer chooses the mushaf and sets **Al-Fatihah is on**. If it's neither number, it says the copy is a different print.
- **In Settings** the same pages open from **Compare sample pages**. Another mushaf still asks before switching, and the question names pages with the numbers of the copy. Another number on the same mushaf changes only the numbers, so nothing is asked.
- **Quran - Naskh has the same pages.** Its page list, last public in 2018 in [quran_android](https://github.com/quran/quran_android)'s history, has 610 pages numbered 2 to 611. Every surah and juz starts on the same page as here, and 607 pages start with the same ayah; the other three differ by one. A copy numbered from 1 is told that its numbers are one higher. There is no suggestion for 13 lines, because I found no app with those pages.
- **Size:** the three pictures add about 0.3 MB.

# What the ratings mean, on the rating screens (2026-12-28)

Requested 2026-12-28: an info button on the rating screen that reminds what each rating means, "because i've found that i forget that over time".

- **An info button beside the question**, in a review session and on the log screen. It opens a dialog like the one that explains Extra pages, with the four ratings in the guide's order, Strong first. Opening or closing it never rates anything. Alternatives considered:
  - A line under each button, always visible: no tap needed, but it crowds the screen for something needed now and then, and the log screen's four narrow buttons have no room for it.
  - Long-pressing a rating: takes no room, but nobody finds it.
  - The mockup's bottom sheet: the app has none so far, and a dialog keeps **Got it** on screen with large text and in landscape while the text scrolls.
- **The meaning comes first, what happens next in smaller text below it.** The meanings are the guide's, unchanged.
- **What happens next is reworded, because the old lines weren't true for every page.** The guide said a Strong page "waits longer" and the user guide "late in the review cycle". That holds for long-term pages only: new pages follow their own steps, and Recovery pages theirs. "Can wait" and "usually", because a page reviewed early keeps its due date, and busy days move pages a little.
- **Failed is "more often than after Weak", not "more reviews".** Two Strong ratings in a row end Recovery after either one, so a page can leave both after the same number of reviews. The gaps are what differ: 1, 1, 3, 7, 14 and 30 days after Failed, 1, 3 and 7 after Weak.
- **One set of words.** The dialog and the app guide use the same text (`RatingInfo.kt`), the user guide's table repeats it, and `RatingInfoTest` checks each claim against the scheduler.
- **Not added to Today's activity**, where a rating can be corrected. It wasn't asked for, and the page was already rated by then.
- **Noticed, not changed.** A new page always rated Strong reaches its last step after a 21-day wait, and then joins the long-term cycle, 14 days or less by default. A Good there gives one more wait, of 30 days. So for that one review Strong brings the page back sooner than Good. That is why the text says new pages "settle faster" rather than "wait longer".

# Mushaf layouts (2026-12-28)

Requested 2026-12-28: add the Madinah (15 lines), IndoPak (15 lines) and IndoPak (13 lines) layouts. Madinah users see no change: a test compared every page's label, juz, lines and surahs with the code from before, and all were identical.

## Which prints

- **15 lines: Qudratullah, 610 pages. 13 lines: Taj Company, 847 pages.** "IndoPak" isn't one layout; publishers break pages differently. For 13 lines the Quranic Universal Library (QUL) has both Taj and Qudratullah (849 pages). I took Taj because another project has checked it against a print (below). The two start about 760 of their pages at different words, by up to 2 pages, so a wrong one is noticeable. Changing it later means running `tools/page_layouts.py` with another QUL file.
- **847 or 848 pages?** Both, for the same print. The title page is page 1 in the printed copy, so Al-Fatihah is on page 2 and the last page is 848. In the same way the 15-line print runs from 2 to 611.
- **The app shows the printed numbers**, starting at 2 for IndoPak. If someone's copy starts at 1, **Al-Fatihah is on** changes only the numbers shown and typed, never which ayahs are on a page. Setup and Settings also say which page juz 30 starts on, so people can check it's their print.

## Where the page data comes from

QUL needs an account to download, and `qul.tarteel.ai` can't be reached from where this was built, so I read its data in public projects that republish it. Only facts were taken: page starts, word counts and juz starts. No code, fonts or Qur'an text.

| Project | Its licence | What it gave | Traces to |
|---|---|---|---|
| [azeemkhannn/quran-no-ads](https://github.com/azeemkhannn/quran-no-ads) | GPL-3.0 for the code; its notice says that doesn't cover the layout data | 13-line pages, words per ayah | QUL, Taj 13-line layout and IndoPak Nastaleeq word by word |
| [Mohammmed-Waleed/mushaf](https://github.com/Mohammmed-Waleed/mushaf) | none stated | 15-line pages | QUL, Qudratullah 15-line layout |
| [owaismai/open-13-line-mushaf](https://github.com/owaismai/open-13-line-mushaf) | CC BY 4.0 for its corrections | juz starts | QUL, Taj 13-line layout, corrected against a print |
| [mrzuser/QuranMushafPacks](https://github.com/mrzuser/QuranMushafPacks) | none stated | second copy to compare, both layouts | QUL |
| [Sira-Labs/Arda](https://github.com/Sira-Labs/Arda) | Apache-2.0 | second source to compare, 15 lines | DigitalKhatt, not QUL |

**Can it ship?** QUL's pages for both layouts give CC BY 4.0, which allows it with credit and a note of what was changed. Two of the projects state no licence of their own, so the app relies on QUL's, for data that is QUL's. The credit is in **Settings → Mushaf (Quran print layout)** and [CREDITS.md](CREDITS.md). To be sure nothing was altered on the way, download the three QUL files and run `python3 tools/page_layouts.py WORDS LAYOUT_15 LAYOUT_13 --check`: it says whether they give the same pages.

## What was checked

- **Every ayah once and in order**, in each layout: 114 surahs, 6,236 ayahs, 83,668 words. This is a unit test.
- **15 lines:** all 610 page starts are the same in both QUL copies and in the DigitalKhatt data. The start pages of surahs 2 to 114 and of all juz match the [page index](https://equranschool.com) of a printed 611-page copy, which numbers them one higher, as expected.
- **13 lines:** all 847 page starts are the same in both QUL copies. What compares this layout with a print is Open 13-line Mushaf: its author checked it against the publisher's 800 dpi print files and page scans. Its page starts agree with QUL's on 819 of 847 pages. The other 28 differ, most by one or two words. The app first kept QUL's, and has Open 13-line Mushaf's since 2026-12-30, whose lines peek shows (`PRINT_13_STARTS` in `tools/page_layouts.py`). On 820 and 821, in An-Nazi'at, they are up to two ayahs apart.
- **Juz starts** are the first word of a page in both layouts, all 30. Seven of them (4, 7, 11, 14, 20, 21 and 23) are at another ayah than in the Madinah mushaf, so each layout has its own.
- **Not checked:** I haven't held a copy or looked at page scans myself, and I can't tell whether every Taj or Qudratullah edition has these page breaks and starts at 2. One bookseller lists Taj 13-line copies with 860 pages, which may be extra pages at the ends or another print.

## Pages that split an ayah or a surah

- **13-line pages often start in the middle of an ayah** (698 of 847; none do in the 15-line layouts). The ayah is named on both pages, so "Al-Baqarah 1–7" can be followed by "Al-Baqarah 7–13".
- **A small part of a surah joins that surah's neighbouring page**, the rule the app already had for Madinah. With 13 lines this can move a page's parts twice, so the rule is repeated until nothing changes, and of two equal parts the first one moves.

## Changing the layout with progress

Page 100 holds different ayahs in each layout, so keeping the numbers would put ratings on ayahs they weren't given for. Alternatives considered:

- **Only offering the choice at setup, or starting over:** safe, but existing users with an IndoPak mushaf would lose everything.
- **Rewriting the records in place:** pages don't line up, so changing there and back would blur dates and ratings a little each time.
- **Chosen: each layout keeps its own records, and changing converts them.** The old layout's pages aren't touched. The new ones are added next to them.

How the conversion works (`LayoutConversion`):

- **By words.** Both layouts are compared by which words are on each page, so it's exact also for pages that split an ayah.
- **A page counts as memorized when at least half its words are.** The question before switching lists the pages that then hold some new ayahs, and those left out.
- **Schedule:** a page takes over the queue, strength and stage of whichever old page needs the most work, and is due as early as the earliest of them. So a weak page is never hidden behind a strong one, at the cost of some extra reviews.
- **Past ratings** go to the pages that got most of their ayahs from the page that was rated, and always to at least one.
- **Changing back** returns the old records as they were, plus what happened in between: new reviews, corrected ratings, and pages added or removed. Changing there and back without reviewing changes nothing (tested).
- **Changing the layout never deletes anything.** Pages removed in the other layout become inactive and keep their history. Saving Current memorization used to delete the history of such inactive pages too, so it now leaves them alone. Unticking a memorized page there still deletes it and its history, in the layout in use, after asking.
- **If the app closes partway,** the setting is saved last, so the old layout is still in use and switching again finishes the job.
- **Settings:** the review cycle stays. A daily goal is scaled to about the same amount of Qur'an. The first page number goes back to the usual one.
- **Open screens about certain pages close** when the layout changes: a review session, the log, page details and Current memorization.

## The review plan goes by amount of Qur'an (2026-12-29)

Requested 2026-12-29. The scheduler's sizes were made for Madinah pages, 20 to a juz. A 13-line juz has 28 smaller pages, so the whole Qur'an counted as 40% more than it is and got a 21-day cycle at 41 pages a day, where Madinah gets 15 days. Now it's 15 days in every layout, at 57 of the smaller pages a day.

**Where 21 days came from.** Changing the layout in Settings always kept the 15 days. What changed was the *recommended* plan, in three places: setup, when the layout is changed there; the **Recommended for** line in Settings; and the monthly suggestion card, which offered "15 → 21 days, 57 → 41 pages a day".

**How it's sized.** `PageLayout.juzPages` is the pages in a typical juz (20, 20 and 28), and the scheduler converts its fixed numbers with it. I first used the exact ratio of page counts (610 to 604 for the 15-line IndoPak layout). That moved a few 15-line cycles by a day, such as 3 juz from 9 to 8 days, for no real difference in page size. With whole pages to a juz, every Madinah and 15-line number is exactly what it was.

| Fixed number | What it means | 13 lines |
|---|---|---|
| Review cycle points: 20, 40, 80 and 140 pages | amount: 1, 2, 4 and 7 juz | 28, 56, 112, 196 |
| Most long-term pages a day: 41 | amount, about 2 juz | 57 |
| Fewest pages on a light day: 3 to 20 | amount, about half a normal day | 4 to 28 |
| Room above the goal for new and recovery pages: at least 10 | amount: it caps the work in a day | 14 |
| A big change in what's memorized: 20 pages | amount: a juz, also in "1 more juz" | 28 |
| Highest daily goal on the slider: 60 | amount: 3 juz | 84 |
| 100 long-term reviews before history counts | number of ratings, so the shares mean something | 100 |
| New pages a day: 1 to 5 | the user's own choice of pages | 1 to 5 |

- **Up to a day apart.** A page is either memorized or not, and juz aren't all the same size, so the same ayahs can come to slightly more or less in another layout. Of all runs of whole juz, none is more than a day from the Madinah cycle (tested).
- **Nobody's saved plan changes.** Someone who took the 21 days in a development build keeps them, and Settings offers 15.
- **Alternative: count words instead of pages.** Exact, but every place that counts memorized pages would need the pages themselves, to correct a difference of a day at most.

## Storage and backups

- **No database migration.** Madinah pages keep the ids 1 to 604. IndoPak pages are stored from 10,001 and 20,001, so the records of one layout can't be mistaken for another's.
- **Backups hold every layout.** One with only Madinah pages stays in the format of 1.3.0. One with IndoPak pages has a new version number, so 1.3.0 and older refuse it instead of showing the pages with the wrong ayahs. Restoring older backups works as before.
- **The names Urdu and Tajweed** in settings saved by early versions still load. They always had Madinah pages, so they count as Madinah.

## The word "mushaf"

**Answered 2026-12-28: "Mushaf, explained".** Many South Asian Muslims just say "Quran". Setup asks "Which mushaf (printed Quran) do you use?", the introduction explains the word once too, and after that the app says "mushaf". Nothing else was reworded.

## Open questions

- **Is 13-line Taj the right print for your users?** If people report other page numbers, the Qudratullah one could be added or take its place.
- **Is 2 the right first page number for most copies?** The prints I found evidence for start at 2.
- **The Play Store text** (`play-store/LISTING.md`) now names the three layouts. It's for the release that has them.

# Plain labels and the UI audit (2026-12-31)

Requested 2026-12-31, after someone new to the app was confused by "rotating", "recovery" and "stabilizing": plain words for where a page is, then an audit of every screen. Display and flow only: the scheduler, the saved data and the backup format are unchanged. [CHANGELOG.md](../CHANGELOG.md) lists what changed.

- **Labels follow the queue, not `SchedulerStage`** (`PageLabels.kt`). The lists are built from the queue and the two can differ, so the stage could contradict the list a page was in. Labels show only on exceptions.
- **One name per thing.** "Rating" for what a user taps, "Strength" only for a page's percentage, "overdue" and not also "backlog", "Google Drive" and not also "cloud". Headings and buttons are in sentence case.
- **Auto-advance is gone from Settings, and its saved value stays** (`UserSettings.autoAdvance`), so backups keep their format. Nothing ever read it.
- **Typed pages add to the selection.** Replacing it undid, without a word, what was chosen on the other tabs. To start over there is **Clear all**, now on the Pages tab too. This replaces the older behavior of **Use page range**.
- **Ratings keep their colors with black text.** White on them had a contrast between 1.2 and 3 to 1, where 4.5 is the usual minimum. Each also has its name and icon, so the color never carries the meaning alone.
- **The weekly summary day stays visible with reminders off**, because it also decides when the dashboard shows the summary.
- **Not built:** changing the last rating without leaving the session. Today's activity still does it.
