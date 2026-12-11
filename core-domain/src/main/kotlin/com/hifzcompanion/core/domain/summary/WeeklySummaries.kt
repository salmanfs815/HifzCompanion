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

/** The summary card: this week, and the saved week before it to compare against (none for the first). */
data class WeeklySummaryCard(
    val summary: WeeklySummary,
    val previous: WeeklySummary?,
    /** Pages reviewed in the 7 days before this week, from the review history. */
    val pagesReviewedLastWeek: Int
) {
    val heading: String get() = WeeklySummaries.heading(summary.weekStart, summary.weekEnd)
    val healthTrend: Trend? get() = previous?.let { Trend.of(summary.healthScore, it.healthScore) }
    val strongTrend: Trend? get() = previous?.let { Trend.of(summary.strongPercent, it.strongPercent) }
    val weakTrend: Trend? get() = previous?.let { Trend.of(summary.weakPercent, it.weakPercent) }
    val failedTrend: Trend? get() = previous?.let { Trend.of(summary.failedPercent, it.failedPercent) }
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
        return WeeklySummary(
            weekStart = start,
            weekEnd = weekEnd,
            healthScore = healthScore,
            pagesReviewed = week.size,
            strong = week.count { it.quality == ReviewResult.STRONG },
            good = week.count { it.quality == ReviewResult.GOOD },
            weak = week.count { it.quality == ReviewResult.WEAK },
            failed = week.count { it.quality == ReviewResult.FAILED },
            newlyMemorized = newlyMemorized,
            daysWithoutReviews = countedDays.count { it !in reviewDays }
        )
    }

    fun pagesReviewedBefore(weekStart: LocalDate, events: List<ReviewRecord>, zone: ZoneId = ZoneId.systemDefault()): Int =
        events.count { it.date(zone) in weekStart.minusDays(7)..weekStart.minusDays(1) }

    /** "Week of 1–7 Dec", or "Week of 28 Nov – 4 Dec" across two months. */
    fun heading(start: LocalDate, end: LocalDate, locale: Locale = Locale.getDefault()): String {
        fun month(date: LocalDate) = date.month.getDisplayName(TextStyle.SHORT, locale)
        return if (start.month == end.month) {
            "Week of ${start.dayOfMonth}–${end.dayOfMonth} ${month(end)}"
        } else {
            "Week of ${start.dayOfMonth} ${month(start)} – ${end.dayOfMonth} ${month(end)}"
        }
    }

    private fun ReviewRecord.date(zone: ZoneId): LocalDate = Instant.ofEpochMilli(timestamp).atZone(zone).toLocalDate()
}
