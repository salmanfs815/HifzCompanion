package com.hifzcompanion.core.domain.summary

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.WeeklySummary
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneOffset
import java.util.Locale

class WeeklySummariesTest {
    private val zone = ZoneOffset.UTC
    private val sunday = LocalDate.of(2026, 12, 6)
    private var nextId = 1

    private fun review(page: Int, date: LocalDate, quality: ReviewResult, type: ReviewType = ReviewType.SCHEDULED) =
        ReviewRecord(nextId++, page, date.atTime(10, 0).toInstant(zone).toEpochMilli(), quality, type)

    private fun memorized(page: Int, on: LocalDate) =
        Progress(page, QueueType.LONG_TERM, 0, on.plusDays(3), on, ReviewResult.GOOD, dateMemorized = on)

    @Test
    fun headingNamesTheWeek() {
        assertEquals("Week of 1–7 Dec", WeeklySummaries.heading(LocalDate.of(2026, 12, 1), LocalDate.of(2026, 12, 7), Locale.UK))
        assertEquals("Week of 28 Nov – 4 Dec", WeeklySummaries.heading(LocalDate.of(2026, 11, 28), LocalDate.of(2026, 12, 4), Locale.UK))
    }

    @Test
    fun summaryDayFollowsTheWeeklySetting() {
        assertTrue(WeeklySummaries.isSummaryDay(sunday, 7))
        assertFalse(WeeklySummaries.isSummaryDay(sunday.minusDays(1), 7))
    }

    @Test
    fun summarizesOnlyTheSevenDaysEndingOnTheSummaryDay() {
        val events = listOf(
            review(1, sunday.minusDays(7), ReviewResult.STRONG), // the week before
            review(1, sunday.minusDays(6), ReviewResult.STRONG),
            review(2, sunday.minusDays(6), ReviewResult.WEAK),
            review(3, sunday.minusDays(2), ReviewResult.FAILED),
            review(4, sunday, ReviewResult.GOOD)
        )
        val summary = WeeklySummaries.summarize(sunday, sunday, events, emptyList(), healthScore = 80, zone = zone)

        assertEquals(sunday.minusDays(6), summary.weekStart)
        assertEquals(4, summary.pagesReviewed)
        assertEquals(25, summary.strongPercent)
        assertEquals(25, summary.weakPercent)
        assertEquals(25, summary.failedPercent)
        // Reviews on Mon and Fri; Tue, Wed, Thu and Sat missed. Sunday isn't over, so it doesn't count.
        assertEquals(4, summary.daysWithoutReviews)
        assertEquals(1, WeeklySummaries.pagesReviewedBefore(summary.weekStart, events, zone))
    }

    @Test
    fun onlyPagesMarkedMemorizedCountAsNew() {
        val tuesday = sunday.minusDays(5)
        val progress = listOf(memorized(10, tuesday), memorized(20, tuesday), memorized(30, sunday.minusDays(30)))
        val events = listOf(
            review(10, tuesday, ReviewResult.GOOD, ReviewType.MANUAL), // marked memorized
            review(20, tuesday, ReviewResult.STRONG), // added in onboarding, reviewed on schedule
            review(30, tuesday, ReviewResult.GOOD, ReviewType.MANUAL) // an extra review of an old page
        )
        val summary = WeeklySummaries.summarize(sunday, sunday, events, progress, healthScore = 90, zone = zone)
        assertEquals(1, summary.newlyMemorized)
    }

    @Test
    fun theFirstSummaryHasNoArrows() {
        val summary = WeeklySummary(sunday.minusDays(6), sunday, 80, 10, 6, 2, 1, 1, 0, 0)
        val first = WeeklySummaryCard(summary, previous = null, pagesReviewedLastWeek = 0)
        assertNull(first.healthTrend)
        assertNull(first.strongTrend)

        val previous = summary.copy(weekStart = sunday.minusDays(13), weekEnd = sunday.minusDays(7), healthScore = 85, strong = 4)
        val second = WeeklySummaryCard(summary, previous, pagesReviewedLastWeek = 10)
        assertEquals(Trend.DOWN, second.healthTrend)
        assertEquals(Trend.UP, second.strongTrend)
        assertEquals(Trend.SAME, second.failedTrend)
    }
}
