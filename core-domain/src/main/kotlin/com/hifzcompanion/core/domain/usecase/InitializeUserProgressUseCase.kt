package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.SchedulerStage
import java.time.LocalDate
import javax.inject.Inject

class InitializeUserProgressUseCase @Inject constructor(
    private val hifzRepository: HifzRepository,
    private val userSettingsRepository: UserSettingsRepository
) {
    suspend operator fun invoke(settings: UserSettings, memorizedPageIds: List<Int>) {
        // Save settings
        userSettingsRepository.updateUserSettings(settings.copy(onboardingCompleted = true))

        // Initialize progress for memorized pages
        val today = LocalDate.now()
        memorizedPageIds.forEach { pageId ->
            hifzRepository.updateProgress(
                Progress(
                    unitId = pageId,
                    queueType = QueueType.LONG_TERM,
                    stage = SchedulerStage.ROTATING,
                    currentStep = 0,
                    nextReviewDate = today, // Start reviewing from today/tomorrow
                    lastReviewDate = null,
                    lastResult = null,
                    dateMemorized = today
                )
            )
        }
    }
}
