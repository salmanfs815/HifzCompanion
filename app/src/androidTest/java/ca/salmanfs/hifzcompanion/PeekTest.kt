package ca.salmanfs.hifzcompanion

import android.os.Build
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.SemanticsNodeInteraction
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.getUnclippedBoundsInRoot
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.rememberTextMeasurer
import ca.salmanfs.hifzcompanion.ui.review.PageLines
import ca.salmanfs.hifzcompanion.ui.review.PageText
import ca.salmanfs.hifzcompanion.ui.review.ReviewContent
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.scheduler.models.ReviewResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test

/** Holding the button in a review session shows the page, and only for as long as it is held. */
class PeekTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private var page by mutableIntStateOf(604)
    private val rated = mutableListOf<ReviewResult>()

    private fun show(canPeek: Boolean = true) {
        composeRule.setContent {
            HifzCompanionTheme {
                ReviewContent(
                    pageId = page, current = 1, total = 2, daysAhead = 0,
                    onRate = { rated += it }, onSkip = {}, canPeek = canPeek
                )
            }
        }
    }

    private val button: SemanticsNodeInteraction get() = composeRule.onNodeWithText(HOLD)

    private fun waitForPageText(text: String) = composeRule.waitUntil(10_000) {
        composeRule.onAllNodes(hasText(text, substring = true)).fetchSemanticsNodes().isNotEmpty()
    }

    private fun assertNoPageText() {
        for (text in listOf(LAST_SURAH, PAGE_20)) composeRule.onNodeWithText(text, substring = true).assertDoesNotExist()
    }

    @Test
    fun showsThePageOnlyWhileHeld() {
        show()
        assertNoPageText()
        button.performScrollTo().performTouchInput { down(center) }
        waitForPageText(LAST_SURAH)
        composeRule.onNodeWithText(LAST_SURAH, substring = true).assertIsDisplayed()
        composeRule.onNodeWithText(HOLD).performTouchInput { up() }
        assertNoPageText()

        // Peeking rates nothing, and the ratings still work after it.
        assertEquals(emptyList<ReviewResult>(), rated)
        composeRule.onNodeWithText("Good").performScrollTo().performClick()
        assertEquals(listOf(ReviewResult.GOOD), rated)
    }

    @Test
    fun aFingerThatMovesKeepsThePage() {
        show()
        button.performScrollTo()
        val top = button.getUnclippedBoundsInRoot().top
        button.performTouchInput { down(center) }
        waitForPageText(LAST_SURAH)
        repeat(8) { button.performTouchInput { moveBy(Offset(0f, -40f)) } }
        composeRule.onNodeWithText(LAST_SURAH, substring = true).assertIsDisplayed()
        // The screen under it didn't scroll either.
        assertEquals(top, button.getUnclippedBoundsInRoot().top)
        button.performTouchInput { up() }
        assertNoPageText()
    }

    @Test
    fun aPressNeverGoesOnToTheNextPage() {
        show()
        button.performScrollTo().performTouchInput { down(center) }
        waitForPageText(LAST_SURAH)
        page = 20
        composeRule.waitForIdle()
        assertNoPageText()
        button.performTouchInput { up() }
        // The next page has its own text.
        button.performScrollTo().performTouchInput { down(center) }
        waitForPageText(PAGE_20)
        composeRule.onNodeWithText(LAST_SURAH, substring = true).assertDoesNotExist()
        button.performTouchInput { up() }
        assertNoPageText()
    }

    /** TalkBack and Switch Access can't hold, so their tap keeps the page open until the next one. */
    @Test
    fun aTapFromTalkBackOpensAndClosesThePage() {
        show()
        button.performSemanticsAction(SemanticsActions.OnClick)
        waitForPageText(LAST_SURAH)
        composeRule.onNodeWithText("Hide page").performSemanticsAction(SemanticsActions.OnClick)
        assertNoPageText()

        button.performSemanticsAction(SemanticsActions.OnClick)
        waitForPageText(LAST_SURAH)
        composeRule.onNodeWithText(LAST_SURAH, substring = true).performSemanticsAction(SemanticsActions.OnClick)
        assertNoPageText()
        assertEquals(emptyList<ReviewResult>(), rated)
    }

    @Test
    fun isNotOfferedWithoutTheMushafsText() {
        show(canPeek = false)
        composeRule.onNodeWithText("Good").assertExists()
        button.assertDoesNotExist()
    }

    /**
     * Android joins and stacks the letters itself, so this compares the widest line of some pages with what its text
     * library, HarfBuzz, makes of them elsewhere. Another font, or letters left unjoined, would be much wider or narrower.
     * Before HarfBuzz 2.0, so on Android 8 and 9, the font's closer spacing after letters like waw and reh isn't applied.
     */
    @Test
    fun androidShapesTheTextAsExpected() {
        val expected = if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mapOf(2 to 15.84f, 3 to 16.77f, 177 to 16.24f, 376 to 18.44f, 454 to 19.19f, 550 to 19.31f, 596 to 19.62f)
        } else {
            mapOf(2 to 16.59f, 3 to 17.29f, 177 to 16.82f, 376 to 18.89f, 454 to 19.51f, 550 to 20.21f, 596 to 20.20f)
        }
        var widths by mutableStateOf(emptyMap<Int, Float>())
        composeRule.setContent {
            val context = LocalContext.current
            val measurer = rememberTextMeasurer()
            val density = LocalDensity.current
            widths = remember {
                expected.mapValues { (page, _) ->
                    PageLines(PageText.load(context, page), measurer, density, FontFamily(Font(R.font.digitalkhatt_old_madina))).widthInEms
                }
            }
        }
        composeRule.waitForIdle()
        for ((page, width) in expected) {
            assertTrue("page $page is ${widths[page]} em wide, not $width", widths.getValue(page) in width - 0.1f..width + 0.3f)
        }
    }

    private companion object {
        const val HOLD = "Hold to peek"

        /** From An-Nas 114:1, on page 604 only. */
        const val LAST_SURAH = "بِرَبِّ ٱلنَّاسِ"

        /** From Al-Baqarah 2:128, on page 20. */
        const val PAGE_20 = "مُسْلِمَيْنِ"
    }
}
