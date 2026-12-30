package ca.salmanfs.hifzcompanion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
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
import com.hifzcompanion.core.ui.SamplePagesScreen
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
        val opened = mutableListOf<MushafType>()
        composeRule.setContent {
            HifzCompanionTheme {
                LayoutStep(
                    selected = settings.mushafType,
                    layout = settings.pageLayout,
                    onLayout = { settings = UserSettings(mushafType = it) },
                    onFirstPageNumber = { settings = settings.copy(firstPageNumber = it) },
                    onOpenSample = { opened += it }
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

        // Its sample page opens without choosing it. The app to read from has the same pages, numbered from 2.
        composeRule.onNodeWithContentDescription("Sample page, IndoPak, 15 lines").performScrollTo().performClick()
        assertEquals(listOf(MushafType.INDOPAK_15), opened)
        composeRule.onNodeWithText("IndoPak, 15 lines", substring = true).assertIsNotSelected().performScrollTo().performClick()
        composeRule.onNodeWithText("Get Quran - Naskh").assertExists()
        composeRule.onNodeWithText("with the same page numbers.", substring = true).assertExists()
        settings = settings.copy(firstPageNumber = 1)
        composeRule.onNodeWithText("Its page numbers are one higher than yours.", substring = true).assertExists()
        checkPage(586)
    }

    /** IndoPak copies are numbered in two ways, so the sample asks, and the answer sets the numbering. */
    @Test fun aSamplePageIsChosenByTheNumberOnIt() {
        val chosen = mutableListOf<Pair<MushafType, Int>>()
        var closed = 0
        composeRule.setContent {
            HifzCompanionTheme {
                SamplePagesScreen(
                    first = MushafType.INDOPAK_15, selected = MushafType.MADINAH, firstPageNumber = 1,
                    onChoose = { type, number -> chosen += type to number }, onClose = { closed++ }
                )
            }
        }
        composeRule.onNodeWithText("IndoPak, 15 lines").assertIsSelected()
        composeRule.onNodeWithText("Page 587").performScrollToIfNeeded().performClick()
        composeRule.onNodeWithText("Page 586").performScrollToIfNeeded().performClick()

        composeRule.onNodeWithText("IndoPak, 13 lines").performClick()
        composeRule.onNodeWithText("Page 819").performScrollToIfNeeded().performClick()
        composeRule.onNodeWithText("Page 818").performScrollToIfNeeded().performClick()

        composeRule.onNodeWithText("Madinah, 15 lines").performClick()
        composeRule.onNodeWithText("juz 30 starts on page 582", substring = true).assertExists()
        composeRule.onNodeWithText("Keep this mushaf").performScrollToIfNeeded().performClick()
        assertEquals(
            listOf(
                MushafType.INDOPAK_15 to 2, MushafType.INDOPAK_15 to 1,
                MushafType.INDOPAK_13 to 2, MushafType.INDOPAK_13 to 1, MushafType.MADINAH to 1
            ),
            chosen
        )
        composeRule.onNodeWithContentDescription("Close").performClick()
        assertEquals(1, closed)
    }

    /** On a screen with room for the page and the question, nothing scrolls. */
    private fun SemanticsNodeInteraction.performScrollToIfNeeded() = apply { runCatching { performScrollTo() } }

    private fun checkPage(number: Int) =
        composeRule.onNodeWithText("To check it's your print: juz 30 starts on page $number.").assertExists()

    @Test fun settingsAskOnlyForAnotherLayout() {
        val chosen = mutableListOf<MushafType>()
        // A layout from an early version, which has always had Madinah pages.
        settings = UserSettings(mushafType = MushafType.URDU)
        var samples = 0
        composeRule.setContent {
            HifzCompanionTheme { MushafLayoutSection(settings, onLayout = { chosen += it }, onFirstPageNumber = {}, onOpenSamples = { samples++ }) }
        }
        composeRule.onNodeWithText("Mushaf layout", substring = true).performClick()
        composeRule.onNodeWithText("IndoPak, 15 lines").performClick()
        assertEquals(listOf(MushafType.INDOPAK_15), chosen)
        composeRule.onNodeWithText("Compare sample pages").performClick()
        assertEquals(1, samples)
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

    @Test fun theQuestionNamesPagesAsNumberedInTheCopy() {
        composeRule.setContent {
            HifzCompanionTheme {
                LayoutSwitchDialog(
                    LayoutSwitchPreview(
                        MushafType.INDOPAK_13, memorizedPages = 50, ConvertedPages((1..70).toList(), listOf(30), emptyList()),
                        firstPageNumber = 1
                    ),
                    from = MushafType.MADINAH, onConfirm = {}, onDismiss = {}
                )
            }
        }
        composeRule.onNodeWithText("Page 30 counts as memorized", substring = true).assertExists()
    }
}
