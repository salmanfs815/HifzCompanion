package com.hifzcompanion.core.domain.models

import java.time.LocalDate

/**
 * Today's review pages as first worked out on [date], in the scheduler's order. They stay on the
 * list until each one is reviewed (see [com.hifzcompanion.core.domain.usecase.TodayReview]).
 * [settingsKey] records the scheduler settings they were worked out with.
 */
data class TodayPlan(
    val date: LocalDate,
    val settingsKey: String,
    val pageIds: List<Int>
)
