package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.LayoutChanges
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.TodayPlan
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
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

/**
 * Today's review list keeps its pages until they are reviewed, whatever else is logged (reported
 * 2026-12-19: a page left the list after pages that weren't on it were logged, and came back later).
 */
class TodayReviewTest {
    private val today = LocalDate.now()
    private val scheduler = HifzScheduler()
    private val settings = UserSettings(onboardingCompleted = true, rotationDays = 14, dailyGoal = 3)

    /**
     * 31 memorized pages and a daily goal of 3, so 3 long-term pages and 10 new ones make the
     * daily maximum of 13. Five long-term pages are due: 565 is closest to the end of its review
     * cycle and was memorized most recently, so it is last in the list. New page 600 is one Strong
     * review from moving to long-term review.
     */
    private fun pages(): List<Progress> {
        val pages = mutableMapOf<Int, Progress>()
        fun longTerm(page: Int, last: Long, next: Long, memorized: Long) {
            pages[page] = Progress(
                page, QueueType.LONG_TERM, 0, today.plusDays(next), today.plusDays(last), ReviewResult.GOOD,
                SchedulerStage.ROTATING, dateMemorized = today.plusDays(memorized)
            )
        }
        fun new(page: Int, step: Int, next: Long, memorized: Long) {
            pages[page] = Progress(
                page, QueueType.NEW, step, today.plusDays(next), today.minusDays(1), ReviewResult.GOOD,
                SchedulerStage.STABILIZING, dateMemorized = today.plusDays(memorized)
            )
        }
        for (page in 561..580) longTerm(page, last = -5, next = 3, memorized = -400L + page)
        longTerm(565, last = -13, next = 0, memorized = -150)
        longTerm(562, last = -12, next = 0, memorized = -390)
        longTerm(568, last = -11, next = 0, memorized = -380)
        longTerm(571, last = -10, next = 0, memorized = -370)
        longTerm(574, last = -9, next = 0, memorized = -360)
        (595..604).forEachIndexed { i, page -> new(page, step = if (page == 600) 10 else 5, next = 0, memorized = -11L - i) }
        new(594, step = 5, next = 1, memorized = -21)
        return pages.values.toList()
    }

    private val start = listOf(595, 596, 597, 598, 599, 600, 601, 602, 603, 604, 562, 568, 565)

    @Test
    fun pagesLeaveTodaysListOnlyWhenReviewed() = runTest {
        val repository = TodayRepository(pages())
        val settingsRepository = TodaySettings(settings)
        val plans = MemoryTodayPlans()
        val tasks = GetDailyReviewTasksUseCase(repository, scheduler, settingsRepository, plans, TestSwitches.Off)
        val log = LogManualReviewUseCase(repository, settingsRepository, scheduler)
        suspend fun today() = tasks().first().map { it.unitId }

        assertEquals(start, today())

        // 596 is on the list; 594 isn't.
        log(listOf(596, 594), ReviewResult.GOOD, newlyMemorized = false)
        assertEquals(start - 596, today())

        // 600 is on the list and moves to long-term review; 579 isn't on the list.
        log(listOf(600, 579), ReviewResult.STRONG, newlyMemorized = false)
        assertEquals(start - 596 - 600, today())

        // The pages that weren't on the list come on top of the day's 13.
        val stats = GetDashboardStatsUseCase(repository, tasks)().first()
        assertEquals(4, stats.todayProgressPages)
        assertEquals(15, stats.totalProgressPages)
    }

    /** Rating a whole surah from one page in the session mustn't move other pages off the list either. */
    @Test
    fun ratingAWholeSurahTakesOnlyItsPagesOffTheList() = runTest {
        val repository = TodayRepository(pages())
        val settingsRepository = TodaySettings(settings)
        val tasks = GetDailyReviewTasksUseCase(repository, scheduler, settingsRepository, MemoryTodayPlans(), TestSwitches.Off)
        val record = RecordReviewUseCase(repository, scheduler, settingsRepository)
        assertEquals(start, tasks().first().map { it.unitId })

        // Al-Qalam is pages 564 to 566, and only 565 is on the list; Al-Haqqah is 567 and 568, and only 568 is.
        for ((page, others) in listOf(565 to listOf(564, 566), 568 to listOf(567))) {
            val all = repository.progress.value
            record(listOf(all.getValue(page)), ReviewResult.GOOD, extra = others.map { all.getValue(it) })
        }

        assertEquals(start - 565 - 568, tasks().first().map { it.unitId })
        val stats = GetDashboardStatsUseCase(repository, tasks)().first()
        assertEquals(5, stats.todayProgressPages)
        assertEquals(start.size + 3, stats.totalProgressPages)
    }

    /** What happened before: the list was worked out again after each log. */
    @Test
    fun withoutAKeptPlanThePageLeavesAndComesBack() = runTest {
        val repository = TodayRepository(pages())
        val settingsRepository = TodaySettings(settings)
        val log = LogManualReviewUseCase(repository, settingsRepository, scheduler)
        suspend fun afresh() = TodayReview.tasks(
            repository.progress.value.values.toList(), plan = null, today, settings.toSchedulerConfig(),
            repository.reviewedToday(), scheduler, MushafType.MADINAH
        ).tasks.map { it.unitId }

        assertEquals(start, afresh())
        log(listOf(596, 594), ReviewResult.GOOD, newlyMemorized = false)
        assertFalse(565 in afresh())
        log(listOf(600, 579), ReviewResult.STRONG, newlyMemorized = false)
        assertTrue(565 in afresh())
        assertFalse(562 in afresh())
    }

