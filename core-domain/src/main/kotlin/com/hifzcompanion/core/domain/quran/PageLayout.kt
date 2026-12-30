package com.hifzcompanion.core.domain.quran

data class SurahInfo(
    val number: Int,
    val name: String,
    val pageRange: IntRange
)

data class PageReference(
    val page: Int,
    val juz: Int,
    val surahs: List<SurahInfo>,
    val ayahLabel: String? = null
) {
    val surahLabel: String = surahs.joinToString(" / ") { it.name }
}

/** How selecting a surah maps onto pages it shares with a neighbouring surah. */
enum class SurahPageRule {
    /** Include every page the surah touches (used for the memorized set, so no ayah goes unscheduled). */
    ALL_TOUCHED_PAGES,

    /** Include a page only when the selected surahs cover most of its lines (used when logging a recitation). */
    MAJORITY_OF_PAGE
}

/**
 * The pages of one printed mushaf: which surahs, ayahs and juz each page holds.
 *
 * A page is known by its place in the mushaf, 1 for the page with Al-Fatihah. That is what the app
 * saves and what every `page` below means. The number printed on the page can differ: IndoPak
 * prints count the title page, so Al-Fatihah is on page 2 ([firstPageNumber]). Convert with
 * [numberOf] when showing a page and with [pageNumbered] when reading what someone typed.
 */
class PageLayout internal constructor(private val content: PageContent, val firstPageNumber: Int) {
    val pages: IntRange = 1..content.pageCount
    val pageCount: Int get() = content.pageCount

    /**
     * Pages in a typical juz: 20, or 28 of the smaller 13-line pages. The review plan is sized by it, so
     * the same amount of the Qur'an gets the same review cycle in every layout.
     */
    val juzPages: Int get() = pageCount / 30

    val surahs: List<SurahInfo> get() = content.surahs

    /** The number printed on [page]. */
    fun numberOf(page: Int): Int = page + firstPageNumber - 1

    /** The page with [number] printed on it, or null when there is none. */
    fun pageNumbered(number: Int): Int? = (number - firstPageNumber + 1).takeIf { it in pages }

    /** The printed page numbers, for example 2..611. */
    val pageNumbers: IntRange get() = numberOf(pages.first)..numberOf(pages.last)

    /** Every page that contains at least part of one of the surahs. */
    fun pagesForSurahs(numbers: Collection<Int>): List<Int> = numbers
        .mapNotNull { surahs.getOrNull(it - 1) }
        .flatMap { it.pageRange }
        .distinct()
        .sorted()

    fun pagesForSurahs(numbers: Collection<Int>, rule: SurahPageRule): List<Int> = when (rule) {
        SurahPageRule.ALL_TOUCHED_PAGES -> pagesForSurahs(numbers)
        SurahPageRule.MAJORITY_OF_PAGE -> majorityPagesForSurahs(numbers)
    }

    /**
     * Pages where the given surahs together fill more than half of the lines. Only pages
     * holding several whole short surahs are still shared (see [PageContent]); a short
     * surah there may count for nothing on its own, and selecting it with its neighbours
     * counts the page once they cover most of it.
     */
    fun majorityPagesForSurahs(numbers: Collection<Int>): List<Int> {
        val selected = numbers.filter { it in 1..surahs.size }.toSet()
        return pagesForSurahs(selected).filter { page ->
            selected.sumOf { surahLinesOnPage(page, it) } * 2 > linesOnPage(page)
        }
    }

    /** Lines [surah] occupies on [page], including its header. */
    fun surahLinesOnPage(page: Int, surah: Int): Int =
        fragments(page).filter { it.surah == surah }.sumOf { it.lines }

    /** Lines on [page]; more than the print has where a neighbouring surah's end or start joined it. */
    fun linesOnPage(page: Int): Int = fragments(page).sumOf { it.lines }

    fun pagesForSurahRange(first: Int, last: Int): List<Int> =
        pagesForSurahs((minOf(first, last).coerceIn(1, 114)..maxOf(first, last).coerceIn(1, 114)).toList())

    fun pagesForJuz(juz: Int): List<Int> {
        val safeJuz = juz.coerceIn(1, 30)
        val start = content.juzStarts[safeJuz - 1]
        val end = if (safeJuz == 30) pageCount else content.juzStarts[safeJuz] - 1
        return (start..end).toList()
    }

    fun juzForPage(page: Int): Int {
        val safePage = page.coerceIn(pages)
        return content.juzStarts.indexOfLast { it <= safePage } + 1
    }

    /**
     * For example "Al-Baqarah 6–16". In the 13-line layout an ayah can run on to the next page, and
     * then both pages name it.
     */
    fun ayahLabelForPage(page: Int): String =
        fragments(page.coerceIn(pages)).joinToString("; ") {
            "${surahs[it.surah - 1].name} ${it.firstAyah}–${it.lastAyah}"
        }

    fun referenceForPage(page: Int, ayahLabel: String? = null): PageReference {
        val safePage = page.coerceIn(pages)
        return PageReference(
            page = safePage,
            juz = juzForPage(safePage),
            surahs = fragments(safePage).map { surahs[it.surah - 1] },
            ayahLabel = ayahLabel ?: ayahLabelForPage(safePage)
        )
    }

    /** The words on [page], counted from the first word of the Qur'an, so that two layouts can be compared. */
    internal fun wordsOn(page: Int): List<IntRange> = fragments(page).map { it.words }

    private fun fragments(page: Int): List<PageContent.Fragment> = content.fragments.getOrNull(page - 1).orEmpty()
}
