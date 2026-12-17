package com.hifzcompanion.core.domain.models

import java.time.LocalDate

/** One week's revision, saved on the weekly summary day so later weeks can compare health scores. */
data class WeeklySummary(
    val weekStart: LocalDate,
    /** The weekly summary day; the week is the 7 days ending on it. */
    val weekEnd: LocalDate,
    val healthScore: Int,
    /** Different pages reviewed; a page reviewed twice counts once. */
    val pagesReviewed: Int,
    /**
     * Shares of [pagesReviewed], as whole percentages. Each page counts once, split across its
     * ratings that week: a page rated Failed, Good, Good, Strong is a quarter Failed, half Good and
     * a quarter Strong. So a page reviewed four times weighs no more than one reviewed once.
     */
    val strong: Int,
    val good: Int,
    val weak: Int,
    val failed: Int,
    val newlyMemorized: Int,
    /** Days of the week with no reviews, not counting the summary day itself while it isn't over. */
    val daysWithoutReviews: Int
)
