package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.quran.LayoutChanges
import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestions
import com.hifzcompanion.core.domain.scheduling.describeReviewPlan
import com.hifzcompanion.core.domain.scheduling.withRecommendedScheduler
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Changing the page layout in Settings, with the records of every layout kept side by side. */
class SwitchLayoutUseCaseTest {
    private val today = LocalDate.now()
    private val scheduler = HifzScheduler()
    private val settings = SwitchSettings(
        UserSettings(onboardingCompleted = true, rotationDays = 14, dailyGoal = 30, schedulerSettingsBasisPages = 300)
    )
    private val store = LayeredStore(settings)
    private val repository: HifzRepository = store.current
    private val switchLayout = SwitchLayoutUseCase(repository, settings)

    private fun page(id: Int, due: Long = 0) = Progress(
        id, QueueType.LONG_TERM, 0, today.plusDays(due), today.minusDays(5), ReviewResult.GOOD, SchedulerStage.ROTATING,
        dateMemorized = today.minusYears(1)
    )

    private suspend fun memorized() = repository.getAllProgress().first().filter { it.active }.map { it.unitId }.sorted()

    @Test
    fun switchingConvertsTheProgressAndKeepsTheOriginal() = runTest {
        for (id in 1..302) repository.updateProgress(page(id, due = id % 14L))
        repository.recordReview(293, ReviewResult.WEAK, today, ReviewType.SCHEDULED)
        val original = store.rows.getValue(MushafType.MADINAH).value

        val preview = switchLayout.preview(MushafType.INDOPAK_13)
        assertEquals(302, preview.memorizedPages)
        assertEquals(MushafType.MADINAH, settings.value.value.mushafType)
        switchLayout(MushafType.INDOPAK_13)

        assertEquals(preview.converted.pages, memorized())
        val pages = memorized().size
        assertTrue("$pages pages", pages in 400..440)
        // Al-Kahf 1 to 4 were on page 293 with the end of Al-Isra, and count with Al-Kahf.
        val weak = repository.getAllReviewEvents().first()
        assertTrue(weak.isNotEmpty())
        val layout = settings.value.value.pageLayout
        for (review in weak) assertEquals("Al-Isra", layout.referenceForPage(review.pageId).surahs.single().name)

        // The original is untouched, and switching back returns to it.
        assertEquals(original, store.rows.getValue(MushafType.MADINAH).value)
        switchLayout(MushafType.MADINAH)
        assertEquals((1..302).toList(), memorized())
        assertEquals(original, store.rows.getValue(MushafType.MADINAH).value)
    }

    /** The same amount of the Qur'an a day, so the size of the pages alone never triggers a suggestion. */
    @Test
    fun theDailyGoalFollowsTheSizeOfThePages() = runTest {
        for (id in 1..300) repository.updateProgress(page(id))
        switchLayout(MushafType.INDOPAK_13)
        val now = settings.value.value
        val pages = memorized().size
        assertEquals(14, now.rotationDays)
        assertEquals(Math.round(30 * pages / 300f), now.dailyGoal)
        assertEquals(pages, now.schedulerSettingsBasisPages)

        switchLayout(MushafType.MADINAH)
        assertEquals(30, settings.value.value.dailyGoal)
        assertEquals(300, settings.value.value.schedulerSettingsBasisPages)
    }

    /**
     * The recommended plan stays the recommended one, there and back. Before, the 13-line layout kept
     * the 41 pages a day of the Madinah one, so 15 days became 21, in Settings and on the monthly card.
     */
    @Test
    fun switchingKeepsTheRecommendedPlan() = runTest {
        for (id in 1..604) repository.updateProgress(page(id))
        settings.value.value = UserSettings(
            onboardingCompleted = true, schedulerSettingsBasisPages = 604, schedulerSettingsCheckedOn = today.toString()
        ).withRecommendedScheduler(604)

        for ((layout, goal) in listOf(MushafType.INDOPAK_13 to 57, MushafType.INDOPAK_15 to 41, MushafType.MADINAH to 41)) {
            switchLayout(layout)
            val now = settings.value.value
            val pages = memorized().size
            assertEquals("About $goal pages a day, all 30 juz every 15 days", describeReviewPlan(pages, now))
            assertNull("$layout", SchedulerSuggestions.recommendation(now, pages))
            assertNull("$layout", SchedulerSuggestions.suggestion(now, pages, today))
            assertNull("$layout", SchedulerSuggestions.suggestion(now, pages, today.plusDays(40)))
        }
    }