    @Test
    fun planIsWorkedOutAgainOnANewDayOrWithOtherSettings() {
        val config = settings.toSchedulerConfig()
        val stale = TodayPlan(today.minusDays(1), TodayReview.settingsKey(config, MushafType.MADINAH), listOf(561))
        val yesterday = TodayReview.tasks(pages(), stale, today, config, 0, scheduler, MushafType.MADINAH)
        assertEquals(start, yesterday.tasks.map { it.unitId })
        assertEquals(TodayPlan(today, TodayReview.settingsKey(config, MushafType.MADINAH), start), yesterday.newPlan)

        val otherSettings = TodayPlan(today, "7/0/OLDEST_FIRST", listOf(561))
        assertEquals(start, TodayReview.tasks(pages(), otherSettings, today, config, 0, scheduler, MushafType.MADINAH).tasks.map { it.unitId })

        val kept = TodayPlan(today, TodayReview.settingsKey(config, MushafType.MADINAH), listOf(561))
        val result = TodayReview.tasks(pages(), kept, today, config, 0, scheduler, MushafType.MADINAH)
        assertEquals(listOf(561), result.tasks.map { it.unitId })
        assertEquals(null, result.newPlan)
    }

    @Test
    fun pageMemorizedTodayThatIsDueTodayIsAdded() {
        val config = settings.toSchedulerConfig()
        val added = Progress(
            100, QueueType.LONG_TERM, 0, today, null, null, SchedulerStage.ROTATING, dateMemorized = today
        )
        val plan = TodayPlan(today, TodayReview.settingsKey(config, MushafType.MADINAH), listOf(562))
        val tasks = TodayReview.tasks(pages() + added, plan, today, config, 0, scheduler, MushafType.MADINAH).tasks
        assertEquals(listOf(562, 100), tasks.map { it.unitId })
    }

    @Test
    fun testSwitchPutsOneExtraPageFirstWithoutSavingIt() = runTest {
        val repository = TodayRepository(pages())
        val settingsRepository = TodaySettings(settings)
        val plans = MemoryTodayPlans()
        val on = object : TestSwitches { override val showDaySpecificItems = true }
        val tasks = GetDailyReviewTasksUseCase(repository, scheduler, settingsRepository, plans, on)
        val first = tasks().first()
        val extra = first.first()
        assertTrue(extra.nextReviewDate > today)
        assertEquals(start, first.drop(1).map { it.unitId })
        assertEquals(start, plans.saved.value!!.pageIds)

        // Once reviewed, another page not yet due takes its place.
        LogManualReviewUseCase(repository, settingsRepository, scheduler)(listOf(extra.unitId), ReviewResult.STRONG, newlyMemorized = false)
        val next = tasks().first()
        assertTrue(next.first().unitId != extra.unitId && next.first().nextReviewDate > today)
        assertEquals(start, next.drop(1).map { it.unitId })
    }
}

private class TodaySettings(initial: UserSettings) : UserSettingsRepository {
    private val settings = MutableStateFlow(initial)
    override fun getUserSettings(): Flow<UserSettings> = settings
    override suspend fun updateUserSettings(settings: UserSettings) { this.settings.value = settings }
}

private class TodayRepository(initial: List<Progress>) : HifzRepository {
    override fun inLayout(layout: MushafType): HifzRepository = this
    override suspend fun saveLayoutChanges(changes: LayoutChanges) = Unit
    override suspend fun saveFirstProgress(progress: List<Progress>) { this.progress.value = progress.associateBy { it.unitId } }
    val progress = MutableStateFlow(initial.associateBy { it.unitId })
    private val events = MutableStateFlow<List<Pair<Int, LocalDate>>>(emptyList())

    fun reviewedToday() = events.value.filter { it.second == LocalDate.now() }.map { it.first }.distinct().size

    override fun getAllProgress(): Flow<List<Progress>> = progress.map { it.values.toList() }
    override fun getProgress(unitId: Int): Flow<Progress?> = progress.map { it[unitId] }
    override fun getAllReviewEvents(): Flow<List<ReviewRecord>> = MutableStateFlow(emptyList())
    override fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>> = MutableStateFlow(emptyList())
    override suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord> = emptyList()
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
        events.update { it + (unitId to date) }
    }

    override suspend fun recordReviews(reviews: List<PageReview>) = reviews.forEach {
        updateProgress(it.next)
        recordReview(it.next.unitId, it.result, it.date, it.type, it.durationSeconds, it.notes)
    }
    override fun getReviewCountForDate(date: LocalDate): Flow<Int> =
        events.map { list -> list.filter { it.second == date }.map { it.first }.distinct().size }

    override suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>) {
        changed.forEach { updateProgress(it) }
        removed.forEach { deleteProgressAndHistory(it) }
    }
    override suspend fun deleteProgressAndHistory(unitId: Int) { progress.update { it - unitId } }

}
