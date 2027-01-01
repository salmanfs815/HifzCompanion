package ca.salmanfs.hifzcompanion

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.requiredWidth
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import ca.salmanfs.hifzcompanion.ui.pages.QueueRow
import ca.salmanfs.hifzcompanion.ui.pages.queueRowTitle
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import java.time.LocalDate

/** The rows of the review lists: the page, surah and ayahs on one line, the longest ones too. */
class QueueRowTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    // The five longest, and the longest with one surah.
    private val longest = listOf(600, 601, 602, 603, 604, 576)

    private fun show(fontScale: Float) = composeRule.setContent {
        HifzCompanionTheme {
            CompositionLocalProvider(LocalDensity provides Density(LocalDensity.current.density, fontScale)) {
                Column(Modifier.requiredWidth(360.dp).verticalScroll(rememberScrollState())) {
                    for (page in longest) {
                        QueueRow(Progress(page, QueueType.LONG_TERM, 0, LocalDate.of(2026, 12, 17), null, null), note = "Due tomorrow", onClick = {})
                    }
                }
            }
        }
    }

    private fun layout(page: Int): TextLayoutResult {
        val results = mutableListOf<TextLayoutResult>()
        composeRule.onNodeWithText(queueRowTitle(page, PageLayouts.madinah), useUnmergedTree = true)
            .performSemanticsAction(SemanticsActions.GetTextLayoutResult) { it(results) }
        return results.single()
    }

    private fun assertEachFitsOneLine() = longest.forEach { page ->
        val layout = layout(page)
        assertEquals("lines for page $page", 1, layout.lineCount)
        assertFalse("page $page is cut off", layout.hasVisualOverflow)
    }

    @Test
    fun theLongestTitlesFitOneLineOnANarrowPhone() {
        show(fontScale = 1f)
        assertEachFitsOneLine()
        // Shrunk only as much as needed: a page with one surah not at all, three surahs to no less than about 80%.
        assertEquals(16f, layout(576).layoutInput.style.fontSize.value, 0.01f)
        assertTrue(longest.all { layout(it).layoutInput.style.fontSize.value > 12.5f })
    }

    @Test
    fun theLongestTitlesFitOneLineWithLargeText() {
        show(fontScale = 1.3f)
        assertEachFitsOneLine()
    }
}
