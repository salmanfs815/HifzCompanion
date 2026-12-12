package ca.salmanfs.hifzcompanion

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.salmanfs.hifzcompanion.ui.summary.WeeklySummaryCardView
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.domain.models.WeeklySummary
import com.hifzcompanion.core.domain.summary.WeeklySummaryCard
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

class WeeklySummaryUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private val end = LocalDate.of(2026, 12, 6)
    private val week = WeeklySummary(end.minusDays(6), end, healthScore = 82, pagesReviewed = 120, strong = 70, good = 20, weak = 7, failed = 3, newlyMemorized = 4, daysWithoutReviews = 1)

    @Test fun showsTheWeekAndArrowsAgainstLastWeek() {
        var dismissed = false
        val previous = week.copy(weekStart = end.minusDays(13), weekEnd = end.minusDays(7), pagesReviewed = 98)
        composeRule.setContent {
            HifzCompanionTheme {
                WeeklySummaryCardView(WeeklySummaryCard(week, previous, previousHealthScore = 78), onDismiss = { dismissed = true })
            }
        }
        composeRule.onNodeWithText("Week of", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("120 pages reviewed (last week 98)").assertIsDisplayed()
        composeRule.onNodeWithText("4 pages newly memorized").assertIsDisplayed()
        composeRule.onNodeWithText("1 day with no reviews").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("up from last week").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Dismiss weekly summary").performClick()
        assertTrue(dismissed)
    }

    @Test fun firstWeekHasNoArrows() {
        composeRule.setContent {
            HifzCompanionTheme { WeeklySummaryCardView(WeeklySummaryCard(week, previous = null)) }
        }
        composeRule.onNodeWithText("Health score").assertIsDisplayed()
        composeRule.onNodeWithText("120 pages reviewed").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("up from last week").assertDoesNotExist()
        composeRule.onNodeWithContentDescription("down from last week").assertDoesNotExist()
    }
}
