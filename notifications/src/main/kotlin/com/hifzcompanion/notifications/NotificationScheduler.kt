package com.hifzcompanion.notifications

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.os.Build
import androidx.work.WorkManager
import com.hifzcompanion.core.domain.models.UserSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import java.time.Instant
import java.time.ZonedDateTime
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Schedules reminders with AlarmManager. WorkManager jobs were held back by Doze and app
 * standby until the app was next opened; alarms that are allowed while idle are not.
 */
@Singleton
class NotificationScheduler @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val alarmManager get() = context.getSystemService(AlarmManager::class.java)
    private val prefs get() = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)

    /** Whether reminders can fire on the minute. Without it they may come up to an hour late. */
    fun canScheduleExact(): Boolean = Build.VERSION.SDK_INT < 31 || alarmManager.canScheduleExactAlarms()

    /**
     * Sets every reminder again as the app starts. An unchanged reminder keeps the time it was
     * set for (see [ReminderTimes.onStart]), so a late inexact alarm isn't skipped, and an alarm
     * that a force-stop dropped comes back.
     */
    fun apply(settings: UserSettings) = scheduleAll(settings, onlyChanged = true)

    /** Schedules every reminder again from now, e.g. after a reboot or a time zone change. */
    fun reschedule(settings: UserSettings) = scheduleAll(settings, onlyChanged = false)

    /** Sets the next run while [kind] is being delivered. */
    internal fun scheduleNext(kind: NotificationKind, settings: UserSettings) {
        if (!settings.notificationsEnabled) return
        // Skip the next minute so that the reminder being delivered isn't set again for today.
        schedule(kind, settings, after = ZonedDateTime.now().plusMinutes(1))
    }

    fun cancelAll() {
        val editor = prefs.edit()
        NotificationKind.entries.forEach { kind ->
            pendingIntent(kind, create = false)?.let { alarmManager.cancel(it); it.cancel() }
            editor.remove(kind.name).remove(atKey(kind))
        }
        editor.apply()
    }

    private fun scheduleAll(settings: UserSettings, onlyChanged: Boolean) {
        cancelLegacyWork()
        if (!settings.notificationsEnabled) {
            cancelAll()
            return
        }
        val now = ZonedDateTime.now()
        val exact = canScheduleExact()
        NotificationKind.entries.forEach { kind ->
            val unchanged = onlyChanged && prefs.getString(kind.name, null) == stateKey(kind, settings, exact)
            val lastSet = if (unchanged && prefs.contains(atKey(kind))) Instant.ofEpochMilli(prefs.getLong(atKey(kind), 0L)) else null
            set(kind, settings, ReminderTimes.onStart(kind, settings, now, lastSet), exact)
        }
    }

    private fun schedule(kind: NotificationKind, settings: UserSettings, after: ZonedDateTime) =
        set(kind, settings, ReminderTimes.next(kind, settings, after).toInstant(), canScheduleExact())

    /** Sets [kind]'s alarm for [time], replacing any alarm it already has. */
    private fun set(kind: NotificationKind, settings: UserSettings, time: Instant, exact: Boolean) {
        val at = time.toEpochMilli()
        val intent = requireNotNull(pendingIntent(kind, create = true))
        if (exact) {
            alarmManager.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        } else {
            // Android delivers these within an hour of the time, also while the device is idle.
            alarmManager.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent)
        }
        prefs.edit().putString(kind.name, stateKey(kind, settings, exact)).putLong(atKey(kind), at).apply()
    }

    private fun atKey(kind: NotificationKind) = "${kind.name}_at"

    /** What a reminder was last scheduled for, so a changed time or alarm mode can be told apart. */
    private fun stateKey(kind: NotificationKind, settings: UserSettings, exact: Boolean) =
        "${ReminderTimes.scheduleKey(kind, settings)}|exact=$exact"

    private fun pendingIntent(kind: NotificationKind, create: Boolean): PendingIntent? {
        val intent = Intent(context, ReminderAlarmReceiver::class.java)
            .setAction(ReminderAlarmReceiver.ACTION_REMINDER)
            .putExtra(ReminderAlarmReceiver.EXTRA_KIND, kind.name)
        val flags = PendingIntent.FLAG_IMMUTABLE or if (create) PendingIntent.FLAG_UPDATE_CURRENT else PendingIntent.FLAG_NO_CREATE
        return PendingIntent.getBroadcast(context, kind.ordinal, intent, flags)
    }

    /** Versions up to 1.1.1 used periodic WorkManager jobs; drop them so reminders don't come twice. */
    private fun cancelLegacyWork() {
        if (prefs.getBoolean(KEY_LEGACY_CANCELLED, false)) return
        val workManager = WorkManager.getInstance(context)
        LEGACY_WORK_NAMES.forEach(workManager::cancelUniqueWork)
        prefs.edit().putBoolean(KEY_LEGACY_CANCELLED, true).apply()
    }

    private companion object {
        const val PREFS = "reminder_alarms"
        const val KEY_LEGACY_CANCELLED = "legacy_work_cancelled"
        val LEGACY_WORK_NAMES = listOf("morning_review_notification", "evening_review_notification", "weekly_review_notification")
    }
}

enum class NotificationKind { MORNING, EVENING, WEEKLY }
