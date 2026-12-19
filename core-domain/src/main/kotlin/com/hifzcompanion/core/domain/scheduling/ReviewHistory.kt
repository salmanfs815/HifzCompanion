package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.scheduler.SchedulerSizing
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.ReviewResult
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.temporal.ChronoUnit

/**
 * What the last 4 weeks of reviews say about the scheduler settings (docs/review-history-suggestions.md).
 * Long-term reviews are scheduled ones and Extra or manual ones, except the log made when a page is
 * marked memorized. New and recovery reviews follow their own schedules and aren't counted.
 */
data class ReviewHistoryStats(
    /** Days from the first review ever to today. */
    val daysSinceFirstReview: Int,
    /** Days in the window with at least one review of any kind. */
    val reviewDays: Int,
    /** Days in the window with no reviews, counted from the first review. */
    val missedDays: Int,
    val longTermReviews: Int,
    /** Median long-term reviews on days with any review. */
    val typicalLongTermLoad: Int,
    /** Long-term reviews that came more than the review cycle after the page's previous review. */
    val lateReviews: Int,
    /** Long-term reviews whose page had an earlier review to measure from. */
    val reviewsWithPreviousReview: Int,
    val weakOrFailedReviews: Int,
    /**
     * Review days with fewer long-term reviews than the daily target where the user stopped: fewer
     * reviews in all than the daily maximum. On days at the maximum the app stopped them, often
     * because recovery reviews took the room, and a longer cycle wouldn't help. Each day is measured
     * against the target and maximum for the pages memorized by then.
     */
    val daysBelowTarget: Int,
    /** Review days with at least 25% more long-term reviews than that day's target. */
    val daysWellOverTarget: Int,
    /** Today's daily long-term target and review cycle. */
    val target: Int,
    val rotationDays: Int,
    /** Days since the scheduler settings were last changed; null if never recorded. */
    val daysSinceSettingsChanged: Int?
) {
    val lateShare: Double get() = share(lateReviews, reviewsWithPreviousReview)
    val weakOrFailedShare: Double get() = share(weakOrFailedReviews, longTermReviews)
    val belowTargetShare: Double get() = share(daysBelowTarget, reviewDays)
    val wellOverTargetShare: Double get() = share(daysWellOverTarget, reviewDays)

    /** Enough reviews for the percentages to mean something, whatever the settings were. */
    val hasEnoughReviews: Boolean get() =
        daysSinceFirstReview >= ReviewHistory.WINDOW_DAYS &&
            reviewDays >= ReviewHistory.MIN_REVIEW_DAYS &&
            longTermReviews >= ReviewHistory.MIN_LONG_TERM_REVIEWS

    /** Enough reviews, all under the current settings, to suggest a change from. */
    val isEnough: Boolean get() =
        hasEnoughReviews && (daysSinceSettingsChanged == null || daysSinceSettingsChanged >= ReviewHistory.WINDOW_DAYS)

    private fun share(n: Int, of: Int) = if (of == 0) 0.0 else n.toDouble() / of
}

object ReviewHistory {
    const val WINDOW_DAYS = 28
    const val MIN_REVIEW_DAYS = 20
    const val MIN_LONG_TERM_REVIEWS = 100

    /** At least this many reviews over target for a day to count as "well over". */
    const val WELL_OVER_TARGET = 1.25

    /**
     * The 4 weeks ending yesterday (today isn't over), measured against the current settings. Each
     * day's target and maximum come from the pages memorized by then: they grow as pages are added,
     * and against today's a day at the maximum would look like one the user cut short. Null before
     * the first review.
     */
    fun stats(
        events: List<ReviewRecord>,
        progress: List<Progress>,
        settings: UserSettings,
        memorizedPages: Int,
        today: LocalDate,
        zone: ZoneId = ZoneId.systemDefault()
    ): ReviewHistoryStats? {
        if (events.isEmpty()) return null
        val config = settings.toSchedulerConfig()
        val target = SchedulerSizing.longTermTarget(memorizedPages, config)
        val windowStart = today.minusDays(WINDOW_DAYS.toLong())
        val windowEnd = today.minusDays(1)
        val dated = events.map { it to it.date(zone) }.sortedBy { it.first.timestamp }
        val firstReview = dated.first().second
        val memorizedOn = progress.associate { it.unitId to it.dateMemorized }

        var late = 0
        var measured = 0
        var weakOrFailed = 0
        val longTermByDay = HashMap<LocalDate, Int>()
        val allByDay = HashMap<LocalDate, Int>()
        val reviewDays = HashSet<LocalDate>()
        val previousByPage = HashMap<Int, LocalDate>()
        for ((event, date) in dated) {
            val previous = previousByPage.put(event.pageId, date)
            if (date !in windowStart..windowEnd) continue
            reviewDays += date
            allByDay.merge(date, 1, Int::plus)
            if (!event.isLongTerm(date, memorizedOn)) continue
            longTermByDay.merge(date, 1, Int::plus)
            if (event.quality == ReviewResult.WEAK || event.quality == ReviewResult.FAILED) weakOrFailed++
            if (previous != null && previous != date) {
                measured++
                if (ChronoUnit.DAYS.between(previous, date) > config.rotationDays) late++
            }
        }

        val loads = reviewDays.map { longTermByDay[it] ?: 0 }.sorted()
        val counted = generateSequence(maxOf(windowStart, firstReview)) { it.plusDays(1) }.takeWhile { it <= windowEnd }.count()
        val memorizedDates = progress.filter { it.active }.mapNotNull { it.dateMemorized }
        val pagesOn = reviewDays.associateWith { day -> memorizedDates.count { it <= day } }
        fun targetOn(day: LocalDate) = SchedulerSizing.longTermTarget(pagesOn.getValue(day), config)
        fun maximumOn(day: LocalDate) = SchedulerSizing.dailyMaximum(pagesOn.getValue(day), config)
        val changedOn = runCatching { LocalDate.parse(settings.schedulerSettingsChangedOn) }.getOrNull()
        return ReviewHistoryStats(
            daysSinceFirstReview = ChronoUnit.DAYS.between(firstReview, today).toInt(),
            reviewDays = reviewDays.size,
            missedDays = counted - reviewDays.size,
            longTermReviews = longTermByDay.values.sum(),
            typicalLongTermLoad = median(loads),
            lateReviews = late,
            reviewsWithPreviousReview = measured,
            weakOrFailedReviews = weakOrFailed,
            daysBelowTarget = reviewDays.count { (longTermByDay[it] ?: 0) < targetOn(it) && (allByDay[it] ?: 0) < maximumOn(it) },
            daysWellOverTarget = reviewDays.count { (longTermByDay[it] ?: 0) >= targetOn(it) * WELL_OVER_TARGET },
            target = target,
            rotationDays = config.rotationDays,
            daysSinceSettingsChanged = changedOn?.let { ChronoUnit.DAYS.between(it, today).toInt() }
        )
    }

    /** The upper middle value, so 2 days of 30 and 40 pages give 40. */
    private fun median(sorted: List<Int>): Int = sorted.getOrNull(sorted.size / 2) ?: 0

    private fun ReviewRecord.isLongTerm(date: LocalDate, memorizedOn: Map<Int, LocalDate?>): Boolean = when (reviewType) {
        ReviewType.SCHEDULED -> true
        // Marking a page memorized logs a manual review that day; that one starts the page, it isn't a review.
        ReviewType.MANUAL -> memorizedOn[pageId] != date
        ReviewType.NEW, ReviewType.RECOVERY -> false
    }

    private fun ReviewRecord.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
}
