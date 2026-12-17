package ca.salmanfs.hifzcompanion

import android.Manifest
import android.app.Notification
import android.app.NotificationManager
import android.content.Context
import android.os.Build
import androidx.test.platform.app.InstrumentationRegistry
import androidx.work.ListenableWorker
import androidx.work.WorkerFactory
import androidx.work.WorkerParameters
import androidx.work.testing.TestListenableWorkerBuilder
import com.hifzcompanion.backup.BackupFailureNotifier
import com.hifzcompanion.backup.BackupManager
import com.hifzcompanion.backup.DriveSignInRequiredException
import com.hifzcompanion.backup.auth.BackupSessionStore
import com.hifzcompanion.backup.auth.DriveAccess
import com.hifzcompanion.backup.crypto.CryptoManager
import com.hifzcompanion.backup.drive.BackupStorage
import com.hifzcompanion.backup.worker.BackupWorker
import com.hifzcompanion.core.domain.models.BackupSnapshot
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.repository.BackupRepository
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.InputStream
import java.io.IOException
import java.time.LocalDate

/**
 * The daily backup job, with Google sign-in and Drive replaced by fakes: when it tells the user that
 * backups keep failing, and that a backup that works takes the notification away. Replaces the
 * manual check of the backup failure notification in TESTING.md (not real Google sign-in).
 */
class BackupWorkerTest {
    private val context: Context = InstrumentationRegistry.getInstrumentation().targetContext
    private val store = BackupSessionStore(context, CryptoManager(context))
    private val notifier = BackupFailureNotifier(context)
    private val notifications = context.getSystemService(NotificationManager::class.java)

    @Before
    fun setUp() {
        if (Build.VERSION.SDK_INT >= 33) {
            InstrumentationRegistry.getInstrumentation().uiAutomation
                .grantRuntimePermission(context.packageName, Manifest.permission.POST_NOTIFICATIONS)
        }
        store.clear()
        notifier.dismiss()
        waitFor { failureNotification() == null }
    }

    @After
    fun tearDown() {
        store.clear()
        notifier.dismiss()
    }

    @Test
    fun needingToSignInAgainIsShownAtOnce() = runBlocking {
        val result = worker(SignInNeeded, WorkingStorage()).doWork()

        assertEquals(ListenableWorker.Result.failure(), result)
        val shown = waitForNotification()
        assertEquals("Sign in to keep backing up", shown.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(store.lastFailure.value!!.needsSignIn)
    }

    @Test
    fun aFailingDayRetriesFirstAndOnlyTheThirdFailedDayIsShown() = runBlocking {
        // The first attempt of the day retries, and nothing is recorded or shown yet.
        assertEquals(ListenableWorker.Result.retry(), worker(SignedIn, FailingStorage(), attempt = 0).doWork())
        assertNull(store.lastFailure.value)

        // Two earlier days gave up.
        val today = LocalDate.now()
        assertTrue(!store.recordFailedBackup("Upload failed", false, day = today.minusDays(2)))
        assertTrue(!store.recordFailedBackup("Upload failed", false, day = today.minusDays(1)))
        assertNull(failureNotification())

        // The last retry of the third day gives up and tells the user.
        assertEquals(ListenableWorker.Result.failure(), worker(SignedIn, FailingStorage(), attempt = 3).doWork())
        val shown = waitForNotification()
        assertEquals("Automatic backups are failing", shown.extras.getString(Notification.EXTRA_TITLE))
        assertTrue(shown.extras.getCharSequence(Notification.EXTRA_TEXT).toString().contains("last 3 daily backups"))
        assertEquals(3, store.lastFailure.value!!.consecutiveFailedDays)
    }

    @Test
    fun aBackupThatWorksTakesTheNotificationAway() = runBlocking {
        worker(SignInNeeded, WorkingStorage()).doWork()
        waitForNotification()

        val storage = WorkingStorage()
        assertEquals(ListenableWorker.Result.success(), worker(SignedIn, storage).doWork())

        assertTrue("the backup wasn't uploaded", storage.uploaded)
        assertTrue("the notification is still shown", waitFor { failureNotification() == null })
        assertNull(store.lastFailure.value)
        assertNotNull(store.lastSuccessfulBackup.value)
    }

    private fun worker(access: DriveAccess, storage: BackupStorage, attempt: Int = 0): BackupWorker =
        TestListenableWorkerBuilder<BackupWorker>(context)
            .setRunAttemptCount(attempt)
            .setWorkerFactory(object : WorkerFactory() {
                override fun createWorker(appContext: Context, workerClassName: String, workerParameters: WorkerParameters) =
                    BackupWorker(appContext, workerParameters, BackupManager(FakeBackups, storage), store, access, notifier)
            })
            .build()

    private fun failureNotification(): Notification? =
        notifications.activeNotifications.firstOrNull { it.id == NOTIFICATION_ID }?.notification

    private fun waitForNotification(): Notification {
        waitFor { failureNotification() != null }
        return failureNotification() ?: throw AssertionError("No backup failure notification was shown")
    }

    private fun waitFor(condition: () -> Boolean): Boolean {
        repeat(50) {
            if (condition()) return true
            Thread.sleep(100)
        }
        return condition()
    }

    private object SignedIn : DriveAccess {
        override suspend fun requestDriveAuthorization(activityContext: Context) = "token"
    }

    private object SignInNeeded : DriveAccess {
        override suspend fun requestDriveAuthorization(activityContext: Context): String =
            throw DriveSignInRequiredException("Google Drive needs you to sign in again.")
    }

    private object FakeBackups : BackupRepository {
        override suspend fun createSnapshot() = BackupSnapshot(
            timestamp = 0, quranPages = emptyList(), userPages = emptyList(), reviewEvents = emptyList(),
            schedulerStates = emptyList(), userSettingsEntities = emptyList(), userSettingsDataStore = UserSettings()
        )

        override suspend fun restoreSnapshot(snapshot: BackupSnapshot) = Unit
    }

    private class WorkingStorage : BackupStorage {
        var uploaded = false

        override suspend fun uploadBackup(accessToken: String, inputStream: InputStream, fileName: String): String {
            inputStream.readBytes()
            uploaded = true
            return "file"
        }

        override suspend fun downloadBackup(accessToken: String, fileName: String): InputStream? = null
    }

    private class FailingStorage : BackupStorage {
        override suspend fun uploadBackup(accessToken: String, inputStream: InputStream, fileName: String): String =
            throw IOException("Upload failed")

        override suspend fun downloadBackup(accessToken: String, fileName: String): InputStream? = null
    }

    private companion object {
        /** BackupFailureNotifier's notification. */
        const val NOTIFICATION_ID = 200
    }
}
