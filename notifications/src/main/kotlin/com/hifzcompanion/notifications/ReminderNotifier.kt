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
import com.hifzcompanion.core.domain.navigation.AppLinks
import com.hifzcompanion.core.domain.summary.WeeklySummaries
import com.hifzcompanion.core.domain.usecase.GetDashboardStatsUseCase
import com.hifzcompanion.core.domain.usecase.SaveWeeklySummaryUseCase
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.first
import javax.inject.Inject

internal fun morningReminderText(pages: Int) = if (pages == 1) "1 page is ready to review." else "$pages pages are ready to review."

internal fun eveningReminderText(pages: Int) = if (pages == 1) "1 page left to review." else "$pages pages left to review."

class ReminderNotifier @Inject constructor(
    @param:ApplicationContext private val context: Context,
    private val getStats: GetDashboardStatsUseCase,
    private val saveWeeklySummary: SaveWeeklySummaryUseCase
) {
    suspend fun show(kind: NotificationKind) {
        // A new daily reminder replaces the previous one, even when nothing is left to review.
        previousDailyReminderId(kind)?.let { NotificationManagerCompat.from(context).cancel(it) }
        val stats = getStats().first()
        if (kind != NotificationKind.WEEKLY && stats.todayReviewCount == 0) return
        val (title, body) = when (kind) {
            NotificationKind.MORNING -> "Today's hifz review" to morningReminderText(stats.todayReviewCount)
            NotificationKind.EVENING -> "Finish today's review" to eveningReminderText(stats.todayReviewCount)
            NotificationKind.WEEKLY -> {
                // Saved now so next week has a week to compare against, even if the app isn't opened.
                val summary = saveWeeklySummary()
                val reviewed = if (summary.pagesReviewed == 1) "1 page" else "${summary.pagesReviewed} pages"
                "Your weekly hifz summary" to
                    "${WeeklySummaries.heading(summary.weekStart, summary.weekEnd)}: $reviewed reviewed, health score ${summary.healthScore}%."
            }
        }
        createChannel()
        if (Build.VERSION.SDK_INT >= 33 && ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED) {
            return
        }
        val contentIntent = context.packageManager
            .getLaunchIntentForPackage(context.packageName)
            ?.apply {
                addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
                if (kind == NotificationKind.WEEKLY) putExtra(AppLinks.EXTRA_OPEN, AppLinks.OPEN_WEEKLY_SUMMARY)
            }
            // Its own request code, so the weekly extra doesn't replace the daily reminders' intent.
            ?.let { PendingIntent.getActivity(context, notificationId(kind), it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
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
