package ca.salmanfs.hifzcompanion.ui.review

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.PageLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Every page's text against the app's page map. tools/page_text.py checks the words and lines themselves. */
class PageTextTest {
    private val file = File("src/main/assets/${PageText.ASSET}")
    private val pages = (1..604).associateWith { page -> file.bufferedReader().use { PageText.read(it, page) } }

    private fun ayahsEndingIn(line: PageRow.Line) = line.words.mapNotNull { word ->
        word.substringAfter('\u06DD', "").takeIf { it.isNotEmpty() }?.map(Character::getNumericValue)?.joinToString("")?.toInt()
    }

    @Test
    fun `the text is the file that was checked`() {
        // Changes only when tools/page_text.py writes a new file, after checking every ayah and line.
        val sha256 = MessageDigest.getInstance("SHA-256").digest(file.readBytes()).joinToString("") { "%02x".format(it) }
        assertEquals("77f3629e5d704da51d7264b03f3b27433ee1812b5716ecd7c0fe88856b58adce", sha256)
    }

    @Test
    fun `each page holds exactly the ayahs the page map gives it`() {
        var surah = 0
        var ayah = 0
        for ((page, rows) in pages) {
            // The surah, first and last ayah of each part of the page, as the Madinah layout labels them.
            val parts = mutableListOf<Triple<Int, Int, Int>>()
            if (rows.first() !is PageRow.SurahTitle) parts += Triple(surah, ayah + 1, ayah)
            for (row in rows) {
                if (row is PageRow.SurahTitle) {
                    surah++
                    ayah = 0
                    parts += Triple(surah, 1, 0)
                }
                if (row is PageRow.Line) for (number in ayahsEndingIn(row)) {
                    assertEquals("surah $surah on page $page", ayah + 1, number)
                    ayah = number
                    parts[parts.lastIndex] = parts.last().copy(third = number)
                }
            }
            // A page never ends partway through an ayah.
            val lastLine = rows.last() as PageRow.Line
            assertTrue("page $page ends with an ayah", lastLine.words.last().startsWith('\u06DD'))
            assertEquals(
                PageLayouts.madinah.ayahLabelForPage(page),
                parts.joinToString("; ") { (number, first, last) -> "${PageLayouts.madinah.surahs[number - 1].name} $first–$last" }
            )
        }
        assertEquals(114, surah)
    }

    @Test
    fun `every line of the print is there once`() {
        val rows = pages.values.flatten()
        assertEquals(114, rows.count { it is PageRow.SurahTitle })
        // 8,820 lines of ayahs, and a basmala for every surah but Al-Fatihah, where it is an ayah, and At-Tawbah.
        assertEquals(8_820 + 112, rows.count { it is PageRow.Line })
    }

    @Test
    fun `a page that runs on to the next printed page says where`() {
        // Al-Mumtahanah 12–13 are printed on page 551, with As-Saff.
        val rows = pages.getValue(550)
        assertEquals(listOf(PageRow.PrintedPage(551)), rows.filterIsInstance<PageRow.PrintedPage>())
        assertEquals(15, rows.indexOf(PageRow.PrintedPage(551)))
        assertTrue(pages.getValue(551).first() is PageRow.SurahTitle)
    }

    @Test
    fun `a screen reader gets everyday letters`() {
        val spoken = PageText.spoken(pages.getValue(1))
        assertTrue(spoken, "أَنْعَمْتَ" in spoken && "إِيَّاكَ" in spoken)
        val all = pages.values.joinToString("") { PageText.spoken(it) }
        assertTrue(all.none { it == '\u034F' || it in '\u08F0'..'\u08F2' })
    }

    @Test
    fun `only mushafs with Madinah pages have text`() {
        assertEquals(
            setOf(MushafType.MADINAH, MushafType.URDU, MushafType.TAJWEED),
            MushafType.entries.filter { it.hasPageText }.toSet()
        )
    }
}
