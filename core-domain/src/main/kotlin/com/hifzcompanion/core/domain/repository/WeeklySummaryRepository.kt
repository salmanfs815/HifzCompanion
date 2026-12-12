package com.hifzcompanion.core.domain.repository

import com.hifzcompanion.core.domain.models.WeeklySummary
import kotlinx.coroutines.flow.Flow
import java.time.LocalDate

interface WeeklySummaryRepository {
    /** Saves the week, replacing a saved week with the same end date. */
    suspend fun save(summary: WeeklySummary)
    fun latest(): Flow<WeeklySummary?>
    /** The most recent saved week that ended before [date]. */
    suspend fun latestEndingBefore(date: LocalDate): WeeklySummary?
}
