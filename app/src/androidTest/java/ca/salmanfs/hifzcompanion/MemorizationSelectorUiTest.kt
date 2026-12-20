package ca.salmanfs.hifzcompanion

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.ui.MemorizationSelector
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

class MemorizationSelectorUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private var selection: List<Int> = emptyList()

    private fun showSelector(initial: List<Int>, showSelectAll: Boolean = true) {
        selection = initial
        composeRule.setContent {
            HifzCompanionTheme {
                var pages by remember { mutableStateOf(initial) }
                MemorizationSelector(
                    selectedPages = pages,
                    onSelectionChange = { pages = it; selection = it },
                    modifier = Modifier.fillMaxSize(),
                    showSelectAll = showSelectAll
                )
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
}
