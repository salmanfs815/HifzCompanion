package com.hifzcompanion.core.data.repository

import com.hifzcompanion.core.data.dao.HifzDao
import com.hifzcompanion.core.data.dao.ReviewCorrection
import com.hifzcompanion.core.data.entities.ReviewEventEntity
import com.hifzcompanion.core.data.entities.StoredPages
import com.hifzcompanion.core.data.entities.UserPageEntity
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.LayoutChanges
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

@OptIn(ExperimentalCoroutinesApi::class)
class HifzRepositoryImpl private constructor(
    private val hifzDao: HifzDao,
    /** The pages this repository is about: those of the layout in the settings, or of one layout. */
    private val storedPages: Flow<StoredPages>
) : HifzRepository {

    @Inject
    constructor(hifzDao: HifzDao, settingsRepository: UserSettingsRepository) : this(
        hifzDao,
        settingsRepository.getUserSettings().map { StoredPages.of(it.mushafType) }.distinctUntilChanged()
    )

    override fun inLayout(layout: MushafType): HifzRepository = HifzRepositoryImpl(hifzDao, flowOf(StoredPages.of(layout)))

    override fun getAllProgress(): Flow<List<Progress>> = storedPages.flatMapLatest { stored ->
        hifzDao.getUserPages(stored.first, stored.last).map { entities -> entities.map { it.toDomain(stored) } }
    }

    override fun getProgress(unitId: Int): Flow<Progress?> = storedPages.flatMapLatest { stored ->
        hifzDao.getUserPage(stored.id(unitId)).map { it?.toDomain(stored) }
    }

    override fun getAllReviewEvents(): Flow<List<ReviewRecord>> = storedPages.flatMapLatest { stored ->
        hifzDao.getReviewEvents(stored.first, stored.last).map { events -> events.map { it.toDomain(stored) } }
    }

    override fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>> = storedPages.flatMapLatest { stored ->
        hifzDao.getReviewEventsForPage(stored.id(unitId)).map { events -> events.map { it.toDomain(stored) } }
    }

    override suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord> {
        val stored = storedPages.first()
        return hifzDao.getReviewEventsForPageSnapshot(stored.id(unitId)).map { it.toDomain(stored) }
    }

    override suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult) {
        hifzDao.updateReviewEventQuality(eventId, result.name, result.difficulty())
    }

    override suspend fun updateProgress(progress: Progress) {
        hifzDao.insertUserPage(progress.toEntity(storedPages.first()))
    }

    override suspend fun saveFirstProgress(progress: List<Progress>) {
        val stored = storedPages.first()
        hifzDao.replaceUserPages(progress.map { it.toEntity(stored) })
    }

    override suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>) {
        val stored = storedPages.first()
        hifzDao.saveMemorization(changed.map { it.toEntity(stored) }, removed.map(stored::id))
    }

    override suspend fun recordReview(
        unitId: Int,
        result: ReviewResult,
        date: LocalDate,
        reviewType: ReviewType,
        durationSeconds: Int,
        notes: String?
    ) {
        hifzDao.insertReviewEvent(reviewEvent(storedPages.first().id(unitId), result, date, reviewType, durationSeconds, notes))
    }

    override suspend fun recordReviews(reviews: List<PageReview>) {
        val stored = storedPages.first()
        hifzDao.insertReviews(
            pages = reviews.map { it.next.toEntity(stored) },
            events = reviews.map { reviewEvent(stored.id(it.next.unitId), it.result, it.date, it.type, it.durationSeconds, it.notes) }
        )
    }

    override suspend fun saveLayoutChanges(changes: LayoutChanges) {
        val stored = storedPages.first()
        hifzDao.saveLayoutChanges(
            pages = changes.progress.map { it.toEntity(stored) },
            events = changes.newReviews.map {
                ReviewEventEntity(
                    pageId = stored.id(it.pageId),
                    timestamp = it.timestamp,
                    result = it.quality.name,
                    difficulty = it.quality.difficulty(),
                    reviewType = it.reviewType.name,
                    durationSeconds = it.durationSeconds,
                    notes = it.notes
                )
            },
            corrected = changes.correctedRatings.map { (id, result) -> ReviewCorrection(id, result.name, result.difficulty()) }
        )
    }

    private fun reviewEvent(
        storedId: Int,
        result: ReviewResult,
        date: LocalDate,
        reviewType: ReviewType,
        durationSeconds: Int,
        notes: String?
    ): ReviewEventEntity {
        val timestamp = if (date == LocalDate.now()) {
            System.currentTimeMillis()
        } else {
            date.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli()
        }
        return ReviewEventEntity(
            pageId = storedId,
            timestamp = timestamp,
            result = result.name,
            difficulty = result.difficulty(),
            reviewType = reviewType.name,
            durationSeconds = durationSeconds,
            notes = notes
        )
    }

    override fun getReviewCountForDate(date: LocalDate): Flow<Int> {
        val zone = ZoneId.systemDefault()
        return storedPages.flatMapLatest { stored ->
            hifzDao.getReviewCountBetween(
                date.atStartOfDay(zone).toInstant().toEpochMilli(),
                date.plusDays(1).atStartOfDay(zone).toInstant().toEpochMilli(),
                stored.first,
                stored.last
            )
        }
    }

    override suspend fun deleteProgressAndHistory(unitId: Int) {
        hifzDao.deleteProgressAndHistory(storedPages.first().id(unitId))
    }

    private fun UserPageEntity.toDomain(stored: StoredPages): Progress {
        return Progress(
            unitId = stored.page(pageId),
            queueType = QueueType.valueOf(queueType),
            stage = runCatching { SchedulerStage.valueOf(stage) }.getOrDefault(SchedulerStage.NEW),
            currentStep = currentStep,
            nextReviewDate = Instant.ofEpochMilli(nextReviewDate).atZone(ZoneId.systemDefault()).toLocalDate(),
            lastReviewDate = lastReviewDate?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() },
            lastResult = lastResult?.let { ReviewResult.valueOf(it) },
            dateMemorized = dateMemorized?.let { Instant.ofEpochMilli(it).atZone(ZoneId.systemDefault()).toLocalDate() },
            strength = strength,
            consecutiveStrongReviews = consecutiveStrongReviews,
            active = active,
            notes = notes
        )
    }

    private fun Progress.toEntity(stored: StoredPages): UserPageEntity {
        return UserPageEntity(
            pageId = stored.id(unitId),
            strength = strength,
            queueType = queueType.name,
            currentStep = currentStep,
            nextReviewDate = nextReviewDate.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli(),
            lastReviewDate = lastReviewDate?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
            lastResult = lastResult?.name,
            stage = stage.name,
            dateMemorized = dateMemorized?.atStartOfDay(ZoneId.systemDefault())?.toInstant()?.toEpochMilli(),
            consecutiveStrongReviews = consecutiveStrongReviews,
            active = active,
            notes = notes
        )
    }

    private fun ReviewEventEntity.toDomain(stored: StoredPages) = ReviewRecord(
        id = id,
        pageId = stored.page(pageId),
        timestamp = timestamp,
        quality = ReviewResult.valueOf(result),
        reviewType = runCatching { ReviewType.valueOf(reviewType) }.getOrDefault(ReviewType.SCHEDULED),
        durationSeconds = durationSeconds,
        notes = notes
    )

    private fun ReviewResult.difficulty() = when (this) {
        ReviewResult.STRONG -> 0
        ReviewResult.GOOD -> 1
        ReviewResult.WEAK -> 2
        ReviewResult.FAILED -> 3
    }
}
