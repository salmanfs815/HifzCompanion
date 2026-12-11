package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.CURRENT_SCHEDULE_VERSION
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.scheduling.withRecommendedScheduler
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class SchedulerUpgradeAndSpreadTest {
    private val today = LocalDate.now()

    private fun longTerm(page: Int, next: LocalDate, last: LocalDate?) = Progress(
        page, QueueType.LONG_TERM, 0, next, last, ReviewResult.STRONG, dateMemorized = today.minusYears(1)
    )

    @Test
    fun upgradeMovesPagesScheduledPastTheCycleBackInsideItOnce() = runTest {
        // The old scheduler put Strong pages rotationDays * 2 = 28 days out.
        val repository = MemoryRepository((1..40).map { longTerm(it, today.plusDays(20L + it % 8), today.minusDays(3)) })
        val settings = MemorySettings(UserSettings(onboardingCompleted = true, rotationDays = 14))
        val upgrade = UpgradeSavedScheduleUseCase(repository, settings, HifzScheduler())

        val moved = upgrade(today)

        assertEquals(40, moved)
        repository.progress.value.values.forEach { page ->
            assertTrue("page ${page.unitId} at ${page.nextReviewDate}", page.nextReviewDate <= page.lastReviewDate!!.plusDays(14))
        }
        assertEquals(CURRENT_SCHEDULE_VERSION, settings.value.value.scheduleVersion)
        assertEquals(0, upgrade(today))
    }

    @Test
    fun upgradeDoesNothingBeforeOnboarding() = runTest {
        val repository = MemoryRepository(listOf(longTerm(1, today.plusDays(28), today)))
        val settings = MemorySettings(UserSettings())
        assertEquals(0, UpgradeSavedScheduleUseCase(repository, settings, HifzScheduler())(today))
        assertEquals(0, settings.value.value.scheduleVersion)
    }

    @Test
    fun pagesAddedInMemorizationStatusAreSpreadNotAllDueToday() = runTest {
        val repository = MemoryRepository((1..20).map { longTerm(it, today.plusDays((it % 14).toLong()), today.minusDays(1)) })
        val settings = MemorySettings(UserSettings(onboardingCompleted = true, rotationDays = 14))

        // A juz (20 pages) added at once.
        UpdateMemorizationStatusUseCase(repository, settings, HifzScheduler())((1..40).toList())

        val added = repository.progress.value.values.filter { it.unitId > 20 }
        assertEquals(20, added.size)
        val dueToday = added.count { it.nextReviewDate == today }
        assertTrue("$dueToday new pages due today", dueToday <= 3)
        assertTrue(added.all { it.nextReviewDate < today.plusDays(14) })
        // Pages already memorized keep their dates.
        assertEquals(today.plusDays(5), repository.progress.value.getValue(5).nextReviewDate)
    }

    @Test
    fun onboardingAWholeQuranSpreadsAboutFortyPagesADay() = runTest {
        val repository = MemoryRepository(emptyList())
        val settings = MemorySettings(UserSettings())
        val onboarding = UserSettings().withRecommendedScheduler(604)
        InitializeUserProgressUseCase(repository, settings, HifzScheduler())(onboarding, (1..604).toList())

        assertEquals(15, settings.value.value.rotationDays)
        val perDay = repository.progress.value.values.groupingBy { it.nextReviewDate }.eachCount()
        assertEquals(15, perDay.size)
        assertTrue(perDay.values.all { it <= 41 })
        assertEquals(41, perDay.getValue(LocalDate.now()))
        assertEquals(604, settings.value.value.schedulerSettingsBasisPages)
        assertEquals(CURRENT_SCHEDULE_VERSION, settings.value.value.scheduleVersion)
    }
}

private class MemorySettings(initial: UserSettings) : UserSettingsRepository {
    val value = MutableStateFlow(initial)
    override fun getUserSettings(): Flow<UserSettings> = value
    override suspend fun updateUserSettings(settings: UserSettings) { value.value = settings }
}

private class MemoryRepository(initial: List<Progress>) : HifzRepository {
    val progress = MutableStateFlow(initial.associateBy { it.unitId })
    override fun getAllProgress(): Flow<List<Progress>> = progress.map { it.values.toList() }
    override fun getProgress(unitId: Int): Flow<Progress?> = progress.map { it[unitId] }
    override fun getAllReviewEvents(): Flow<List<ReviewRecord>> = flowOf(emptyList())
    override fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>> = flowOf(emptyList())
    override suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord> = emptyList()
    override suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult) = Unit
    override suspend fun updateProgress(progress: Progress) { this.progress.update { it + (progress.unitId to progress) } }
    override suspend fun recordReview(unitId: Int, result: ReviewResult, date: LocalDate, reviewType: ReviewType, durationSeconds: Int, notes: String?) = Unit
    override fun getReviewCountForDate(date: LocalDate): Flow<Int> = flowOf(0)
    override suspend fun deleteProgressAndHistory(unitId: Int) { progress.update { it - unitId } }
}
