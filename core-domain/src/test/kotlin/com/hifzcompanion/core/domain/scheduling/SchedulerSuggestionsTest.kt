package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.quran.LayoutConversion
import com.hifzcompanion.core.domain.quran.PageLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SchedulerSuggestionsTest {
    private val today = LocalDate.of(2026, 12, 11)
    private fun setUp(pages: Int, layout: MushafType = MushafType.MADINAH) = UserSettings(onboardingCompleted = true, mushafType = layout)
        .withRecommendedScheduler(pages)
        .copy(schedulerSettingsBasisPages = pages, schedulerSettingsCheckedOn = today.toString())

    @Test
    fun significantChangeIsAJuzOrTenPercentWhicheverIsLarger() {
        assertFalse(SchedulerSuggestions.isSignificantChange(100, 119, juzPages = 20))
        assertTrue(SchedulerSuggestions.isSignificantChange(100, 120, juzPages = 20))
        assertFalse(SchedulerSuggestions.isSignificantChange(400, 439, juzPages = 20))
        assertTrue(SchedulerSuggestions.isSignificantChange(400, 440, juzPages = 20))
        assertTrue(SchedulerSuggestions.isSignificantChange(400, 360, juzPages = 20))
    }

    @Test
    fun noSuggestionWhileSettingsStillMatch() {
        assertNull(SchedulerSuggestions.suggestion(setUp(300), 300, today))
        assertNull(SchedulerSuggestions.suggestion(setUp(300), 310, today.plusDays(3)))
    }

    @Test
    fun threeMoreJuzSuggestsNewValuesWithTheReason() {
        val suggestion = SchedulerSuggestions.suggestion(setUp(540), 600, today.plusDays(2))
        assertNotNull(suggestion)
        suggestion!!
        assertEquals(15, suggestion.rotationDays)
        assertEquals(40, suggestion.dailyGoal)
        assertEquals("You've memorized 3 more juz since these were set.", suggestion.reason)
    }

    @Test
    fun dismissedValuesAreNotSuggestedAgainUntilAnotherSignificantChange() {
        val first = SchedulerSuggestions.suggestion(setUp(540), 600, today)!!
        val dismissed = SchedulerSuggestions.dismiss(setUp(540), first, today)
        assertNull(SchedulerSuggestions.suggestion(dismissed, 600, today.plusDays(40)))
        assertNull(SchedulerSuggestions.suggestion(dismissed, 604, today.plusDays(1)))
    }

    @Test
    fun monthlyCheckSuggestsGradualChangesBelowTheThreshold() {
        // 280 → 290 pages: not significant, but a longer cycle than recommended was set.
        val settings = setUp(280).copy(rotationDays = 20)
        assertNull(SchedulerSuggestions.suggestion(settings, 290, today.plusDays(10)))
        assertNotNull(SchedulerSuggestions.suggestion(settings, 290, today.plusDays(30)))
    }

    @Test
    fun theRecommendedPlanIsOfferedAfterADismissalAndAfterAHandSetChange() {
        // Matching values: nothing to offer.
        assertNull(SchedulerSuggestions.recommendation(setUp(300), 300))

        val first = SchedulerSuggestions.suggestion(setUp(540), 600, today)!!
        val dismissed = SchedulerSuggestions.dismiss(setUp(540), first, today)
        assertNull(SchedulerSuggestions.suggestion(dismissed, 600, today.plusDays(1)))
        val line = SchedulerSuggestions.recommendation(dismissed, 600)!!
        assertEquals(first.key, line.key)
        assertEquals("Recommended for 600 pages.", line.reason)

        // A longer cycle set by hand: no card until the monthly check, but the line is there at once.
        val handSet = SchedulerSuggestions.setByHand(setUp(300).copy(rotationDays = 25), 300, today)
        assertNull(SchedulerSuggestions.suggestion(handSet, 300, today.plusDays(1)))
        val offered = SchedulerSuggestions.recommendation(handSet, 300)!!
        assertEquals(14, offered.rotationDays)
        val accepted = SchedulerSuggestions.accept(handSet, offered, today)
        assertNull(SchedulerSuggestions.recommendation(accepted, 300))
    }

    @Test
    fun aHigherGoalSetByHandIsNotAskedToGoDown() {
        val higherGoal = SchedulerSuggestions.setByHand(setUp(300).copy(dailyGoal = 30), 300, today)
        val shorterCycle = SchedulerSuggestions.setByHand(setUp(300).copy(rotationDays = 8), 300, today)
        for (settings in listOf(higherGoal, shorterCycle)) {
            assertTrue(SchedulerSuggestions.higherGoalSetByHand(settings))
            // Not at the monthly check, nor after memorizing more...
            assertNull(SchedulerSuggestions.suggestion(settings, 300, today.plusDays(31)))
            assertNull(SchedulerSuggestions.suggestion(settings, 340, today.plusDays(2)))
            // ...but the quiet line still offers the recommended plan.
            assertNotNull(SchedulerSuggestions.recommendation(settings, 300))
        }
        // A suggestion that raises the goal still comes. 30 a day on a 20-day cycle, set by hand at
        // 300 pages, gives 31 a day for the whole Quran, which needs 41.
        val longCycle = SchedulerSuggestions.setByHand(setUp(300).copy(rotationDays = 20, dailyGoal = 30), 300, today)
        assertTrue(SchedulerSuggestions.higherGoalSetByHand(longCycle))
        val raise = SchedulerSuggestions.suggestion(longCycle, 604, today.plusDays(2))
        assertNotNull(raise)
        assertEquals(41, raise!!.dailyGoal)
    }

    @Test
    fun recommendedValuesAreNotAHigherGoalSetByHand() {
        assertFalse(SchedulerSuggestions.higherGoalSetByHand(setUp(300)))
        assertFalse(SchedulerSuggestions.higherGoalSetByHand(UserSettings(onboardingCompleted = true, rotationDays = 14)))
        val accepted = SchedulerSuggestions.accept(setUp(40), SchedulerSuggestions.suggestion(setUp(40), 200, today)!!, today)
        assertFalse(SchedulerSuggestions.higherGoalSetByHand(accepted))
    }

    @Test
    fun acceptingSavesTheValuesAndResetsTheBasis() {
        val suggestion = SchedulerSuggestions.suggestion(setUp(40), 200, today)!!
        val accepted = SchedulerSuggestions.accept(setUp(40), suggestion, today)
        assertEquals(suggestion.rotationDays, accepted.rotationDays)
        assertEquals(suggestion.dailyGoal, accepted.effectiveDailyGoal(200))
        assertEquals(200, accepted.schedulerSettingsBasisPages)
        assertNull(SchedulerSuggestions.suggestion(accepted, 200, today))
    }

    @Test
    fun upgradedUsersWithOldDefaultsGetOneSuggestion() {
        val upgraded = UserSettings(onboardingCompleted = true, rotationDays = 14)
        val suggestion = SchedulerSuggestions.suggestion(upgraded, 604, today)
        assertNotNull(suggestion)
        assertEquals("Review cycle: 14 → 15 days. Daily goal: 44 → 41 pages a day.", suggestion!!.changes)
    }

    @Test
    fun reviewPlanLine() {
        assertEquals(
            "About 41 pages a day, all 30 juz every 15 days",
            describeReviewPlan(604, UserSettings().withRecommendedScheduler(604))
        )
        assertEquals("About 1 page a day, all 5 pages every 5 days", describeReviewPlan(5, UserSettings().withRecommendedScheduler(5)))
    }

    /** As setup does when the mushaf is changed there: the same ayahs in the new pages, and a new plan. */
    private fun plan(layout: MushafType, juz: IntRange): String {
        val madinah = juz.flatMap { PageLayouts.madinah.pagesForJuz(it) }
        val pages = LayoutConversion(PageLayouts.madinah, PageLayouts.of(layout)).memorizedPages(madinah).pages.size
        return describeReviewPlan(pages, UserSettings(mushafType = layout).withRecommendedScheduler(pages))
    }

    @Test
    fun theSameJuzGetTheSameCycleInEveryMushaf() {
        val plans = listOf(2..2, 1..5, 1..30).map { juz -> MushafType.supported.map { plan(it, juz) } }
        assertEquals(
            listOf(
                listOf(
                    "About 4 pages a day, all 20 pages every 5 days",
                    "About 4 pages a day, all 20 pages every 5 days",
                    "About 6 pages a day, all 28 pages every 5 days"
                ),
                listOf(
                    "About 10 pages a day, all 101 pages every 11 days",
                    "About 10 pages a day, all 101 pages every 11 days",
                    "About 13 pages a day, all 139 pages every 11 days"
                ),
                listOf(
                    "About 41 pages a day, all 30 juz every 15 days",
                    "About 41 pages a day, all 30 juz every 15 days",
                    "About 57 pages a day, all 30 juz every 15 days"
                )
            ),
            plans
        )
    }

    /** Juz aren't all the same size and a page is memorized or not, so some amounts come out a day apart. */
    @Test
    fun anyRunOfJuzGetsTheSameCycleWithinADay() {
        for (layout in MushafType.supported) {
            val conversion = LayoutConversion(PageLayouts.madinah, PageLayouts.of(layout))
            for (first in 1..30) for (last in first..30) {
                val pages = (first..last).flatMap { PageLayouts.madinah.pagesForJuz(it) }
                val converted = conversion.memorizedPages(pages).pages.size
                val expected = UserSettings().withRecommendedScheduler(pages.size).rotationDays
                val cycle = UserSettings(mushafType = layout).withRecommendedScheduler(converted).rotationDays
                assertTrue("$layout, juz $first to $last: $cycle, not $expected", cycle in expected - 1..expected + 1)
            }
        }
    }

    @Test
    fun aJuzIsTwentyEightPagesWithThirteenLines() {
        val settings = setUp(280, MushafType.INDOPAK_13)
        assertNull(SchedulerSuggestions.suggestion(settings, 280 + 27, today.plusDays(2)))
        assertFalse(SchedulerSuggestions.isCheckDue(settings, 280 + 27, today.plusDays(2)))
        assertTrue(SchedulerSuggestions.isCheckDue(settings, 280 + 28, today.plusDays(2)))
        val whole = SchedulerSuggestions.suggestion(setUp(756, MushafType.INDOPAK_13), 840, today.plusDays(2))!!
        assertEquals("You've memorized 3 more juz since these were set.", whole.reason)
        assertEquals("Review cycle: 14 → 15 days. Daily goal: 60 → 56 pages a day.", whole.changes)
    }

    /** Before the plan went by amount, 13 lines gave a 21-day cycle. It stays until the user takes the new one. */
    @Test
    fun anEarlierThirteenLinePlanIsKeptAndTheNewOneOffered() {
        val earlier = setUp(847, MushafType.INDOPAK_13).copy(rotationDays = 21)
        assertEquals("About 41 pages a day, all 30 juz every 21 days", describeReviewPlan(847, earlier))
        assertNull(SchedulerSuggestions.suggestion(earlier, 847, today.plusDays(1)))
        val offered = SchedulerSuggestions.recommendation(earlier, 847)!!
        assertEquals("Review cycle: 21 → 15 days. Daily goal: 41 → 57 pages a day.", offered.changes)
        assertEquals(offered.key, SchedulerSuggestions.suggestion(earlier, 847, today.plusDays(30))!!.key)
        assertNull(SchedulerSuggestions.recommendation(SchedulerSuggestions.accept(earlier, offered, today), 847))
    }
}
