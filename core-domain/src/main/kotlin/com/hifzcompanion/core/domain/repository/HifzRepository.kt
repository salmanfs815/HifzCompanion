package com.hifzcompanion.core.domain.repository

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.quran.LayoutChanges
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

/** Tracked pages and their reviews, for the page layout in the settings. */
interface HifzRepository {
    /** The same for the pages of [layout], whatever the settings say. */
    fun inLayout(layout: MushafType): HifzRepository
    fun getAllProgress(): Flow<List<Progress>>
    fun getProgress(unitId: Int): Flow<Progress?>
    fun getAllReviewEvents(): Flow<List<ReviewRecord>>
    fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>>
    suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord>
    suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult)
    suspend fun updateProgress(progress: Progress)

    /**
     * Saves the pages chosen at setup, in place of any left by a setup that was interrupted, in every
     * layout: all of them, or none if saving fails.
     */
    suspend fun saveFirstProgress(progress: List<Progress>)

    /** Saves [changed] and deletes the pages in [removed] with their reviews: all of it, or nothing if saving fails. */
    suspend fun saveMemorization(changed: List<Progress>, removed: List<Int>)
    suspend fun recordReview(
        unitId: Int,
        result: ReviewResult,
        date: LocalDate,
        reviewType: ReviewType,
        durationSeconds: Int = 0,
        notes: String? = null
    )

    /** Saves each review and the page's new schedule: all of them, or none if saving fails. */
    suspend fun recordReviews(reviews: List<PageReview>)

    /** Saves what a switch to this layout changes: all of it, or nothing if saving fails. */
    suspend fun saveLayoutChanges(changes: LayoutChanges)

    fun getReviewCountForDate(date: LocalDate): Flow<Int>
    suspend fun deleteProgressAndHistory(unitId: Int)
}
