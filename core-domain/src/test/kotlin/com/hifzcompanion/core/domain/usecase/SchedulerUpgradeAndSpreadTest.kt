package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.LayoutChanges
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.CURRENT_SCHEDULE_VERSION
import com.hifzcompanion.core.domain.models.MemorizationDirection
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.scheduling.HistoryRule
import com.hifzcompanion.core.domain.scheduling.ReviewHistory
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestions
import com.hifzcompanion.core.domain.scheduling.withRecommendedScheduler
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.repository.WeeklySummaryRepository
import com.hifzcompanion.core.domain.models.WeeklySummary
import com.hifzcompanion.core.domain.summary.WeeklySummaries
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.ZoneId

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

    /**
     * 1.1.2 offered at most 30 reviews a day by default. Someone with the whole Quran who did them
     * all each day fell behind a 14-day cycle, but didn't stop early.
     */
    private val thirtyADay = (1..40).flatMap { daysAgo ->
        (0 until 30).map { i ->
            ReviewRecord(
                id = daysAgo * 30 + i, pageId = (40 - daysAgo) % 20 * 30 + i + 1,
                timestamp = today.minusDays(daysAgo.toLong()).atTime(9, 0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(),
                quality = ReviewResult.STRONG, reviewType = ReviewType.SCHEDULED
            )
        }
    }
    private val wholeQuran = (1..604).map { longTerm(it, today.plusDays(1), today.minusDays(3)) }

    private fun historyRule(settings: UserSettings, on: LocalDate = today) = SchedulerSuggestions.fromHistory(
        settings, 604, ReviewHistory.stats(thirtyADay, wholeQuran, settings, 604, on)
    ).rule

    @Test
    fun reviewsFromBeforeTheUpgradeDoNotCountAsStoppingEarly() = runTest {
        val old = UserSettings(onboardingCompleted = true, rotationDays = 14)
        // What the old reviews would say if they were judged by the new daily maximum.
        assertEquals(HistoryRule.CANT_KEEP_UP, historyRule(old))
        val settings = MemorySettings(old)

        UpgradeSavedScheduleUseCase(MemoryRepository(wholeQuran), settings, HifzScheduler())(today)

        assertEquals(today.toString(), settings.value.value.schedulerSettingsChangedOn)
        assertEquals(null, historyRule(settings.value.value))
    }

    @Test
    fun anUpgradeThatDidNotRecordItsDateGetsOneWithoutTouchingAnythingElse() = runTest {
        // 1.2.0 upgraded the schedule but left the date empty.
        val upgraded = UserSettings(
            onboardingCompleted = true, scheduleVersion = CURRENT_SCHEDULE_VERSION,
            memorizationDirection = MemorizationDirection.FORWARD, memorizeBy = MemorizeBy.PAGE
        )
        val repository = MemoryRepository(wholeQuran)
        val settings = MemorySettings(upgraded)
        val upgrade = UpgradeSavedScheduleUseCase(repository, settings, HifzScheduler())

        assertEquals(0, upgrade(today))
        assertEquals(upgraded.copy(schedulerSettingsChangedOn = today.toString()), settings.value.value)
        assertEquals(wholeQuran, repository.progress.value.values.toList())
        // Only once: the 4 weeks don't start again at every launch.
        upgrade(today.plusDays(3))
        assertEquals(today.toString(), settings.value.value.schedulerSettingsChangedOn)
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

    /** Before, each page was saved on its own, so closing the app while it saved lost the rest of the changes. */
    @Test
    fun currentMemorizationIsSavedAtOnce() = runTest {
        val legacySuggestion = Progress(50, QueueType.NEW, 0, today, null, null)
        val memory = MemoryRepository((1..20).map { longTerm(it, today.plusDays(1), today.minusDays(1)) } + legacySuggestion)
        val saves = mutableListOf<Pair<List<Int>, List<Int>>>()
        val repository = object : HifzRepository by memory {
            override suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>) {
                saves += changed.map { it.unitId } to removed
            }
            override suspend fun updateProgress(progress: Progress) = error("saved on its own")
            override suspend fun deleteProgressAndHistory(unitId: Int) = error("deleted on its own")
        }
        UpdateMemorizationStatusUseCase(repository, MemorySettings(UserSettings(onboardingCompleted = true)), HifzScheduler())((11..30).toList())

        val (changed, removed) = saves.single()
        assertEquals((21..30).toList() + 50, changed.sorted())
        assertEquals((1..10).toList(), removed.sorted())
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

    /** Before, setup counted as finished first, so closing the app while it saved lost the rest of the pages. */
    @Test
    fun setupIsOnlyFinishedOnceEveryPageIsSaved() = runTest {
        val repository = MemoryRepository(emptyList())
        val settings = MemorySettings(UserSettings())
        val savedWhenFinished = mutableListOf<Int>()
        val closing = object : UserSettingsRepository by settings {
            override suspend fun updateUserSettings(settings: UserSettings) {
                savedWhenFinished += repository.progress.value.size
                throw InterruptedException("closed")
            }
        }
        val pages = (1..604).toList()
        runCatching { InitializeUserProgressUseCase(repository, closing, HifzScheduler())(UserSettings(), pages) }
        assertEquals(listOf(604), savedWhenFinished)
        assertEquals(false, settings.value.value.onboardingCompleted)

        // Asked again, other answers replace the pages saved the first time.
        InitializeUserProgressUseCase(repository, settings, HifzScheduler())(UserSettings(), listOf(1, 2))
        assertEquals(setOf(1, 2), repository.progress.value.keys)
        assertTrue(settings.value.value.onboardingCompleted)
    }
}

private class MemorySettings(initial: UserSettings) : UserSettingsRepository {
    val value = MutableStateFlow(initial)
    override fun getUserSettings(): Flow<UserSettings> = value
    override suspend fun updateUserSettings(settings: UserSettings) { value.value = settings }
}

private class MemoryRepository(initial: List<Progress>) : HifzRepository {
    override fun inLayout(layout: MushafType): HifzRepository = this
    override suspend fun saveLayoutChanges(changes: LayoutChanges) = Unit
    override suspend fun saveFirstProgress(progress: List<Progress>) { this.progress.value = progress.associateBy { it.unitId } }
    val progress = MutableStateFlow(initial.associateBy { it.unitId })
    override fun getAllProgress(): Flow<List<Progress>> = progress.map { it.values.toList() }
    override fun getProgress(unitId: Int): Flow<Progress?> = progress.map { it[unitId] }
    override fun getAllReviewEvents(): Flow<List<ReviewRecord>> = flowOf(emptyList())
    override fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>> = flowOf(emptyList())
    override suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord> = emptyList()
    override suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult) = Unit
    override suspend fun updateProgress(progress: Progress) { this.progress.update { it + (progress.unitId to progress) } }
    override suspend fun recordReview(unitId: Int, result: ReviewResult, date: LocalDate, reviewType: ReviewType, durationSeconds: Int, notes: String?) = Unit
    override suspend fun recordReviews(reviews: List<PageReview>) = reviews.forEach {
        updateProgress(it.next)
        recordReview(it.next.unitId, it.result, it.date, it.type, it.durationSeconds, it.notes)
    }
    override fun getReviewCountForDate(date: LocalDate): Flow<Int> = flowOf(0)
    override suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>) {
        changed.forEach { updateProgress(it) }
        removed.forEach { deleteProgressAndHistory(it) }
    }
    override suspend fun deleteProgressAndHistory(unitId: Int) { progress.update { it - unitId } }
}

