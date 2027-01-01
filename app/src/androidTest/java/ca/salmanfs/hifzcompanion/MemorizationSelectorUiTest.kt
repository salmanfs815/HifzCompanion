package ca.salmanfs.hifzcompanion

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.assert
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.StateRestorationTester
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTextReplacement
import androidx.compose.ui.text.AnnotatedString
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.core.ui.LocalPageLayout
import com.hifzcompanion.core.ui.MemorizationSelector
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MemorizationSelectorUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private var selection: List<Int> = emptyList()

    private fun showSelector(
        initial: List<Int>, showSelectAll: Boolean = true, applyTypedPages: Boolean = false,
        layout: PageLayout = PageLayouts.madinah
    ) {
        selection = initial
        composeRule.setContent {
            HifzCompanionTheme {
                var pages by remember { mutableStateOf(initial) }
                CompositionLocalProvider(LocalPageLayout provides layout) {
                    MemorizationSelector(
                        selectedPages = pages,
                        onSelectionChange = { pages = it; selection = it },
                        modifier = Modifier.fillMaxSize(),
                        showSelectAll = showSelectAll,
                        applyTypedPages = applyTypedPages
                    )
                }
            }
        }
    }

    @Test fun juzTabSelectsAndClearsEveryPage() {
        showSelector(listOf(10, 11))
        composeRule.onNodeWithText("Juz").performClick()
        composeRule.onNodeWithText("Select all").performClick()
        composeRule.onNodeWithText("604 pages selected").assertIsDisplayed()
        assertEquals((1..604).toList(), selection)
        composeRule.onNodeWithText("Juz 1").assertIsOn()
        composeRule.onNodeWithText("Select all").assertIsNotEnabled()

        composeRule.onNodeWithText("Clear all").performClick()
        composeRule.onNodeWithText("0 pages selected").assertIsDisplayed()
        assertEquals(emptyList<Int>(), selection)
        composeRule.onNodeWithText("Juz 1").assertIsOff()
        composeRule.onNodeWithText("Clear all").assertIsNotEnabled()
    }

    @Test fun surahTabSelectsAndClearsEveryPage() {
        showSelector(emptyList())
        composeRule.onNodeWithText("Surahs").performClick()
        composeRule.onNodeWithText("Select all").performClick()
        composeRule.onNodeWithText("604 pages selected").assertIsDisplayed()
        composeRule.onNodeWithText("1. Al-Fatihah", substring = true).assertIsOn()

        composeRule.onNodeWithText("Clear all").performClick()
        composeRule.onNodeWithText("0 pages selected").assertIsDisplayed()
        composeRule.onNodeWithText("1. Al-Fatihah", substring = true).assertIsOff()
    }

    @Test fun pagesTabHasNoSelectAll() {
        showSelector(emptyList())
        composeRule.onNodeWithText("Select all").assertDoesNotExist()
        composeRule.onNodeWithText("Juz").performClick()
        composeRule.onNodeWithText("Select all").assertIsDisplayed()
    }

    @Test fun selectAllCanBeTurnedOff() {
        showSelector(emptyList(), showSelectAll = false)
        composeRule.onNodeWithText("Juz").performClick()
        composeRule.onNodeWithText("Select all").assertDoesNotExist()
        composeRule.onNodeWithText("Clear all").assertDoesNotExist()
    }

    @Test fun typedPagesAreSelectedAsTheyAreTyped() {
        showSelector(emptyList(), applyTypedPages = true)
        composeRule.onNodeWithText("Add these pages").assertDoesNotExist()

        composeRule.onNodeWithText("First page").performTextInput("584")
        composeRule.onNodeWithText("1 page selected").assertExists()
        assertEquals(listOf(584), selection)

        // Half typed, 584 to 5 must not become the 580 pages between them.
        composeRule.onNodeWithText("Last page").performTextInput("5")
        composeRule.onNodeWithText("0 pages selected").assertExists()
        composeRule.onNodeWithText("The last page comes before the first page.").assertExists()
        composeRule.onNodeWithText("Last page").performTextInput("86")
        composeRule.onNodeWithText("3 pages selected").assertExists()
        assertEquals(listOf(584, 585, 586), selection)

        composeRule.onNodeWithText("Last page").performTextReplacement("605")
        composeRule.onNodeWithText("Pages go from 1 to 604.").assertExists()
        assertEquals(emptyList<Int>(), selection)
    }

    @Test fun changingAnIndividualPageClearsTheTypedNumbers() {
        showSelector(emptyList(), applyTypedPages = true)
        composeRule.onNodeWithText("First page").performTextInput("1")
        composeRule.onNodeWithText("Last page").performTextInput("3")
        // Through accessibility actions, since a tap can miss while the keyboard moves the screen.
        composeRule.onNodeWithText("Edit individual pages").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNode(hasText("2") and hasClickAction() and !hasSetTextAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("2 pages selected").assertExists()
        assertEquals(listOf(1, 3), selection)
        composeRule.onNodeWithText("First page").assert(hasEditableText(""))
        composeRule.onNodeWithText("Last page").assert(hasEditableText(""))
    }

    @Test fun typedPagesAreSelectedAgainWhenOnlyTheNumbersWereRestored() {
        // As when Android closes the app in the background: saved state comes back, view models don't.
        val restoration = StateRestorationTester(composeRule)
        restoration.setContent {
            HifzCompanionTheme {
                var pages by remember { mutableStateOf(emptyList<Int>()) }
                MemorizationSelector(
                    selectedPages = pages,
                    onSelectionChange = { pages = it; selection = it },
                    modifier = Modifier.fillMaxSize(),
                    applyTypedPages = true
                )
            }
        }
        composeRule.onNodeWithText("First page").performTextInput("584")
        composeRule.onNodeWithText("1 page selected").assertExists()
        restoration.emulateSavedInstanceStateRestore()
        composeRule.onNodeWithText("1 page selected").assertExists()
        assertEquals(listOf(584), selection)
    }

    /** Setup and Current memorization: the selection is every memorized page, so typed pages add to it and never replace it. */
    @Test fun whereTypedPagesNeedTheButtonTheyAreAddedToTheSelection() {
        showSelector((1..40).toList())
        composeRule.onNodeWithText("First page").performTextInput("510")
        composeRule.onNodeWithText("Last page").performTextInput("512")
        composeRule.onNodeWithText("40 pages selected").assertExists()
        assertEquals((1..40).toList(), selection)

        composeRule.onNodeWithText("Add these pages").performSemanticsAction(SemanticsActions.OnClick)
        composeRule.onNodeWithText("43 pages selected").assertExists()
        assertEquals((1..40) + listOf(510, 511, 512), selection)
        // Ready for the next pages.
        composeRule.onNodeWithText("First page").assert(hasEditableText(""))
        composeRule.onNodeWithText("Last page").assert(hasEditableText(""))

        // One number is enough, and a wrong one says why it can't be added.
        composeRule.onNodeWithText("First page").performTextInput("604")
        composeRule.onNodeWithText("Add these pages").performSemanticsAction(SemanticsActions.OnClick)
        assertEquals((1..40) + listOf(510, 511, 512, 604), selection)
        composeRule.onNodeWithText("First page").performTextInput("605")
        composeRule.onNodeWithText("Pages go from 1 to 604.").assertExists()
        composeRule.onNodeWithText("Add these pages").assertIsNotEnabled()
    }

    private fun hasEditableText(text: String) =
        SemanticsMatcher.expectValue(SemanticsProperties.EditableText, AnnotatedString(text))

    /** IndoPak pages are shown and typed with the numbers printed on them, one more than their place. */
    @Test fun indoPakPagesUseTheNumbersInTheMushaf() {
        showSelector(emptyList(), applyTypedPages = true, layout = PageLayouts.of(MushafType.INDOPAK_13))
        composeRule.onNodeWithText("First page").performTextInput("848")
        composeRule.onNodeWithText("1 page selected").assertExists()
        assertEquals(listOf(847), selection)
        composeRule.onNodeWithText("First page").performTextReplacement("849")
        composeRule.onNodeWithText("Pages go from 2 to 848.").assertExists()

        composeRule.onNodeWithText("Juz").performClick()
        composeRule.onNodeWithText("Pages 2–28").assertExists()
        composeRule.onNodeWithText("Select all").performClick()
        composeRule.onNodeWithText("847 pages selected").assertExists()
        composeRule.onNodeWithText("Surahs").performClick()
        composeRule.onNodeWithText("Page 2").assertExists()
    }

    @Test fun aPageRangeUsesTheNumbersInTheMushaf() {
        showSelector(emptyList(), layout = PageLayouts.of(MushafType.INDOPAK_15))
        composeRule.onNodeWithText("First page").performTextInput("587")
        composeRule.onNodeWithText("Last page").performTextInput("611")
        composeRule.onNodeWithText("Add these pages").performClick()
        assertEquals((586..610).toList(), selection)
    }
}
