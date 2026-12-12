package com.hifzcompanion.notifications

import com.hifzcompanion.core.domain.models.UserSettings
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Test
import java.time.Instant
import java.time.ZonedDateTime

class ReminderTimesTest {
    // 2026-12-04 is a Friday.
    private val settings = UserSettings(morningNotificationTime = "06:40", eveningNotificationTime = "20:00", weeklyNotificationDay = 5)

    private fun next(kind: NotificationKind, after: String, settings: UserSettings = this.settings) =
        ReminderTimes.next(kind, settings, ZonedDateTime.parse(after))

    @Test
    fun `a time still ahead is due today, exactly on the minute`() {
        assertEquals(ZonedDateTime.parse("2026-12-04T06:40:00Z"), next(NotificationKind.MORNING, "2026-12-04T06:38:21.5Z"))
    }

    @Test
    fun `a time that is now or has passed is due tomorrow`() {
        assertEquals(ZonedDateTime.parse("2026-12-05T06:40:00Z"), next(NotificationKind.MORNING, "2026-12-04T06:40:00Z"))
        assertEquals(ZonedDateTime.parse("2026-12-05T06:40:00Z"), next(NotificationKind.MORNING, "2026-12-04T09:00:00Z"))
    }

    @Test
    fun `weekly summary is due on the chosen day at the evening time`() {
        assertEquals(ZonedDateTime.parse("2026-12-04T20:00:00Z"), next(NotificationKind.WEEKLY, "2026-12-04T19:59:00Z"))
        assertEquals(ZonedDateTime.parse("2026-12-11T20:00:00Z"), next(NotificationKind.WEEKLY, "2026-12-04T20:00:00Z"))
        assertEquals(ZonedDateTime.parse("2026-12-06T20:00:00Z"), next(NotificationKind.WEEKLY, "2026-12-04T21:00:00Z", settings.copy(weeklyNotificationDay = 7)))
    }

    @Test
    fun `local time is kept across daylight saving changes`() {
        val zone = "[America/Toronto]"
        assertEquals(ZonedDateTime.parse("2026-11-01T06:40:00-05:00$zone"), next(NotificationKind.MORNING, "2026-10-31T07:00:00-04:00$zone"))
        // 02:30 doesn't exist on the day clocks go forward, but it must be back to 02:30 the day after.
        val night = settings.copy(morningNotificationTime = "02:30")
        assertEquals(ZonedDateTime.parse("2026-03-08T03:30:00-04:00$zone"), next(NotificationKind.MORNING, "2026-03-07T03:00:00-05:00$zone", night))
        assertEquals(ZonedDateTime.parse("2026-03-09T02:30:00-04:00$zone"), next(NotificationKind.MORNING, "2026-03-08T04:00:00-04:00$zone", night))
    }

    @Test
    fun `schedule key changes only with the settings that affect that reminder`() {
        fun changed(kind: NotificationKind, other: UserSettings) =
            ReminderTimes.scheduleKey(kind, settings) != ReminderTimes.scheduleKey(kind, other)

        val evening = settings.copy(eveningNotificationTime = "21:00", rotationDays = 20)
        assertEquals(listOf(false, true, true), NotificationKind.entries.map { changed(it, evening) })
        val day = settings.copy(weeklyNotificationDay = 1)
        assertEquals(listOf(false, false, true), NotificationKind.entries.map { changed(it, day) })
        assertNotEquals(ReminderTimes.scheduleKey(NotificationKind.MORNING, settings), ReminderTimes.scheduleKey(NotificationKind.MORNING, settings.copy(morningNotificationTime = "06:41")))
    }

    private fun onStart(now: String, lastSet: String?) =
        ReminderTimes.onStart(NotificationKind.MORNING, settings, ZonedDateTime.parse(now), lastSet?.let(Instant::parse))

    @Test
    fun `on start an unchanged reminder keeps the time it was set for`() {
        // Ahead: the alarm is set again for the same time, which also brings back one that a force-stop dropped.
        assertEquals(Instant.parse("2026-12-05T06:40:00Z"), onStart("2026-12-04T09:00:00Z", "2026-12-05T06:40:00Z"))
        // Passed a little: an inexact alarm can still be on its way, so it goes off now instead of being skipped.
        assertEquals(Instant.parse("2026-12-04T06:40:00Z"), onStart("2026-12-04T07:20:00Z", "2026-12-04T06:40:00Z"))
    }

    @Test
    fun `on start a reminder long past or changed is set for its next time`() {
        assertEquals(Instant.parse("2026-12-05T06:40:00Z"), onStart("2026-12-04T07:40:00Z", "2026-12-04T06:40:00Z"))
        assertEquals(Instant.parse("2026-12-05T06:40:00Z"), onStart("2026-12-04T09:00:00Z", "2026-12-02T06:40:00Z"))
        assertEquals(Instant.parse("2026-12-05T06:40:00Z"), onStart("2026-12-04T09:00:00Z", null))
        assertEquals(Instant.parse("2026-12-04T06:40:00Z"), onStart("2026-12-04T06:00:00Z", null))
    }
}
