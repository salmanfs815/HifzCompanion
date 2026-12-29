package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.SchedulerStage
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

class UpdateMemorizationStatusUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository,
    private val scheduler: HifzScheduler
) {
    suspend operator fun invoke(selectedPageIds: Collection<Int>) {
        val settings = settingsRepository.getUserSettings().first()
        val selected = selectedPageIds.filter { it in settings.pageLayout.pages }.toSet()
        val existing = repository.getAllProgress().first().associateBy { it.unitId }
        val today = LocalDate.now()

        val newlyMemorized = selected.filter { page ->
            val progress = existing[page]
            progress == null || progress.dateMemorized == null || !progress.active
        }
        // Pages that stay memorized keep their dates; newly added ones are spread over the review
        // cycle around them instead of all coming up today.
        val remaining = existing.values.filter { it.unitId in selected && it.unitId !in newlyMemorized }
        val config = settings.toSchedulerConfig()
        val firstReviews = scheduler.spreadFirstReviews(newlyMemorized, remaining, today, config)

        existing.values.forEach { progress ->
            when {
                progress.unitId in newlyMemorized ->
                    repository.updateProgress(progress.asMemorized(today, firstReviews[progress.unitId] ?: today))
                progress.unitId !in selected && progress.active && progress.dateMemorized != null ->
                    repository.deleteProgressAndHistory(progress.unitId)
                progress.unitId !in selected && progress.active ->
                    repository.updateProgress(progress.copy(active = false))
            }
        }

        (selected - existing.keys).forEach { page ->
            repository.updateProgress(
                Progress(
                    unitId = page,
                    queueType = QueueType.LONG_TERM,
                    currentStep = 0,
                    nextReviewDate = firstReviews[page] ?: today,
                    lastReviewDate = null,
                    lastResult = null,
                    stage = SchedulerStage.ROTATING,
                    dateMemorized = today
                )
            )
        }
    }

    private fun Progress.asMemorized(today: LocalDate, firstReview: LocalDate) = copy(
        queueType = QueueType.LONG_TERM,
        stage = SchedulerStage.ROTATING,
        currentStep = 0,
        nextReviewDate = firstReview,
        dateMemorized = dateMemorized ?: today,
        active = true
    )
}
