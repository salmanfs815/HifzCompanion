# Roadmap

Ideas being considered for future versions. Nothing here is committed or scheduled.

## Suggest the next page to memorize

Show the page to memorize next, based on the direction the user is memorizing in, and let them mark it as memorized in one tap so it enters the new-page schedule.

Background: onboarding used to ask for a memorization order (front to back or back to front). It only picked one page to suggest at setup, and the scheduler skipped that page because it had no memorized date, so it never appeared anywhere. The setting was removed rather than left half-built. A proper version would:

- Ask for (or infer from the memorized pages) whether the user is going forward from Al-Fatihah or backward from An-Nas, and let them change it in Settings.
- Show the suggested page on the dashboard, and move on to the following page once it is marked memorized.
- Offer a quick "Mark as memorized" action on the suggestion, equivalent to logging it as newly memorized in the manual review screen.
- Handle gaps (non-contiguous memorized pages) and the ends of the mushaf sensibly.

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
