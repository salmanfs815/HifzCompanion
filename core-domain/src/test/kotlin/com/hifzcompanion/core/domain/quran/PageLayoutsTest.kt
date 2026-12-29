package com.hifzcompanion.core.domain.quran

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.quran.TypedPages.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** The page data of every layout, and the numbers printed on IndoPak pages. */
class PageLayoutsTest {
    private val indoPak15 = PageLayouts.of(MushafType.INDOPAK_15)
    private val indoPak13 = PageLayouts.of(MushafType.INDOPAK_13)
    private val all = MushafType.supported.associateWith { PageLayouts.of(it) }

    /** Where each juz starts in IndoPak prints. Juz 4, 7, 11, 14, 20, 21 and 23 differ from Madinah's. */
    private val indoPakJuz = ("1:1 2:142 2:253 3:92 4:24 4:148 5:83 6:111 7:88 8:41 9:94 11:6 12:53 15:2 17:1 18:75 21:1 " +
        "23:1 25:21 27:60 29:45 33:31 36:22 39:32 41:47 46:1 51:31 58:1 67:1 78:1").split(' ')

    /** The Qur'an has 6,236 ayahs in this count, and the surahs known by their lengths have them. */
    @Test
    fun ayahCounts() {
        val counts = (1..114).map { surah -> AyahIndex.ayahAt(AyahIndex.wordsOf(surah).last) }
        assertEquals(6236, counts.sum())
        assertEquals(listOf(7, 286, 200, 176, 120), counts.take(5))
        assertEquals(listOf(3, 6, 3, 5, 4, 5, 6), counts.takeLast(7))
    }

    @Test
    fun everyWordIsOnExactlyOnePageInOrder() {
        for ((type, layout) in all) {
            val words = layout.pages.flatMap { page -> layout.wordsOn(page).flatMap { it } }
            assertEquals("$type", (1..AyahIndex.wordCount).toList(), words)
            for (page in layout.pages) assertTrue("$type page $page is empty", layout.linesOnPage(page) > 0)
        }
    }

    @Test
    fun pageCounts() {
        assertEquals(listOf(604, 610, 847), all.values.map { it.pageCount })
    }

    /** Both 15-line layouts end every page with a complete ayah; 13-line pages often don't. */
    @Test
    fun ayahsRunOverPagesOnlyInThe13LineLayout() {
        // A start partway through an ayah names the word: "2:13.7".
        assertEquals(0, IndoPakPages.FIFTEEN_LINES_STARTS.count { it == '.' })
        assertEquals(692, IndoPakPages.THIRTEEN_LINES_STARTS.count { it == '.' })
        assertEquals("Al-Baqarah 5–13", indoPak13.ayahLabelForPage(3))
        assertEquals("Al-Baqarah 13–20", indoPak13.ayahLabelForPage(4))
    }

    @Test
    fun everyIndoPakJuzStartsAtTheTopOfItsPage() {
        for (layout in listOf(indoPak15, indoPak13)) {
            for (juz in 1..30) {
                val first = layout.pagesForJuz(juz).first()
                assertEquals("juz $juz", AyahIndex.parse(indoPakJuz[juz - 1]), firstPrintedWord(layout, first))
                assertEquals(juz, layout.juzForPage(first))
                if (juz > 1) assertEquals(juz - 1, layout.juzForPage(first - 1))
            }
            assertEquals(layout.pages.toList(), (1..30).flatMap(layout::pagesForJuz))
        }
    }

    // A few ayahs before a page's first may have joined it from a page they shared with another surah.
    private fun firstPrintedWord(layout: PageLayout, page: Int): Int {
        val encoded = if (layout === indoPak15) IndoPakPages.FIFTEEN_LINES_STARTS else IndoPakPages.THIRTEEN_LINES_STARTS
        return AyahIndex.parse(encoded.split('|')[page - 1])
    }

