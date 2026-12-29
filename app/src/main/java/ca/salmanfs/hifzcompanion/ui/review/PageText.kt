package ca.salmanfs.hifzcompanion.ui.review

import android.content.Context
import com.hifzcompanion.core.domain.models.MushafType
import java.io.BufferedReader
import java.text.Normalizer

/** One row of a page, as the Madinah mushaf prints it. */
internal sealed interface PageRow {
    data class SurahTitle(val words: List<String>) : PageRow

    /** A line of text. The print stretches it to the full width, unless it is [centered]. */
    data class Line(val words: List<String>, val centered: Boolean) : PageRow

    /** What follows is on the next printed page: the end of a surah that joined this page, or the page after its start. */
    data class PrintedPage(val number: Int) : PageRow
}

/** Whether [PageText] has this mushaf's pages. Settings saved as URDU or TAJWEED have always used Madinah's. */
internal val MushafType.hasPageText: Boolean
    get() = this in listOf(MushafType.MADINAH, MushafType.URDU, MushafType.TAJWEED)

/**
 * The Qur'an text of the app's pages, line by line as in the 1405H Madinah mushaf. The file is written
 * and checked by tools/page_text.py, which also describes its rows.
 */
internal object PageText {
    const val ASSET = "quran/madinah-1405.txt"

    /** Reads the file up to [page]. Don't call it on the main thread. */
    fun load(context: Context, page: Int): List<PageRow> =
        context.assets.open(ASSET).bufferedReader().use { read(it, page) }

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
        Normalizer.normalize(joined, Normalizer.Form.NFC)
    }
}
