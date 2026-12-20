package com.hifzcompanion.core.domain.repository

import com.hifzcompanion.core.domain.models.TodayPlan
import kotlinx.coroutines.flow.Flow

/** Keeps today's review pages, so they survive the app being closed during the day. */
interface TodayPlanRepository {
    /** The saved plan, or null if none has been saved. It may be from an earlier day. */
    fun plan(): Flow<TodayPlan?>
    suspend fun save(plan: TodayPlan)
}
