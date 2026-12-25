package ca.salmanfs.hifzcompanion.ui.pages

import org.junit.Assert.assertEquals
import org.junit.Test

class QueueRowTitleTest {
    @Test
    fun `names the surah and ayahs on the page`() {
        assertEquals("Page 590 • Al-Buruj 1–22", queueRowTitle(590))
        assertEquals("Page 578 • Al-Qiyamah 20–40", queueRowTitle(578))
        assertEquals("Page 534 • Al-Waqi'ah 1–16", queueRowTitle(534))
    }

    @Test
    fun `names every surah on a shared page`() {
        assertEquals("Page 596 • Ad-Duha 1–11; Ash-Sharh 1–8", queueRowTitle(596))
        assertEquals("Page 604 • Al-Ikhlas 1–4; Al-Falaq 1–5; An-Nas 1–6", queueRowTitle(604))
    }
}
