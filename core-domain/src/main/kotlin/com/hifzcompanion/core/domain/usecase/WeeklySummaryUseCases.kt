package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.WeeklySummary
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.repository.WeeklySummaryRepository
import com.hifzcompanion.core.domain.summary.WeeklySummaries
import com.hifzcompanion.core.domain.summary.WeeklySummaryCard
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/**
 * Saves the week ending [today], when the weekly reminder fires, so later weeks have one to
 * compare against even if the app isn't opened that day. Returns the summary for the notification.
 */
class SaveWeeklySummaryUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val getStats: GetDashboardStatsUseCase,
    private val summaries: WeeklySummaryRepository
) {
    suspend operator fun invoke(today: LocalDate = LocalDate.now()): WeeklySummary {
        val summary = WeeklySummaries.summarize(
            weekEnd = today,
            today = today,
            events = repository.getAllReviewEvents().first(),
            progress = repository.getAllProgress().first(),
            healthScore = getStats().first().healthScore
        )
        summaries.save(summary)
        return summary
    }
}

/**
 * The dashboard's summary card: shown on the weekly summary day only, until the end of the day or
 * until dismissed. Kept up to date during the day and saved each time it changes, so the week is
 * saved even when reminders are off.
 */
class GetWeeklySummaryCardUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository,
    private val getStats: GetDashboardStatsUseCase,
    private val summaries: WeeklySummaryRepository
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<WeeklySummaryCard?> = systemDateFlow().flatMapLatest { today ->
        combine(
            settingsRepository.getUserSettings(),
            getStats(),
            repository.getAllReviewEvents(),
            repository.getAllProgress()
        ) { settings, stats, events, progress ->
            if (!settings.onboardingCompleted || !WeeklySummaries.isSummaryDay(today, settings.weeklyNotificationDay)) {
                return@combine null
            }
            if (settings.dismissedWeeklySummary == today.toString()) return@combine null
            val summary = WeeklySummaries.summarize(today, today, events, progress, stats.healthScore)
            summaries.save(summary)
            WeeklySummaryCard(
                summary = summary,
                previous = summaries.latestEndingBefore(summary.weekStart),
                pagesReviewedLastWeek = WeeklySummaries.pagesReviewedBefore(summary.weekStart, events)
            )
        }
    }.distinctUntilChanged()

    suspend fun dismiss(card: WeeklySummaryCard) {
        val settings = settingsRepository.getUserSettings().first()
        settingsRepository.updateUserSettings(settings.copy(dismissedWeeklySummary = card.summary.weekEnd.toString()))
    }

    /** Tapping the weekly notification shows the card again even if it was dismissed. */
    suspend fun show() {
        val settings = settingsRepository.getUserSettings().first()
        if (settings.dismissedWeeklySummary.isNotEmpty()) {
            settingsRepository.updateUserSettings(settings.copy(dismissedWeeklySummary = ""))
        }
    }
}

/** The latest saved week, for Statistics. */
class GetLatestWeeklySummaryUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val summaries: WeeklySummaryRepository
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<WeeklySummaryCard?> = summaries.latest().flatMapLatest { latest ->
        repository.getAllReviewEvents().map { events ->
            latest?.let {
                WeeklySummaryCard(
                    summary = it,
                    previous = summaries.latestEndingBefore(it.weekStart),
                    pagesReviewedLastWeek = WeeklySummaries.pagesReviewedBefore(it.weekStart, events)
                )
            }
        }
    }.distinctUntilChanged()
}
