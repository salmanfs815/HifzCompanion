package ca.salmanfs.hifzcompanion.ui.pages

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.PageLayouts
import org.junit.Assert.assertEquals
import org.junit.Test

class QueueRowTitleTest {
    @Test
    fun `names the surah and ayahs on the page`() {
        assertEquals("Page 590 • Al-Buruj 1–22", queueRowTitle(590, PageLayouts.madinah))
        assertEquals("Page 578 • Al-Qiyamah 20–40", queueRowTitle(578, PageLayouts.madinah))
        assertEquals("Page 534 • Al-Waqi'ah 1–16", queueRowTitle(534, PageLayouts.madinah))
    }

    @Test
    fun `names every surah on a shared page`() {
        assertEquals("Page 596 • Ad-Duha 1–11; Ash-Sharh 1–8", queueRowTitle(596, PageLayouts.madinah))
        assertEquals("Page 604 • Al-Ikhlas 1–4; Al-Falaq 1–5; An-Nas 1–6", queueRowTitle(604, PageLayouts.madinah))
    }

    @Test
    fun `gives the number printed on the page`() {
        val indoPak = PageLayouts.of(MushafType.INDOPAK_15)
        assertEquals("Page 587 • An-Naba 1–27", queueRowTitle(indoPak.surahs[77].pageRange.first, indoPak))
    }
}
