package ca.salmanfs.hifzcompanion.listeningtrial

import kotlin.math.abs

/**
 * Tells whether Tilawa's place is still by the page being recited. When a phrase from a similar ayah is said, Tilawa
 * looks through the whole Quran, moves to the other surah and stops checking the page, even when it was told the page.
 * The take then starts listening again on the page, and marks where that happened. Tested without a phone.
 */
class PageKeeper(private val page: AyahRange) {
    enum class Move { Here, OnToNext, OnToNextAfterAll, Away }

    /** What Tilawa is told when the take starts over. */
    var passage = page
        private set

    /** The surahs of this take so far. */
    val surahs get() = page.surah..furthest

    private var furthest = page.surah
    private val trail = ArrayDeque<Pair<Long, Place>>()
    private var wentToNext = false
    private var away = false

    /**
     * Whether the page was found again since the time before. Until then it is still the same phrase that takes a new
     * session away too, even to yet another surah.
     */
    var wasBack = false
        private set

    fun follow(place: Place, heardMs: Long): Move {
        val last = trail.lastOrNull()?.second
        val next = place.surah == passage.surah + 1 && last?.surah == passage.surah
        val move = when {
            // On, or back to repeat. More than a page from the last place it is a similar phrase read earlier in the take.
            place.surah in surahs -> if (last == null || pagesApart(last, place) <= 1) Move.Here else Move.Away
            next && place.ayah <= 2 && last!!.ayah >= Pages.lastAyahOf(passage.surah) - 1 -> Move.OnToNext
            // To the next surah a second time, without finding the page in between: that is reading on, not a slip.
            next && wentToNext -> Move.OnToNextAfterAll
            else -> Move.Away
        }
        wentToNext = move == Move.Away && next
        if (move == Move.Away) {
            wasBack = !away
            away = true
            return move
        }
        away = false
        if (place.surah != passage.surah) {
            passage = if (place.surah == page.surah) page else AyahRange(place.surah, 1, Pages.lastAyahOf(place.surah))
            furthest = maxOf(furthest, place.surah)
        }
        trail += heardMs to place
        while (trail.size > 1 && trail[1].first < heardMs - LOOK_BACK_MS) trail.removeFirst()
        return move
    }

    /**
     * Where the other words were said: the last place, or the one before Tilawa leapt about on the page looking for them
     * in the seconds before it left. Null when no place was found yet.
     */
    fun slip(): Place? {
        val at = (1..trail.lastIndex).firstOrNull { i ->
            val from = trail[i - 1].second
            val to = trail[i].second
            from.surah == to.surah && to.ayah !in from.ayah..from.ayah + 1
        }
        if (at != null) while (trail.size > at) trail.removeLast()
        return trail.lastOrNull()?.second
    }

    private fun pagesApart(a: Place, b: Place) = abs((Pages.pageOf(a.surah, a.ayah) ?: 0) - (Pages.pageOf(b.surah, b.ayah) ?: 0))

    private companion object {
        const val LOOK_BACK_MS = 8_000
    }
}
