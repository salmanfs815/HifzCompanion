package ca.salmanfs.hifzcompanion.listeningtrial

import ca.salmanfs.hifzcompanion.listeningtrial.PageKeeper.Move
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PageKeeperTest {
    private val keeper = PageKeeper(Pages.passageFrom(Pages.pageOf(57, 1)!!))
    private var ms = 0L

    private fun at(surah: Int, ayah: Int, word: Int = 1, after: Long = 1_000): Move {
        ms += after
        return keeper.follow(Place(surah, ayah, word), ms)
    }

    @Test fun `a similar ayah of another surah is off the page, and the slip is at the last place`() {
        assertEquals(Move.Here, at(57, 2))
        assertEquals(Move.Here, at(57, 3, 2))
        assertEquals(Move.Away, at(59, 1, 5))
        assertEquals(Place(57, 3, 2), keeper.slip())
        assertEquals(Move.Away, at(59, 1, 9)) // still saying it
        assertEquals(Place(57, 3, 2), keeper.slip())
        assertEquals(Move.Here, at(57, 4))
        assertEquals(AyahRange(57, 1, 29), keeper.passage)
    }

    @Test fun `a second jump from the same place is a slip of its own`() {
        at(57, 7, 4)
        at(64, 8, 8)
        assertTrue(keeper.isNewSlip)
        at(64, 8, 10)
        assertFalse(keeper.isNewSlip) // the same phrase, still going
        at(24, 62, 7)
        assertTrue(keeper.isNewSlip)
        at(57, 7, 4)
        at(24, 62, 7)
        assertTrue(keeper.isNewSlip) // back on the page in between
    }

    @Test fun `leaping about on the page first doesn't move the slip`() {
        at(57, 6)
        at(57, 7, 3)
        at(57, 9, 4)
        assertEquals(Move.Away, at(64, 8, 8))
        assertEquals(Place(57, 7, 3), keeper.slip())
    }

    @Test fun `a leap long before is the reciter's own`() {
        at(57, 5)
        at(57, 1)
        at(57, 2, after = 9_000)
        at(59, 1, 5)
        assertEquals(Place(57, 2, 1), keeper.slip())
    }

    @Test fun `nothing to point at before the first place`() {
        assertEquals(Move.Away, at(59, 1))
        assertNull(keeper.slip())
    }

    @Test fun `reading on into the next surah moves there`() {
        at(57, 29, 10)
        assertEquals(Move.OnToNext, at(58, 1))
        assertEquals(AyahRange(58, 1, 22), keeper.passage)
        assertEquals(Move.Here, at(58, 9))
        assertEquals(Move.Away, at(64, 8))
        assertEquals(58, keeper.passage.surah)
        assertEquals(Move.Here, at(57, 3)) // back to repeat
        assertEquals(AyahRange(57, 1, 29), keeper.passage)
        assertEquals(57..58, keeper.surahs)
    }

    @Test fun `the next surah twice in a row is reading on after all`() {
        at(57, 27)
        assertEquals(Move.Away, at(58, 1))
        assertEquals(Move.OnToNextAfterAll, at(58, 1, 6))
        assertEquals(58, keeper.passage.surah)
    }
}
