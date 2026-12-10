# Roadmap

Ideas being considered for future versions. Nothing here is committed or scheduled.

## Suggest the next page to memorize

Show the page to memorize next, based on the direction the user is memorizing in, and let them mark it as memorized in one tap so it enters the new-page schedule.

Background: onboarding used to ask for a memorization order (front to back or back to front). It only picked one page to suggest at setup, and the scheduler skipped that page because it had no memorized date, so it never appeared anywhere. The setting was removed rather than left half-built. A proper version would:

- Ask for (or infer from the memorized pages) whether the user is going forward from Al-Fatihah or backward from An-Nas, and let them change it in Settings.
- Show the suggested page on the dashboard, and move on to the following page once it is marked memorized.
- Offer a quick "Mark as memorized" action on the suggestion, equivalent to logging it as newly memorized in the manual review screen.
- Handle gaps (non-contiguous memorized pages) and the ends of the mushaf sensibly.

## Better weekly summary

The weekly summary notification is a single line (average reviews per day and current streak). Make it more useful, and show it in the app too:

- Show the summary as a card on the dashboard on the weekly summary day, so it can be read without the notification.
- Include the change in health status since last week's summary (for example the health score and the Strong / Weak / Failed proportions, with up or down arrows). This needs each week's summary saved so there is something to compare against.
- Consider adding pages reviewed this week against last week, pages newly memorized, and pages that moved into or out of recovery.
- Have the notification open the summary card rather than just the app.

## Back up at a set time of day

Let the user choose when the automatic daily backup runs (for example, overnight while the phone is charging), instead of roughly every 24 hours from whenever it was first turned on.

Background: `BackupWorker.schedule()` sets up a repeating background job with a 1-day interval and no start delay, so the first backup runs soon after the switch is turned on and later ones drift around that time. Because the job is kept rather than replaced when scheduled again, the only way to move it today is to turn the switch off and back on. A proper version would:

- Add a backup time setting under the automatic backup switch, with a sensible default such as 2 AM.
- Set the job's start delay to the next occurrence of that time, as `NotificationScheduler` already does for reminders, and replace the existing job when the time changes.
- Possibly require charging as well as an unmetered network for overnight runs, and explain in Settings that Android may still run the backup somewhat later than the chosen time.

## Tell the user when backups keep failing

Make failed automatic backups visible. Today they fail silently: after the first attempt and 3 retries the day's run gives up, the job tries again the next day, and only successful backups are recorded. A backup that needs the user to sign in to Google Drive again will fail every day until they notice the last backup date getting old.

Options, not yet decided (could do one or both):

- **Note in Settings:** record the time and reason of the last failed attempt, and show "Last backup failed" with the reason (and a "Sign in again" or "Back up now" action) next to the last successful backup time.
- **Notification after repeated failures:** keep a count of consecutive failed days, reset on success, and post a notification once it reaches a threshold (for example 3 days), or right away when the failure needs the user to sign in again. Tapping it would open the backup section of Settings.

## Audit the scheduling engine and its default settings

Check that the scheduler spreads reviews evenly over time with the default settings. After several days of Strong ratings, nothing may be due for about two weeks, so every page offered is "Extra" (pulled forward early).

Likely causes to check in `HifzScheduler`:

- A Strong rating on a long-term page schedules it `rotationDays * 2` days out (28 days by default) and Good schedules it `rotationDays` days out (14 days), whatever its history. A run of Strong days moves a large block of pages to the same dates a month away, which leaves a gap before then.
- The daily queue takes due long-term pages up to the full capacity (`dailyCapacity` × `maximumOverloadPercent`, 30 pages by default), not just the target of `max(minimumPages, memorizedPages / rotationDays)`. Catching up or reviewing a full queue therefore uses up the next days' pages early.
- Pulled-forward "Extra" pages are rescheduled from today like any other review, so reviewing them early pushes them further out and adds to the gap instead of filling it.
- How the defaults (`dailyCapacity` 20, `minimumPages` 10, `rotationDays` 14, overload 150%, the new, weak and failed step lists) behave together for small and large memorized totals.

Settings should mean what they say. "Rotation days" is described as the number of days in which the app cycles through the memorized pages, so every long-term page should come up at least once in that many days, however well it went last time. Scheduling a Strong page `rotationDays * 2` days out breaks that promise and needs fixing as part of the audit. A Strong rating could instead move a page later within the rotation, but never past it. Check every other setting the same way: its label and description in Settings should match what the scheduler actually does.

A proper audit would:

- Simulate several months of reviews for typical users (a few juz, half the Quran, the whole Quran) with mostly-Strong, mixed and occasionally-missed ratings, and chart pages due per day.
- Decide whether long-term intervals should be spread (for example with jitter or by balancing against how many pages are already due on each day), capped to the daily target, or based on the page's strength.
- Decide how early reviews of "Extra" pages should be scheduled, and whether the dashboard should explain why the queue is empty.
- Adjust the defaults if needed, and add scheduler tests for the cases found.

## Suggest scheduler settings from review history

Use the user's own review history to suggest better values for the scheduler settings, rather than leaving them to guess numbers in Settings.

Ideas for what to suggest:

- **Daily capacity and minimum pages:** from how many pages the user actually reviews on a typical day, and how often they stop with pages still due.
- **Rotation days:** longer if long-term pages are almost always rated Strong, shorter if they are often Weak or Failed.
- **New, weak and failed step lists:** from how pages rated at each step do at their next review (for example, add a step if many pages fail just after leaving the new schedule).

A proper version would:

- Only suggest once there is enough history (for example, a few weeks of reviews), and say what each suggestion is based on.
- Show the suggestion in Settings or as an occasional card, and let the user accept it, dismiss it or keep their own values. Never change settings without asking.
- Depend on the scheduling audit above, so that suggestions are based on a scheduler that behaves well.
