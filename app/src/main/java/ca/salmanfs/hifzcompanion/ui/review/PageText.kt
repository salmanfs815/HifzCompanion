package ca.salmanfs.hifzcompanion.ui.review

import android.content.Context
import androidx.annotation.FontRes
import ca.salmanfs.hifzcompanion.R
import com.hifzcompanion.core.domain.models.MushafType
import java.io.BufferedReader
import java.text.Normalizer

/** One row of a page, as the mushaf prints it. */
sealed interface PageRow {
    data class SurahTitle(val words: List<String>) : PageRow

    /** A line of text. The print stretches it to the full width, unless it is [centered]. */
    data class Line(val words: List<String>, val centered: Boolean) : PageRow

    /**
     * What follows is on the next printed page: the end of a surah that joined this page, or the page after its start.
     * [number] counts from 1 for the page with Al-Fatihah, like the app's pages.
     */
    data class PrintedPage(val number: Int) : PageRow
}

/** The text of this mushaf's pages. Settings saved as URDU or TAJWEED have always used Madinah's. */
val MushafType.pageText: PageText
    get() = when (this) {
        MushafType.MADINAH, MushafType.URDU, MushafType.TAJWEED -> PageText.MADINAH
        MushafType.INDOPAK_15 -> PageText.INDOPAK_15
        MushafType.INDOPAK_13 -> PageText.INDOPAK_13
    }

/**
 * The Qur'an text of the app's pages, line by line as in print: the 1405H Madinah mushaf, and the IndoPak ones the
 * app has pages for. The files are written and checked by tools/page_text.py, which also describes their rows, and
 * tools/indopak_text.py. The text of each is written for its [font].
 */
enum class PageText(val asset: String, @param:FontRes val font: Int) {
    MADINAH("quran/madinah-1405.txt", R.font.digitalkhatt_old_madina),
    INDOPAK_15("quran/indopak-15.txt", R.font.digitalkhatt_indopak),
    INDOPAK_13("quran/indopak-13.txt", R.font.digitalkhatt_indopak);

    /**
     * [word] as it has to be written for the font. A digit makes Android treat a word's end as left to right. The
     * IndoPak font then puts the marks over an ayah's number beside it, and on older versions the number goes missing.
     */
    fun drawn(word: String): String =
        if (this != MADINAH && word.any(Char::isDigit)) "$RIGHT_TO_LEFT$word$END_DIRECTION" else word

    /** Reads the file up to [page]. Don't call it on the main thread. */
    fun load(context: Context, page: Int): List<PageRow> =
        context.assets.open(asset).bufferedReader().use { read(it, page) }

    companion object {
        private const val RIGHT_TO_LEFT = '\u202E'
        private const val END_DIRECTION = '\u202C'

        fun read(source: BufferedReader, page: Int): List<PageRow> = source.lineSequence()
            .dropWhile { it != "=$page" }
            .drop(1)
            .takeWhile { !it.startsWith("=") }
            .map(::parse)
            .toList()

        private fun parse(row: String): PageRow = when (row.first()) {
            '-' -> PageRow.PrintedPage(row.drop(1).toInt())
            '^' -> PageRow.SurahTitle(row.drop(1).split(' '))
            '~' -> PageRow.Line(row.drop(1).split(' '), centered = true)
            else -> PageRow.Line(row.split(' '), centered = false)
        }

        /** The page for a screen reader: the same words, in the everyday spelling of letters the font needs written apart. */
        fun spoken(rows: List<PageRow>): String = rows.mapNotNull { row ->
            when (row) {
                is PageRow.SurahTitle -> row.words
                is PageRow.Line -> row.words
                is PageRow.PrintedPage -> null
            }
        }.joinToString("\n") { words ->
            val joined = words.joinToString(" ").replace("\u034F", "")
                .replace('\u08F0', '\u064B').replace('\u08F1', '\u064C').replace('\u08F2', '\u064D')
                .replace('\u06E4', '\u0653')
            Normalizer.normalize(joined, Normalizer.Form.NFC)
        }
    }
}
