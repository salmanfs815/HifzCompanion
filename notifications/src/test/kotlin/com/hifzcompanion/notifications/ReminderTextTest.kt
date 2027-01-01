package com.hifzcompanion.notifications

import org.junit.Assert.assertEquals
import org.junit.Test

class ReminderTextTest {
    @Test
    fun `one page is singular, any other count is plural`() {
        assertEquals("1 page is ready to review.", morningReminderText(1))
        assertEquals("7 pages are ready to review.", morningReminderText(7))
        assertEquals("1 page left to review.", eveningReminderText(1))
        assertEquals("3 pages left to review.", eveningReminderText(3))
    }
}
