package com.hifzcompanion.notifications

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import dagger.hilt.android.AndroidEntryPoint
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import javax.inject.Inject

/** Receives a reminder's alarm: sets the next one, then shows the notification. */
@AndroidEntryPoint
class ReminderAlarmReceiver : BroadcastReceiver() {
    @Inject lateinit var settingsRepository: UserSettingsRepository
    @Inject lateinit var notificationScheduler: NotificationScheduler
    @Inject lateinit var notifier: ReminderNotifier

    override fun onReceive(context: Context, intent: Intent) {
        if (intent.action != ACTION_REMINDER) return
        val kind = NotificationKind.entries.firstOrNull { it.name == intent.getStringExtra(EXTRA_KIND) } ?: return

        val pendingResult = goAsync()
        CoroutineScope(Dispatchers.IO).launch {
            try {
                val settings = settingsRepository.getUserSettings().first()
                notificationScheduler.scheduleNext(kind, settings)
                if (settings.notificationsEnabled) runCatching { notifier.show(kind) }
            } finally {
                pendingResult.finish()
            }
        }
    }

    internal companion object {
        const val ACTION_REMINDER = "com.hifzcompanion.notifications.REMINDER"
        const val EXTRA_KIND = "kind"
    }
}
