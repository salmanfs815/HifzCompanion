package com.hifzcompanion.notifications

import android.content.Context
import androidx.work.*
import com.hifzcompanion.core.domain.models.UserSettings
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.time.Duration
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class NotificationScheduler @Inject constructor(@param:ApplicationContext private val context: Context) {
    private val workManager get() = WorkManager.getInstance(context)

    /**
     * Schedules reminders whose time changed and leaves the rest alone. This runs on every
     * process start, including one started to deliver a reminder that is already due, so
     * rescheduling an unchanged reminder here could skip it.
     */
    suspend fun apply(settings: UserSettings) {
        if (!settings.notificationsEnabled) {
            cancelAll()
            return
        }
        NotificationKind.entries.forEach { kind ->
            val tag = ReminderTimes.scheduleTag(kind, settings)
            val upToDate = workManager.getWorkInfosForUniqueWorkFlow(kind.workName).first()
                .any { !it.state.isFinished && tag in it.tags }
            if (!upToDate) scheduleFresh(kind, settings)
        }
    }

    /** Schedules every reminder again from now. */
    fun reschedule(settings: UserSettings) {
        if (!settings.notificationsEnabled) {
            cancelAll()
            return
        }
        NotificationKind.entries.forEach { scheduleFresh(it, settings) }
    }

    /**
     * Sets the next run while [kind] is being delivered. WorkManager would otherwise count
     * the interval from when this run finished, so a delayed reminder would stay late.
     */
    internal fun scheduleNext(kind: NotificationKind, settings: UserSettings) {
        if (!settings.notificationsEnabled) return
        // Skip the next hour so that a run that starts slightly early isn't repeated.
        val next = ReminderTimes.next(kind, settings, after = ZonedDateTime.now().plusHours(1))
        val request = requestBuilder(kind, settings).setNextScheduleTimeOverride(next.toInstant().toEpochMilli()).build()
        workManager.enqueueUniquePeriodicWork(kind.workName, ExistingPeriodicWorkPolicy.UPDATE, request)
    }

    fun cancelAll() {
        NotificationKind.entries.forEach { workManager.cancelUniqueWork(it.workName) }
    }

    private fun scheduleFresh(kind: NotificationKind, settings: UserSettings) {
        val now = ZonedDateTime.now()
        val delay = Duration.between(now, ReminderTimes.next(kind, settings, after = now))
        val request = requestBuilder(kind, settings).setInitialDelay(delay.toMillis(), TimeUnit.MILLISECONDS).build()
        workManager.enqueueUniquePeriodicWork(kind.workName, ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE, request)
    }

    private fun requestBuilder(kind: NotificationKind, settings: UserSettings) =
        PeriodicWorkRequestBuilder<ReviewNotificationWorker>(if (kind == NotificationKind.WEEKLY) 7L else 1L, TimeUnit.DAYS)
            .setInputData(workDataOf(ReviewNotificationWorker.KEY_KIND to kind.name))
            .addTag(ReminderTimes.scheduleTag(kind, settings))
}

enum class NotificationKind(internal val workName: String) {
    MORNING("morning_review_notification"),
    EVENING("evening_review_notification"),
    WEEKLY("weekly_review_notification")
}