    /** As when the app was closed between saving the pages and the setting. */
    @Test
    fun switchingAgainAfterItWasInterruptedDoesNothingTwice() = runTest {
        for (id in 582..604) repository.updateProgress(page(id))
        repository.recordReview(590, ReviewResult.STRONG, today, ReviewType.SCHEDULED)
        val before = settings.value.value
        switchLayout(MushafType.INDOPAK_15)
        val rows = store.rows.getValue(MushafType.INDOPAK_15).value
        val reviews = store.reviews.getValue(MushafType.INDOPAK_15).value

        settings.value.value = before
        switchLayout(MushafType.INDOPAK_15)
        assertEquals(rows, store.rows.getValue(MushafType.INDOPAK_15).value)
        assertEquals(reviews, store.reviews.getValue(MushafType.INDOPAK_15).value)
    }

    /** A copy numbered from 1, as answered on its sample page. */
    @Test
    fun switchingSetsHowTheCopyIsNumbered() = runTest {
        for (id in 582..604) repository.updateProgress(page(id))
        val preview = switchLayout.preview(MushafType.INDOPAK_15, firstPageNumber = 1)
        assertEquals(1, preview.firstPageNumber)
        switchLayout(preview.layout, preview.firstPageNumber)
        val layout = settings.value.value.pageLayout
        assertEquals(586, layout.numberOf(memorized().first()))

        // Without an answer, the usual numbers.
        switchLayout(MushafType.INDOPAK_13)
        assertEquals(819, settings.value.value.pageLayout.numberOf(memorized().first()))
    }

    /** Before, switching back set the usual numbers, one off in a copy numbered from 1. */
    @Test
    fun switchingBackKeepsHowEachCopyIsNumbered() = runTest {
        for (id in 582..604) repository.updateProgress(page(id))
        switchLayout(MushafType.INDOPAK_15)
        assertEquals(2, settings.value.value.pageLayout.firstPageNumber)
        // Changed in Settings, not while switching.
        settings.value.value = settings.value.value.copy(firstPageNumber = 1)

        switchLayout(MushafType.MADINAH)
        assertEquals(1, settings.value.value.pageLayout.firstPageNumber)
        assertEquals(582, settings.value.value.pageLayout.numberOf(memorized().first()))
        switchLayout(MushafType.INDOPAK_13)
        assertEquals(2, settings.value.value.pageLayout.firstPageNumber)

        // The dialog names pages by the numbers they will have.
        assertEquals(1, switchLayout.preview(MushafType.INDOPAK_15).firstPageNumber)
        switchLayout(MushafType.INDOPAK_15)
        assertEquals(1, settings.value.value.pageLayout.firstPageNumber)
        assertEquals(586, settings.value.value.pageLayout.numberOf(memorized().first()))

        // An answer on the sample page replaces it, the usual number included.
        switchLayout(MushafType.MADINAH)
        switchLayout(MushafType.INDOPAK_15, firstPageNumber = 2)
        switchLayout(MushafType.MADINAH)
        switchLayout(MushafType.INDOPAK_15)
        assertEquals(2, settings.value.value.pageLayout.firstPageNumber)
    }

    @Test
    fun switchingWithNothingMemorizedJustChangesTheLayout() = runTest {
        assertEquals(0, switchLayout.preview(MushafType.INDOPAK_15).converted.pages.size)
        switchLayout(MushafType.INDOPAK_15)
        assertEquals(PageLayouts.of(MushafType.INDOPAK_15), settings.value.value.pageLayout)
        assertEquals(emptyList<Int>(), memorized())
        assertEquals(30, settings.value.value.dailyGoal)
    }

    /** Today's list is worked out again for the new pages, and never keeps page ids of the old layout. */
    @Test
    fun todaysListIsForTheNewPages() = runTest {
        for (id in 582..604) repository.updateProgress(page(id))
        val plans = MemoryTodayPlans()
        val tasks = GetDailyReviewTasksUseCase(repository, scheduler, settings, plans, TestSwitches.Off)
        val madinah = tasks().first().map { it.unitId }
        assertTrue(madinah.isNotEmpty() && madinah.all { it >= 582 })

        switchLayout(MushafType.INDOPAK_13)
        val indoPak = tasks().first().map { it.unitId }
        assertTrue(indoPak.isNotEmpty())
        assertTrue("$indoPak", indoPak.all { it in PageLayouts.of(MushafType.INDOPAK_13).pagesForJuz(30) })
        assertEquals(indoPak, plans.saved.value!!.pageIds)

        switchLayout(MushafType.MADINAH)
        assertEquals(madinah, tasks().first().map { it.unitId })
    }

