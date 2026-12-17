package com.hifzcompanion.notifications

import com.hifzcompanion.core.domain.models.UserSettings
import java.time.DayOfWeek
import java.time.Duration
import java.time.Instant
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit
import java.time.temporal.TemporalAdjusters

internal object ReminderTimes {
    /** How late an alarm that hasn't gone off yet can still come. Android delivers inexact alarms within the hour. */
    val STILL_PENDING: Duration = Duration.ofHours(1)

    /**
     * When to set [kind] for as the app starts. [lastSet] is the time it was last set for, or null if its setting
     * changed since then. The alarm itself may be gone (a force-stop drops an app's alarms), so it is always set
     * again: for [lastSet] while that is ahead or passed by less than [STILL_PENDING], so a late alarm isn't
     * skipped, and otherwise for the next time after [now].
     */
    fun onStart(kind: NotificationKind, settings: UserSettings, now: ZonedDateTime, lastSet: Instant?): Instant {
        val nowInstant = now.toInstant()
        if (lastSet != null && lastSet.isAfter(nowInstant.minus(STILL_PENDING))) return lastSet
        return next(kind, settings, now).toInstant()
    }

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
    fun scheduleKey(kind: NotificationKind, settings: UserSettings): String {
        val time = timeOf(kind, settings)
        return if (kind == NotificationKind.WEEKLY) "${weeklyDay(settings)}@$time" else "$time"
    }

    private fun timeOf(kind: NotificationKind, settings: UserSettings): LocalTime {
        // The weekly summary goes out at the evening reminder's time.
        val value = if (kind == NotificationKind.MORNING) settings.morningNotificationTime else settings.eveningNotificationTime
        return runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.of(8, 0)).truncatedTo(ChronoUnit.MINUTES)
    }

    private fun weeklyDay(settings: UserSettings): DayOfWeek = DayOfWeek.of(settings.weeklyNotificationDay.coerceIn(1, 7))
}
