package com.hifzcompanion.core.domain.summary

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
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
            review(2, sunday.minusDays(2), ReviewResult.FAILED),
            review(4, sunday, ReviewResult.GOOD)
        )
        val summary = WeeklySummaries.summarize(sunday, sunday, events, emptyList(), healthScore = 80, zone = zone)

        assertEquals(sunday.minusDays(6), summary.weekStart)
        // Page 2 was reviewed twice, so it counts as half Weak and half Failed: 3 pages, page 1
        // Strong, page 4 Good.
        assertEquals(3, summary.pagesReviewed)
        assertEquals(33, summary.strong)
        assertEquals(33, summary.good)
        assertEquals(17, summary.weak)
        assertEquals(17, summary.failed)
        // Reviews on Mon and Fri; Tue, Wed, Thu and Sat missed. Sunday isn't over, so it doesn't count.
        assertEquals(4, summary.daysWithoutReviews)
    }

    @Test
    fun eachPageCountsOnceSplitAcrossItsRatings() {
        val monday = sunday.minusDays(6)
        val events = listOf(
            // The roadmap's example: a quarter Failed, half Good, a quarter Strong.
            review(1, monday, ReviewResult.FAILED),
            review(1, monday.plusDays(1), ReviewResult.GOOD),
            review(1, monday.plusDays(2), ReviewResult.GOOD),
            review(1, monday.plusDays(3), ReviewResult.STRONG),
            // A solid page reviewed once weighs as much as the page above.
            review(2, monday.plusDays(3), ReviewResult.STRONG)
        )
        val summary = WeeklySummaries.summarize(sunday, sunday, events, emptyList(), healthScore = 80, zone = zone)
        assertEquals(2, summary.pagesReviewed)
        // Page 1: 0.25 Strong, 0.5 Good, 0.25 Failed; page 2: 1 Strong. Out of 2 pages.
        assertEquals(63, summary.strong)
        assertEquals(25, summary.good)
        assertEquals(0, summary.weak)
        assertEquals(13, summary.failed)
    }

    @Test
    fun noReviewsMeansNoShares() {
        val summary = WeeklySummaries.summarize(sunday, sunday, emptyList(), emptyList(), healthScore = 80, zone = zone)
        assertEquals(0, summary.pagesReviewed)
        assertEquals(0, summary.strong + summary.good + summary.weak + summary.failed)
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
    fun theFirstWeekHasNoArrows() {
        val events = listOf(review(1, sunday.minusDays(3), ReviewResult.STRONG))
        val summary = WeeklySummaries.summarize(sunday, sunday, events, emptyList(), healthScore = 80, zone = zone)
        val card = WeeklySummaries.card(summary, events, emptyList(), saved = null, zone = zone)
        assertNull(card.previous)
        assertNull(card.pagesReviewedLastWeek)
        assertNull(card.healthTrend)
        assertNull(card.strongTrend)
    }

    @Test
    fun lastWeekComesFromTheHistoryAndOnlyItsHealthScoreFromTheSavedWeek() {
        val lastWeek = sunday.minusDays(7)
        val events = listOf(
            review(1, lastWeek.minusDays(2), ReviewResult.STRONG),
            review(2, lastWeek.minusDays(1), ReviewResult.WEAK),
            review(1, sunday.minusDays(3), ReviewResult.STRONG),
            review(2, sunday.minusDays(2), ReviewResult.STRONG)
        )
        val summary = WeeklySummaries.summarize(sunday, sunday, events, emptyList(), healthScore = 80, zone = zone)

        // Last week wasn't saved (the app wasn't opened, or a restore from an older backup): the
        // rating arrows still show, the health arrow doesn't.
        val unsaved = WeeklySummaries.card(summary, events, emptyList(), saved = null, zone = zone)
        assertEquals(2, unsaved.pagesReviewedLastWeek)
        assertEquals(Trend.UP, unsaved.strongTrend)
        assertEquals(Trend.DOWN, unsaved.weakTrend)
        assertNull(unsaved.healthTrend)

        val saved = WeeklySummaries.summarize(lastWeek, lastWeek, events, emptyList(), healthScore = 85, zone = zone)
        assertEquals(Trend.DOWN, WeeklySummaries.card(summary, events, emptyList(), saved, zone).healthTrend)
        // A saved week from longer ago isn't last week.
        val old = saved.copy(weekStart = sunday.minusDays(27), weekEnd = sunday.minusDays(21))
        assertNull(WeeklySummaries.card(summary, events, emptyList(), old, zone).healthTrend)
    }
}
