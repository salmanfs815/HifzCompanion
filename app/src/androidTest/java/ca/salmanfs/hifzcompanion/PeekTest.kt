package ca.salmanfs.hifzcompanion

import android.graphics.Rect
import android.os.Build
import android.text.TextPaint
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.geometry.Offset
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
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.res.ResourcesCompat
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

    private fun show(pageText: PageText? = PageText.MADINAH) {
        composeRule.setContent {
            HifzCompanionTheme {
                ReviewContent(
                    pageId = page, current = 1, total = 2, daysAhead = 0,
                    onRate = { rated += it }, onSkip = {}, pageText = pageText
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
        show(pageText = null)
        composeRule.onNodeWithText("Good").assertExists()
        button.assertDoesNotExist()
    }

    /**
     * Android joins and stacks the letters itself, so this compares the widest line of some pages with what its text
     * library, HarfBuzz, makes of them elsewhere. Another font, or letters left unjoined, would be much wider or narrower.
     * Before HarfBuzz 2.0, so on Android 8 and 9, the font's closer spacing after letters like waw and reh isn't applied.
     */
    @Test
    fun androidShapesTheMadinahTextAsExpected() = assertWidths(
        PageText.MADINAH,
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            mapOf(2 to 15.84f, 3 to 16.77f, 177 to 16.24f, 376 to 18.44f, 454 to 19.19f, 550 to 19.31f, 596 to 19.62f)
        } else {
            mapOf(2 to 16.59f, 3 to 17.29f, 177 to 16.82f, 376 to 18.89f, 454 to 19.51f, 550 to 20.21f, 596 to 20.20f)
        }
    )

    /** The widths here are the newest Android's own, where the pages were looked at. Android 8's are within 0.15 em. */
    @Test
    fun androidShapesTheIndoPakTextAsExpected() {
        assertWidths(PageText.INDOPAK_15, mapOf(3 to 16.67f, 253 to 21.35f, 562 to 18.08f, 604 to 18.95f))
        assertWidths(PageText.INDOPAK_13, mapOf(3 to 15.76f, 576 to 14.25f, 821 to 19.89f, 839 to 18.95f))
    }

    private data class Box(val width: Float, val height: Float)

    /**
     * Older versions of Android drew these words with letters out of order, a number missing or marks in the wrong place,
     * which hardly changes how wide a page is. The sizes, in ems, are those of the newest version, where they are right.
     */
    @Test
    fun indoPakMarksAreInPlace() {
        val words = mapOf(
            // The end of ayah 1, with a pause mark over it.
            "\u06DD\u0661\u06D9" to Box(0.68f, 1.02f),
            // "alayhim" with a small 6 under its pause marks.
            "\u0639\u064E\u0644\u064E\u064A\u0652\u0647\u0650\u0645\u0652\u0666\u08E2\u06D9" to Box(2.10f, 1.45f),
            // "ad-dallin", with a long madd.
            "\u0627\u0644\u0636\u0651\u064E\u0627\u06E4\u0644\u0651\u0650\u064A\u0652\u0646\u064E" to Box(2.55f, 1.30f),
            // "Alif lam mim".
            "\u0627\u0644\u06E4\u0645\u0651\u06E4" to Box(1.05f, 1.07f),
            // "ula'ika", with a hamza over a kasra.
            "\u0627\u064F\u0648\u0644\u0670\u06E4\u0649\u0655\u034F\u0650\u0643\u064E" to Box(1.90f, 1.52f)
        )
        val paint = TextPaint().apply {
            typeface = ResourcesCompat.getFont(composeRule.activity, PageText.INDOPAK_15.font)
            textSize = 200f
        }
        for ((word, expected) in words) {
            val drawn = PageText.INDOPAK_15.drawn(word)
            val bounds = Rect()
            paint.getTextBounds(drawn, 0, drawn.length, bounds)
            val box = Box(bounds.width() / 200f, bounds.height() / 200f)
            assertEquals("The width of $word", expected.width, box.width, 0.08f)
            assertEquals("The height of $word", expected.height, box.height, 0.08f)
        }
    }

    /** [expected] is how many ems wide the widest line of each page is. */
    private fun assertWidths(text: PageText, expected: Map<Int, Float>) {
        val density = Density(composeRule.activity)
        val measurer = TextMeasurer(createFontFamilyResolver(composeRule.activity), density, LayoutDirection.Ltr)
        val widths = expected.mapValues { (page, _) ->
            PageLines(text.load(composeRule.activity, page), measurer, density, text).widthInEms
        }
        assertTrue(
            "The pages of $text are $widths em wide, not $expected",
            expected.all { (page, width) -> widths.getValue(page) in width - 0.2f..width + 0.3f }
        )
    }

    private companion object {
        const val HOLD = "Hold to peek"

        /** From An-Nas 114:1, on page 604 only. */
        const val LAST_SURAH = "بِرَبِّ ٱلنَّاسِ"

        /** From Al-Baqarah 2:128, on page 20. */
        const val PAGE_20 = "مُسْلِمَيْنِ"
    }
}
