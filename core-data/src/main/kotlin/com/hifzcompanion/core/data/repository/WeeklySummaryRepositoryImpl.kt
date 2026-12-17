package com.hifzcompanion.core.data.repository

import com.hifzcompanion.core.data.dao.HifzDao
import com.hifzcompanion.core.data.entities.WeeklySummaryEntity
import com.hifzcompanion.core.domain.models.WeeklySummary
import com.hifzcompanion.core.domain.repository.WeeklySummaryRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

class WeeklySummaryRepositoryImpl @Inject constructor(private val dao: HifzDao) : WeeklySummaryRepository {
    override suspend fun save(summary: WeeklySummary) = dao.upsertWeeklySummary(WeeklySummaryEntity.from(summary))

    override fun latest(): Flow<WeeklySummary?> = dao.getLatestWeeklySummary().map { it?.toDomain() }

    override suspend fun latestEndingBefore(date: LocalDate): WeeklySummary? =
        dao.getLatestWeeklySummaryEndingBefore(date.toEpochDay())?.toDomain()
}
