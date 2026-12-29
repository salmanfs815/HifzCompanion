package ca.salmanfs.hifzcompanion

import android.Manifest
import android.os.Build
import androidx.compose.ui.test.ComposeTimeoutException
import androidx.compose.ui.test.ExperimentalTestApi
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.isRoot
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performScrollToNode
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.printToString
import androidx.test.espresso.Espresso
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/** Recreating the activity is what Android does when the phone is rotated or switches to dark mode. */
@OptIn(ExperimentalTestApi::class)
@RunWith(AndroidJUnit4::class)
class NavigationStateTest {
    @get:Rule
    val compose = createAndroidComposeRule<MainActivity>()

    @Test
    fun openScreenAndItsContentsSurviveRecreation() {
        reachDashboard()

        // The dashboard's top bar can appear before its content has loaded.
        compose.waitUntilAtLeastOneExists(hasText("Log memorization or extra review"), TIMEOUT)
        compose.onNodeWithText("Log memorization or extra review").performClick()
        compose.waitUntilAtLeastOneExists(hasText("First page"), TIMEOUT)
        compose.onNodeWithText("First page").performTextInput("510")
        compose.onNodeWithText("Last page").performTextInput("512")
        // The typed pages count straight away. On a small screen the keyboard scrolls the count away,
        // and on Android 8 the screen resizes a moment after the keyboard closes, so wait for it.
        Espresso.closeSoftKeyboard()
        try {
            compose.waitUntil(TIMEOUT) {
                runCatching { compose.onNodeWithText("3 pages selected").performScrollTo().assertIsDisplayed() }.isSuccess
            }
        } catch (e: ComposeTimeoutException) {
            // Say where the line ended up, since the emulator's screen can't be seen from CI.
            val count = runCatching { compose.onNodeWithText("3 pages selected").fetchSemanticsNode().boundsInWindow }
            val roots = compose.onAllNodes(isRoot()).fetchSemanticsNodes().map { it.boundsInWindow }
            throw AssertionError(
                "\"3 pages selected\" not displayed. Its bounds: $count, windows: $roots\n" +
                    compose.onAllNodes(isRoot(), useUnmergedTree = true).printToString(maxDepth = Int.MAX_VALUE),
                e
            )
        }

        compose.activityRule.scenario.recreate()
        compose.waitUntilAtLeastOneExists(hasText("3 pages selected"), TIMEOUT)

        compose.onNodeWithContentDescription("Back").performClick()
        compose.waitUntilAtLeastOneExists(hasText("Today's Review"), TIMEOUT)
        // On a small screen the queue cards can sit below the fold of the dashboard's grid.
        compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText("Overdue"))
        compose.waitUntilAtLeastOneExists(hasText("Overdue"), TIMEOUT)

        // A screen that takes an argument.
        compose.onNodeWithText("Overdue").performClick()
        compose.waitUntilAtLeastOneExists(hasText("No pages in this list."), TIMEOUT)
        compose.activityRule.scenario.recreate()
        compose.waitUntilAtLeastOneExists(hasText("No pages in this list."), TIMEOUT)
        compose.onNodeWithText("Overdue").assertIsDisplayed()
    }

    private fun reachDashboard() {
        if (Build.VERSION.SDK_INT >= 33) {
            val instrumentation = InstrumentationRegistry.getInstrumentation()
            instrumentation.uiAutomation.grantRuntimePermission(
                instrumentation.targetContext.packageName, Manifest.permission.POST_NOTIFICATIONS
            )
        }
        compose.waitUntilAtLeastOneExists(hasText("Skip") or hasContentDescription("Settings"), TIMEOUT)
        if (compose.onAllNodes(hasText("Skip")).fetchSemanticsNodes().isEmpty()) return
        compose.onNodeWithText("Skip").performClick()
        compose.onNodeWithText("Skip for now").performClick()
        // The mushaf layout, then the memorized pages.
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Next").performClick()
        compose.onNodeWithText("Finish").performClick()
        compose.waitUntilAtLeastOneExists(hasContentDescription("Settings"), TIMEOUT)
    }

    private companion object {
        const val TIMEOUT = 10_000L
    }
}
