package ca.salmanfs.hifzcompanion.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DayCountTest {
    @Test
    fun `one day is singular, any other count is plural`() {
        assertEquals("0 days", dayCount(0))
        assertEquals("1 day", dayCount(1))
        assertEquals("2 days", dayCount(2))
        assertEquals("1 page", pageCount(1))
        assertEquals("31 pages", pageCount(31))
    }
}
