package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.LayoutChanges
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

/** Rating a whole short surah from one of its pages in a review session. */
class WholeSurahTest {
    private val today = LocalDate.now()

    private fun longTerm(page: Int, next: Long = 0, last: Long = -10) = Progress(
        page, QueueType.LONG_TERM, 0, today.plusDays(next), today.plusDays(last), ReviewResult.GOOD,
        SchedulerStage.ROTATING, dateMemorized = today.minusYears(1)
    )

    private fun memorized(pages: Iterable<Int>) = pages.associateWith { longTerm(it) }

    private fun offer(page: Int, progress: Map<Int, Progress> = memorized(1..604)) = WholeSurah.forPage(page, progress, today, PageLayouts.madinah)

    @Test
    fun offersTheRestOfAShortSurahFromAnyOfItsPages() {
        // Al-Qiyamah, the page in the request.
        for (page in 577..578) {
            val offer = offer(page)!!
            assertEquals("Al-Qiyamah", offer.surah.name)
            assertEquals(listOf(577, 578), offer.pages)
            assertEquals(emptyList<Int>(), offer.reviewedToday)
        }
        assertEquals((507..510).toList(), offer(509)!!.pages) // Muhammad, 4 pages
    }

    @Test
    fun notOfferedForLongerSurahsOrSurahsOnOnePage() {
        assertNull(offer(503)) // Al-Ahqaf, 5 pages
        assertNull(offer(20)) // Al-Baqarah
        assertNull(offer(582)) // An-Naba
        assertNull(offer(604)) // three surahs on the page
    }

    /** So one rating is always for one surah and never touches a neighbour's ayahs. */
    @Test
    fun noOfferedPageBelongsToAnotherSurahToo() {
        val offered = (1..604).mapNotNull { offer(it) }.distinctBy { it.surah.number }
        assertEquals(32, offered.size)
        for (offer in offered) for (page in offer.pages) {
            assertEquals(listOf(offer.surah), PageLayouts.madinah.referenceForPage(page).surahs)
        }
    }

    @Test
    fun notOfferedUntilTheWholeSurahIsMemorized() {
        assertNull(offer(577, memorized(listOf(577))))
        assertNull(offer(577, memorized(577..578) + (578 to longTerm(578).copy(active = false))))
        assertNull(offer(577, memorized(577..578) + (578 to longTerm(578).copy(dateMemorized = null))))
    }

    @Test
    fun pagesAlreadyReviewedTodayKeepTheirRating() {
        val some = memorized(564..566) + (565 to longTerm(565, next = 3, last = 0))
        assertEquals(listOf(564, 566), offer(566, some)!!.pages)
        assertEquals(listOf(565), offer(566, some)!!.reviewedToday)
        // Nothing left to add to rating the page itself.
        assertNull(offer(577, memorized(577..578) + (578 to longTerm(578, next = 3, last = 0))))
        // The page on screen is always rated.
        assertEquals(listOf(577, 578), offer(577, memorized(577..578) + (577 to longTerm(577, last = 0)))!!.pages)
    }

    @Test
    fun surahPagesStillToComeMoveUpBehindThePageRated() {
        val tasks = listOf(10, 578, 20, 577, 30).map { longTerm(it) }
        assertEquals(listOf(10, 578, 577, 20, 30), tasks.withReviewedTogether(1, listOf(577, 578)).map { it.unitId })
        // A page of the surah that isn't on the list adds nothing to it.
        val without577 = listOf(10, 578, 20).map { longTerm(it) }
        assertEquals(without577, without577.withReviewedTogether(1, listOf(577, 578)))
        assertEquals(tasks, tasks.withReviewedTogether(1, listOf(578)))
    }

