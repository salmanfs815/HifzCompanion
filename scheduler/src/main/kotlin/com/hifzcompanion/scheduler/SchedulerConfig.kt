package com.hifzcompanion.scheduler

/**
 * Scheduler settings. Only [rotationDays] and [dailyGoal] are user settings; everything else the
 * scheduler needs (long-term pages a day, minimum pages, daily maximum) is derived from them and
 * the number of memorized pages by [SchedulerSizing].
 */
data class SchedulerConfig(
    /** Every long-term page comes up at least once in this many days. */
    val rotationDays: Int = Intervals.LONG_TERM_ROTATION_DEFAULT,
    /**
     * Long-term pages offered a day. The scheduler never offers fewer than it needs to keep
     * [rotationDays] (memorized ÷ rotation days), so a goal below that has no effect.
     * 0 means "just enough for the rotation".
     */
    val dailyGoal: Int = 0,
    val recoveryStrongReviewsRequired: Int = 2,
    val reviewOrder: SchedulerReviewOrder = SchedulerReviewOrder.OLDEST_FIRST,
    val newSchedule: List<Int> = Intervals.NEW_MEMORIZATION,
    val weakSchedule: List<Int> = Intervals.RECOVERY_WEAK,
    val failedSchedule: List<Int> = Intervals.RECOVERY_FAILED,
    /** Pages in a juz of the user's mushaf, so that sizes go by amount of Quran ([SchedulerSizing]). */
    val juzPages: Int = SchedulerSizing.STANDARD_JUZ_PAGES
) {
    init {
        require(rotationDays > 0)
        require(dailyGoal >= 0)
        require(juzPages > 0)
        require(newSchedule.isNotEmpty() && weakSchedule.isNotEmpty() && failedSchedule.isNotEmpty())
        require(recoveryStrongReviewsRequired > 0)
    }
}

enum class SchedulerReviewOrder { OLDEST_FIRST, NEWEST_FIRST, PAGE_ORDER }
