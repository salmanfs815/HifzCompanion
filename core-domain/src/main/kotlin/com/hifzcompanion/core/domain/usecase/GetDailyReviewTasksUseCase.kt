package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.repository.TodayPlanRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.ExperimentalCoroutinesApi
import javax.inject.Inject

/** Today's review pages; they stay on the list until reviewed ([TodayReview]). */
class GetDailyReviewTasksUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val scheduler: HifzScheduler,
    private val settingsRepository: UserSettingsRepository,
    private val planRepository: TodayPlanRepository,
    private val switches: TestSwitches
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<List<Progress>> {
        return systemDateFlow().flatMapLatest { today ->
            combine(
                repository.getAllProgress(),
                settingsRepository.getUserSettings(),
                repository.getReviewCountForDate(today),
                planRepository.plan()
            ) { allProgress, settings, reviewedToday, plan ->
                val result = TodayReview.tasks(allProgress, plan, today, settings.toSchedulerConfig(), reviewedToday, scheduler)
                // Only once setup is finished, so the plan is worked out with the pages chosen there.
                if (settings.onboardingCompleted) result.newPlan?.let { planRepository.save(it) }
                if (switches.showDaySpecificItems) TodayReview.withOneExtraPage(result.tasks, allProgress, today) else result.tasks
            }
        }
    }
}
