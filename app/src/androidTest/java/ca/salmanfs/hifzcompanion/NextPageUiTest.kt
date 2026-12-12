package ca.salmanfs.hifzcompanion

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.salmanfs.hifzcompanion.ui.dashboard.NextToMemorizeCard
import ca.salmanfs.hifzcompanion.ui.onboarding.OnboardingUiState
import ca.salmanfs.hifzcompanion.ui.onboarding.PlanStep
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.domain.models.MemorizationDirection
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.scheduling.SuggestedPage
import com.hifzcompanion.core.domain.usecase.NextPagesToday
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class NextPageUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    @Test fun planStepShowsTheInferredPlanAndEachPartCanBeChanged() {
        var direction: MemorizationDirection? = null
        composeRule.setContent {
            HifzCompanionTheme {
                PlanStep(
                    state = OnboardingUiState(
                        currentStep = 3,
                        memorizedPages = (582..604).toList(),
                        reviewPlan = "About 3 pages a day, all 23 pages every 7 days",
                        memorizeBy = MemorizeBy.JUZ,
                        firstSuggestion = SuggestedPage(562, "Juz 29, page 562 (1 of 20) · Al-Mulk")
                    ),
                    onDirection = { direction = it },
                    onMemorizeBy = {},
                    onPagesPerDay = {}
                )
            }
        }
        composeRule.onNodeWithText("based on the pages you've memorized", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("First page to memorize: Juz 29, page 562", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Backward from An-Nas").performClick()
        composeRule.onNodeWithText("Forward from Al-Fatihah").performClick()
        assertEquals(MemorizationDirection.FORWARD, direction)
    }

    @Test fun nextPageCanBeMarkedMemorized() {
        var marked = 0
        composeRule.setContent {
            HifzCompanionTheme {
                NextToMemorizeCard(
                    NextPagesToday(listOf(SuggestedPage(580, "Surah Al-Mursalat, page 580 (1 of 2)")), 0, 1, null),
                    onMarkMemorized = { marked = it }
                )
            }
        }
        composeRule.onNodeWithText("Surah Al-Mursalat, page 580 (1 of 2)").assertIsDisplayed()
        composeRule.onNodeWithText("Mark as memorized").performClick()
        assertEquals(580, marked)
    }

    @Test fun doneForTodayShowsWhatComesNext() {
        composeRule.setContent {
            HifzCompanionTheme {
                NextToMemorizeCard(NextPagesToday(emptyList(), 1, 1, SuggestedPage(581, "Surah Al-Mursalat, page 581 (2 of 2)")), onMarkMemorized = {})
            }
        }
        composeRule.onNodeWithText("Done for today. Next: Surah Al-Mursalat, page 581 (2 of 2)").assertIsDisplayed()
    }
}
