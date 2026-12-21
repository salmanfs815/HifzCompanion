package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.WeeklySummary
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.TestSwitches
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
import kotlinx.coroutines.flow.mapNotNull
import java.time.LocalDate
import com.hifzcompanion.scheduler.models.Progress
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
 * until dismissed. Reading the card never saves anything; [keepSaved] does that.
 */
class GetWeeklySummaryCardUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository,
    private val getStats: GetDashboardStatsUseCase,
    private val summaries: WeeklySummaryRepository,
    private val switches: TestSwitches
) {
    private class SummaryDay(
        val settings: UserSettings,
        val summary: WeeklySummary,
        val events: List<ReviewRecord>,
        val progress: List<Progress>
    )

    /**
     * This week's summary while it is the summary day, kept up to date as reviews come in. With
     * [anyDay], every day is (the test switch, for the card only: nothing is saved on other days).
     */
    @OptIn(ExperimentalCoroutinesApi::class)
    private fun summaryDay(anyDay: Boolean = false): Flow<SummaryDay?> = systemDateFlow().flatMapLatest { today ->
        combine(
            settingsRepository.getUserSettings(),
            getStats(),
            repository.getAllReviewEvents(),
            repository.getAllProgress()
        ) { settings, stats, events, progress ->
            if (!settings.onboardingCompleted || !(anyDay || WeeklySummaries.isSummaryDay(today, settings.weeklyNotificationDay))) {
                null
            } else {
                SummaryDay(settings, WeeklySummaries.summarize(today, today, events, progress, stats.healthScore), events, progress)
            }
        }
    }

    operator fun invoke(): Flow<WeeklySummaryCard?> = summaryDay(anyDay = switches.showDaySpecificItems).map { day ->
        if (day == null || day.settings.dismissedWeeklySummary == day.summary.weekEnd.toString()) return@map null
        WeeklySummaries.card(day.summary, day.events, day.progress, summaries.latestEndingBefore(day.summary.weekStart))
    }.distinctUntilChanged()

    /**
     * Saves the week each time it changes during the summary day, for as long as the caller keeps
     * this running (the app, while it is open). The saved week ends up with the day's last health
     * score, which next week's card compares against, even when reminders are off.
     */
    suspend fun keepSaved() {
        summaryDay().mapNotNull { it?.summary }.distinctUntilChanged().collect { summaries.save(it) }
    }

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
        combine(repository.getAllReviewEvents(), repository.getAllProgress()) { events, progress ->
            latest?.let { WeeklySummaries.card(it, events, progress, summaries.latestEndingBefore(it.weekStart)) }
        }
    }.distinctUntilChanged()
}
