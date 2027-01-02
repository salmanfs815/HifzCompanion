package com.hifzcompanion.recite

import android.content.Context
import android.content.pm.ApplicationInfo
import androidx.core.content.edit
import androidx.hilt.work.HiltWorker
import androidx.work.BackoffPolicy
import androidx.work.Constraints
import androidx.work.CoroutineWorker
import androidx.work.ExistingWorkPolicy
import androidx.work.NetworkType
import androidx.work.OneTimeWorkRequestBuilder
import androidx.work.WorkManager
import androidx.work.WorkerParameters
import com.hifzcompanion.core.domain.repository.TestSwitches
import dagger.Binds
import dagger.Module
import dagger.assisted.Assisted
import dagger.assisted.AssistedInject
import dagger.hilt.InstallIn
import dagger.hilt.android.qualifiers.ApplicationContext
import dagger.hilt.components.SingletonComponent
import java.util.concurrent.TimeUnit
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.flow.MutableStateFlow

/** Whether Settings offers reciting at all. */
class ReciteAvailability @Inject constructor(
    @ApplicationContext private val context: Context,
    private val testSwitches: TestSwitches
) {
    val isOffered: Boolean
        get() = IN_RELEASES || context.applicationInfo.flags and ApplicationInfo.FLAG_DEBUGGABLE != 0 || testSwitches.showReciting

    companion object {
        /**
         * Until someone can recite with it, only debug builds offer it. Turning this on puts it in
         * front of everyone; docs/RECITING.md lists what has to go with that.
         */
        const val IN_RELEASES = false
    }
}

@Singleton
class SavedReciteChoice @Inject constructor(@ApplicationContext context: Context) : ReciteChoice {
    private val preferences = context.getSharedPreferences("recite", Context.MODE_PRIVATE)
    override val saved = MutableStateFlow(read(KEY_CHOICE, ReciteChoice.Saved.OFF))
    override val problem: ReciteProblem get() = read(KEY_PROBLEM, ReciteProblem.INTERRUPTED)

    override fun save(value: ReciteChoice.Saved, problem: ReciteProblem) {
        preferences.edit {
            putString(KEY_CHOICE, value.name)
            putString(KEY_PROBLEM, problem.name)
        }
        saved.value = value
    }

    private inline fun <reified T : Enum<T>> read(key: String, default: T): T =
        enumValues<T>().find { it.name == preferences.getString(key, null) } ?: default

    private companion object {
        const val KEY_CHOICE = "choice"
        const val KEY_PROBLEM = "problem"
    }
}

class PhoneReciteStorage @Inject constructor(@ApplicationContext private val context: Context) : ReciteStorage {
    override fun isLow() = context.noBackupFilesDir.usableSpace < ROOM_TO_WORK

    override fun deleteFiles() {
        ReciteFiles.folder(context).deleteRecursively()
    }

    private companion object {
        /** The engine's largest file is 26 MB, and its module is unpacked beside it. */
        const val ROOM_TO_WORK = 60_000_000L
    }
}

@HiltWorker
class ReciteDownloadWorker @AssistedInject constructor(
    @Assisted context: Context,
    @Assisted params: WorkerParameters,
    private val download: ReciteDownload
) : CoroutineWorker(context, params) {
    override suspend fun doWork(): Result =
        if (download.run(mayRetry = runAttemptCount < MAX_RETRIES)) Result.success() else Result.retry()

    private companion object {
        const val MAX_RETRIES = 3
    }
}

/** A background job rather than the screen's own work, so it goes on if the user leaves the app or loses the connection. */
class WorkManagerDownloadJob @Inject constructor(@ApplicationContext private val context: Context) : DownloadJob {
    override fun start() {
        val request = OneTimeWorkRequestBuilder<ReciteDownloadWorker>()
            .setConstraints(Constraints.Builder().setRequiredNetworkType(NetworkType.CONNECTED).build())
            .setBackoffCriteria(BackoffPolicy.LINEAR, 10, TimeUnit.SECONDS)
            .build()
        WorkManager.getInstance(context).enqueueUniqueWork(WORK_NAME, ExistingWorkPolicy.REPLACE, request)
    }

    override fun cancel() {
        WorkManager.getInstance(context).cancelUniqueWork(WORK_NAME)
    }

    private companion object {
        const val WORK_NAME = "recite_download"
    }
}

@Module
@InstallIn(SingletonComponent::class)
abstract class ReciteModule {
    @Binds abstract fun choice(impl: SavedReciteChoice): ReciteChoice
    @Binds abstract fun delivery(impl: PlayEngineDelivery): EngineDelivery
    @Binds abstract fun engine(impl: InstalledEngine): EngineProvider
    @Binds abstract fun storage(impl: PhoneReciteStorage): ReciteStorage
    @Binds abstract fun job(impl: WorkManagerDownloadJob): DownloadJob
}
