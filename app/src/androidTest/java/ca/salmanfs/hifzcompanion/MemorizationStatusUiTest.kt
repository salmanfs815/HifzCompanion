package ca.salmanfs.hifzcompanion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.salmanfs.hifzcompanion.ui.memorization.MemorizationStatusContent
import ca.salmanfs.hifzcompanion.ui.memorization.MemorizationStatusState
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/** Saving Current memorization asks first when it would delete pages and their history. */
class MemorizationStatusUiTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private var saved = 0
    private var left = 0

    private fun show(memorized: List<Int>) {
        composeRule.setContent {
            HifzCompanionTheme {
                var state by androidx.compose.runtime.remember {
                    mutableStateOf(MemorizationStatusState(selectedPages = memorized, memorizedPages = memorized, loading = false))
                }
                MemorizationStatusContent(
                    state = state,
                    onBack = { left++ },
                    onSelect = { state = state.copy(selectedPages = it) },
                    // As the view model does: ask when pages would be removed.
                    onSave = { if (state.removedPages > 0) state = state.copy(confirmRemoving = state.removedPages) else saved++ },
                    onConfirmSave = { state = state.copy(confirmRemoving = 0); saved++ },
                    onCancelSave = { state = state.copy(confirmRemoving = 0) }
                )
            }
        }
    }

    @Test fun clearAllThenSaveAsksBeforeDeletingEverything() {
        show((1..40).toList())
        composeRule.onNodeWithText("Juz").performClick()
        composeRule.onNodeWithText("Clear all").performClick()
        composeRule.onNodeWithText("Save changes").performClick()
        composeRule.onNodeWithText("Remove 40 pages?").assertIsDisplayed()
        composeRule.onNodeWithText("Cancel").performClick()
        composeRule.onNodeWithText("Remove 40 pages?").assertDoesNotExist()
        assertEquals(0, saved)

        composeRule.onNodeWithText("Save changes").performClick()
        composeRule.onNodeWithText("Remove").performClick()
        assertEquals(1, saved)
    }

    @Test fun leavingAsksOnlyWhenThereAreChangesToLose() {
        show((1..40).toList())
        // Nothing changed yet: nothing to save, and Back just leaves.
        composeRule.onNodeWithText("Save changes").assertIsNotEnabled()
        composeRule.onNodeWithContentDescription("Back").performClick()
        assertEquals(1, left)

        composeRule.onNodeWithText("Juz").performClick()
        composeRule.onNodeWithText("Select all").performClick()
        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Leave without saving?").assertIsDisplayed()
        composeRule.onNodeWithText("Keep editing").performClick()
        assertEquals(1, left)
        composeRule.onNodeWithText("604 pages selected").assertIsDisplayed()

        composeRule.onNodeWithContentDescription("Back").performClick()
        composeRule.onNodeWithText("Leave").performClick()
        assertEquals(2, left)
        assertEquals(0, saved)
    }

    @Test fun addingPagesSavesWithoutAsking() {
        show((1..40).toList())
        composeRule.onNodeWithText("Juz").performClick()
        composeRule.onNodeWithText("Select all").performClick()
        composeRule.onNodeWithText("Save changes").performClick()
        composeRule.onNodeWithText("pages?", substring = true).assertDoesNotExist()
        assertEquals(1, saved)
    }
}
