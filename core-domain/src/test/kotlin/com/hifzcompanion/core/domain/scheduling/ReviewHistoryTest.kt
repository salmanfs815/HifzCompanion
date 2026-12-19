package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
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

class ReviewHistoryTest {
    private val zone = ZoneOffset.UTC
    private val today = LocalDate.of(2026, 12, 29)
    // 20 pages every 5 days: 4 long-term pages a day.
    private val settings = UserSettings(onboardingCompleted = true, rotationDays = 5)
    private var nextId = 1

    private fun review(page: Int, date: LocalDate, type: ReviewType = ReviewType.SCHEDULED, quality: ReviewResult = ReviewResult.STRONG) =
        ReviewRecord(nextId++, page, date.atStartOfDay(zone).plusHours(9).toInstant().toEpochMilli(), quality, type)

    private fun page(id: Int, memorized: LocalDate = LocalDate.of(2026, 1, 1)) = Progress(
        unitId = id, queueType = QueueType.LONG_TERM, currentStep = 0, nextReviewDate = today,
        lastReviewDate = null, lastResult = null, dateMemorized = memorized
    )

    private fun dec(day: Int) = LocalDate.of(2026, 12, day)

    @Test
    fun theFourWeeksBeforeTodayAreMeasuredAgainstTheCurrentSettings() {
        val events = listOf(
            review(1, LocalDate.of(2026, 11, 20)), // before the window: only the gap to the next review counts
            review(1, dec(1)), // 11 days after the previous review: late
            review(1, dec(4)),
            review(2, dec(2), ReviewType.MANUAL), // logged when memorized: a review day, not a review
            review(2, dec(10)), // 8 days after: late
            review(3, dec(3), ReviewType.NEW), // a review day, not long-term
            review(4, dec(5), quality = ReviewResult.WEAK),
            review(5, today) // today isn't over
        ) + (6..10).map { review(it, dec(5)) }
        val progress = (1..20).map { if (it == 2) page(it, memorized = dec(2)) else page(it) }

        val stats = ReviewHistory.stats(events, progress, settings, 20, today, zone)!!

        assertEquals(39, stats.daysSinceFirstReview)
        assertEquals(6, stats.reviewDays)
        assertEquals(22, stats.missedDays)
        assertEquals(9, stats.longTermReviews)
        // Long-term reviews on review days: 0, 0, 1, 1, 1, 6.
        assertEquals(1, stats.typicalLongTermLoad)
        assertEquals(2, stats.lateReviews)
        assertEquals(3, stats.reviewsWithPreviousReview)
        assertEquals(1, stats.weakOrFailedReviews)
        assertEquals(4, stats.target)
        assertEquals(5, stats.daysBelowTarget)
        assertEquals(1, stats.daysWellOverTarget)
        assertNull(stats.daysSinceSettingsChanged)
    }

    /**
     * 100 pages every 10 days: 10 long-term pages a day, at most 20 reviews. Another 40 pages on
     * December 15 make that 14 and 24.
     */
    @Test
    fun eachDayIsMeasuredAgainstThePagesMemorizedByThen() {
        val tenDays = settings.copy(rotationDays = 10)
        val progress = (1..100).map { page(it) } + (101..140).map { page(it, memorized = dec(15)) }
        fun day(date: LocalDate, longTerm: Int, recovery: Int) =
            (1..longTerm).map { review(it, date) } + (51..50 + recovery).map { review(it, date, ReviewType.RECOVERY) }
        fun stats(events: List<ReviewRecord>) = ReviewHistory.stats(events, progress, tenDays, 140, today, zone)!!

        // Recovery filled the maximum of 20: the app stopped the user, however many pages came later.
        assertEquals(0, stats(day(dec(5), longTerm = 8, recovery = 12)).daysBelowTarget)
        // 10 was the whole target then, so a day without recovery wasn't cut short either.
        assertEquals(0, stats(day(dec(5), longTerm = 10, recovery = 0)).daysBelowTarget)
        assertEquals(1, stats(day(dec(5), longTerm = 8, recovery = 0)).daysBelowTarget)
        // With 140 pages the same days were cut short.
        assertEquals(1, stats(day(dec(20), longTerm = 8, recovery = 12)).daysBelowTarget)
        assertEquals(1, stats(day(dec(20), longTerm = 10, recovery = 0)).daysBelowTarget)
        // 13 is well over 10, but not over 14.
        assertEquals(1, stats(day(dec(5), longTerm = 13, recovery = 0)).daysWellOverTarget)
        assertEquals(0, stats(day(dec(20), longTerm = 13, recovery = 0)).daysWellOverTarget)
        // The target shown is today's.
        assertEquals(14, stats(day(dec(5), longTerm = 8, recovery = 0)).target)
    }

    @Test
    fun missedDaysCountFromTheFirstReview() {
        val events = listOf(review(1, dec(20)), review(2, dec(22)))
        val stats = ReviewHistory.stats(events, (1..20).map { page(it) }, settings, 20, today, zone)!!
        // December 20 to 28: 9 days, 2 with reviews.
        assertEquals(7, stats.missedDays)
        assertEquals(9, stats.daysSinceFirstReview)
    }

    @Test
    fun noReviewsMeansNoHistory() {
        assertNull(ReviewHistory.stats(emptyList(), emptyList(), settings, 20, today, zone))
    }

    @Test
    fun enoughHistoryNeedsFourWeeksTwentyReviewDaysAndAHundredLongTermReviews() {
        val events = (1..28).flatMap { day -> (1..4).map { review(it + day % 5 * 4, dec(day)) } }
        val stats = ReviewHistory.stats(events, (1..20).map { page(it) }, settings, 20, today, zone)!!
        // First review on December 1: exactly 28 days, every day reviewed, 112 long-term reviews.
        assertEquals(28, stats.daysSinceFirstReview)
        assertEquals(28, stats.reviewDays)
        assertEquals(112, stats.longTermReviews)
        assertTrue(stats.isEnough)
        assertFalse(stats.copy(daysSinceFirstReview = 27).isEnough)
        assertFalse(stats.copy(reviewDays = 19).isEnough)
        assertFalse(stats.copy(longTermReviews = 99).isEnough)
        assertFalse(stats.copy(daysSinceSettingsChanged = 27).isEnough)
        assertTrue(stats.copy(daysSinceSettingsChanged = 28).isEnough)

        val changed = ReviewHistory.stats(events, (1..20).map { page(it) }, settings.copy(schedulerSettingsChangedOn = dec(10).toString()), 20, today, zone)!!
        assertEquals(19, changed.daysSinceSettingsChanged)
        assertFalse(changed.isEnough)
    }
}
