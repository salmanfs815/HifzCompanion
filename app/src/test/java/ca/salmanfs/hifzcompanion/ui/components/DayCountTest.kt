package ca.salmanfs.hifzcompanion.ui.components

import org.junit.Assert.assertEquals
import org.junit.Test

class DayCountTest {
    @Test
    fun `one day is singular, any other count is plural`() {
        assertEquals("0 days", dayCount(0))
        assertEquals("1 day", dayCount(1))
        assertEquals("2 days", dayCount(2))
        assertEquals("1 Day", dayCount(1, capitalized = true))
        assertEquals("31 Days", dayCount(31, capitalized = true))
    }
}
