package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate

/** The review-history rules (docs/review-history-suggestions.md). */
class HistorySuggestionsTest {
    private val today = LocalDate.of(2026, 12, 11)
    private fun setUp(pages: Int) = UserSettings(onboardingCompleted = true)
        .withRecommendedScheduler(pages)
        .copy(schedulerSettingsBasisPages = pages, schedulerSettingsCheckedOn = today.minusDays(30).toString())

    /** 4 weeks with a review every day and nothing unusual, against [target] pages a day. */
    private fun history(
        target: Int,
        rotation: Int,
        reviewDays: Int = 28,
        missedDays: Int = 28 - reviewDays,
        typical: Int = target,
        latePercent: Int = 0,
        weakPercent: Int = 0,
        daysBelow: Int = 0,
        daysWellOver: Int = 0,
        longTermReviews: Int = 1000
    ) = ReviewHistoryStats(
        daysSinceFirstReview = 100,
        reviewDays = reviewDays,
        missedDays = missedDays,
        longTermReviews = longTermReviews,
        typicalLongTermLoad = typical,
        lateReviews = latePercent * 10,
        reviewsWithPreviousReview = 1000,
        weakOrFailedReviews = weakPercent * longTermReviews / 100,
        daysBelowTarget = daysBelow,
        daysWellOverTarget = daysWellOver,
        target = target,
        rotationDays = rotation,
        daysSinceSettingsChanged = null
    )

    // 604 pages: 15-day cycle, 41 a day. 300 pages: 14-day cycle, 22 a day.
    private val whole = setUp(604)
    private val half = setUp(300)
    private fun behind(latePercent: Int = 25, daysBelow: Int = 28, typical: Int = 28) =
        history(41, 15, typical = typical, latePercent = latePercent, daysBelow = daysBelow)

    @Test
    fun cantKeepUpSuggestsTheCycleTheTypicalDayCovers() {
        val check = SchedulerSuggestions.fromHistory(whole, 604, behind())
        assertEquals(HistoryRule.CANT_KEEP_UP, check.rule)
        val suggestion = check.suggestion!!
        assertEquals(22, suggestion.rotationDays)
        assertEquals(28, suggestion.dailyGoal)
        assertEquals("On a typical day you review about 28 pages, so a 22-day cycle fits better than 15.", suggestion.reason)
        assertEquals(22.0 / 15, suggestion.rotationAdjustment!!, 1e-9)
    }

    @Test
    fun cantKeepUpNeedsTwentyPercentLate() {
        assertNull(SchedulerSuggestions.fromHistory(whole, 604, behind(latePercent = 19)).rule)
        assertEquals(HistoryRule.CANT_KEEP_UP, SchedulerSuggestions.fromHistory(whole, 604, behind(latePercent = 20)).rule)
    }

    @Test
    fun cantKeepUpNeedsTheGoalMissedOnMostDays() {
        // 16 of 28 days is 57%; 17 is 61%.
        assertNull(SchedulerSuggestions.fromHistory(whole, 604, behind(daysBelow = 16)).rule)
        assertEquals(HistoryRule.CANT_KEEP_UP, SchedulerSuggestions.fromHistory(whole, 604, behind(daysBelow = 17)).rule)
    }

    @Test
    fun slippingFromMissedDaysSuggestsNothing() {
        val missedAQuarter = behind().copy(reviewDays = 21, missedDays = 7)
        val check = SchedulerSuggestions.fromHistory(whole, 604, missedAQuarter)
        assertEquals(HistoryRule.MISSED_DAYS, check.rule)
        assertNull(check.suggestion)
        val missedFewer = behind().copy(reviewDays = 22, missedDays = 6)
        assertEquals(HistoryRule.CANT_KEEP_UP, SchedulerSuggestions.fromHistory(whole, 604, missedFewer).rule)
    }

    @Test
    fun theLongestCycleSuggestedIsSixtyDays() {
        assertEquals(60, SchedulerSuggestions.fromHistory(whole, 604, behind(typical = 5)).suggestion!!.rotationDays)
    }

    @Test
    fun cantKeepUpCanLowerAGoalSetByHand() {
        // 50 a day chosen by hand, about 41 done: same cycle, a goal that's met.
        val handSet = whole.copy(dailyGoal = 50)
        val suggestion = SchedulerSuggestions.fromHistory(handSet, 604, history(50, 15, typical = 41, latePercent = 25, daysBelow = 28)).suggestion!!
        assertEquals(15, suggestion.rotationDays)
        assertEquals(41, suggestion.dailyGoal)
        assertEquals("On a typical day you review about 41 pages, so a goal of 41 fits better than 50.", suggestion.reason)
    }

