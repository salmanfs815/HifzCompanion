package ca.salmanfs.hifzcompanion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import ca.salmanfs.hifzcompanion.ui.onboarding.LayoutStep
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.quran.ConvertedPages
import com.hifzcompanion.core.domain.usecase.LayoutSwitchPreview
import com.hifzcompanion.settings.ui.LayoutSwitchDialog
import com.hifzcompanion.settings.ui.MushafLayoutSection
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Choosing the mushaf layout, at setup and in Settings. */
class MushafLayoutUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private var settings by mutableStateOf(UserSettings())

    @Test fun setupOffersEveryLayoutWithAPageToCheck() {
        composeRule.setContent {
            HifzCompanionTheme {
                LayoutStep(
                    selected = settings.mushafType,
                    layout = settings.pageLayout,
                    onLayout = { settings = UserSettings(mushafType = it) },
                    onFirstPageNumber = { settings = settings.copy(firstPageNumber = it) }
                )
            }
        }
        composeRule.onNodeWithText("Which mushaf (printed Quran) do you use?").assertExists()
        composeRule.onNodeWithText("Madinah, 15 lines", substring = true).assertIsSelected()
        composeRule.onNodeWithText("Get Quran for Android").assertExists()
        composeRule.onNodeWithText("Al-Fatihah is on", substring = true).assertDoesNotExist()
        checkPage(582)

        composeRule.onNodeWithText("IndoPak, 13 lines", substring = true).performScrollTo().performClick()
        composeRule.onNodeWithText("IndoPak, 13 lines", substring = true).assertIsSelected()
        composeRule.onNodeWithText("Madinah, 15 lines", substring = true).assertIsNotSelected()
        composeRule.onNodeWithText("Get Quran for Android").assertDoesNotExist()
        checkPage(819)

        // A copy numbered from 1.
        composeRule.onNodeWithText("Al-Fatihah is on", substring = true).performScrollTo().performClick()
        composeRule.onNodeWithText("Page 1").performClick()
        checkPage(818)
    }

    private fun checkPage(number: Int) =
        composeRule.onNodeWithText("To check it's your print: juz 30 starts on page $number.").assertExists()

    @Test fun settingsAskOnlyForAnotherLayout() {
        val chosen = mutableListOf<MushafType>()
        // A layout from an early version, which has always had Madinah pages.
        settings = UserSettings(mushafType = MushafType.URDU)
        composeRule.setContent {
            HifzCompanionTheme { MushafLayoutSection(settings, onLayout = { chosen += it }, onFirstPageNumber = {}) }
        }
        composeRule.onNodeWithText("Mushaf layout", substring = true).performClick()
        composeRule.onNodeWithText("IndoPak, 15 lines").performClick()
        assertEquals(listOf(MushafType.INDOPAK_15), chosen)
    }

    @Test fun theQuestionSaysWhatHappensToThePages() {
        var switched = 0
        var cancelled = 0
        val converted = ConvertedPages(pages = (1..70).toList(), partlyNew = listOf(30, 70), leftOut = listOf(71))
        composeRule.setContent {
            HifzCompanionTheme {
                LayoutSwitchDialog(
                    LayoutSwitchPreview(MushafType.INDOPAK_13, memorizedPages = 50, converted),
                    from = MushafType.MADINAH, onConfirm = { switched++ }, onDismiss = { cancelled++ }
                )
            }
        }
        composeRule.onNodeWithText("Switch to IndoPak, 13 lines?").assertExists()
        composeRule.onNodeWithText("You have 50 pages memorized. In this layout that is 70 pages", substring = true).assertExists()
        // With the numbers printed on the pages.
        composeRule.onNodeWithText("Pages 31 and 71 count as memorized, but have some ayahs", substring = true).assertExists()
        composeRule.onNodeWithText("Page 72 isn't counted", substring = true).assertExists()
        composeRule.onNodeWithText("Your Madinah, 15 lines pages are kept.", substring = true).assertExists()
        composeRule.onNodeWithText("Switch").performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(1 to 1, switched to cancelled)
    }
}
