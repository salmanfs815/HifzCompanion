package ca.salmanfs.hifzcompanion.listeningtrial

import org.junit.Assert.assertEquals
import org.junit.Test

class PagesTest {
    @Test fun `the ranges read back from the labels cover every ayah once`() {
        val ayahs = Pages.ranges.flatten().flatMap { range -> (range.first..range.last).map { range.surah to it } }
        assertEquals(6236, ayahs.size)
        assertEquals(6236, ayahs.toSet().size)
        assertEquals(6236, (1..Pages.LAST).sumOf(Pages::ayahsOn))
    }

    @Test fun `a passage runs from the page's first ayah to the end of its surah`() {
        assertEquals(AyahRange(78, 1, 40), Pages.passageFrom(582))
        assertEquals(AyahRange(78, 31, 40), Pages.passageFrom(583))
        assertEquals(AyahRange(2, 6, 286), Pages.passageFrom(3))
    }

    @Test fun `every passage starts on its own page`() {
        for (page in 1..Pages.LAST) Pages.passageFrom(page).let { assertEquals(page, Pages.pageOf(it.surah, it.first)) }
    }
}
