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
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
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
        val layouts = settingsRepository.getUserSettings().map { it.mushafType }.distinctUntilChanged()
        return combine(systemDateFlow(), layouts, ::Pair).flatMapLatest { (today, layout) ->
            // Everything below is for this one layout, also in the moment it changes: a plan saved
            // with another layout's pages would last all day.
            val pages = repository.inLayout(layout)
            combine(
                pages.getAllProgress(),
                settingsRepository.getUserSettings().filter { it.mushafType == layout },
                pages.getReviewCountForDate(today),
                planRepository.plan()
            ) { allProgress, settings, reviewedToday, plan ->
                val result = TodayReview.tasks(
                    allProgress, plan, today, settings.toSchedulerConfig(), reviewedToday, scheduler, layout
                )
                // Only once setup is finished, so the plan is worked out with the pages chosen there.
                if (settings.onboardingCompleted) result.newPlan?.let { planRepository.save(it) }
                if (switches.showDaySpecificItems) TodayReview.withOneExtraPage(result.tasks, allProgress, today) else result.tasks
            }
        }
    }
}
