package com.hifzcompanion.core.data.dao

import androidx.room.Dao
import androidx.room.Insert
import androidx.room.OnConflictStrategy
import androidx.room.Query
import androidx.room.Update
import com.hifzcompanion.core.data.entities.QuranPageEntity
import com.hifzcompanion.core.data.entities.ReviewEventEntity
import com.hifzcompanion.core.data.entities.SchedulerStateEntity
import com.hifzcompanion.core.data.entities.UserPageEntity
import com.hifzcompanion.core.data.entities.UserSettingsEntity
import com.hifzcompanion.core.data.entities.WeeklySummaryEntity
import kotlinx.coroutines.flow.Flow

data class ReviewCorrection(val eventId: Int, val result: String, val difficulty: Int)

@Dao
interface HifzDao {
    @Query("SELECT * FROM quran_pages")
    fun getAllQuranPages(): Flow<List<QuranPageEntity>>

    @Query("SELECT * FROM user_pages WHERE pageId BETWEEN :first AND :last")
    fun getUserPages(first: Int, last: Int): Flow<List<UserPageEntity>>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserPage(userPage: UserPageEntity)

    @Update
    suspend fun updateUserPage(userPage: UserPageEntity)

    @Insert
    suspend fun insertReviewEvent(event: ReviewEventEntity)

    @Query("SELECT * FROM review_events WHERE pageId = :pageId")
    fun getReviewEventsForPage(pageId: Int): Flow<List<ReviewEventEntity>>

    @Query("SELECT * FROM review_events WHERE pageId = :pageId ORDER BY timestamp, id")
    suspend fun getReviewEventsForPageSnapshot(pageId: Int): List<ReviewEventEntity>

    @Query("UPDATE review_events SET result = :result, difficulty = :difficulty WHERE id = :eventId")
    suspend fun updateReviewEventQuality(eventId: Int, result: String, difficulty: Int)

    @Query("SELECT * FROM review_events WHERE pageId BETWEEN :first AND :last ORDER BY timestamp DESC, id DESC")
    fun getReviewEvents(first: Int, last: Int): Flow<List<ReviewEventEntity>>

    @Query("SELECT * FROM user_pages WHERE pageId = :pageId LIMIT 1")
    fun getUserPage(pageId: Int): Flow<UserPageEntity?>

    @Query("SELECT * FROM quran_pages")
    suspend fun getAllQuranPagesSnapshot(): List<QuranPageEntity>

    @Query("SELECT * FROM user_pages")
    suspend fun getAllUserPagesSnapshot(): List<UserPageEntity>

    @Query("SELECT * FROM review_events")
    suspend fun getAllReviewEventsSnapshot(): List<ReviewEventEntity>

    @Query("SELECT * FROM scheduler_state")
    suspend fun getAllSchedulerStateSnapshot(): List<SchedulerStateEntity>

    @Query("SELECT * FROM user_settings")
    suspend fun getAllUserSettingsSnapshot(): List<UserSettingsEntity>

    @Query("DELETE FROM user_pages")
    suspend fun deleteAllUserPages()

    @Query("DELETE FROM review_events")
    suspend fun deleteAllReviewEvents()

    @Query("DELETE FROM scheduler_state")
    suspend fun deleteAllSchedulerState()

    @Query("DELETE FROM user_settings")
    suspend fun deleteAllUserSettings()

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun upsertWeeklySummary(summary: WeeklySummaryEntity)

    @Query("SELECT * FROM weekly_summary ORDER BY weekEnd DESC LIMIT 1")
    fun getLatestWeeklySummary(): Flow<WeeklySummaryEntity?>

    @Query("SELECT * FROM weekly_summary WHERE weekEnd < :epochDay ORDER BY weekEnd DESC LIMIT 1")
    suspend fun getLatestWeeklySummaryEndingBefore(epochDay: Long): WeeklySummaryEntity?

    @Query("DELETE FROM weekly_summary")
    suspend fun deleteAllWeeklySummaries()

    @Query("SELECT * FROM weekly_summary")
    suspend fun getAllWeeklySummariesSnapshot(): List<WeeklySummaryEntity>

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertWeeklySummaries(summaries: List<WeeklySummaryEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserPages(pages: List<UserPageEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertReviewEvents(events: List<ReviewEventEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertSchedulerStates(states: List<SchedulerStateEntity>)

    @Insert(onConflict = OnConflictStrategy.REPLACE)
    suspend fun insertUserSettings(settings: List<UserSettingsEntity>)

    @androidx.room.Transaction
    suspend fun replaceBackupData(
        pages: List<UserPageEntity>,
        events: List<ReviewEventEntity>,
        states: List<SchedulerStateEntity>,
        settings: List<UserSettingsEntity>,
        summaries: List<WeeklySummaryEntity>
    ) {
        deleteAllUserPages()
        deleteAllReviewEvents()
        deleteAllSchedulerState()
        deleteAllUserSettings()
        deleteAllWeeklySummaries()
        insertUserPages(pages)
        insertReviewEvents(events)
        insertSchedulerStates(states)
        insertUserSettings(settings)
        insertWeeklySummaries(summaries)
    }

    /** The pages chosen at setup as the only ones, all or none. */
    @androidx.room.Transaction
    suspend fun replaceUserPages(pages: List<UserPageEntity>) {
        deleteAllUserPages()
        insertUserPages(pages)
    }

    /** Changed pages, and removed ones deleted with their reviews, all or none. */
    @androidx.room.Transaction
    suspend fun saveMemorization(changed: List<UserPageEntity>, removed: List<Int>) {
        insertUserPages(changed)
        removed.forEach { deleteProgressAndHistory(it) }
    }

    /** Reviews with the schedules they lead to, all or none. */
    @androidx.room.Transaction
    suspend fun insertReviews(pages: List<UserPageEntity>, events: List<ReviewEventEntity>) {
        insertUserPages(pages)
        insertReviewEvents(events)
    }

    @Query(
        "SELECT COUNT(DISTINCT pageId) FROM review_events " +
            "WHERE timestamp >= :start AND timestamp < :end AND pageId BETWEEN :firstPage AND :lastPage"
    )
    fun getReviewCountBetween(start: Long, end: Long, firstPage: Int, lastPage: Int): Flow<Int>

    /** What a switch to another page layout changes in that layout's records, all or none. */
    @androidx.room.Transaction
    suspend fun saveLayoutChanges(pages: List<UserPageEntity>, events: List<ReviewEventEntity>, corrected: List<ReviewCorrection>) {
        insertUserPages(pages)
        insertReviewEvents(events)
        corrected.forEach { updateReviewEventQuality(it.eventId, it.result, it.difficulty) }
    }

    @Query("DELETE FROM review_events WHERE pageId = :pageId")
    suspend fun deleteReviewEventsForPage(pageId: Int)

    @Query("DELETE FROM user_pages WHERE pageId = :pageId")
    suspend fun deleteUserPage(pageId: Int)

    @androidx.room.Transaction
    suspend fun deleteProgressAndHistory(pageId: Int) {
        deleteReviewEventsForPage(pageId)
        deleteUserPage(pageId)
    }
}
