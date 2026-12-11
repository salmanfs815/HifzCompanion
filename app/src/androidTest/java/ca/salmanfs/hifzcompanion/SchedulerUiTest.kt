package ca.salmanfs.hifzcompanion

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.salmanfs.hifzcompanion.ui.dashboard.SchedulerSuggestionCard
import ca.salmanfs.hifzcompanion.ui.review.ReviewContent
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

class SchedulerUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    @Test fun tappingTheExtraLabelAsksForTheExplanation() {
        var taps = 0
        composeRule.setContent {
            HifzCompanionTheme {
                ReviewContent(pageId = 12, current = 1, total = 3, daysAhead = 4, onRate = {}, onSkip = {}, onExtraLabel = { taps++ })
            }
        }
        composeRule.onNodeWithText("Extra · due in 4 days", substring = true).assertIsDisplayed().performClick()
        assertEquals(1, taps)
    }

    @Test fun suggestionShowsWhatChangesAndWhy() {
        var accepted = false
        val suggestion = SchedulerSuggestion(
            rotationDays = 15, dailyGoal = 40, currentRotationDays = 14, currentDailyGoal = 39,
            memorizedPages = 600, reason = "You've memorized 3 more juz since these were set."
        )
        composeRule.setContent {
            HifzCompanionTheme {
                SchedulerSuggestionCard(suggestion, onAccept = { accepted = true }, onDismiss = {})
            }
        }
        composeRule.onNodeWithText("3 more juz", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Review cycle: 14 → 15 days", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Not now").assertIsDisplayed()
        composeRule.onNodeWithText("Use these").performClick()
        assertTrue(accepted)
    }
}
