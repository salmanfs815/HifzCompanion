package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.DueLoad
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import kotlinx.coroutines.flow.first
import java.time.LocalDate
import javax.inject.Inject

class RecordReviewUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val scheduler: HifzScheduler,
    private val settingsRepository: UserSettingsRepository
) {
    /**
     * Records one rating for pages recited together, usually just one: all of them or, if saving
     * fails, none. [listed] are on today's list. [extra] aren't, so they are logged as an extra
     * review would be ([LogManualReviewUseCase]): a manual review, next due tomorrow at the earliest.
     */
    suspend operator fun invoke(
        listed: List<Progress>,
        result: ReviewResult,
        extra: List<Progress> = emptyList(),
        durationSeconds: Int = 0,
        notes: String? = null
    ) {
        val today = LocalDate.now()
        val config = settingsRepository.getUserSettings().first().toSchedulerConfig()
        val scheduled = repository.getAllProgress().first().associateByTo(LinkedHashMap()) { it.unitId }

        fun review(progress: Progress, type: ReviewType, earliest: LocalDate): PageReview {
            // Long-term reviews go on a day with room, so the rotation stays even (docs/overnight-decisions.md).
            // The pages already placed count, so pages reviewed together don't overfill a day.
            val load = DueLoad.forReview(scheduled.values, config, progress.unitId)
            val next = scheduler.scheduleNext(progress, result, today, config, load)
                .let { it.copy(nextReviewDate = maxOf(it.nextReviewDate, earliest)) }
            scheduled[next.unitId] = next
            return PageReview(next, result, today, type, durationSeconds, notes)
        }

        repository.recordReviews(
            listed.map { review(it, it.queueType.reviewType(), earliest = today) } +
                extra.map { review(it, ReviewType.MANUAL, earliest = today.plusDays(1)) }
        )
    }

    private fun QueueType.reviewType() = when (this) {
        QueueType.NEW -> ReviewType.NEW
        QueueType.RECOVERY_WEAK, QueueType.RECOVERY_FAILED -> ReviewType.RECOVERY
        QueueType.LONG_TERM -> ReviewType.SCHEDULED
    }
}
