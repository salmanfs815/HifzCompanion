package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SchedulerSuggestionsTest {
    private val today = LocalDate.of(2026, 12, 11)
    private fun setUp(pages: Int) = UserSettings(onboardingCompleted = true)
        .withRecommendedScheduler(pages)
        .copy(schedulerSettingsBasisPages = pages, schedulerSettingsCheckedOn = today.toString())

    @Test
    fun significantChangeIsAJuzOrTenPercentWhicheverIsLarger() {
        assertFalse(SchedulerSuggestions.isSignificantChange(100, 119))
        assertTrue(SchedulerSuggestions.isSignificantChange(100, 120))
        assertFalse(SchedulerSuggestions.isSignificantChange(400, 439))
        assertTrue(SchedulerSuggestions.isSignificantChange(400, 440))
        assertTrue(SchedulerSuggestions.isSignificantChange(400, 360))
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
}
