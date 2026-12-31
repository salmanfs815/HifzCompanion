package ca.salmanfs.hifzcompanion.ui.review

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.PageLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.security.MessageDigest

/** Every page's text against the app's page map. tools/page_text.py and tools/indopak_text.py check the words and lines themselves. */
class PageTextTest {
    private val PageText.file get() = File("src/main/assets/$asset")

    private val layouts = mapOf(
        PageText.MADINAH to PageLayouts.madinah,
        PageText.INDOPAK_15 to PageLayouts.of(MushafType.INDOPAK_15),
        PageText.INDOPAK_13 to PageLayouts.of(MushafType.INDOPAK_13)
    )

    /** The pages of each text. Read at once and not with [PageText.read] for each page, which goes through the file every time. */
    private val texts: Map<PageText, Map<Int, List<PageRow>>> = PageText.entries.associateWith { text ->
        val sections = text.file.readText().split("\n=").drop(1)
        sections.associate { section ->
            val page = section.substringBefore('\n').toInt()
            page to PageText.read("=$section".reader().buffered(), page)
        }
    }

    /** Whether the word is an ayah's end mark. A sajdah's mark can come before it. */
    private fun isAyahEnd(word: String) = '\u06DD' in word

    /** The number in an ayah's end mark; null for the one after the basmala of Al-Fatihah in the IndoPak mushafs. */
    private fun ayahNumber(word: String) =
        word.filter(Char::isDigit).map(Character::getNumericValue).joinToString("").toIntOrNull()

    /** A "wa" that the 13-line print has at the end of the line before its word. */
    private fun isLoneWa(word: String) = word.first() == '\u0648' && word.drop(1).none(Char::isLetter)

    @Test
    fun `the texts are the files that were checked`() {
        // Change only when the tools write new files, after checking every ayah and line.
        val sha256 = PageText.entries.associateWith { text ->
            MessageDigest.getInstance("SHA-256").digest(text.file.readBytes()).joinToString("") { "%02x".format(it) }
        }
        assertEquals("77f3629e5d704da51d7264b03f3b27433ee1812b5716ecd7c0fe88856b58adce", sha256[PageText.MADINAH])
        assertEquals("838d8324ce39517d7dff686523c07e87fdd8bebce8e2e24a105d6012c2f6d209", sha256[PageText.INDOPAK_15])
        assertEquals("9a4509bd761251d7699e99762d054a2f489dc23065a466312d94dba78c21f88f", sha256[PageText.INDOPAK_13])
    }

    @Test
    fun `each page holds exactly the ayahs the page map gives it`() {
        for ((text, pages) in texts) {
            val layout = layouts.getValue(text)
            assertEquals(layout.pages.toList(), pages.keys.toList())
            var surah = 0
            var ended = 0
            for ((page, rows) in pages) {
                // The surah, first and last ayah of each part of the page, as the layout labels them.
                val parts = mutableListOf<Triple<Int, Int, Int>>()
                if (rows.first() !is PageRow.SurahTitle) parts += Triple(surah, ended + 1, ended)
                for (row in rows) {
                    if (row is PageRow.SurahTitle) {
                        surah++
                        ended = 0
                        parts += Triple(surah, 1, 0)
                    }
                    if (row is PageRow.Line) for (word in row.words.filter(::isAyahEnd)) {
                        ended++
                        if (surah > 1 || text == PageText.MADINAH) {
                            assertEquals("$text, surah $surah on page $page", ended, ayahNumber(word))
                        }
                        parts[parts.lastIndex] = parts.last().copy(third = ended)
                    }
                }
                // Only a 13-line page can end partway through an ayah, which then runs on to the next page.
                val lastWord = (rows.last() as PageRow.Line).words.last { !isLoneWa(it) }
                if (!isAyahEnd(lastWord)) {
                    assertEquals("page $page ends with an ayah", PageText.INDOPAK_13, text)
                    parts[parts.lastIndex] = parts.last().copy(third = ended + 1)
                }
                assertEquals(
                    "$text, page $page",
                    layout.ayahLabelForPage(page),
                    parts.joinToString("; ") { (number, first, last) -> "${layout.surahs[number - 1].name} $first–$last" }
                )
            }
            assertEquals(114, surah)
        }
    }

