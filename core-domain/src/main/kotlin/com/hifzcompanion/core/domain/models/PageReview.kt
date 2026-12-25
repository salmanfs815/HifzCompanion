package com.hifzcompanion.core.domain.models

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.ReviewResult
import java.time.LocalDate

/** A review of one page and the schedule it leads to ([next]), saved together. */
data class PageReview(
    val next: Progress,
    val result: ReviewResult,
    val date: LocalDate,
    val type: ReviewType,
    val durationSeconds: Int = 0,
    val notes: String? = null
)
