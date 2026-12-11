package com.hifzcompanion.backup.worker

import android.content.Context
import androidx.core.content.edit
import androidx.hilt.work.HiltWorker
import androidx.work.*
import com.hifzcompanion.backup.BackupFailureNotifier
import com.hifzcompanion.backup.BackupManager
import com.hifzcompanion.backup.DriveSignInRequiredException
import com.hifzcompanion.backup.auth.BackupSessionStore
import com.hifzcompanion.backup.auth.GoogleAuthManager
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import java.time.ZonedDateTime
import java.util.concurrent.TimeUnit

@HiltWorker
class BackupWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val backupManager: BackupManager,
    private val sessionStore: BackupSessionStore,
    private val authManager: GoogleAuthManager,
    private val failureNotifier: BackupFailureNotifier
) : CoroutineWorker(context, params) {

    override suspend fun doWork(): Result {
        val accessToken = try {
            authManager.requestDriveAuthorization(applicationContext)
        } catch (error: DriveSignInRequiredException) {
            // Retrying won't help until the user signs in again, so say so now.
            return giveUp(error.message ?: "Google Drive needs you to sign in again.", needsSignIn = true)
        } catch (error: Exception) {
            return retryOrGiveUp(error.message ?: "Couldn't connect to Google Drive.")
        }
        sessionStore.saveAccessToken(accessToken)
        val result = backupManager.performBackup(accessToken)

        return if (result.isSuccess) {
            sessionStore.recordSuccessfulBackup()
            failureNotifier.dismiss()
            Result.success()
        } else {
            retryOrGiveUp(result.exceptionOrNull()?.message ?: "The backup couldn't be uploaded.")
        }
    }

    /** The first attempt and 3 retries; after that the day's run gives up and tomorrow's tries again. */
    private fun retryOrGiveUp(reason: String): Result =
        if (runAttemptCount < MAX_RETRIES) Result.retry() else giveUp(reason, needsSignIn = false)

    private fun giveUp(reason: String, needsSignIn: Boolean): Result {
        if (sessionStore.recordFailedBackup(reason, needsSignIn)) {
            sessionStore.lastFailure.value?.let(failureNotifier::show)
        }
        return Result.failure()
    }

    companion object {
        private const val WORK_NAME = "daily_backup_work"
        private const val PREFS = "backup_worker"
        private const val KEY_SCHEDULED_TIME = "scheduled_time"
        private const val MAX_RETRIES = 3

        /**
         * Runs the daily backup at [backupTime] ("HH:mm"), or as soon after it as Android allows.
         * Keeps the existing job when the time is unchanged and replaces it when the time changes.
         */
        fun schedule(context: Context, backupTime: String) {
            val time = BackupSchedule.parse(backupTime)
            val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
            val unchanged = prefs.getString(KEY_SCHEDULED_TIME, null) == time.toString()

            val constraints = Constraints.Builder()
                .setRequiredNetworkType(NetworkType.CONNECTED)
                .setRequiresBatteryNotLow(true)
                .build()

            val request = PeriodicWorkRequestBuilder<BackupWorker>(1, TimeUnit.DAYS)
                .setConstraints(constraints)
                .setInitialDelay(BackupSchedule.initialDelay(ZonedDateTime.now(), time).toMillis(), TimeUnit.MILLISECONDS)
                .setBackoffCriteria(BackoffPolicy.EXPONENTIAL, 1, TimeUnit.HOURS)
                .build()

            WorkManager.getInstance(context).enqueueUniquePeriodicWork(
                WORK_NAME,
                if (unchanged) ExistingPeriodicWorkPolicy.KEEP else ExistingPeriodicWorkPolicy.CANCEL_AND_REENQUEUE,
                request
            )
            prefs.edit { putString(KEY_SCHEDULED_TIME, time.toString()) }
        }

        fun cancel(context: Context) {
            WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit { remove(KEY_SCHEDULED_TIME) }
        }
    }
}
