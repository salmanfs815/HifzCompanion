package ca.salmanfs.hifzcompanion.listeningtrial

import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import java.util.Locale

enum class Verdict(val text: String) { MySlip("my slip"), SaidRight("I said it right") }

data class Place(val surah: Int, val ayah: Int, val word: Int) {
    override fun toString() = "$surah:$ayah word $word"

    /** In the same ayah, a few words apart at most. */
    fun isBy(other: Place) = surah == other.surah && ayah == other.ayah && word - other.word in -3..3
}

/** Something Tilawa marked as a possible mistake. */
data class Mark(val id: String, val kind: String, val place: Place, val verdict: Verdict? = null, val times: Int = 1) {
    val text get() = Take.kindText(kind) + if (times > 1) ", $times times" else ""
}

data class Battery(val percent: Int, val microampHours: Long?, val celsius: Double, val pluggedIn: Boolean)

/**
 * What one take showed, kept as numbers and places: no audio and no Quran text. Tested without a phone. What the screen
 * shows is Compose state, so the screen follows every change by itself. Times called wall are milliseconds since the microphone opened; heard is the same moment on Tilawa's clock,
 * which counts the audio it was given, so the difference is how far behind the reciter it is.
 */
class Take(val startPage: Int, val toldThePage: Boolean, private val batteryBefore: Battery?) {
    var state by mutableStateOf("acquiring")
        private set
    var place by mutableStateOf<Place?>(null)
        private set
    var missedSlips by mutableIntStateOf(0)
    private var allMarks by mutableStateOf(listOf<Mark>())

    /** Where the page was left is shown only while Tilawa has no mark of its own right there. It can still take its own down. */
    val marks: List<Mark> get() = allMarks.filter { mark ->
        mark.kind != MISFIT || mark.verdict != null || allMarks.none { it.kind != MISFIT && it.place.isBy(mark.place) }
    }

    private var firstFoundMs: Long? = null
    private val lostAt = mutableListOf<Place>()
    private var unsure = 0
    private var awaySince: Long? = null
    private var awayMs = 0L
    private val jumps = mutableListOf<Pair<Place, Place>>()
    private val behind = mutableListOf<Long>()
    private val startedOver = mutableListOf<Pair<Place?, Place>>()
    private var followed by mutableStateOf(mapOf<Int, Set<Pair<Int, Int>>>())

    /** Ayahs it was on, without those it marked as skipped from their first word: it can touch one on its way past. */
    fun followedOn(page: Int): Int {
        val skipped = marks.filter { it.kind == "skipped_passage" && it.place.word == 1 }.map { it.place.surah to it.place.ayah }
        return followed[page]?.count { it !in skipped } ?: 0
    }

    fun onPosition(wallMs: Long, heardMs: Long, newState: String, word: Place?, spanStart: Place? = word) {
        val before = place
        // Only while following: finding a place looks back over audio from seconds ago.
        if (state == "locked" && newState == "locked") behind += (wallMs - heardMs).coerceAtLeast(0)
        if (state == "locked" && newState != "locked") {
            awaySince = wallMs
            if (newState == "ambiguous") unsure++
        }
        // It can go from following to unsure to lost: that is one loss.
        if (newState == "lost" && state != "lost" && before != null) lostAt += before
        if (newState == "locked" && word != null) {
            if (firstFoundMs == null) firstFoundMs = wallMs
            awaySince?.let { awayMs += wallMs - it }
            awaySince = null
            if (before != null && isJump(before, word)) jumps += before to word
            place = word
            // What it had already heard counts when it first finds the place. After that only the word it is on does,
            // because Tilawa's matched range also covers ayahs that were skipped.
            follow(if (before == null && spanStart != null) spanStart else word, word)
        }
        state = newState
    }

    /** Ahead by more than two ayahs, or to a surah that isn't the next one. Going back to repeat is normal. */
    private fun isJump(from: Place, to: Place) = when (to.surah) {
        from.surah -> to.ayah > from.ayah + 2
        from.surah + 1 -> to.ayah > 2
        else -> true
    }

    private fun follow(from: Place, to: Place) {
        val ayahs = if (from.surah == to.surah) (from.ayah..to.ayah).map { from.surah to it }
        else listOf(from.surah to from.ayah, to.surah to to.ayah)
        for (ayah in ayahs) Pages.pageOf(ayah.first, ayah.second)?.let { page ->
            val known = followed[page].orEmpty()
            if (ayah !in known) followed = followed + (page to known + ayah)
        }
    }

    /** Tilawa's rule for what to show: confirmed, or still owed after reading on; taken down if it is settled otherwise. */
    fun onChecker(id: String, checkerState: String, due: Boolean, kind: String, at: Place) {
        if (checkerState == "confirmed" || due) {
            allMarks = if (allMarks.any { it.id == id }) allMarks.map { if (it.id == id) it.copy(kind = kind, place = at) else it }
            else allMarks + Mark(id, kind, at)
        } else if (checkerState != "suspected") {
            allMarks = allMarks.filter { it.id != id }
        }
    }

