package com.hifzcompanion.core.domain.quran

/**
 * What each page of a printed mushaf holds, worked out from where its pages start.
 *
 * @param starts the first ayah on each page, as surah:ayah, or surah:ayah.word for a page that
 * starts partway through an ayah. Pages are separated by |.
 * @param sharedLines the lines each surah takes on pages shared by two or more surahs, as
 * page:surah=lines,surah=lines. A surah's header (title and basmala) counts toward that surah.
 * Pages not listed belong to a single surah.
 * @param juzStarts the page each juz starts on.
 */
internal class PageContent(
    starts: String,
    sharedLines: String,
    val juzStarts: IntArray,
    private val linesPerPage: Int
) {
    /** The part of one surah that sits on a page: [words], counted from the first word of the Qur'an, in [lines] lines. */
    data class Fragment(val surah: Int, val words: IntRange, val lines: Int) {
        val firstAyah: Int get() = AyahIndex.ayahAt(words.first)
        val lastAyah: Int get() = AyahIndex.ayahAt(words.last)
    }

    private val sharedPageLines: Map<Int, Map<Int, Int>> = sharedLines.split('|').associate { entry ->
        val (page, owners) = entry.split(':')
        page.toInt() to owners.split(',').associate { owner ->
            val (surah, lines) = owner.split('=')
            surah.toInt() to lines.toInt()
        }
    }

    /** The pages as printed. */
    private val printed: List<List<Fragment>> = run {
        val firstWords = starts.split('|').map(AyahIndex::parse)
        firstWords.mapIndexed { index, first ->
            val last = (firstWords.getOrNull(index + 1) ?: (AyahIndex.wordCount + 1)) - 1
            (AyahIndex.surahAt(first)..AyahIndex.surahAt(last)).map { surah ->
                val all = AyahIndex.wordsOf(surah)
                Fragment(
                    surah,
                    maxOf(first, all.first)..minOf(last, all.last),
                    sharedPageLines[index + 1]?.get(surah) ?: linesPerPage
                )
            }
        }
    }

    val pageCount: Int get() = printed.size

    /**
     * The app's pages. They follow the printed mushaf except where a surah ends and the
     * next one begins on the same page: there the smaller part joins its own surah's
     * neighbouring page, so each page belongs to one surah and a surah can be recited and
     * logged without its neighbour. In the Madinah mushaf, page 551 (Al-Mumtahanah 12–13,
     * As-Saff 1–5) becomes As-Saff 1–5, and Al-Mumtahanah 12–13 joins page 550. A surah
     * that fits entirely on a shared page (such as the last three on page 604) has nowhere
     * else to go and stays.
     */
    val fragments: List<List<Fragment>> = run {
        // Once is enough for the Madinah mushaf. In the 13-line IndoPak one, Al-Infitar has as many
        // lines on page 824 as on 825; joined there, it outgrows the start of Al-Mutaffifin.
        var pages = printed
        while (true) {
            val joined = withPartsJoined(pages)
            if (joined == pages) break
            pages = joined
        }
        pages
    }

    private fun withPartsJoined(before: List<List<Fragment>>): List<List<Fragment>> {
        val ranges = before.withIndex()
            .flatMap { (index, fragments) -> fragments.map { it.surah to index + 1 } }
            .groupBy({ it.first }, { it.second })
        // A part of a surah moves to the surah's neighbouring page when it is not the main
        // content of its own page, keyed by (page index, surah) to the target page index.
        val moves = mutableMapOf<Pair<Int, Int>, Int>()
        before.forEachIndexed { index, fragments ->
            if (fragments.size < 2) return@forEachIndexed
            val page = index + 1
            val largest = fragments.maxOf { it.lines }
            for (fragment in fragments) {
                if (fragment.lines >= largest) continue
                val range = ranges.getValue(fragment.surah)
                moves[index to fragment.surah] = when {
                    page == range.last() && page > range.first() -> index - 1 // end of a surah
                    page == range.first() && page < range.last() -> index + 1 // start of a surah
                    else -> continue // the whole surah is on this page
                }
            }
        }
        // When both parts of a split surah would move (e.g. Al-'Adiyat on Madinah pages 599-600),
        // only the smaller one does, joining the larger. Of two equal parts, the first moves.
        val opposites = moves.filter { (key, target) -> moves[target to key.second] == key.first }
        for ((key, target) in opposites) {
            val (index, surah) = key
            val lines = before[index].first { it.surah == surah }.lines
            val otherLines = before[target].first { it.surah == surah }.lines
            if (lines > otherLines || lines == otherLines && index > target) moves -= key
        }
        val pages = before.map { it.toMutableList() }
        for ((key, target) in moves) {
            val (index, surah) = key
            val fragment = pages[index].first { it.surah == surah }
            pages[index].remove(fragment)
            val position = pages[target].indexOfFirst { it.surah == surah }
            val neighbour = pages[target][position]
            pages[target][position] = Fragment(
                surah,
                minOf(fragment.words.first, neighbour.words.first)..maxOf(fragment.words.last, neighbour.words.last),
                fragment.lines + neighbour.lines
            )
        }
        return pages
    }

    val surahs: List<SurahInfo> = SURAH_NAMES.mapIndexed { index, name ->
        val pages = fragments.indices.filter { page -> fragments[page].any { it.surah == index + 1 } }
        SurahInfo(index + 1, name, (pages.first() + 1)..(pages.last() + 1))
    }
}

