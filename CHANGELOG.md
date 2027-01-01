# Changelog

All notable user-facing changes are documented here.

## [Unreleased]

### Added

- **Start today's session** is also under the list of today's pages, since tapping a page there opens its details.
- Restoring from Google Drive in Settings asks first, because the backup replaces everything on the phone.
- Leaving **Current memorization** with unsaved changes asks first.

### Changed

- Plain words for where a page is in its schedule, in place of "rotating", "stabilizing", "weak" and "recovery". **Today's review** labels only the pages that need special attention, **New** or **Needs practice**. The other lists say when a page is due, such as "Due tomorrow" or "3 days overdue", and a page's details say **In regular review**, **Recently memorized** or **Needs practice**.
- On the dashboard, **New Memorization** is now **Recently memorized** and **Recovery** is now **Needs practice**. The app guide, the ratings info and Statistics use the same words. When pages come up hasn't changed.
- The **Recently memorized** card counts every page in its list, as **Needs practice** already did. Before, it counted only the ones in Today's review.
- **Setup:** the title says which step you're on, the phone's Back button goes back a step instead of closing the app, and the Google Drive step says what it is: an optional backup. The last step says that Android will ask about reminders.
- **Choosing pages:** typed page numbers are added to the selection with **Add these pages**. Before, they replaced everything selected on the other tabs. One number is enough for a single page, and a wrong one says why.
- **Dashboard:** a new user sees what to do first instead of zeros and a 100% health score. When the day's pages are done it says so, instead of showing a button that can't be tapped. Recently memorized and Overdue have icons of their own.
- **Empty lists** say whether that's good news and what would show up there.
- **Page details:** dates read "Dec 31, 2026", the next review says how far off it is, and Strength is explained.
- **Review history** and **Today's activity** mention how a review came about only when it was outside today's review.
- **Ratings** have black text on their colors, which is easier to read than white.
- **Statistics:** the health score comes first, with what it is made of. "Backlog" is **Overdue pages**, and the average out of 4 is a **Typical rating** in words.
- **Settings:** "Scheduler" is **Review plan**, the review orders are written out, the weekly summary day is picked from a list, the reminder times show only with reminders on, and the credits are together at the end. Automatic backup says when it still needs you to sign in.
- Times follow the phone's 12-hour or 24-hour clock.
- The guide is called **App guide**, and opens with the question mark on the dashboard.

### Removed

- **Auto-advance after rating** in Settings. It had no effect: a session always goes on to the next page.

### Fixed

- After a rating is corrected in **Today's activity**, the message gives the page's number in your mushaf. With an IndoPak layout it was a wrong, much higher number.
- Reminders say "1 page is ready", not "1 pages are ready".

## [1.4.0] - 2026-12-30

### Added

- **Hold to peek** in a review session, for when you forget how a page starts. Hold it to see the page with the lines of your mushaf, and let go to hide it. It works offline and with every layout: Madinah (1405H print), IndoPak 15 lines and IndoPak 13 lines.
- An info button beside the rating question, in a review session and on **Log memorization or review**, reminds you what Strong, Good, Weak and Failed mean and what each does to the page's next review.
- Two more mushaf layouts besides the Madinah one: **IndoPak, 15 lines** (610 pages, as printed by Qudratullah) and **IndoPak, 13 lines** (847 pages, as printed by Taj Company). Pages, page numbers, surahs and juz everywhere in the app follow the layout you choose.
- Setup asks which mushaf (printed Quran) you use, with a sample page of each to compare with your own. Tap one to see it large. IndoPak copies number their pages in two ways, so it asks which number is on that page in yours. You can change the mushaf later in **Settings → Mushaf (Quran print layout)**, which has the same sample pages.
- For the 15-line IndoPak layout, setup suggests a free app to read from: Quran - Naskh, which has the same pages.
- Changing the layout carries your memorized pages, their schedule and their past ratings over to the new pages. Your pages in the old layout are kept, and come back if you change back.
- The recommended review cycle, daily goal and daily limits go by how much of the Qur'an you've memorized, not by the number of pages. All 30 juz is a 15-day cycle in every layout: about 41 pages a day, or 57 of the smaller 13-line ones.

### Changed

- A backup made after choosing an IndoPak layout can only be restored by this version or newer.

### Fixed

- On **Log memorization or review**, the page numbers you type are selected as you type them. Before, they were ignored until you tapped **Use page range**, so tapping a rating said no page was selected. For a single page, one number is enough.
- Finishing setup saves all your memorized pages at once. Before, it could take several seconds with many pages, and closing the app in that time lost the pages not saved yet.
- Saving **Current memorization** also saves all the changes at once, so closing the app right after can't lose some of them.

## [1.3.0] - 2026-12-25

### Added

- In a review session, a page of a surah of 2 to 4 pages has a checkbox such as **Rate all of Al-Qiyamah**. Tick it before rating and every page of the surah gets the rating, including pages that weren't on today's list.

### Changed