    /** They don't number the basmala. The 6 is within the last ayah, for those who end one there. */
    @Test
    fun `the IndoPak mushafs number Al-Fatihah in their own way`() {
        for (text in listOf(PageText.INDOPAK_15, PageText.INDOPAK_13)) {
            val words = texts.getValue(text).getValue(1).filterIsInstance<PageRow.Line>().flatMap { it.words }
            assertEquals(listOf(null, 1, 2, 3, 4, 5, 7), words.filter(::isAyahEnd).map(::ayahNumber))
            assertEquals(1, words.count { !isAyahEnd(it) && ayahNumber(it) == 6 })
        }
    }

    @Test
    fun `every line of the print is there once`() {
        // Lines of ayahs, and a basmala for every surah but Al-Fatihah, where it is an ayah, and At-Tawbah.
        val lines = mapOf(PageText.MADINAH to 8_820, PageText.INDOPAK_15 to 8_905, PageText.INDOPAK_13 to 10_769)
        for ((text, pages) in texts) {
            val rows = pages.values.flatten()
            assertEquals(114, rows.count { it is PageRow.SurahTitle })
            assertEquals("$text", lines.getValue(text) + 112, rows.count { it is PageRow.Line })
        }
    }

    @Test
    fun `a page that runs on to the next printed page says where`() {
        // Al-Mumtahanah 12–13 are printed on page 551, with As-Saff.
        val pages = texts.getValue(PageText.MADINAH)
        val rows = pages.getValue(550)
        assertEquals(listOf(PageRow.PrintedPage(551)), rows.filterIsInstance<PageRow.PrintedPage>())
        assertEquals(15, rows.indexOf(PageRow.PrintedPage(551)))
        assertTrue(pages.getValue(551).first() is PageRow.SurahTitle)
    }

    /** As Open 13-line Mushaf read it from the print, with the word's other letters on the next line. */
    @Test
    fun `the 13-line print ends some lines with a wa by itself`() {
        val lines = texts.getValue(PageText.INDOPAK_13).values.flatten().filterIsInstance<PageRow.Line>()
        assertEquals(411, lines.count { isLoneWa(it.words.last()) })
        assertTrue(texts.filterKeys { it != PageText.INDOPAK_13 }.values.flatMap { it.values.flatten() }
            .none { it is PageRow.Line && isLoneWa(it.words.last()) })
    }

    @Test
    fun `reading one page finds that page`() {
        for ((text, pages) in texts) for (page in listOf(1, 20, pages.keys.last())) {
            assertEquals(pages.getValue(page), text.file.bufferedReader().use { PageText.read(it, page) })
        }
    }

    @Test
    fun `a screen reader gets everyday letters`() {
        val spoken = PageText.spoken(texts.getValue(PageText.MADINAH).getValue(1))
        assertTrue(spoken, "أَنْعَمْتَ" in spoken && "إِيَّاكَ" in spoken)
        val all = texts.values.flatMap { it.values }.joinToString("") { PageText.spoken(it) }
        assertTrue(all.none { it == '\u034F' || it == '\u06E4' || it in '\u08F0'..'\u08F2' })
    }

    @Test
    fun `every mushaf has the text of its own pages`() {
        for (type in MushafType.entries) {
            assertEquals("$type", PageLayouts.of(type).pageCount, texts.getValue(type.pageText).size)
        }
    }

    /**
     * Android 8 has Unicode 9. It draws the letters around a newer character in the wrong order. These are the blocks'
     * characters since then, and U+06E4 is the font's own way around one (tools/indopak_font.py).
     */
    @Test
    fun `the text has no characters that Android 8 doesn't know`() {
        val newer = ('\u0870'..'\u089F') + ('\u08B5'..'\u08B5') + ('\u08BE'..'\u08D3') + '\u061C' + '\u061D'
        for (text in PageText.entries) assertEquals("$text", emptySet<Char>(), text.file.readText().toSet() intersect newer.toSet())
    }

    @Test
    fun `IndoPak words with a number are drawn right to left`() {
        assertEquals("\u202E\u06DD\u0661\u06D9\u202C", PageText.INDOPAK_15.drawn("\u06DD\u0661\u06D9"))
        assertEquals("\u06DD", PageText.INDOPAK_13.drawn("\u06DD"))
        assertEquals("\u06DD\u0661", PageText.MADINAH.drawn("\u06DD\u0661"))
    }
}