    /**
     * The page every surah starts on in a 611-page IndoPak print (the index of equranschool.com's
     * 15-line Qur'an), a source of its own: it agrees for every surah, one page number later than
     * the layout's own numbering from 1. Al-Fatihah is left out, as that index starts it on the
     * title page.
     */
    @Test
    fun surahsStartOnThePagesOfA15LinePrint() {
        val printed = listOf(
            3, 51, 78, 107, 129, 152, 178, 188, 209, 222, 236, 250, 256, 262, 268, 283, 294, 306, 313, 323, 332, 343, 351,
            360, 367, 377, 386, 397, 405, 412, 416, 419, 429, 435, 441, 446, 453, 459, 468, 478, 484, 490, 496, 499, 503, 507,
            512, 516, 519, 521, 524, 527, 529, 532, 535, 538, 543, 546, 550, 552, 554, 555, 557, 559, 561, 563, 565, 568, 570,
            572, 574, 577, 579, 581, 583, 585, 587, 588, 590, 591, 592, 593, 595, 596, 597, 598, 598, 599, 601, 601, 602, 603,
            603, 604, 604, 605, 605, 606, 606, 607, 607, 608, 608, 608, 609, 609, 609, 609, 610, 610, 610, 611, 611
        )
        val firstWords = IndoPakPages.FIFTEEN_LINES_STARTS.split('|').map(AyahIndex::parse)
        val starts = (2..114).map { surah ->
            indoPak15.numberOf(firstWords.indexOfLast { it <= AyahIndex.wordsOf(surah).first } + 1)
        }
        assertEquals(printed, starts)
    }

    /** As in the Madinah layout, a page that isn't a few whole short surahs belongs to one surah. */
    @Test
    fun aSurahSharesPagesOnlyWhenItIsOnASinglePage() {
        for ((type, layout) in all) for (page in layout.pages) {
            val surahs = layout.referenceForPage(page).surahs
            if (surahs.size > 1) assertTrue("$type page $page", surahs.all { it.pageRange.first == it.pageRange.last })
        }
        // Two equal halves of a surah.
        assertEquals("At-Takwir 18–29", indoPak13.ayahLabelForPage(824))
        assertEquals("Al-Infitar 1–19", indoPak13.ayahLabelForPage(825))
        // Al-Hijr 1 is at the foot of the last page of Ibrahim, and joins the rest of its surah.
        assertEquals("Al-Hijr 1–18", indoPak15.ayahLabelForPage(262))
    }

    @Test
    fun indoPakPagesAreNumberedFrom2() {
        assertEquals(1..604, PageLayouts.madinah.pageNumbers)
        assertEquals(2..611, indoPak15.pageNumbers)
        assertEquals(2..848, indoPak13.pageNumbers)
        assertEquals(587, indoPak15.numberOf(indoPak15.pagesForJuz(30).first()))
        assertEquals(819, indoPak13.numberOf(indoPak13.pagesForJuz(30).first()))
        assertNull(indoPak15.pageNumbered(1))
        assertEquals(1, indoPak15.pageNumbered(2))
        assertEquals(610, indoPak15.pageNumbered(611))
        assertNull(indoPak15.pageNumbered(612))
    }

    @Test
    fun aCopyCanBeNumberedFrom1() {
        val settings = UserSettings(mushafType = MushafType.INDOPAK_15)
        assertSame(indoPak15, settings.pageLayout)
        val from1 = settings.copy(firstPageNumber = 1).pageLayout
        assertEquals(1..610, from1.pageNumbers)
        // Only the numbers differ: a page holds the same ayahs, so nothing saved has to change.
        for (page in from1.pages) assertEquals(indoPak15.ayahLabelForPage(page), from1.ayahLabelForPage(page))
    }

    @Test
    fun typedNumbersAreTheNumbersInTheCopy() {
        assertEquals(TypedPages(listOf(585, 586)), TypedPages.of("586", "587", indoPak15))
        assertEquals(TypedPages(emptyList(), Problem.NOT_A_PAGE), TypedPages.of("1", "", indoPak15))
        assertEquals(TypedPages(listOf(847)), TypedPages.of("848", "", indoPak13))
        assertEquals(TypedPages(emptyList(), Problem.NOT_A_PAGE), TypedPages.of("849", "", indoPak13))
    }

    /** Settings saved with these layouts always had Madinah pages. */
    @Test
    fun layoutsFromEarlyVersionsKeepMadinahPages() {
        for (type in listOf(MushafType.URDU, MushafType.TAJWEED)) {
            assertSame(PageLayouts.madinah, UserSettings(mushafType = type).pageLayout)
        }
    }
}