    @Test
    fun everyPageGetsTheRatingInOneSave() = runTest {
        val pages = listOf(
            longTerm(564, next = 5), // not on today's list
            longTerm(565),
            Progress(566, QueueType.NEW, 5, today, today.minusDays(1), ReviewResult.GOOD, SchedulerStage.STABILIZING, today.minusDays(20))
        )
        val repository = SavingRepository(pages)
        record(repository)(listed = listOf(pages[1], pages[2]), result = ReviewResult.STRONG, extra = listOf(pages[0]))

        val saved = repository.saves.single().associateBy { it.next.unitId }
        assertEquals(setOf(564, 565, 566), saved.keys)
        assertTrue(saved.values.all { it.result == ReviewResult.STRONG && it.date == today && it.next.lastReviewDate == today })
        assertEquals(ReviewType.MANUAL, saved.getValue(564).type)
        assertEquals(ReviewType.SCHEDULED, saved.getValue(565).type)
        assertEquals(ReviewType.NEW, saved.getValue(566).type)
        // Reviewed early, so no later than it was already due, as for any extra review.
        assertEquals(today.plusDays(5), saved.getValue(564).next.nextReviewDate)
    }

    @Test
    fun aFailedExtraPageDoesNotComeBackTheSameDay() = runTest {
        val pages = listOf(longTerm(577, next = 5), longTerm(578))
        val repository = SavingRepository(pages)
        record(repository)(listed = listOf(pages[1]), result = ReviewResult.FAILED, extra = listOf(pages[0]))

        val saved = repository.saves.single().associateBy { it.next.unitId }
        assertEquals(today.plusDays(1), saved.getValue(577).next.nextReviewDate)
        assertTrue(saved.values.all { it.next.queueType == QueueType.RECOVERY_FAILED })
    }

    /** With room for one page a day, the second page sees the first one's new date and takes another day. */
    @Test
    fun pagesRatedTogetherDoNotOverfillADay() = runTest {
        val pages = listOf(longTerm(577), longTerm(578))
        val repository = SavingRepository(pages)
        record(repository)(listed = pages, result = ReviewResult.STRONG)
        assertEquals(2, repository.saves.single().map { it.next.nextReviewDate }.distinct().size)
    }

    private fun record(repository: HifzRepository) = RecordReviewUseCase(repository, HifzScheduler(), object : UserSettingsRepository {
        override fun getUserSettings(): Flow<UserSettings> = flowOf(UserSettings(rotationDays = 14, dailyGoal = 1))
        override suspend fun updateUserSettings(settings: UserSettings) = Unit
    })
}

/** Keeps each save, and refuses to save pages one at a time. */
private class SavingRepository(initial: List<Progress>) : HifzRepository {
    override fun inLayout(layout: MushafType): HifzRepository = this
    override suspend fun saveLayoutChanges(changes: LayoutChanges) = Unit
    override suspend fun saveFirstProgress(progress: List<Progress>) = error("saved outside recordReviews")
    private val progress = MutableStateFlow(initial)
    val saves = mutableListOf<List<PageReview>>()

    override fun getAllProgress(): Flow<List<Progress>> = progress
    override fun getProgress(unitId: Int): Flow<Progress?> = progress.map { all -> all.find { it.unitId == unitId } }
    override fun getAllReviewEvents(): Flow<List<ReviewRecord>> = flowOf(emptyList())
    override fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>> = flowOf(emptyList())
    override suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord> = emptyList()
    override suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult) = Unit
    override suspend fun updateProgress(progress: Progress) = error("saved outside recordReviews")
    override suspend fun recordReview(
        unitId: Int, result: ReviewResult, date: LocalDate, reviewType: ReviewType, durationSeconds: Int, notes: String?
    ) = error("saved outside recordReviews")
    override suspend fun recordReviews(reviews: List<PageReview>) { saves += reviews }
    override fun getReviewCountForDate(date: LocalDate): Flow<Int> = flowOf(0)
    override suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>) = error("saved outside recordReviews")
    override suspend fun deleteProgressAndHistory(unitId: Int) = Unit
}
