package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.scheduling.NextPageSuggester
import com.hifzcompanion.core.domain.scheduling.SuggestedPage
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import javax.inject.Inject

/** Today's suggested new pages, for the dashboard. */
data class NextPagesToday(
    /** Pages still to memorize today; empty once today's pages are done or nothing is left. */
    val pages: List<SuggestedPage>,
    /** Pages marked memorized today. */
    val memorizedToday: Int,
    val pagesPerDay: Int,
    /** The next page after today's, shown once today's are done; null when everything is memorized. */
    val upNext: SuggestedPage?
)

class GetNextPagesUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository
) {
    @OptIn(ExperimentalCoroutinesApi::class)
    operator fun invoke(): Flow<NextPagesToday> = systemDateFlow().flatMapLatest { today ->
        combine(repository.getAllProgress(), settingsRepository.getUserSettings()) { all, settings ->
            val memorized = all.filter { it.active && it.dateMemorized != null }
            // Pages added at onboarding or in the memorization status screen also get today's date,
            // but they skip the new-page queue, so only pages in it count as memorized today.
            val newPages = memorized.filter { it.queueType == QueueType.NEW }
            val memorizedToday = newPages.count { it.dateMemorized == today }
            val recent = newPages.maxWithOrNull(compareBy<Progress> { it.dateMemorized }.thenBy { it.unitId })?.unitId
            val perDay = settings.newPagesPerDay.coerceAtLeast(1)
            val remaining = (perDay - memorizedToday).coerceAtLeast(0)
            val suggestions = NextPageSuggester.suggest(
                memorized.map { it.unitId }, settings.memorizationDirection, settings.memorizeBy,
                settings.pageLayout,
                count = remaining.coerceAtLeast(1), recentlyMemorized = recent
            )
            NextPagesToday(
                pages = if (remaining > 0) suggestions else emptyList(),
                memorizedToday = memorizedToday,
                pagesPerDay = perDay,
                upNext = if (remaining > 0) null else suggestions.firstOrNull()
            )
        }
    }.distinctUntilChanged()
}

/**
 * "Mark as memorized" on a suggested page: the same as logging it as newly memorized in the manual
 * review screen, so it enters the new-page schedule. Returns what [undo] needs.
 */
class MarkPageMemorizedUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val logManualReview: LogManualReviewUseCase
) {
    data class Undo(val page: Int, val previous: Progress?)

    suspend operator fun invoke(page: Int): Undo {
        val previous = repository.getProgress(page).first()
        // Good: a page just memorized is known but not yet solid.
        logManualReview(listOf(page), ReviewResult.GOOD, newlyMemorized = true)
        return Undo(page, previous)
    }

    /**
     * Puts the page back as it was. A suggested page isn't memorized, and removing a memorized page
     * already deletes its history, so the only history it has is the review just logged.
     */
    suspend fun undo(undo: Undo) {
        repository.deleteProgressAndHistory(undo.page)
        undo.previous?.let { repository.updateProgress(it) }
    }
}
