package com.hifzcompanion.core.domain.models

import kotlinx.serialization.Serializable

/** Saved schedules from before this version may have pages past the review cycle. */
const val CURRENT_SCHEDULE_VERSION = 2

@Serializable
data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val mushafType: MushafType = MushafType.MADINAH,
    val reviewOrder: ReviewOrder = ReviewOrder.OLDEST_FIRST,
    /** Review cycle: every long-term page comes up at least once in this many days. */
    val rotationDays: Int = 14,
    /**
     * Long-term pages a day. The scheduler never offers fewer than the review cycle needs
     * (memorized ÷ rotationDays); 0 means exactly that.
     */
    val dailyGoal: Int = 0,
    /** Memorized pages when the scheduler settings were last set or suggested; -1 if never. */
    val schedulerSettingsBasisPages: Int = -1,
    /** ISO date the scheduler settings were last set, suggested or checked; empty if never. */
    val schedulerSettingsCheckedOn: String = "",
    /** The last suggestion dismissed, as "rotationDays/dailyGoal"; empty if none. */
    val dismissedSchedulerSuggestion: String = "",
    /**
     * ISO date the review cycle or daily goal last changed, by hand or by accepting a suggestion, or
     * the app was upgraded from a version with other daily limits; empty if never recorded. Review history from before it describes other settings.
     */
    val schedulerSettingsChangedOn: String = "",
    /**
     * How much longer (above 1) or shorter (below 1) the review cycle is than the one recommended for
     * the memorized pages, from an accepted review-history suggestion. Kept when pages are added.
     */
    val rotationAdjustment: Double = 1.0,
    /** Bumped by one-off upgrades of saved schedules ([CURRENT_SCHEDULE_VERSION]). */
    val scheduleVersion: Int = 0,
    /** Whether the "Extra" pages explanation has been shown since the scheduler changed. */
    val extraPagesExplained: Boolean = false,
    val notificationsEnabled: Boolean = true,
    val morningNotificationTime: String = "08:00",
    val eveningNotificationTime: String = "20:00",
    val weeklyNotificationDay: Int = 7,
    /** End date (ISO) of the weekly summary the user dismissed from the dashboard. */
    val dismissedWeeklySummary: String = "",
    /** Order of surahs or juz for new memorization; inferred at onboarding. */
    val memorizationDirection: MemorizationDirection = MemorizationDirection.BACKWARD,
    /** Unit new memorization follows; inferred at onboarding. */
    val memorizeBy: MemorizeBy = MemorizeBy.SURAH,
    /** Pages the dashboard suggests memorizing each day. */
    val newPagesPerDay: Int = 1,
    val automaticBackupEnabled: Boolean = false,
    /** Time of day ("HH:mm") the automatic backup aims for. */
    val backupTime: String = "02:00",
    val autoAdvance: Boolean = true,
    val theme: AppTheme = AppTheme.SYSTEM,
    val sessionSortOrder: SessionSortOrder = SessionSortOrder.PRIORITY
)

/**
 * Whether these settings come from before the current scheduler, or from 1.2.0, which upgraded the
 * schedule without recording when ([UserSettings.schedulerSettingsChangedOn]).
 */
val UserSettings.needsScheduleUpgrade: Boolean
    get() = onboardingCompleted && (scheduleVersion < CURRENT_SCHEDULE_VERSION || schedulerSettingsChangedOn.isEmpty())

/**
 * Page layouts. Only [MADINAH] has page data ([com.hifzcompanion.core.domain.quran.QuranMetadata]);
 * [URDU] and [TAJWEED] remain so settings and backups saved by earlier versions still load.
 */
@Serializable
enum class MushafType(val label: String) {
    MADINAH("Madinah (15-line, 604 pages)"),
    URDU("Indopak"),
    TAJWEED("Tajweed");

    companion object {
        /** Layouts the app has page data for, offered during onboarding. */
        val supported: List<MushafType> = listOf(MADINAH)
    }
}

@Serializable
enum class ReviewOrder { OLDEST_FIRST, NEWEST_FIRST, PAGE_ORDER }

@Serializable
enum class AppTheme { SYSTEM, LIGHT, DARK }

/** Display order of today's already-selected review pages; does not change which pages are selected. */
@Serializable
enum class SessionSortOrder { PRIORITY, PAGE_NUMBER }

/** Forward from Al-Fatihah, or backward from An-Nas. Applies to surahs or juz, not to pages within them. */
@Serializable
enum class MemorizationDirection(val label: String) {
    FORWARD("Forward from Al-Fatihah"),
    BACKWARD("Backward from An-Nas")
}

@Serializable
enum class MemorizeBy(val label: String) {
    SURAH("Surah by surah"),
    JUZ("Juz by juz"),
    PAGE("Page by page")
}
