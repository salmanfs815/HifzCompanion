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
