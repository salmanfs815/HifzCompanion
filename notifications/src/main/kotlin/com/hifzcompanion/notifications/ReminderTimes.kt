package com.hifzcompanion.notifications

import com.hifzcompanion.core.domain.models.UserSettings
import java.time.DayOfWeek
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal object ReminderTimes {
    /** The first time [kind] is due strictly after [after]. */
    fun next(kind: NotificationKind, settings: UserSettings, after: ZonedDateTime): ZonedDateTime {
        val time = timeOf(kind, settings)
        if (kind != NotificationKind.WEEKLY) {
            val today = after.with(time)
            return if (today.isAfter(after)) today else after.plusDays(1).with(time)
        }
        val thisWeek = after.with(TemporalAdjusters.nextOrSame(weeklyDay(settings))).with(time)
        return if (thisWeek.isAfter(after)) thisWeek else thisWeek.plusWeeks(1).with(time)
    }

    /** Identifies when [kind] is set to fire, so a changed setting can be told apart from an unchanged one. */
    fun scheduleTag(kind: NotificationKind, settings: UserSettings): String {
        val time = timeOf(kind, settings)
        return if (kind == NotificationKind.WEEKLY) "schedule:${weeklyDay(settings)}@$time" else "schedule:$time"
    }

    private fun timeOf(kind: NotificationKind, settings: UserSettings): LocalTime {
        // The weekly summary goes out at the evening reminder's time.
        val value = if (kind == NotificationKind.MORNING) settings.morningNotificationTime else settings.eveningNotificationTime
        return runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(8, 0)).truncatedTo(ChronoUnit.MINUTES)
    }

    private fun weeklyDay(settings: UserSettings): DayOfWeek = DayOfWeek.of(settings.weeklyNotificationDay.coerceIn(1, 7))
}