class NextPagesUseCaseTest {
    private val today = LocalDate.now()
    private val juzAmma = (582..604).toList()

    private fun onboarded(page: Int) = Progress(
        page, QueueType.LONG_TERM, 0, today.plusDays((page % 14).toLong()), null, null,
        stage = SchedulerStage.ROTATING, dateMemorized = today
    )

    @Test
    fun upgradeInfersTheMemorizationPlanFromMemorizedPages() = runTest {
        val repository = MemoryRepository(juzAmma.map(::onboarded))
        val settings = MemorySettings(UserSettings(onboardingCompleted = true, memorizationDirection = MemorizationDirection.FORWARD))

        UpgradeSavedScheduleUseCase(repository, settings, HifzScheduler())(today)

        assertEquals(MemorizationDirection.BACKWARD, settings.value.value.memorizationDirection)
        assertEquals(MemorizeBy.JUZ, settings.value.value.memorizeBy)
    }

    @Test
    fun pagesAddedAtOnboardingDoNotCountAsMemorizedToday() = runTest {
        val repository = MemoryRepository(juzAmma.map(::onboarded))
        val settings = MemorySettings(UserSettings(onboardingCompleted = true))

        val next = GetNextPagesUseCase(repository, settings)().first()

        assertEquals(0, next.memorizedToday)
        assertEquals(listOf(580), next.pages.map { it.page })
        assertEquals(null, next.upNext)
    }

    @Test
    fun markAsMemorizedMovesOnForTheDayAndUndoPutsThePageBack() = runTest {
        val repository = MemoryRepository(juzAmma.map(::onboarded))
        val settings = MemorySettings(UserSettings(onboardingCompleted = true, scheduleVersion = CURRENT_SCHEDULE_VERSION))
        val mark = MarkPageMemorizedUseCase(repository, LogManualReviewUseCase(repository, settings, HifzScheduler()))
        val nextPages = GetNextPagesUseCase(repository, settings)

        val undo = mark(580)

        val marked = repository.progress.value.getValue(580)
        assertEquals(QueueType.NEW, marked.queueType)
        assertEquals(today, marked.dateMemorized)
        assertTrue(marked.nextReviewDate > today)
        val afterMark = nextPages().first()
        assertEquals(1, afterMark.memorizedToday)
        assertTrue(afterMark.pages.isEmpty())
        assertEquals(581, afterMark.upNext?.page)

        mark.undo(undo)

        assertEquals(null, repository.progress.value[580])
        assertEquals(listOf(580), nextPages().first().pages.map { it.page })
    }

