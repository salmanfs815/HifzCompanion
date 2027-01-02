package ca.salmanfs.hifzcompanion

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.recite.ReciteProblem
import com.hifzcompanion.recite.ReciteState
import com.hifzcompanion.settings.ui.ReciteSetting
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test

/** The Recite aloud setting. ReciteDownloadTest in releasetest downloads it for real. */
class ReciteSettingTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private var state by mutableStateOf<ReciteState>(ReciteState.Off)
    private val taps = mutableListOf<String>()

    @Before
    fun setUp() = composeRule.setContent {
        HifzCompanionTheme {
            ReciteSetting(state, onTurnOn = { taps += "on" }, onTurnOff = { taps += "off" })
        }
    }

    @Test
    fun saysWhatItCostsBeforeDownloading() {
        composeRule.onNode(isToggleable()).assertIsOff().performClick()
        composeRule.onNodeWithText("It downloads 56 MB once. After that it works offline.").assertIsDisplayed()
        composeRule.onNodeWithText("Not now").performClick()
        assertEquals(emptyList<String>(), taps)

        composeRule.onNode(isToggleable()).performClick()
        composeRule.onNodeWithText("Download").performClick()
        assertEquals(listOf("on"), taps)
    }

    @Test
    fun showsTheDownloadAndStopsItWithoutAsking() {
        state = ReciteState.Downloading(12_400_000, 56_000_000)
        composeRule.onNodeWithText("12 of 56 MB").assertIsDisplayed()
        composeRule.onNode(isToggleable()).assertIsOn().performClick()
        assertEquals(listOf("off"), taps)
    }

    @Test
    fun saysWhyADownloadFailedAndTriesAgain() {
        state = ReciteState.Failed(ReciteProblem.NO_SPACE)
        composeRule.onNodeWithText("There isn't enough space", substring = true).assertIsDisplayed()
        composeRule.onNodeWithText("Try again").performClick()
        assertEquals(listOf("on"), taps)
    }

    @Test
    fun asksBeforeRemovingAFinishedDownload() {
        state = ReciteState.Ready
        composeRule.onNode(isToggleable()).assertIsOn().performClick()
        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(emptyList<String>(), taps)

        composeRule.onNode(isToggleable()).performClick()
        composeRule.onNodeWithText("Turn off").performClick()
        assertEquals(listOf("off"), taps)
    }
}
