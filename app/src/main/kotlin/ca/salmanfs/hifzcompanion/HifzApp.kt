package ca.salmanfs.hifzcompanion

import android.app.Application
import androidx.hilt.work.HiltWorkerFactory
import androidx.work.Configuration
import dagger.hilt.android.HiltAndroidApp
import javax.inject.Inject
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.notifications.NotificationScheduler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import com.hifzcompanion.core.domain.models.CURRENT_SCHEDULE_VERSION
import com.hifzcompanion.core.domain.usecase.UpgradeSavedScheduleUseCase
import kotlinx.coroutines.launch

@HiltAndroidApp
class HifzApp : Application(), Configuration.Provider {

    @Inject
    lateinit var workerFactory: HiltWorkerFactory

    @Inject lateinit var settingsRepository: UserSettingsRepository
    @Inject lateinit var notificationScheduler: NotificationScheduler
    @Inject lateinit var upgradeSavedSchedule: UpgradeSavedScheduleUseCase

    private val applicationScope = CoroutineScope(SupervisorJob() + Dispatchers.Default)

    override fun onCreate() {
        super.onCreate()
        applicationScope.launch {
            settingsRepository.getUserSettings().distinctUntilChanged().collect(notificationScheduler::apply)
        }
        applicationScope.launch {
            // Saved schedules from before the scheduler fix (after an upgrade, or after restoring an
            // older backup) are moved back inside the review cycle once.
            settingsRepository.getUserSettings()
                .map { it.onboardingCompleted && it.scheduleVersion < CURRENT_SCHEDULE_VERSION }
                .distinctUntilChanged()
                .filter { it }
                .collect { upgradeSavedSchedule() }
        }
    }

    override val workManagerConfiguration: Configuration
        get() = Configuration.Builder()
            .setWorkerFactory(workerFactory)
            .build()
}