    @Test
    fun twoPagesADaySuggestsTwoAndCountsDown() = runTest {
        val repository = MemoryRepository(juzAmma.map(::onboarded))
        val settings = MemorySettings(UserSettings(onboardingCompleted = true, newPagesPerDay = 2))
        val mark = MarkPageMemorizedUseCase(repository, LogManualReviewUseCase(repository, settings, HifzScheduler()))

        assertEquals(listOf(580, 581), GetNextPagesUseCase(repository, settings)().first().pages.map { it.page })
        mark(580)
        assertEquals(listOf(581), GetNextPagesUseCase(repository, settings)().first().pages.map { it.page })
    }
}

class WeeklySummaryUseCaseTest {
    private val summaryDay = LocalDate.now()

    @Test
    fun cardShowsOnTheSummaryDayUntilDismissedAndComparesWithTheSavedWeek() = runTest {
        val repository = MemoryRepository(listOf(Progress(1, QueueType.LONG_TERM, 0, summaryDay.plusDays(5), null, null, dateMemorized = summaryDay.minusDays(40))))
        val settings = MemorySettings(UserSettings(onboardingCompleted = true, weeklyNotificationDay = summaryDay.dayOfWeek.value))
        val summaries = MemorySummaries()
        val stats = GetDashboardStatsUseCase(repository, GetDailyReviewTasksUseCase(repository, HifzScheduler(), settings, MemoryTodayPlans(), TestSwitches.Off))
        val lastWeek = WeeklySummaries.summarize(summaryDay.minusDays(7), summaryDay.minusDays(7), emptyList(), emptyList(), healthScore = 50)
        summaries.save(lastWeek)
        val useCase = GetWeeklySummaryCardUseCase(repository, settings, stats, summaries, TestSwitches.Off)

        val card = useCase().first()!!
        assertEquals(summaryDay, card.summary.weekEnd)
        assertEquals(50, card.previousHealthScore)
        // Reading the card saves nothing; keepSaved does, so the week is kept even with reminders off.
        assertEquals(null, summaries.saved[summaryDay])
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { useCase.keepSaved() }
        assertEquals(card.summary, summaries.saved.getValue(summaryDay))

        useCase.dismiss(card)
        assertEquals(null, useCase().first())
        useCase.show()
        assertTrue(useCase().first() != null)

        settings.value.update { it.copy(weeklyNotificationDay = summaryDay.plusDays(1).dayOfWeek.value) }
        assertEquals(null, useCase().first())
    }
}

private class MemorySummaries : WeeklySummaryRepository {
    val saved = sortedMapOf<LocalDate, WeeklySummary>()
    private val latest = MutableStateFlow<WeeklySummary?>(null)
    override suspend fun save(summary: WeeklySummary) { saved[summary.weekEnd] = summary; latest.value = saved.values.last() }
    override fun latest(): Flow<WeeklySummary?> = latest
    override suspend fun latestEndingBefore(date: LocalDate): WeeklySummary? = saved.headMap(date).values.lastOrNull()
}

/** The release UI tests' switch (docs/TESTING.md): day-specific items show on any day. */
class DaySpecificItemsSwitchTest {
    private object On : TestSwitches { override val showDaySpecificItems = true }

    private val today = LocalDate.now()
    private val pages = (1..60).map { Progress(it, QueueType.LONG_TERM, 0, today.plusDays(it % 20L + 1), null, null, dateMemorized = today.minusDays(100)) }

    @Test
    fun weeklyCardShowsOnAnyDayButNothingIsSaved() = runTest {
        val repository = MemoryRepository(pages)
        val notToday = today.plusDays(1).dayOfWeek.value
        val settings = MemorySettings(UserSettings(onboardingCompleted = true, weeklyNotificationDay = notToday))
        val summaries = MemorySummaries()
        val stats = GetDashboardStatsUseCase(repository, GetDailyReviewTasksUseCase(repository, HifzScheduler(), settings, MemoryTodayPlans(), TestSwitches.Off))

        assertEquals(null, GetWeeklySummaryCardUseCase(repository, settings, stats, summaries, TestSwitches.Off)().first())
        val useCase = GetWeeklySummaryCardUseCase(repository, settings, stats, summaries, On)
        val card = useCase().first()!!
        assertEquals(today, card.summary.weekEnd)
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { useCase.keepSaved() }
        assertTrue(summaries.saved.isEmpty())
        useCase.dismiss(card)
        assertEquals(null, useCase().first())
    }

    @Test
    fun suggestionCheckIsDueEveryDayAndNotNowStillHidesIt() = runTest {
        val repository = MemoryRepository(pages)
        // Checked today, nothing changed since: no card without the switch.
        val settings = MemorySettings(
            UserSettings(onboardingCompleted = true, rotationDays = 60, schedulerSettingsBasisPages = 60, schedulerSettingsCheckedOn = today.toString())
        )
        assertEquals(null, GetSchedulerSuggestionUseCase(repository, settings, TestSwitches.Off)().first())
        val useCase = GetSchedulerSuggestionUseCase(repository, settings, On)
        val suggestion = useCase().first()!!
        UpdateSchedulerSettingsUseCase(repository, settings).dismiss(suggestion, today)
        assertEquals(null, useCase().first())
    }
}
