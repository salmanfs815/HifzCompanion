package com.hifzcompanion.core.domain.repository

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.core.domain.models.PageReview
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface HifzRepository {
    fun getAllProgress(): Flow<List<Progress>>
    fun getProgress(unitId: Int): Flow<Progress?>
    fun getAllReviewEvents(): Flow<List<ReviewRecord>>
    fun getReviewEvents(unitId: Int): Flow<List<ReviewRecord>>
    suspend fun getReviewEventsSnapshot(unitId: Int): List<ReviewRecord>
    suspend fun updateReviewEventQuality(eventId: Int, result: ReviewResult)
    suspend fun updateProgress(progress: Progress)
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

    fun getReviewCountForDate(date: LocalDate): Flow<Int>
    suspend fun deleteProgressAndHistory(unitId: Int)
}
