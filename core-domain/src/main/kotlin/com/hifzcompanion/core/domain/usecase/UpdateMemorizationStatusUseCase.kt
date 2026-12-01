package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.SchedulerStage
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

class UpdateMemorizationStatusUseCase @Inject constructor(
    private val repository: HifzRepository
) {
    suspend operator fun invoke(selectedPageIds: Collection<Int>) {
        val selected = selectedPageIds.filter { it in 1..604 }.toSet()
        val existing = repository.getAllProgress().first().associateBy { it.unitId }
        val today = LocalDate.now()

        existing.values.forEach { progress ->
            when {
                progress.unitId in selected && (progress.dateMemorized == null || !progress.active) ->
                    repository.updateProgress(progress.asMemorized(today))
                progress.unitId !in selected && progress.dateMemorized != null ->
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
                    nextReviewDate = today,
                    lastReviewDate = null,
                    lastResult = null,
                    stage = SchedulerStage.ROTATING,
                    dateMemorized = today
                )
            )
        }
    }

    private fun Progress.asMemorized(today: LocalDate) = copy(
        queueType = QueueType.LONG_TERM,
        stage = SchedulerStage.ROTATING,
        currentStep = 0,
        nextReviewDate = today,
        dateMemorized = dateMemorized ?: today,
        active = true
    )
}