    @Test
    fun aReviewIsSavedForTheLayoutInUse() = runTest {
        repository.updateProgress(page(562))
        switchLayout(MushafType.INDOPAK_13)
        LogManualReviewUseCase(repository, settings, scheduler)(listOf(846, 847), ReviewResult.STRONG, newlyMemorized = true)
        assertTrue(847 in memorized())
        assertNull(store.rows.getValue(MushafType.MADINAH).value[847])
        switchLayout(MushafType.MADINAH)
        // The last two pages of the 13-line layout, Al-Masad to An-Nas, hold all of Madinah's page 604.
        assertEquals(listOf(562, 604), memorized())
    }
}

private class SwitchSettings(initial: UserSettings) : UserSettingsRepository {
    val value = MutableStateFlow(initial)
    override fun getUserSettings(): Flow<UserSettings> = value
    override suspend fun updateUserSettings(settings: UserSettings) { value.value = settings }
}

/** The records of each layout, as the database keeps them. */
private class LayeredStore(settings: UserSettingsRepository) {
    val rows = MushafType.supported.associateWith { MutableStateFlow<Map<Int, Progress>>(emptyMap()) }
    val reviews = MushafType.supported.associateWith { MutableStateFlow<List<ReviewRecord>>(emptyList()) }
    private var nextId = 1
    val current: HifzRepository = View(settings.getUserSettings().map { it.mushafType })

    @OptIn(ExperimentalCoroutinesApi::class)
    private inner class View(private val layout: Flow<MushafType>) : HifzRepository {
        private suspend fun rows() = rows.getValue(layout.first())
        private suspend fun reviews() = reviews.getValue(layout.first())

        override fun inLayout(layout: MushafType): HifzRepository = View(flowOf(layout))
        override suspend fun saveLayoutChanges(changes: LayoutChanges) {
            rows().update { it + changes.progress.associateBy(Progress::unitId) }
            reviews().update { all ->
                all.map { r -> changes.correctedRatings[r.id]?.let { r.copy(quality = it) } ?: r } +
                    changes.newReviews.map { it.copy(id = nextId++) }
            }
        }
        override suspend fun saveFirstProgress(progress: List<Progress>) {
            rows.values.forEach { it.value = emptyMap() }
            rows().value = progress.associateBy(Progress::unitId)
        }
        override fun getAllProgress(): Flow<List<Progress>> =
            layout.flatMapLatest { rows.getValue(it) }.map { it.values.sortedBy(Progress::unitId) }
        override fun getProgress(unitId: Int): Flow<Progress?> = layout.flatMapLatest { rows.getValue(it) }.map { it[unitId] }
        override fun getAllReviewEvents(): Flow<List<ReviewRecord>> = layout.flatMapLatest { reviews.getValue(it) }
        override fun getReviewEvents(unitId: Int) = getAllReviewEvents().map { all -> all.filter { it.pageId == unitId } }
        override suspend fun getReviewEventsSnapshot(unitId: Int) = getReviewEvents(unitId).first()
        override suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult) =
            reviews().update { all -> all.map { if (it.id == eventId) it.copy(quality = result) else it } }
        override suspend fun updateProgress(progress: Progress) = rows().update { it + (progress.unitId to progress) }
        override suspend fun recordReview(
            unitId: Int, result: ReviewResult, date: LocalDate, reviewType: ReviewType, durationSeconds: Int, notes: String?
        ) = reviews().update { it + ReviewRecord(nextId, unitId, 1_000L + nextId++, result, reviewType, durationSeconds, notes) }
        override suspend fun recordReviews(reviews: List<PageReview>) = reviews.forEach {
            updateProgress(it.next)
            recordReview(it.next.unitId, it.result, it.date, it.type, it.durationSeconds, it.notes)
        }
        override fun getReviewCountForDate(date: LocalDate): Flow<Int> = flowOf(0)
        override suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>) {
            changed.forEach { updateProgress(it) }
            removed.forEach { deleteProgressAndHistory(it) }
        }
        override suspend fun deleteProgressAndHistory(unitId: Int) {
            rows().update { it - unitId }
            reviews().update { all -> all.filter { it.pageId != unitId } }
        }
    }
}
