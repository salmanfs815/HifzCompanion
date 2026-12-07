package com.hifzcompanion.notifications

import android.Manifest
import android.annotation.SuppressLint
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.app.ActivityCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.hifzcompanion.core.domain.usecase.GetDashboardStatsUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import java.util.Locale
import javax.inject.Inject

class ReminderNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val getStats: GetDashboardStatsUseCase
) {
    suspend fun show(kind: NotificationKind) {
        // A new daily reminder replaces the previous one, even when nothing is left to review.
        previousDailyReminderId(kind)?.let { NotificationManagerCompat.from(context).cancel(it) }
        val stats = getStats().first()
        if (kind != NotificationKind.WEEKLY && stats.todayReviewCount == 0) return
        val (title, body) = when (kind) {
            NotificationKind.MORNING -> "Today's hifz review" to "${stats.todayReviewCount} pages are ready to review."
            NotificationKind.EVENING -> "Finish today's review" to "${stats.todayReviewCount} pages remain."
            NotificationKind.WEEKLY -> "Your weekly hifz summary" to "Average ${String.format(Locale.getDefault(), "%.1f", stats.averageReviewsPerDay)} reviews/day • ${stats.currentStreak}-day streak."
        }
        createChannel()
        if (Build.VERSION.SDK_INT >= 33 && ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val contentIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply { addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP) }
            ?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setContentIntent(contentIntent)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_REMINDER)
            .setPriority(NotificationCompat.PRIORITY_DEFAULT)
            .build()
        notifySafely(notificationId(kind), notification)
    }

    @SuppressLint("MissingPermission")
    private fun notifySafely(id: Int, notification: Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(id, notification) }
    }

    private fun createChannel() {
        val manager = context.getSystemService(NotificationManager::class.java)
        manager.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Hifz review reminders", NotificationManager.IMPORTANCE_DEFAULT))
    }

    companion object {
        const val MORNING_NOTIFICATION_ID = 100
        const val EVENING_NOTIFICATION_ID = 101
        private const val CHANNEL_ID = "hifz_review_reminders"

        private fun notificationId(kind: NotificationKind) = when (kind) {
            NotificationKind.MORNING -> MORNING_NOTIFICATION_ID
            NotificationKind.EVENING -> EVENING_NOTIFICATION_ID
            NotificationKind.WEEKLY -> 102
        }

        private fun previousDailyReminderId(kind: NotificationKind) = when (kind) {
            NotificationKind.MORNING -> EVENING_NOTIFICATION_ID
            NotificationKind.EVENING -> MORNING_NOTIFICATION_ID
            NotificationKind.WEEKLY -> null
        }
    }
}
