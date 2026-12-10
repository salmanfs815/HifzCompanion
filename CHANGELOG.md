# Changelog

All notable user-facing changes are documented here.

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
