# Roadmap

Ideas being considered for future versions. Nothing here is scheduled for a release yet.

Suggested order (agreed 2026-12-10):

1. Fix the scheduling engine, together with setting scheduler settings from how much is memorized.
2. The two backup items together, since both change `BackupWorker`.
3. Simplify onboarding, together with suggesting the next page to memorize, since both change onboarding.
4. Better weekly summary.
5. Suggest scheduler settings from review history, which depends on 1.

Items 1–4 are built on the `roadmap/overnight-2026-12-11` branch, with the decisions made along the way and open questions in [overnight-decisions.md](overnight-decisions.md). Item 5 has design notes in [review-history-suggestions.md](review-history-suggestions.md).

## Fix the scheduling engine

**Problem.** With the default settings the scheduler doesn't spread reviews evenly. After several days of Strong ratings nothing is due for weeks, so every page offered is "Extra" (pulled forward early), and then a large batch comes due at once. Settings also don't mean what they say: "Rotation days" promises that every long-term page comes up at least once in that many days, but a Strong rating schedules a page `rotationDays * 2` days out (28 by default).

**Simulation of the current scheduler.** `gradlew :scheduler:simulateScheduler` drives `HifzScheduler` the way the app does for 180 days, for 2, 15 and 30 juz with mostly-Strong ratings, mixed ratings and 15% missed days, and writes daily counts to `scheduler/build/simulation` (one CSV per scenario plus `summary.md`). With default settings:

- Onboarding makes every page due on day 1. Clearing that backlog takes 11 days for 15 juz and 25 days for 30 juz, and those pages then come back together in waves about every 28 days.
- 15 juz, mostly Strong: days 12–33 are almost entirely "Extra" pages, followed by 23–28 due pages a day for five days. This is the reported empty-queue problem.
- For 15 and 30 juz, 69–89% of long-term reviews come more than 14 days after the previous one (median 28 days, longest 53).
- 30 juz with mixed ratings never catches up: about 300 pages stay overdue, because a 14-day rotation needs 43 pages a day and the daily maximum is 30 (capacity 20 × 150%).
- 2 juz: the 10-page daily minimum brings every page up about every 5 days, so nothing is ever due and every page is labelled "Extra".

**Decided changes.**

- **Never past the rotation.** Every long-term page comes up at least once every `rotationDays` days, whatever its last rating.
- **Balance the load.** A Strong or Good long-term review goes on the least busy day in a window that ends at `rotationDays`: Strong in roughly the second half of the rotation, Good slightly earlier. `scheduleNext` will need the number of pages already due on each upcoming day, which it doesn't see today.
- **Cap the daily queue at the target.** Long-term pages per day stop at the target (`max(minimumPages, memorized / rotationDays)`), not the full capacity. Overdue pages beyond the target move to the next day, most overdue first.
- **Spread newly added pages.** Pages selected at onboarding, or added later in the memorization status screen, get first due dates spread across the rotation instead of all being due on day 1.
- **Early reviews don't push pages out.** Reviewing an "Extra" page early never schedules it later than it was already due.
- **Existing users.** On upgrade, run once over pages already scheduled past `rotationDays` (from the old `rotationDays * 2` rule) and spread them back inside the rotation.
- **Explain "Extra" once, then on request.** Days with nothing due should be rare after these changes, but can still happen (for example a small hifz just after a review round). The minimum pages are still offered, labelled "Extra". The first time Extra pages appear, show a short explanation: nothing is due today, these are pages reviewed ahead of time, and when the next page is actually due. After that, don't repeat it; tapping the "Extra" label shows the explanation again. Existing users see it once after upgrading, since the behavior changed.
- **Prove it with the simulation.** Rerun the same scenarios on the new scheduler and compare against the numbers above, and add scheduler tests for each case found.

## Set scheduler settings from how much is memorized

**Problem.** The scheduler settings have fixed defaults (daily capacity 20, minimum 10 pages, rotation 14 days, overload 150%) that only suit a middle-sized hifz. The simulation shows them failing at both ends: 30 juz can't be kept on a 14-day rotation with a daily maximum of 30, and 2 juz gets every page as "Extra" because of the 10-page minimum. There are also too many overlapping numbers in Settings ("daily capacity", "minimum pages", "rotation days", "maximum overload", three step lists), and none of them is the "daily goal" a user actually thinks in. Users shouldn't have to work out the right numbers themselves.

**Decided.**

