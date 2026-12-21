package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.scheduling.ReviewHistory
import com.hifzcompanion.core.domain.scheduling.ReviewHistoryStats
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestion
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestions
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/** Number of memorized pages, as the scheduler counts them. */
fun HifzRepository.memorizedPageCount(): Flow<Int> =
    getAllProgress().map { all -> all.count { it.active && it.dateMemorized != null } }.distinctUntilChanged()

/** The scheduler settings suggestion to show, if any (Settings and the dashboard). */
class GetSchedulerSuggestionUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository,
    private val switches: TestSwitches
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<SchedulerSuggestion?> = systemDateFlow().flatMapLatest { today ->
        combine(settingsRepository.getUserSettings(), repository.memorizedPageCount()) { saved, memorized ->
            // The test switch makes the monthly check due every day. A dismissal still counts.
            val settings = if (switches.showDaySpecificItems) saved.copy(schedulerSettingsCheckedOn = "") else saved
            Triple(settings, memorized, today)
        }.distinctUntilChanged().flatMapLatest { (settings, memorized, today) ->
            // Review history is only read when the card could show: after a big change in memorized
            // pages or at the monthly check, not on every review.
            if (!SchedulerSuggestions.isCheckDue(settings, memorized, today)) {
                flowOf(null)
            } else {
                combine(repository.getAllReviewEvents(), repository.getAllProgress()) { events, progress ->
                    val history = ReviewHistory.stats(events, progress, settings, memorized, today)
                    SchedulerSuggestions.suggestion(settings, memorized, today, history)
                }
            }
        }
    }.distinctUntilChanged()
}

/** The last 4 weeks of reviews, for the line under the scheduler settings; null before any review. */
class GetReviewHistoryStatsUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<ReviewHistoryStats?> = systemDateFlow().flatMapLatest { today ->
        combine(
            settingsRepository.getUserSettings(),
            repository.memorizedPageCount(),
            repository.getAllReviewEvents(),
            repository.getAllProgress()
        ) { settings, memorized, events, progress ->
            ReviewHistory.stats(events, progress, settings, memorized, today)
        }
    }.distinctUntilChanged()
}

/** Accepting or dismissing a suggestion, and changing the settings by hand. */
class UpdateSchedulerSettingsUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository
) {
    suspend fun accept(suggestion: SchedulerSuggestion, today: LocalDate = LocalDate.now()) {
        val settings = settingsRepository.getUserSettings().first()
        settingsRepository.updateUserSettings(SchedulerSuggestions.accept(settings, suggestion, today))
    }

    suspend fun dismiss(suggestion: SchedulerSuggestion, today: LocalDate = LocalDate.now()) {
        val settings = settingsRepository.getUserSettings().first()
        settingsRepository.updateUserSettings(SchedulerSuggestions.dismiss(settings, suggestion, today))
    }

    /**
     * A review cycle chosen by hand. The daily goal goes back to "what the cycle needs", so the
     * two stay linked.
     */
    suspend fun setRotationDays(days: Int, today: LocalDate = LocalDate.now()) = setByHand(today) {
        it.copy(rotationDays = days.coerceIn(1, 365), dailyGoal = 0)
    }

    /** A daily goal chosen by hand; Settings then offers the matching review cycle. */
    suspend fun setDailyGoal(pages: Int, today: LocalDate = LocalDate.now()) = setByHand(today) {
        it.copy(dailyGoal = pages.coerceAtLeast(1))
    }

    private suspend fun setByHand(today: LocalDate, change: (com.hifzcompanion.core.domain.models.UserSettings) -> com.hifzcompanion.core.domain.models.UserSettings) {
        val settings = settingsRepository.getUserSettings().first()
        val memorized = repository.memorizedPageCount().first()
        settingsRepository.updateUserSettings(SchedulerSuggestions.setByHand(change(settings), memorized, today))
    }
}
