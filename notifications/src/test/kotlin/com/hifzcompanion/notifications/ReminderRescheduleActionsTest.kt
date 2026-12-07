package com.hifzcompanion.notifications

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class ReminderRescheduleActionsTest {
    @Test
    fun `boot, app replacement, clock changes and alarm permission trigger reminder recovery`() {
        assertTrue(ReminderRescheduleActions.contains(ReminderRescheduleActions.BOOT_COMPLETED))
        assertTrue(ReminderRescheduleActions.contains(ReminderRescheduleActions.MY_PACKAGE_REPLACED))
        assertTrue(ReminderRescheduleActions.contains(ReminderRescheduleActions.TIME_SET))
        assertTrue(ReminderRescheduleActions.contains(ReminderRescheduleActions.TIMEZONE_CHANGED))
        assertTrue(ReminderRescheduleActions.contains(ReminderRescheduleActions.EXACT_ALARM_PERMISSION_CHANGED))
    }

    @Test
    fun `unrelated and missing actions are ignored`() {
        assertFalse(ReminderRescheduleActions.contains("android.intent.action.LOCALE_CHANGED"))
        assertFalse(ReminderRescheduleActions.contains(null))
    }
}
