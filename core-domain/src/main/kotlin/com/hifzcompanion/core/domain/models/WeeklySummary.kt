package com.hifzcompanion.core.domain.models

import java.time.LocalDate
import kotlin.math.roundToInt

/** One week's revision, saved when the weekly summary goes out so later weeks can compare. */
data class WeeklySummary(
    val weekStart: LocalDate,
    /** The weekly summary day; the week is the 7 days ending on it. */
    val weekEnd: LocalDate,
    val healthScore: Int,
    val pagesReviewed: Int,
    val strong: Int,
    val good: Int,
    val weak: Int,
    val failed: Int,
    val newlyMemorized: Int,
    /** Days of the week with no reviews, not counting the summary day itself while it isn't over. */
    val daysWithoutReviews: Int
) {
    val strongPercent: Int get() = percent(strong)
    val weakPercent: Int get() = percent(weak)
    val failedPercent: Int get() = percent(failed)

    private fun percent(count: Int) = if (pagesReviewed == 0) 0 else (count * 100.0 / pagesReviewed).roundToInt()
}