    /**
     * Tilawa went to [heardAs], off the page, over words said at [slip], and the take starts over. One place is one mark,
     * however often it is repeated and goes wrong there; [wasBack] tells a new try from the same phrase still going on.
     */
    fun onAway(slip: Place?, heardAs: Place, heardMs: Long, wasBack: Boolean) {
        startedOver += slip to heardAs
        val known = allMarks.lastOrNull { slip != null && it.kind == MISFIT && it.place.isBy(slip) }
        if (known != null) {
            if (wasBack) allMarks = allMarks.map { if (it === known) it.copy(times = it.times + 1) else it }
        } else if (slip != null) {
            allMarks = allMarks + Mark("away-$heardMs", MISFIT, slip)
        }
    }

    /** The last time it went off the page was the reciter reading on into the next surah. */
    fun wasReadingOn() {
        val (slip, _) = startedOver.removeLastOrNull() ?: return
        val mark = allMarks.lastOrNull { slip != null && it.kind == MISFIT && it.verdict == null && it.place.isBy(slip) } ?: return
        allMarks = if (mark.times > 1) allMarks.map { if (it === mark) it.copy(times = it.times - 1) else it } else allMarks.filter { it !== mark }
    }

    /** Tapping the same answer again takes it back. */
    fun judge(id: String, verdict: Verdict) {
        allMarks = allMarks.map { if (it.id == id) it.copy(verdict = if (it.verdict == verdict) null else verdict) else it }
    }

    fun report(recitedMs: Long, finishMs: Long, batteryAfter: Battery?, memoryMb: Int?): String = buildString {
        appendLine("Started at page $startPage (${Pages.label(startPage)}), " + if (toldThePage) "told the page" else "not told the page")
        appendLine("Recited for ${duration(recitedMs)}")
        if (followed.isEmpty()) appendLine("Never found the place")
        for (page in followed.keys.sorted()) appendLine("  Page $page: followed ${followedOn(page)} of ${Pages.ayahsOn(page)} ayahs")
        firstFoundMs?.let { appendLine("Found the place after ${seconds(it)}") }
        val away = awayMs + (awaySince?.let { (recitedMs - it).coerceAtLeast(0) } ?: 0)
        appendLine("Lost the place: ${lostAt.size}" + lostAt.joinToString(prefix = " (", postfix = ")").takeIf { lostAt.isNotEmpty() }.orEmpty() +
            ". Unsure: $unsure. Not following for ${seconds(away)} in all")
        appendLine("Jumped ahead or elsewhere: ${jumps.size}" + jumps.joinToString(prefix = " (", postfix = ")") { "${it.first} to ${it.second}" }.takeIf { jumps.isNotEmpty() }.orEmpty())
        if (startedOver.isNotEmpty()) appendLine("Went off the page and started over: ${startedOver.size}" +
            startedOver.joinToString("; ", prefix = " (", postfix = ")") { "${it.first ?: "before finding it"}, heard as ${it.second}" })
        if (behind.isNotEmpty()) appendLine("Behind me by ${seconds(behind.sorted()[behind.size / 2])} usually, ${seconds(behind.max())} at most. Done ${seconds(finishMs)} after Stop")
        appendLine("Marked: ${marks.size}. My slips: ${marks.count { it.verdict == Verdict.MySlip }}. I said it right: ${marks.count { it.verdict == Verdict.SaidRight }}. Slips it missed: $missedSlips")
        for (mark in marks) appendLine("  ${mark.place}, ${mark.text}: ${mark.verdict?.text ?: "not answered"}")
        if (batteryBefore != null && batteryAfter != null) {
            val used = if (batteryBefore.microampHours != null && batteryAfter.microampHours != null)
                ", ${(batteryBefore.microampHours - batteryAfter.microampHours) / 1000} mAh" else ""
            val plugged = if (batteryBefore.pluggedIn || batteryAfter.pluggedIn) " (plugged in, so this says nothing)" else ""
            appendLine("Battery: ${batteryBefore.percent}% to ${batteryAfter.percent}%$used, ${batteryBefore.celsius} to ${batteryAfter.celsius} °C$plugged")
        }
        memoryMb?.let { appendLine("Memory: $it MB") }
    }.trimEnd()

    companion object {
        const val MISFIT = "misfit"

        fun kindText(kind: String) = when (kind) {
            "wrong_word" -> "heard a different word"
            "omitted_word" -> "word not heard"
            "added_word" -> "heard an extra word"
            "skipped_passage" -> "skipped from here"
            MISFIT -> "heard other words around here"
            else -> kind.replace('_', ' ')
        }

        fun seconds(ms: Long) = String.format(Locale.ROOT, "%.1f s", ms / 1000.0)

        private fun duration(ms: Long) = "${ms / 60_000} min ${ms / 1000 % 60} s"
    }
}
