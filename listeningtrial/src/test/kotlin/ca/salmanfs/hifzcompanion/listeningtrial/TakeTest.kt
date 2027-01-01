package ca.salmanfs.hifzcompanion.listeningtrial

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class TakeTest {
    private val take = Take(582, toldThePage = true, Battery(80, 3_000_000, 30.0, pluggedIn = false))

    private fun locked(wallMs: Long, ayah: Int, word: Int = 1, from: Int = ayah, surah: Int = 78, heardMs: Long = wallMs - 500) =
        take.onPosition(wallMs, heardMs, "locked", Place(surah, ayah, word), Place(surah, from, 1))

    private fun report() = take.report(90_000, 700, Battery(79, 2_970_000, 31.5, pluggedIn = false), 300)

    @Test fun `counts the ayahs followed on each page`() {
        locked(2_000, 2, from = 1, surah = 2)
        locked(5_000, 3, from = 1, surah = 2)
        locked(6_000, 5, from = 1, surah = 2) // ayah 4 skipped: the range covers it, but it wasn't followed
        locked(7_000, 6, from = 1, surah = 2)
        assertEquals(4, take.followedOn(2))
        assertEquals(1, take.followedOn(3))
        assertTrue(report(), "Page 2: followed 4 of 5 ayahs" in report())
        take.onChecker("a", "confirmed", false, "skipped_passage", Place(2, 3, 1))
        assertTrue(report(), "Page 2: followed 3 of 5 ayahs" in report())
        assertTrue(report(), "Found the place after 2.0 s" in report())
    }

    @Test fun `going from following to unsure to lost is one loss`() {
        locked(2_000, 5)
        take.onPosition(4_000, 3_500, "ambiguous", null)
        take.onPosition(5_000, 4_500, "lost", null)
        take.onPosition(6_000, 5_500, "acquiring", null)
        locked(7_000, 6)
        assertTrue(report(), "Lost the place: 1 (78:5 word 1). Unsure: 1. Not following for 3.0 s in all" in report())
    }

    @Test fun `a loss that lasts to the end counts until Stop`() {
        locked(2_000, 5)
        take.onPosition(80_000, 79_500, "lost", null)
        assertTrue(report(), "Not following for 10.0 s in all" in report())
    }

    @Test fun `looking for the first place isn't a loss`() {
        take.onPosition(500, 400, "acquiring", null)
        take.onPosition(900, 800, "lost", null)
        locked(1_500, 1)
        assertTrue(report(), "Lost the place: 0. Unsure: 0. Not following for 0.0 s in all" in report())
    }

    @Test fun `repeating is no jump, and neither is reading on into the next surah`() {
        locked(1_000, 10)
        locked(2_000, 7)
        locked(3_000, 40, surah = 78)
        locked(4_000, 1, surah = 79)
        locked(5_000, 3, surah = 112)
        assertTrue(report(), "Jumped ahead or elsewhere: 2 (78:7 word 1 to 78:40 word 1, 79:1 word 1 to 112:3 word 1)" in report())
    }

    @Test fun `shows a mark once confirmed or owed, and takes it down when settled`() {
        val at = Place(78, 3, 2)
        take.onChecker("a", "suspected", false, "omitted_word", at)
        assertTrue(take.marks.isEmpty())
        take.onChecker("a", "suspected", true, "omitted_word", at)
        assertEquals(1, take.marks.size)
        take.judge("a", Verdict.SaidRight)
        take.onChecker("a", "confirmed", false, "omitted_word", at)
        assertEquals(Verdict.SaidRight, take.marks.single().verdict)
        assertTrue(report(), "78:3 word 2, word not heard: I said it right" in report())
        take.judge("a", Verdict.SaidRight)
        assertEquals(null, take.marks.single().verdict)
        take.onChecker("a", "resolved", false, "omitted_word", at)
        assertTrue(take.marks.isEmpty())
    }

    @Test fun `going off the page is one mark for each place, unless Tilawa marks the word itself`() {
        take.onAway(null, Place(59, 1, 5), 500, wasBack = true) // before any place: nothing to point at
        assertTrue(take.marks.isEmpty())
        take.onAway(Place(78, 5, 1), Place(59, 1, 5), 3_000, wasBack = true)
        take.onAway(Place(78, 5, 1), Place(64, 8, 4), 4_000, wasBack = false) // the same phrase, still going
        assertEquals("heard other words around here", take.marks.single().text)
        take.onChecker("a", "confirmed", false, "wrong_word", Place(78, 5, 2))
        assertEquals("wrong_word", take.marks.single().kind)
        take.onChecker("a", "uncertain", false, "wrong_word", Place(78, 5, 2)) // taken down: the other one still stands
        take.onAway(Place(78, 5, 2), Place(64, 8, 4), 9_000, wasBack = true) // repeated, and wrong again
        assertEquals("heard other words around here, 2 times", take.marks.single().text)
        take.onAway(Place(78, 6, 1), Place(64, 8, 4), 12_000, wasBack = true)
        assertEquals(2, take.marks.size)
        assertTrue(report(), "Went off the page and started over: 5 (before finding it, heard as 59:1 word 5; 78:5 word 1, heard as 59:1 word 5; " in report())
        take.wasReadingOn()
        assertEquals(1, take.marks.size)
        assertTrue(report(), "started over: 4 (" in report())
    }

    @Test fun `reports the delay, the battery and being plugged in`() {
        take.onPosition(500, 0, "acquiring", null)
        locked(1_000, 1, heardMs = 0) // finding the place: not a delay
        locked(1_500, 1, heardMs = 1_200)
        locked(2_000, 2, heardMs = 1_500)
        locked(9_000, 3, heardMs = 5_000)
        assertTrue(report(), "Behind me by 0.5 s usually, 4.0 s at most. Done 0.7 s after Stop" in report())
        assertTrue(report(), "Battery: 80% to 79%, 30 mAh, 30.0 to 31.5 °C" in report())
        val plugged = take.report(90_000, 700, Battery(79, null, 31.5, pluggedIn = true), null)
        assertTrue(plugged, "Battery: 80% to 79%, 30.0 to 31.5 °C (plugged in, so this says nothing)" in plugged)
    }
}