- The lists behind the dashboard cards (Today's Review, New Memorization, Recovery and Overdue) show each page's surah and ayahs next to its number.

### Fixed

- Tapping a rating twice quickly no longer records the page twice, and a rating that can't be saved shows a message instead of closing the app.

## [1.2.1] - 2026-12-20

### Added

- **Select all** and **Clear all** on the Surahs and Juz tabs when choosing memorized pages, at setup and in Current memorization.

### Changed

- Saving Current memorization asks first when it would remove pages, since their review history is deleted too.

### Fixed

- Today's review list no longer changes while you review. Each page stays on it until you review it, and pages you log that weren't on the list come on top of the day's pages. Before, every page you logged counted against the day's goal and daily maximum, so a page on the list could move to the next day and sometimes come back later.
- While you were still memorizing new pages, days when you finished every review could be counted as days you stopped early, so the app suggested a longer and longer review cycle. Each day is now compared with the goal and daily maximum you had then.
- After upgrading from 1.1 or restoring its backup, suggestions from your review history wait until there are 4 weeks of reviews under the new daily limits. Before, finishing everything the old version offered could count as stopping early.

## [1.2.0] - 2026-12-17

### Added

- The dashboard suggests the next page to memorize, and **Mark as memorized** adds it in one tap, with Undo. Settings has the direction, unit (surah, juz or page) and pages per day.
- A weekly summary card on the dashboard on summary day: health score, Strong / Weak / Failed shares of the pages reviewed (each page counts once) with arrows against last week, pages reviewed and memorized, and days with no reviews. The latest week stays in Statistics, is included in Google Drive backups, and the weekly notification opens the card.
- Automatic backups run at a chosen time, 2 AM by default.
- Settings shows when the last automatic backup failed and why, with a button to sign in again or back up now. A notification follows after 3 failed days, or straight away when Google Drive needs signing in again.
- Suggested review settings when the memorized pages change a lot, and once a month. A higher daily goal chosen by hand isn't questioned.
- Settings always shows the recommended review cycle and daily goal when they differ from yours, with a button to use them.
- Suggested review settings from the last 4 weeks of reviews: a longer cycle when reviews keep coming late and the daily goal is usually missed, a shorter one when many pages come back Weak or Failed, and a higher goal when you regularly do more. Settings shows the last 4 weeks at a glance.
- An explanation of "Extra" pages the first time they appear, and when the label is tapped.

### Changed

- Long-term pages are now always scheduled within the review cycle, never twice as far out, and reviews are spread evenly instead of arriving in waves. Pages selected at setup are spread across the cycle instead of all being due on day 1.
- The review cycle, daily goal and daily limits are worked out from how much is memorized. Settings now shows just the review cycle and daily goal; daily capacity, minimum pages, overload, the step lists and the Strong reviews needed to leave recovery are gone.
- Setup no longer asks for the mushaf layout, and ends with a summary of the plan the app worked out, which can be changed there or later.
- The splash screen uses the logo's cream background instead of white, and the logo in setup and the guide is round.

### Fixed

- With large text on a small phone, titles, buttons and tabs no longer break in the middle of a word, and the page number in a review session stays on one line.
- With large text on a small phone, the dashboard now scrolls as a whole, so the queues are no longer squeezed into one line between the progress card and the buttons.
- Reminders now come back when the app is opened after being force-stopped (from Settings or by a phone's battery saver). Before, they could stop until the phone restarted or a reminder time was changed.

## [1.1.2] - 2026-12-09

### Added

- Settings offers to allow "Alarms & reminders" so reminders arrive on the minute.

### Fixed

- Reminders now arrive while the phone is asleep. Before, they could be held back until the app was next opened.
- The evening reminder now replaces the morning one, and the next morning's reminder replaces the evening one, instead of both staying in the notification shade.
- Reminders follow changes to the phone's time or time zone.
- The health score label on the Statistics screen no longer breaks in the middle of a word.
- A one-day streak now reads "1 day" instead of "1 days".

## [1.1.1] - 2026-12-04

### Added

- Onboarding explains that Hifz Companion has no mushaf built in, and suggests a printed 15-line Madinah mushaf or the Quran for Android app.

### Changed

- The app is now a much smaller download.

### Fixed

- The app icon no longer shows as a solid block when the phone's themed (color palette) icons are turned on.
- The splash screen logo now displays correctly, without a green grid behind it.
- When choosing surahs or juz, tapping anywhere on the row now ticks it, not just the checkbox.
- The "Strong" rating label no longer wraps onto two lines when logging memorization or a review.
- Changing a reminder's time now always takes effect. Before, a reminder that had already gone off kept its old time until the phone restarted or the app was updated.
- Reminders no longer arrive early, or drift later from day to day.
- The keyboard no longer covers the notes and rating buttons when logging memorization or a review.
- Status bar icons stay readable when the app's theme differs from the phone's.
- The Overdue list no longer shows a page you never memorized.
- Backup and restore messages in Settings now scroll into view.
- Rotating the phone, switching dark mode, or returning after Android closed the app in the background no longer sends you back to the dashboard or clears what you entered.
- Review sessions can be rated with the phone held sideways, and the Google Drive buttons in setup are no longer cut off.

### Removed

- The memorization order step in onboarding. It only chose which page to suggest first, and that suggestion was never shown.

## [1.1.0] - 2026-11-22

### Added

- An intro guide in onboarding and on the dashboard.
- Priority and page-number sorting for today's review.
- Tips on the Statistics screen explaining the health score.

### Changed

- The health score is now shown as proportions.
- Page boundaries now follow surah boundaries; in the manual log, a page shared by two surahs is credited to the surah with most of its lines.
- A surah that shares a page can now be unticked.
- Today's review scrolls back to the top after reordering.
- The minimum pages setting is now enforced.
- Mushaf selection is limited to the Madinah Mushaf.

## [1.0.1] - 2026-08-03

### Added

- Automated cross-installation backup and primary offline-journey tests.
- Portfolio README plus user, architecture, privacy, OAuth, and testing documentation.

### Changed

- Simplified Google Drive backup to a versioned JSON snapshot in the private AppData area.
- Removed unused starter resources and resolved project-owned lint warnings.
- Recreate scheduled review reminders after a device restart or app update.
- Use a recognizable book icon for review notifications and open the app when they are tapped.
- Keep the dashboard Recovery count synchronized with Weak and Failed pages, including ratings from today's session.

## [1.0.0] - 2026-08-03

- Initial release.
- Offline revision scheduling, review tracking, statistics, notifications, settings, and optional Google Drive backup.
