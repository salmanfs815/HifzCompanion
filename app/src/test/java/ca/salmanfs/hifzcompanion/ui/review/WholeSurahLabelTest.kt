package ca.salmanfs.hifzcompanion.ui.review

import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.core.domain.usecase.WholeSurah
import org.junit.Assert.assertEquals
import org.junit.Test

class WholeSurahLabelTest {
    private val layout = PageLayouts.madinah

    private fun label(surah: Int, pages: List<Int>, reviewed: List<Int> = emptyList()) =
        wholeSurahPagesLabel(WholeSurah(layout.surahs[surah - 1], pages, reviewed), layout)

    @Test
    fun `names the pages the rating is for`() {
        assertEquals("Pages 577–578", label(75, listOf(577, 578)))
        assertEquals("Pages 507–510", label(47, (507..510).toList()))
    }

    @Test
    fun `names pages that keep an earlier rating from today`() {
        assertEquals("Pages 564–565. Already rated today: 566", label(68, listOf(564, 565), listOf(566)))
        assertEquals("Pages 507, 509. Already rated today: 508, 510", label(47, listOf(507, 509), listOf(508, 510)))
    }
}
