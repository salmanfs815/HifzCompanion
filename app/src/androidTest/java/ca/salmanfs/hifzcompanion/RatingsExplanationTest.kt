package ca.salmanfs.hifzcompanion

import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ca.salmanfs.hifzcompanion.ui.review.ReviewContent
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.scheduler.models.ReviewResult
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** The info button beside the rating question in a review session. ManualLogTest has the log screen's. */
class RatingsExplanationTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    @Test
    fun explainsEveryRatingWithoutRatingThePage() {
        val rated = mutableListOf<ReviewResult>()
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            HifzCompanionTheme {
                ReviewContent(pageId = 20, current = 1, total = 2, daysAhead = 0, onRate = { rated += it }, onSkip = {})
            }
        }
        composeRule.onNodeWithText(TITLE).assertDoesNotExist()
        composeRule.onNodeWithContentDescription(TITLE).performScrollTo().performClick()

        // Still open after the screen is recreated, as when the phone is turned.
        restoration.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithText(TITLE).assertIsDisplayed()
        for (meaning in listOf(
            "Fluent and confident.",
            "Correct with minor hesitation.",
            "Needed prompting or hesitated repeatedly.",
            "Could not complete it reliably."
        )) composeRule.onNodeWithText(meaning).performScrollTo().assertIsDisplayed()

        composeRule.onNodeWithText("Got it").performClick()
        composeRule.onNodeWithText(TITLE).assertDoesNotExist()
        assertEquals(emptyList<ReviewResult>(), rated)

        composeRule.onNodeWithText("Weak").performScrollTo().performClick()
        assertEquals(listOf(ReviewResult.WEAK), rated)
    }

    private companion object {
        const val TITLE = "What the ratings mean"
    }
}