    @Test
    fun strugglingSuggestsACycleAboutAFifthShorter() {
        val check = SchedulerSuggestions.fromHistory(half, 300, history(22, 14, weakPercent = 15))
        assertEquals(HistoryRule.STRUGGLING, check.rule)
        val suggestion = check.suggestion!!
        assertEquals(11, suggestion.rotationDays)
        assertEquals(28, suggestion.dailyGoal)
        assertEquals(
            "About 1 in 7 long-term reviews came back Weak or Failed, so reviewing pages more often should help.",
            suggestion.reason
        )
        assertNull(SchedulerSuggestions.fromHistory(half, 300, history(22, 14, weakPercent = 14)).rule)
    }

    @Test
    fun strugglingSuggestsNothingThatNeedsMoreThanFortyOnePagesADay() {
        // 604 pages in 12 days would be 51 a day.
        val check = SchedulerSuggestions.fromHistory(whole, 604, history(41, 15, weakPercent = 30))
        assertEquals(HistoryRule.STRUGGLING, check.rule)
        assertNull(check.suggestion)
    }

    @Test
    fun strugglingKeepsAHigherGoalSetByHand() {
        val handSet = half.copy(dailyGoal = 35)
        val suggestion = SchedulerSuggestions.fromHistory(handSet, 300, history(35, 14, typical = 35, weakPercent = 20)).suggestion!!
        assertEquals(11, suggestion.rotationDays)
        assertEquals(35, suggestion.dailyGoal)
    }

    @Test
    fun strugglingDoesNotShortenACycleLengthenedForMissingTheGoal() {
        val lengthened = half.copy(rotationDays = 20, rotationAdjustment = 20.0 / 14)
        val check = SchedulerSuggestions.fromHistory(lengthened, 300, history(15, 20, weakPercent = 20))
        assertEquals(HistoryRule.STRUGGLING, check.rule)
        assertNull(check.suggestion)
    }

    @Test
    fun strugglingStopsAtHalfTheRecommendedCycle() {
        // 40 pages: 7 days recommended, so 4 at the shortest.
        val small = setUp(40).copy(rotationDays = 5)
        assertEquals(4, SchedulerSuggestions.fromHistory(small, 40, history(8, 5, weakPercent = 20)).suggestion!!.rotationDays)
        assertNull(SchedulerSuggestions.fromHistory(small.copy(rotationDays = 4), 40, history(10, 4, weakPercent = 20)).suggestion)
    }

    @Test
    fun doingMoreSuggestsTheTypicalLoadAsTheGoal() {
        // 22 a day is the goal; 17 of 28 days had at least 28 (25% more).
        val check = SchedulerSuggestions.fromHistory(half, 300, history(22, 14, typical = 30, daysWellOver = 17))
        assertEquals(HistoryRule.DOING_MORE, check.rule)
        val suggestion = check.suggestion!!
        assertEquals(10, suggestion.rotationDays)
        assertEquals(30, suggestion.dailyGoal)
        assertEquals("You've been reviewing about 30 pages a day, more than your goal of 22.", suggestion.reason)
        assertNull(SchedulerSuggestions.fromHistory(half, 300, history(22, 14, typical = 30, daysWellOver = 16)).rule)
    }

    @Test
    fun doingMoreNeedsNoSlipping() {
        val slipping = history(22, 14, typical = 30, daysWellOver = 20, latePercent = 20)
        assertNull(SchedulerSuggestions.fromHistory(half, 300, slipping).rule)
    }

    @Test
    fun theFirstRuleThatAppliesWins() {
        val behindAndStruggling = behind().copy(weakOrFailedReviews = 300)
        assertEquals(HistoryRule.CANT_KEEP_UP, SchedulerSuggestions.fromHistory(whole, 604, behindAndStruggling).rule)
        val strugglingAndDoingMore = history(22, 14, typical = 30, daysWellOver = 20, weakPercent = 20)
        assertEquals(HistoryRule.STRUGGLING, SchedulerSuggestions.fromHistory(half, 300, strugglingAndDoingMore).rule)
    }

    @Test
    fun nothingWithoutEnoughHistory() {
        val enough = behind()
        listOf(
            enough.copy(daysSinceFirstReview = 27),
            enough.copy(reviewDays = 19, missedDays = 0),
            enough.copy(longTermReviews = 99),
            enough.copy(daysSinceSettingsChanged = 27),
            null
        ).forEach { assertEquals(HistoryCheck.NONE, SchedulerSuggestions.fromHistory(whole, 604, it)) }
    }