- **Every value comes from how much is memorized.** At onboarding, and in every later suggestion, all scheduler values are calculated from the number of memorized pages, never taken from fixed defaults. That includes the rotation, the daily long-term load, the daily maximum and the minimum pages. The new, weak and failed step lists keep their standard values unless the simulation shows they should depend on size too.
- **Reference points.** Small hifz: rotation as short as 5–7 days and minimum pages as low as 3–5, so pages come up often without every page being "Extra". Middle: a 14-day rotation. Whole Quran: a 15-day rotation, about 40 long-term pages a day, and a daily maximum of about 60 pages (3 juz). These are points on a scale, not fixed values: the daily maximum, for example, is much lower for a small hifz.
- **Long-term load tops out at about 40 pages a day.** Above that, the rotation gets longer instead of the load getting heavier.
- **Room for new pages and recovery.** The daily maximum sits above the long-term load to leave room for new-page and recovery reviews. A page in the new schedule is reviewed on many of its first 30 days, so memorizing 1 page a day adds several reviews a day.
- **Simplify Settings.** Show only the settings a user understands and would want to change, and derive everything else. Likely just a review cycle (rotation days) and a daily goal, which are linked: daily goal ≈ memorized pages ÷ rotation days. Values that can be derived (daily maximum, minimum pages, overload) are not shown as settings. Settings that remain must say exactly what the scheduler does.
- **Hide the step lists, or remove them.** The new, weak and failed step lists are unintelligible to users. At minimum, hide them from Settings. Remove them as settings altogether if nothing needs them to be adjustable (backups and old settings that contain them must still restore).
- **Changing one setting suggests the others.** When the user changes a setting by hand, suggest matching values for the others, even if the memorized pages haven't changed. For example, with 30 juz memorized: raising the daily goal to 3 juz suggests a 10-day rotation, so there aren't many days of "Extra" pages; lowering it to 20 pages suggests a 20- to 30-day rotation.
- **Suggest updates when the memorized pages change significantly.** A significant change is a juz (20 pages) or 10% of the memorized total, whichever is larger, since the settings were last set or suggested. It can happen at once (a juz added in the memorization status screen) or gradually (pages memorized one at a time).
- **Also check monthly.** Once a month, recalculate the values and suggest them only if they differ from the current ones.
- **Always a suggestion.** Show what would change and why ("You've memorized 3 more juz since these were set"), and let the user accept or dismiss it. Never change settings without asking. After a dismissal, don't suggest the same values again until the memorized pages change significantly again.
- **Not asked at onboarding.** Onboarding sets these values without asking. The onboarding step that shows the inferred memorization settings (see "Suggest the next page to memorize") shows the resulting review plan in one line, for example "About 40 pages a day, all 30 juz every 15 days", labelled as based on the memorized pages. Changes are made later in Settings.

**Open questions, to settle with the simulation once the scheduler is fixed.**

- The formula between the reference points: exactly where the rotation, minimum pages and daily maximum sit for each size of hifz.
- The final list of settings shown, and whether the step lists can be removed rather than hidden.

## Simplify onboarding

**Problem.** Onboarding should ask only what the app can't work out and needs on day 1. Today it has three steps: connect Google Drive (with Restore and Skip), choose a mushaf, and select memorized pages. The mushaf step offers a single option, since only the Madinah layout is supported.

**Decided.**

- **Ask only what's needed to start.** Besides the Google Drive step, the memorized pages are the only question. Everything else is inferred from them (scheduler settings, memorization direction and unit) or left to Settings.
- **Keep the Google Drive step.** Connecting backups, restoring and skipping all stay on the first screen.
- **No mushaf question while there is one layout.** Drop the mushaf step and use Madinah. Keep the "No mushaf built in" note with the Quran for Android link, moved next to the memorized pages step. Bring the question back only if a second layout is added.
- **Review every remaining screen** (including the app guide pages) for questions or text that can be dropped or shortened.

## Suggest the next page to memorize

**Problem.** The app doesn't help with new memorization: users work out their next page themselves and log it in the manual review screen. Onboarding used to ask for a memorization order (front to back or back to front). It only picked one page to suggest at setup, and the scheduler skipped that page because it had no memorized date, so it never appeared anywhere. The setting was removed rather than left half-built.

**Decided.**

