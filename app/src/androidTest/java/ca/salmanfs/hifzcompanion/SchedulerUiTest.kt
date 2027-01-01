package ca.salmanfs.hifzcompanion

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasProgressBarRangeInfo
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.salmanfs.hifzcompanion.ui.dashboard.SchedulerSuggestionCard
import ca.salmanfs.hifzcompanion.ui.review.ReviewContent
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.scheduling.ReviewHistoryStats
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestion
import com.hifzcompanion.settings.ui.SchedulerSettingsSection
import org.junit.Assert.assertNull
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

    // The whole Quran on the old 14-day default: 15 days and 41 a day are recommended.
    private val oldDefaults = UserSettings(onboardingCompleted = true, rotationDays = 14, schedulerSettingsBasisPages = 604)

    @Test fun theRecommendedPlanLineAppliesTheValues() {
        var accepted: SchedulerSuggestion? = null
        composeRule.setContent {
            HifzCompanionTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { SchedulerSettingsSection(
                    settings = oldDefaults, memorizedPages = 604, suggestion = null,
                    onAcceptSuggestion = { accepted = it }, onDismissSuggestion = {},
                    onRotationDays = {}, onDailyGoal = {}
                ) }
            }
        }
        composeRule.onNodeWithText("Recommended for 604 pages: 15-day cycle, 41 pages a day").performScrollTo().assertIsDisplayed()
        composeRule.onNodeWithText("Use these").performScrollTo().performClick()
        assertEquals(15, accepted?.rotationDays)
        assertEquals(41, accepted?.dailyGoal)
    }

    @Test fun theThirteenLinePlanIsInItsOwnPages() {
        composeRule.setContent {
            HifzCompanionTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { SchedulerSettingsSection(
                    settings = UserSettings(onboardingCompleted = true, mushafType = MushafType.INDOPAK_13, rotationDays = 15),
                    memorizedPages = 847, suggestion = null,
                    onAcceptSuggestion = {}, onDismissSuggestion = {},
                    onRotationDays = {}, onDailyGoal = {}
                ) }
            }
        }
        composeRule.onNodeWithText("About 57 pages a day, all 30 juz every 15 days.").assertIsDisplayed()
        // The slider goes up to 3 juz a day, as it does for Madinah.
        composeRule.onNode(hasProgressBarRangeInfo(ProgressBarRangeInfo(57f, 1f..84f))).assertExists()
        composeRule.onNodeWithText("Recommended for", substring = true).assertDoesNotExist()
    }

    @Test fun theLastFourWeeksAreShownOnceThereAreEnoughReviews() {
        val history = ReviewHistoryStats(
            daysSinceFirstReview = 60, reviewDays = 26, missedDays = 2, longTermReviews = 1000,
            typicalLongTermLoad = 38, lateReviews = 30, reviewsWithPreviousReview = 1000, weakOrFailedReviews = 60,
            daysBelowTarget = 4, daysWellOverTarget = 0, target = 41, rotationDays = 15, daysSinceSettingsChanged = 10
        )
        composeRule.setContent {
            HifzCompanionTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { SchedulerSettingsSection(
                    settings = oldDefaults, memorizedPages = 604, suggestion = null,
                    onAcceptSuggestion = {}, onDismissSuggestion = {},
                    onRotationDays = {}, onDailyGoal = {}, history = history
                ) }
            }
        }
        composeRule.onNodeWithText("Last 4 weeks: about 38 pages in regular review on a typical day, 3% late, 6% Weak or Failed.")
            .performScrollTo().assertIsDisplayed()
    }

    @Test fun theRecommendedPlanLineWaitsWhileTheCardShowsTheSameValues() {
        val card = SchedulerSuggestion(
            rotationDays = 15, dailyGoal = 41, currentRotationDays = 14, currentDailyGoal = 44,
            memorizedPages = 604, reason = "Based on the 604 pages you've memorized."
        )
        var accepted: SchedulerSuggestion? = null
        composeRule.setContent {
            HifzCompanionTheme {
                Column(Modifier.verticalScroll(rememberScrollState())) { SchedulerSettingsSection(
                    settings = oldDefaults, memorizedPages = 604, suggestion = card,
                    onAcceptSuggestion = { accepted = it }, onDismissSuggestion = {},
                    onRotationDays = {}, onDailyGoal = {}
                ) }
            }
        }
        composeRule.onNodeWithText("Recommended for", substring = true).assertDoesNotExist()
        composeRule.onNodeWithText("Suggested review plan").performScrollTo().assertIsDisplayed()
        assertNull(accepted)
    }
}
