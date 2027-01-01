package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.LayoutChanges
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Covers the primary offline journey across onboarding, queue generation, and review recording. */
class HifzJourneyEndToEndTest {
    @Test
    fun onboardingToReviewUpdatesQueuesAndHistory() = runTest {
        val repository = JourneyRepository()
        val settingsRepository = JourneySettingsRepository()
        val scheduler = HifzScheduler()
        val settings = UserSettings()
        val plans = MemoryTodayPlans()

        InitializeUserProgressUseCase(repository, settingsRepository, scheduler)(settings, listOf(1, 2))

        assertTrue(settingsRepository.settings.value.onboardingCompleted)
        assertEquals(QueueType.LONG_TERM, repository.progress.value.getValue(1).queueType)
        assertEquals(setOf(1, 2), repository.progress.value.keys)
        // First reviews are spread over the review cycle, one page a day for two pages.
        val today = LocalDate.now()
        assertEquals(today, repository.progress.value.getValue(1).nextReviewDate)
        assertEquals(today.plusDays(1), repository.progress.value.getValue(2).nextReviewDate)

        // Page 2 isn't due yet; it is offered as an Extra page to reach the daily minimum.
        val beforeReview = GetDailyReviewTasksUseCase(repository, scheduler, settingsRepository, plans, TestSwitches.Off)().first()
        assertEquals(listOf(1, 2), beforeReview.map { it.unitId })

        RecordReviewUseCase(repository, scheduler, settingsRepository)(
            listOf(repository.progress.value.getValue(1)),
            ReviewResult.WEAK,
            durationSeconds = 90,
            notes = "Needs another pass"
        )

        val reviewed = repository.progress.value.getValue(1)
        assertEquals(QueueType.RECOVERY_WEAK, reviewed.queueType)
        assertEquals(ReviewType.SCHEDULED, repository.events.single().reviewType)
        assertEquals(90, repository.events.single().durationSeconds)
        assertFalse(GetDailyReviewTasksUseCase(repository, scheduler, settingsRepository, plans, TestSwitches.Off)().first().any { it.unitId == 1 })
        val stats = GetDashboardStatsUseCase(repository, GetDailyReviewTasksUseCase(repository, scheduler, settingsRepository, plans, TestSwitches.Off))().first()
        assertEquals(1, stats.recoveryCount)
        assertEquals(1, stats.todayProgressPages)
        assertEquals(2, stats.totalProgressPages)
    }

    @Test
    fun recentlyMemorizedCountsPagesDueOnOtherDaysToo() = runTest {
        val today = LocalDate.now()
        val repository = JourneyRepository()
        fun new(id: Int, due: LocalDate) =
            Progress(id, QueueType.NEW, 0, due, null, null, dateMemorized = today.minusDays(9))
        listOf(
            new(1, due = today),
            new(2, due = today.plusDays(1)),
            new(3, due = today.plusDays(12)),
            // In no list: a suggestion left by an older version, a removed page, and a long-term page.
            new(4, due = today).copy(dateMemorized = null),
            new(5, due = today).copy(active = false),
            new(6, due = today).copy(queueType = QueueType.LONG_TERM)
        ).forEach { repository.updateProgress(it) }
        val dailyTasks = GetDailyReviewTasksUseCase(
            repository, HifzScheduler(), JourneySettingsRepository(), MemoryTodayPlans(), TestSwitches.Off
        )

        val stats = GetDashboardStatsUseCase(repository, dailyTasks)().first()

        assertEquals(3, stats.newMemorizationCount)
        assertEquals(1, dailyTasks().first().count { it.queueType == QueueType.NEW })
    }
}

private class JourneySettingsRepository : UserSettingsRepository {
    val settings = MutableStateFlow(UserSettings())
    override fun getUserSettings(): Flow<UserSettings> = settings
    override suspend fun updateUserSettings(settings: UserSettings) { this.settings.value = settings }
}

private class JourneyRepository : HifzRepository {
    override fun inLayout(layout: MushafType): HifzRepository = this
    override suspend fun saveLayoutChanges(changes: LayoutChanges) = Unit
    override suspend fun saveFirstProgress(progress: List<Progress>) { this.progress.value = progress.associateBy { it.unitId } }
    val progress = MutableStateFlow<Map<Int, Progress>>(emptyMap())
    val events = mutableListOf<ReviewRecord>()

    override fun getAllProgress(): Flow<List<Progress>> = progress.map { it.values.toList() }
    override fun getProgress(unitId: Int): Flow<Progress?> = progress.map { it[unitId] }
    override fun getAllReviewEvents(): Flow<List<ReviewRecord>> = MutableStateFlow(events)
    override fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>> = MutableStateFlow(events.filter { it.pageId == unitId })
    override suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord> = events.filter { it.pageId == unitId }
    override suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult) = Unit
    override suspend fun updateProgress(progress: Progress) { this.progress.update { it + (progress.unitId to progress) } }
    override suspend fun recordReview(
        unitId: Int,
        result: ReviewResult,
        date: LocalDate,
        reviewType: ReviewType,
        durationSeconds: Int,
        notes: String?
    ) {
        events += ReviewRecord(
            id = events.size + 1,
            pageId = unitId,
            timestamp = 0,
            quality = result,
            reviewType = reviewType,
            durationSeconds = durationSeconds,
            notes = notes
        )
    }

    override suspend fun recordReviews(reviews: List<PageReview>) = reviews.forEach {
        updateProgress(it.next)
        recordReview(it.next.unitId, it.result, it.date, it.type, it.durationSeconds, it.notes)
    }
    override fun getReviewCountForDate(date: LocalDate): Flow<Int> = MutableStateFlow(events.size)
    override suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>) {
        changed.forEach { updateProgress(it) }
        removed.forEach { deleteProgressAndHistory(it) }
    }
    override suspend fun deleteProgressAndHistory(unitId: Int) {
        progress.update { it - unitId }
        events.removeAll { it.pageId == unitId }
    }
}
