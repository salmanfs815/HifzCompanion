package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.CURRENT_SCHEDULE_VERSION
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.SchedulerStage
import java.time.LocalDate
import javax.inject.Inject

class InitializeUserProgressUseCase @Inject constructor(
    private val hifzRepository: HifzRepository,
    private val userSettingsRepository: UserSettingsRepository,
    private val scheduler: HifzScheduler
) {
    suspend operator fun invoke(settings: UserSettings, memorizedPageIds: List<Int>) {
        val today = LocalDate.now()
        val pages = memorizedPageIds.filter { it in settings.pageLayout.pages }.distinct()
        // First reviews spread over the review cycle instead of all due on day one.
        val firstReviews = scheduler.spreadFirstReviews(pages, emptyList(), today, settings.toSchedulerConfig())
        // The pages first, all at once: if the app is closed before the settings are saved, setup hasn't
        // finished and is asked again, instead of opening with some of the pages missing.
        hifzRepository.inLayout(settings.mushafType).saveFirstProgress(
            pages.map { pageId ->
                Progress(
                    unitId = pageId,
                    queueType = QueueType.LONG_TERM,
                    stage = SchedulerStage.ROTATING,
                    currentStep = 0,
                    nextReviewDate = firstReviews[pageId] ?: today,
                    lastReviewDate = null,
                    lastResult = null,
                    dateMemorized = today
                )
            }
        )
        userSettingsRepository.updateUserSettings(
            settings.copy(
                onboardingCompleted = true,
                scheduleVersion = CURRENT_SCHEDULE_VERSION,
                // A new install has nothing to compare with the old scheduler.
                extraPagesExplained = true,
                schedulerSettingsBasisPages = pages.size,
                schedulerSettingsCheckedOn = today.toString(),
                schedulerSettingsChangedOn = today.toString()
            )
        )
    }
}
