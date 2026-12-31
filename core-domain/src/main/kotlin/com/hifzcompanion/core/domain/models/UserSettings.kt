package com.hifzcompanion.core.domain.models

import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.domain.quran.PageLayouts
import kotlinx.serialization.Serializable

/** Saved schedules from before this version may have pages past the review cycle. */
const val CURRENT_SCHEDULE_VERSION = 2

@Serializable
data class UserSettings(
    val onboardingCompleted: Boolean = false,
    val mushafType: MushafType = MushafType.MADINAH,
    /** The number on Al-Fatihah's page in the user's copy; 0 for the layout's usual one. */
    val firstPageNumber: Int = 0,
    /** The same for the layouts used before, for switching back to them ([withLayout]). */
    val otherFirstPageNumbers: Map<MushafType, Int> = emptyMap(),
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
 * The page layout of the mushaf the user recites from ([com.hifzcompanion.core.domain.quran.PageLayouts]).
 * [URDU] and [TAJWEED] never had pages of their own and used Madinah's; they remain so settings and
 * backups saved by earlier versions still load.
 */
@Serializable
enum class MushafType(val label: String) {
    MADINAH("Madinah, 15 lines"),
    URDU("Madinah, 15 lines"),
    TAJWEED("Madinah, 15 lines"),
    INDOPAK_15("IndoPak, 15 lines"),
    INDOPAK_13("IndoPak, 13 lines");

    /** The layout whose pages this one uses. */
    val supportedType: MushafType get() = if (this == URDU || this == TAJWEED) MADINAH else this

    /** The number most copies print on Al-Fatihah's page: IndoPak prints count the title page. */
    val usualFirstPageNumber: Int get() = if (supportedType == MADINAH) 1 else 2

    companion object {
        /** Layouts the app has pages for, offered during setup and in Settings. */
        val supported: List<MushafType> = listOf(MADINAH, INDOPAK_15, INDOPAK_13)
    }
}

/** The pages of the user's mushaf, numbered as in their copy. */
val UserSettings.pageLayout: PageLayout
    get() = PageLayouts.of(mushafType, firstPageNumber.takeIf { it > 0 } ?: mushafType.usualFirstPageNumber)

/** The number on Al-Fatihah's page when [layout] was last used; 0 for its usual one. */
fun UserSettings.firstPageNumberIn(layout: MushafType): Int =
    if (layout.supportedType == mushafType.supportedType) firstPageNumber else otherFirstPageNumbers[layout.supportedType] ?: 0

/** [layout] with its page numbers as they were when it was last used, keeping those of the layout in use now. */
fun UserSettings.withLayout(layout: MushafType): UserSettings = copy(
    mushafType = layout,
    firstPageNumber = firstPageNumberIn(layout),
    otherFirstPageNumbers = (otherFirstPageNumbers + (mushafType.supportedType to firstPageNumber))
        .filter { (type, number) -> number > 0 && type != layout.supportedType }
)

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
