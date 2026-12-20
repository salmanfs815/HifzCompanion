package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.TodayPlan
import com.hifzcompanion.core.domain.repository.TodayPlanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow

/** Today's plan kept in memory, for tests. */
internal class MemoryTodayPlans(initial: TodayPlan? = null) : TodayPlanRepository {
    val saved = MutableStateFlow(initial)
    override fun plan(): Flow<TodayPlan?> = saved
    override suspend fun save(plan: TodayPlan) { saved.value = plan }
}
