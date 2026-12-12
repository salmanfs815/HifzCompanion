package com.hifzcompanion.core.domain.summary

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.WeeklySummary
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.ReviewResult
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.format.TextStyle
import java.util.Locale
import kotlin.math.roundToInt

/** The summary card: this week, and the week before it to compare against (none for the first). */
data class WeeklySummaryCard(
    val summary: WeeklySummary,
    /**
     * The 7 days before this week, worked out from the review history; null when there is no
     * history before this week. Its health score isn't used: see [previousHealthScore].
     */
    val previous: WeeklySummary?,
    /**
     * Last week's health score. It can't be worked out from the history afterwards, so it comes
     * from the saved summary; null if last week wasn't saved.
     */
    val previousHealthScore: Int? = null
) {
    val heading: String get() = WeeklySummaries.heading(summary.weekStart, summary.weekEnd)
    val pagesReviewedLastWeek: Int? get() = previous?.pagesReviewed
    val healthTrend: Trend? get() = previousHealthScore?.let { Trend.of(summary.healthScore, it) }
    val strongTrend: Trend? get() = previous?.let { Trend.of(summary.strong, it.strong) }
    val weakTrend: Trend? get() = previous?.let { Trend.of(summary.weak, it.weak) }
    val failedTrend: Trend? get() = previous?.let { Trend.of(summary.failed, it.failed) }
}

enum class Trend {
    UP, DOWN, SAME;

    companion object {
        fun of(current: Int, previous: Int) = when {
            current > previous -> UP
            current < previous -> DOWN
            else -> SAME
        }
    }
}

object WeeklySummaries {
    fun isSummaryDay(day: LocalDate, weeklyNotificationDay: Int): Boolean =
        day.dayOfWeek == DayOfWeek.of(weeklyNotificationDay.coerceIn(1, 7))

    fun weekStart(weekEnd: LocalDate): LocalDate = weekEnd.minusDays(6)

    fun summarize(
        weekEnd: LocalDate,
        today: LocalDate,
        events: List<ReviewRecord>,
        progress: List<Progress>,
        healthScore: Int,
        zone: ZoneId = ZoneId.systemDefault()
    ): WeeklySummary {
        val start = weekStart(weekEnd)
        val week = events.filter { it.date(zone) in start..weekEnd }
        val reviewDays = week.map { it.date(zone) }.toSet()
        // The summary day isn't over when the summary is made, so it doesn't count as a missed day.
        val countedDays = generateSequence(start) { it.plusDays(1) }.takeWhile { it <= weekEnd && it < today }
        val memorizedOn = progress.filter { it.active }.associate { it.unitId to it.dateMemorized }
        // A page marked memorized gets a manual review on the day it was memorized; pages added at
        // onboarding or in the memorization status screen don't, so they aren't counted as new.
        val newlyMemorized = week
            .filter { it.reviewType == ReviewType.MANUAL && memorizedOn[it.pageId] == it.date(zone) }
            .map { it.pageId }
            .distinct()
            .size
        val shares = RatingShares.of(week)
        return WeeklySummary(
            weekStart = start,
            weekEnd = weekEnd,
            healthScore = healthScore,
            pagesReviewed = shares.pages,
            strong = shares.percent(ReviewResult.STRONG),
            good = shares.percent(ReviewResult.GOOD),
            weak = shares.percent(ReviewResult.WEAK),
            failed = shares.percent(ReviewResult.FAILED),
            newlyMemorized = newlyMemorized,
            daysWithoutReviews = countedDays.count { it !in reviewDays }
        )
    }

    /**
     * The card for [summary]. Last week is worked out again from the review history, so the arrows
     * don't depend on last week having been saved; only its health score comes from [saved], the
     * latest saved week ending before this one.
     */
    fun card(
        summary: WeeklySummary,
        events: List<ReviewRecord>,
        progress: List<Progress>,
        saved: WeeklySummary?,
        zone: ZoneId = ZoneId.systemDefault()
    ): WeeklySummaryCard {
        val start = summary.weekStart
        val lastWeekEnd = start.minusDays(1)
        val savedLastWeek = saved?.takeIf { it.weekEnd in start.minusDays(7)..lastWeekEnd }
        val previous = if (events.any { it.date(zone) < start }) {
            summarize(lastWeekEnd, start, events, progress, savedLastWeek?.healthScore ?: 0, zone)
        } else null
        return WeeklySummaryCard(summary, previous, savedLastWeek?.healthScore)
    }

    /** "Week of 1–7 Dec", or "Week of 28 Nov – 4 Dec" across two months. */
    fun heading(start: LocalDate, end: LocalDate, locale: Locale = Locale.getDefault()): String {
        fun month(date: LocalDate) = date.month.getDisplayName(TextStyle.SHORT, locale)
        return if (start.month == end.month) {
            "Week of ${start.dayOfMonth}–${end.dayOfMonth} ${month(end)}"
        } else {
            "Week of ${start.dayOfMonth} ${month(start)} – ${end.dayOfMonth} ${month(end)}"
        }
    }

    /** Each page's share of each rating, averaged over the pages. */
    private class RatingShares(val pages: Int, private val totals: Map<ReviewResult, Double>) {
        fun percent(result: ReviewResult): Int =
            if (pages == 0) 0 else ((totals[result] ?: 0.0) * 100 / pages).roundToInt()

        companion object {
            fun of(reviews: List<ReviewRecord>): RatingShares {
                val byPage = reviews.groupBy { it.pageId }.values
                val totals = mutableMapOf<ReviewResult, Double>()
                for (pageReviews in byPage) {
                    for (review in pageReviews) {
                        totals.merge(review.quality, 1.0 / pageReviews.size, Double::plus)
                    }
                }
                return RatingShares(byPage.size, totals)
            }
        }
    }

    private fun ReviewRecord.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
}