/** Finds the surah and ayah of a word, counted from the first word of the Qur'an, and back. */
internal object AyahIndex {
    /** For each surah, the first word of each of its ayahs, and one past the end. */
    private val ayahStarts: List<IntArray> = run {
        var next = 1
        AyahWords.ENCODED.split('|').map { surah ->
            val counts = surah.trim().split(' ').map(String::toInt)
            IntArray(counts.size + 1) { i -> if (i == 0) next else { next += counts[i - 1]; next } }
        }
    }

    val wordCount: Int = ayahStarts.last().last() - 1

    fun wordsOf(surah: Int): IntRange = ayahStarts[surah - 1].let { it.first() until it.last() }

    fun surahAt(word: Int): Int = ayahStarts.indexOfLast { it.first() <= word } + 1

    fun ayahAt(word: Int): Int = ayahStarts[surahAt(word) - 1].indexOfLast { it <= word } + 1

    /** The word that "surah:ayah" or "surah:ayah.word" names. */
    fun parse(place: String): Int {
        val (surah, rest) = place.split(':')
        val ayah = rest.substringBefore('.').toInt()
        val word = rest.substringAfter('.', "1").toInt()
        return ayahStarts[surah.toInt() - 1][ayah - 1] + word - 1
    }
}

private val SURAH_NAMES = listOf(
    "Al-Fatihah", "Al-Baqarah", "Ali 'Imran", "An-Nisa", "Al-Ma'idah", "Al-An'am",
    "Al-A'raf", "Al-Anfal", "At-Tawbah", "Yunus", "Hud", "Yusuf", "Ar-Ra'd", "Ibrahim",
    "Al-Hijr", "An-Nahl", "Al-Isra", "Al-Kahf", "Maryam", "Taha", "Al-Anbya", "Al-Hajj",
    "Al-Mu'minun", "An-Nur", "Al-Furqan", "Ash-Shu'ara", "An-Naml", "Al-Qasas",
    "Al-'Ankabut", "Ar-Rum", "Luqman", "As-Sajdah", "Al-Ahzab", "Saba", "Fatir", "Ya-Sin",
    "As-Saffat", "Sad", "Az-Zumar", "Ghafir", "Fussilat", "Ash-Shura", "Az-Zukhruf",
    "Ad-Dukhan", "Al-Jathiyah", "Al-Ahqaf", "Muhammad", "Al-Fath", "Al-Hujurat", "Qaf",
    "Adh-Dhariyat", "At-Tur", "An-Najm", "Al-Qamar", "Ar-Rahman", "Al-Waqi'ah", "Al-Hadid",
    "Al-Mujadilah", "Al-Hashr", "Al-Mumtahanah", "As-Saff", "Al-Jumu'ah", "Al-Munafiqun",
    "At-Taghabun", "At-Talaq", "At-Tahrim", "Al-Mulk", "Al-Qalam", "Al-Haqqah", "Al-Ma'arij",
    "Nuh", "Al-Jinn", "Al-Muzzammil", "Al-Muddaththir", "Al-Qiyamah", "Al-Insan",
    "Al-Mursalat", "An-Naba", "An-Nazi'at", "'Abasa", "At-Takwir", "Al-Infitar",
    "Al-Mutaffifin", "Al-Inshiqaq", "Al-Buruj", "At-Tariq", "Al-A'la", "Al-Ghashiyah",
    "Al-Fajr", "Al-Balad", "Ash-Shams", "Al-Layl", "Ad-Duha", "Ash-Sharh", "At-Tin",
    "Al-'Alaq", "Al-Qadr", "Al-Bayyinah", "Az-Zalzalah", "Al-'Adiyat", "Al-Qari'ah",
    "At-Takathur", "Al-'Asr", "Al-Humazah", "Al-Fil", "Quraysh", "Al-Ma'un", "Al-Kawthar",
    "Al-Kafirun", "An-Nasr", "Al-Masad", "Al-Ikhlas", "Al-Falaq", "An-Nas"
)
