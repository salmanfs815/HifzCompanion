package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.CURRENT_SCHEDULE_VERSION
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.scheduling.NextPageSuggester
import com.hifzcompanion.scheduler.HifzScheduler
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

/**
 * Runs once after upgrading from a version whose scheduler put Strong pages `rotationDays * 2`
 * days out: moves those pages back inside the review cycle. Also runs after a restore from such a
 * version's backup, since the restored settings carry the old [UserSettings.scheduleVersion].
 * Those versions had no memorization settings, so it also infers the direction and unit for
 * next-page suggestions from the memorized pages, as onboarding does now. Returns the number of
 * pages moved.
 */
class UpgradeSavedScheduleUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository,
    private val scheduler: HifzScheduler
) {
    suspend operator fun invoke(today: LocalDate = LocalDate.now()): Int {
        val settings = settingsRepository.getUserSettings().first()
        if (!settings.onboardingCompleted || settings.scheduleVersion >= CURRENT_SCHEDULE_VERSION) return 0
        val all = repository.getAllProgress().first()
        val moved = scheduler.rebalanceBeyondRotation(all, today, settings.toSchedulerConfig())
        moved.forEach { repository.updateProgress(it) }
        val plan = NextPageSuggester.infer(all.filter { it.active && it.dateMemorized != null }.map { it.unitId })
        settingsRepository.updateUserSettings(
            settings.copy(
                scheduleVersion = CURRENT_SCHEDULE_VERSION,
                memorizationDirection = plan.direction,
                memorizeBy = plan.memorizeBy
            )
        )
        return moved.size
    }
}