    @Test
    fun theCardShowsAHistorySuggestionAtTheMonthlyCheck() {
        val card = SchedulerSuggestions.suggestion(whole, 604, today, behind())!!
        assertEquals(22, card.rotationDays)
        assertEquals("On a typical day you review about 28 pages, so a 22-day cycle fits better than 15.", card.reason)
        // Not before the monthly check.
        assertNull(SchedulerSuggestions.suggestion(whole.copy(schedulerSettingsCheckedOn = today.minusDays(10).toString()), 604, today, behind()))
    }

    @Test
    fun theCardGivesBothReasonsWhenThePagesChangedToo() {
        val card = SchedulerSuggestions.suggestion(setUp(540).copy(schedulerSettingsCheckedOn = today.toString()), 600, today, behind())!!
        assertEquals(
            "You've memorized 3 more juz since these were set. On a typical day you review about 28 pages, so a 22-day cycle fits better than 14.",
            card.reason
        )
        assertEquals(22, card.rotationDays)
    }

    @Test
    fun whenARuleAppliesButNothingShouldChangeTheMonthlyCheckStaysQuiet() {
        // A longer cycle than recommended, so the memorized amount alone would suggest 14 days.
        val settings = setUp(300).copy(rotationDays = 20)
        assertNotNull(SchedulerSuggestions.suggestion(settings, 300, today, null))
        val missedDays = history(15, 20, reviewDays = 18, missedDays = 10, latePercent = 30, daysBelow = 18)
            .copy(reviewDays = 20, missedDays = 8)
        assertEquals(HistoryRule.MISSED_DAYS, SchedulerSuggestions.fromHistory(settings, 300, missedDays).rule)
        assertNull(SchedulerSuggestions.suggestion(settings, 300, today, missedDays))
    }

    @Test
    fun anAcceptedAdjustmentCarriesOverAsPagesAreAdded() {
        // 300 pages, about 15 a day: 20 days instead of 14.
        val suggestion = SchedulerSuggestions.fromHistory(half, 300, history(22, 14, typical = 15, latePercent = 25, daysBelow = 28)).suggestion!!
        assertEquals(20, suggestion.rotationDays)
        val accepted = SchedulerSuggestions.accept(half, suggestion, today)
        assertEquals(today.toString(), accepted.schedulerSettingsChangedOn)
        assertEquals(0, accepted.dailyGoal)
        // 400 pages: the recommended 14 days, scaled, is still 20, so nothing to suggest.
        assertNull(SchedulerSuggestions.recommendation(accepted, 400))
        // The whole Quran: 15 days scaled to 21, not back to 15.
        val later = SchedulerSuggestions.suggestion(accepted, 604, today.plusDays(60))!!
        assertEquals(21, later.rotationDays)
        assertEquals(29, later.dailyGoal)
    }

    @Test
    fun anAcceptedHigherGoalIsKeptAsANumber() {
        val suggestion = SchedulerSuggestions.fromHistory(half, 300, history(22, 14, typical = 32, daysWellOver = 20)).suggestion!!
        assertEquals(10, suggestion.rotationDays)
        assertEquals(32, suggestion.dailyGoal)
        val accepted = SchedulerSuggestions.accept(half, suggestion, today)
        assertEquals(32, accepted.dailyGoal)
        assertEquals(32, accepted.effectiveDailyGoal(300))
    }

    @Test
    fun aShorterAdjustedCycleNeverNeedsMoreThanFortyOnePagesADay() {
        assertEquals(15, SchedulerSuggestions.recommendedFor(604, 0.5, juzPages = 20).rotationDays)
        assertEquals(8, SchedulerSuggestions.recommendedFor(300, 0.5, juzPages = 20).rotationDays)
        assertEquals(60, SchedulerSuggestions.recommendedFor(604, 10.0, juzPages = 20).rotationDays)
    }

    /** 22 juz on a shorter cycle need 40 Madinah pages a day or 56 with 13 lines: within the most a day in both. */
    @Test
    fun theMostPagesADayFollowsThePageSize() {
        val madinah = SchedulerSuggestions.fromHistory(setUp(440), 440, history(32, 14, weakPercent = 20)).suggestion!!
        val settings = UserSettings(onboardingCompleted = true, mushafType = MushafType.INDOPAK_13).withRecommendedScheduler(616)
        val thirteenLines = SchedulerSuggestions.fromHistory(settings, 616, history(44, 14, weakPercent = 20)).suggestion!!
        assertEquals("11/40", madinah.key)
        assertEquals("11/56", thirteenLines.key)
        assertEquals(madinah.rotationAdjustment!!, thirteenLines.rotationAdjustment!!, 1e-9)
        assertEquals(15, SchedulerSuggestions.recommendedFor(847, 0.5, juzPages = 28).rotationDays)
    }
}
