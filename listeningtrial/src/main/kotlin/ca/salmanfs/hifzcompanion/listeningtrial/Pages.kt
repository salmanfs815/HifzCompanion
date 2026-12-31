package ca.salmanfs.hifzcompanion.listeningtrial

import com.hifzcompanion.core.domain.quran.QuranMetadata

data class AyahRange(val surah: Int, val first: Int, val last: Int)

/** Hifz Companion's own pages, as ayah ranges. */
object Pages {
    const val LAST = 604

    /** [QuranMetadata] keeps its ranges private and shows them as "Ya-Sin 1–12; ...", so they are read back from there. */
    val ranges: List<List<AyahRange>> = (1..LAST).map { page ->
        val labels = QuranMetadata.ayahLabelForPage(page).split("; ")
        QuranMetadata.referenceForPage(page).surahs.zip(labels) { surah, label ->
            val (first, last) = label.substringAfterLast(' ').split('–').map(String::toInt)
            AyahRange(surah.number, first, last)
        }
    }

    private val pageByAyah: Map<Pair<Int, Int>, Int> = buildMap {
        ranges.forEachIndexed { index, page ->
            page.forEach { range -> for (ayah in range.first..range.last) put(range.surah to ayah, index + 1) }
        }
    }

    fun pageOf(surah: Int, ayah: Int): Int? = pageByAyah[surah to ayah]

    fun ayahsOn(page: Int): Int = ranges[page - 1].sumOf { it.last - it.first + 1 }

    fun label(page: Int): String = QuranMetadata.ayahLabelForPage(page)

    fun surahName(surah: Int): String = QuranMetadata.surahs[surah - 1].name

    private val lastAyahs: Map<Int, Int> = pageByAyah.keys.groupBy({ it.first }, { it.second }).mapValues { it.value.max() }

    fun lastAyahOf(surah: Int): Int = lastAyahs.getValue(surah)

    /** From the start of [page] to the end of the surah it starts in, so reading on to the next page is still inside. */
    fun passageFrom(page: Int): AyahRange {
        val start = ranges[page - 1].first()
        return AyahRange(start.surah, start.first, lastAyahOf(start.surah))
    }
}
