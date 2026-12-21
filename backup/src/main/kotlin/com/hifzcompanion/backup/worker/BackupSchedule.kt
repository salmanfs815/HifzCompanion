package com.hifzcompanion.backup.worker

import java.time.Duration
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.temporal.ChronoUnit

/** When the daily automatic backup should start (docs/overnight-decisions.md, "Backup at a set time, and failures"). */
object BackupSchedule {
    const val DEFAULT_TIME = "02:00"

    fun parse(value: String): LocalTime =
        runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.parse(DEFAULT_TIME)).truncatedTo(ChronoUnit.MINUTES)

    /** Time until the next [time] after [now], in [now]'s time zone. */
    fun initialDelay(now: ZonedDateTime, time: LocalTime): Duration {
        var next = now.with(time)
        if (!next.isAfter(now)) next = now.plusDays(1).with(time)
        return Duration.between(now, next)
    }
}