- **Onboarding infers, nothing to answer.** Add a step right after the user selects their memorized pages. It shows the inferred settings, the review plan (see "Set scheduler settings from how much is memorized") and the first suggested page, labelled as based on their memorized pages (for example "Based on what you've memorized: backward, surah by surah, 1 page a day"). Nothing on it has to be answered: the defaults should be good enough that people just tap Finish. Each inferred memorization setting can be tapped to change it there, and everything can be changed later in Settings.
- **Direction.** Forward from Al-Fatihah or backward from An-Nas. Infer backward if most memorized pages are in the second half of the mushaf (for example starting from Juz 'Amma), otherwise forward.
- **Memorize by surah, juz or page.** Most people memorize surah by surah or juz by juz, so add a "Memorize by" setting (Surah, Juz or Page). Infer Juz if the memorized pages are whole juz, otherwise Surah. Suggestions follow the chosen unit: "Surah Al-Mulk, page 563 (2 of 3)" rather than a bare page number.
- **Direction applies to units, not pages.** Going backward means the order of surahs or juz (An-Nas, then Al-Falaq, ...), but the pages within a surah or juz are still suggested front to back.
- **Fill gaps first.** Finish the surah or juz the user is partway through, then suggest the first unit in the chosen direction that isn't fully memorized, even if later units are already done. Once everything is memorized, say so instead of suggesting a page.
- **Shared pages.** Short surahs often share a page, and memorization is tracked per page. A page counts as part of a surah's work if that surah has lines on it (`QuranMetadata.surahLinesOnPage`), and the suggestion names every surah on the page. Juz boundaries come from `QuranMetadata.pagesForJuz`.
- **Pages per day.** Add a "pages to memorize per day" setting, default 1, the smallest practical amount even though many people memorize half a page a day. The dashboard suggests that many pages and moves on once they are marked memorized.
- **Nothing memorized yet.** If the user selects no pages at onboarding, default to backward from An-Nas, surah by surah, 1 page a day, so a beginner starts with the short surahs of Juz 'Amma.
- **Mark as memorized in one tap.** The suggestion has a "Mark as memorized" action that does the same as logging the page as newly memorized in the manual review screen, so it enters the new-page schedule. It shows a snackbar with Undo, since one tap is easy to make by accident.
- **Remove leftover fields.** Don't reuse `dailyTargetPages`: it is a leftover from a review-target step removed from onboarding in v1.0.0. Onboarding still sets it silently (`max(10, memorized / 14)`) but nothing reads it, so existing users have values of 10 or more. Remove it and `isAutoTarget`, checking that older backups containing them still restore.

## Better weekly summary

**Problem.** The weekly summary notification is a single line (average reviews per day and current streak), and it can't be seen in the app at all.

**Decided.**

- **Show it on the dashboard.** A summary card appears on the weekly summary day only, and disappears at the end of that day or earlier if dismissed, so it never shows a stale week. It is headed with the week it covers (for example "Week of 1–7 Dec").
- **Show the change since last week.** Include the health score and the Strong / Weak / Failed proportions with up or down arrows against the previous week. The first summary has nothing to compare against, so it shows no arrows.
- **Show the week's activity.** Pages reviewed this week against last week, pages newly memorized this week, and days with no reviews this week.
- **Keep it in Statistics.** After summary day, the latest summary stays viewable from the Statistics screen, with the same week heading.
- **Save each week.** Store each week's snapshot in a new Room table (`weekly_summary`, with a database migration). Compute it when the weekly alarm fires, so there is a week to compare against even if the app isn't opened that day.
- **Notification opens the card.** Tapping the notification opens the dashboard with the summary card, not just the app.
- **Not included.** Pages moving into or out of recovery; the Strong / Weak / Failed proportions already show this.

## Back up at a set time of day

**Problem.** `BackupWorker.schedule()` sets up a repeating background job with a 1-day interval and no start delay, so the first backup runs soon after the switch is turned on and later ones drift around that time. Because the job is kept rather than replaced when scheduled again, the only way to move it today is to turn the switch off and back on.

**Decided.**

- **Backup time setting.** Add a time setting under the automatic backup switch, default 2 AM.
- **Run at that time.** Set the job's start delay to the next occurrence of that time, as `NotificationScheduler` already does for reminders, and replace the existing job when the time changes.
- **Same conditions as today.** Keep the current constraints (any network connection, battery not low). Don't require charging: people who don't charge overnight would never get an automatic backup.
- **Set expectations.** Explain in Settings that Android may run the backup somewhat later than the chosen time.

## Tell the user when backups keep failing

**Problem.** Failed automatic backups are silent. After the first attempt and 3 retries the day's run gives up, the job tries again the next day, and only successful backups are recorded. A backup that needs the user to sign in to Google Drive again fails every day until they notice the last backup date getting old.

**Decided: do both of these.**

- **Note in Settings.** Record the time and reason of the last failed attempt, and show "Last backup failed" with the reason and a "Sign in again" or "Back up now" action next to the last successful backup time.
- **Notification.** Keep a count of consecutive failed days, reset on success, and post a notification when it reaches 3, or right away when the failure needs the user to sign in again. Tapping it opens the backup section of Settings.

## Suggest scheduler settings from review history

**Problem.** Defaults based on how much is memorized (see above) are a starting point, but they can't know how a particular user's reviews go. Their review history can.

Ideas for what to suggest:

- **Daily goal:** from how many pages the user actually reviews on a typical day, and how often they stop with pages still due.
- **Rotation days:** longer if long-term pages are almost always rated Strong, shorter if they are often Weak or Failed.
- Not the new, weak and failed step lists: they are hidden or removed (see "Set scheduler settings from how much is memorized"), so there is nothing to suggest.

**Decided.**

- **Enough history first.** Only suggest once there are at least 4 weeks of reviews, and say what each suggestion is based on.
- **Always a suggestion.** Show it the same way as the suggestions from the memorized amount, and let the user accept it, dismiss it or keep their own values. Never change settings without asking.
- **After the scheduler fix.** Design the details once the scheduling engine is fixed and the settings are set from the memorized amount, so suggestions are based on a scheduler that behaves well.

**Open questions.**

- How these suggestions and the ones from the memorized amount combine when both apply. Proposed in [review-history-suggestions.md](review-history-suggestions.md): one card with one set of values and up to two reasons.
