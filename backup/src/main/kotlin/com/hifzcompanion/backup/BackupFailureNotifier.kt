package com.hifzcompanion.backup

import android.Manifest
import android.annotation.SuppressLint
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
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject

/** Tells the user that automatic backups keep failing; a tap opens the backup section of Settings. */
class BackupFailureNotifier @Inject constructor(@param:ApplicationContext private val context: Context) {

    fun show(failure: BackupFailure) {
        if (Build.VERSION.SDK_INT >= 33 &&
            ActivityCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
        ) return
        context.getSystemService(NotificationManager::class.java).createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Backup problems", NotificationManager.IMPORTANCE_DEFAULT)
        )
        val (title, body) = if (failure.needsSignIn) {
            "Sign in to keep backing up" to "Google Drive needs you to sign in again before Hifz Companion can back up."
        } else {
            "Automatic backups are failing" to
                "The last ${failure.consecutiveFailedDays} daily backups didn't finish. ${failure.reason}".trim()
        }
        val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.apply {
            addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP)
            putExtra(AppLinks.EXTRA_OPEN, AppLinks.OPEN_BACKUP_SETTINGS)
        }?.let { PendingIntent.getActivity(context, REQUEST_CODE, it, PendingIntent.FLAG_UPDATE_CURRENT or PendingIntent.FLAG_IMMUTABLE) }
        val notification = NotificationCompat.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_backup_notification)
            .setContentTitle(title)
            .setContentText(body)
            .setStyle(NotificationCompat.BigTextStyle().bigText(body))
            .setContentIntent(open)
            .setAutoCancel(true)
            .setCategory(NotificationCompat.CATEGORY_ERROR)
            .build()
        notify(notification)
    }

    fun dismiss() {
        NotificationManagerCompat.from(context).cancel(NOTIFICATION_ID)
    }

    @SuppressLint("MissingPermission")
    private fun notify(notification: android.app.Notification) {
        runCatching { NotificationManagerCompat.from(context).notify(NOTIFICATION_ID, notification) }
    }

    private companion object {
        const val CHANNEL_ID = "backup_problems"
        const val NOTIFICATION_ID = 200
        const val REQUEST_CODE = 200
    }
}
