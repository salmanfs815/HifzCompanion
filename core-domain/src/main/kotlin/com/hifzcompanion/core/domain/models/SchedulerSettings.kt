package com.hifzcompanion.core.domain.models

import com.hifzcompanion.scheduler.SchedulerConfig
import com.hifzcompanion.scheduler.SchedulerReviewOrder

/**
 * The step lists for new, weak and failed pages, and the Strong reviews needed to leave recovery,
 * are no longer settings: the scheduler always uses the standard ones
 * ([com.hifzcompanion.scheduler.Intervals], two Strong reviews). Values saved by earlier versions are
 * ignored, and backups that contain them still restore.
 */
fun UserSettings.toSchedulerConfig() = SchedulerConfig(
    rotationDays = rotationDays.coerceAtLeast(1),
    dailyGoal = dailyGoal.coerceAtLeast(0),
    reviewOrder = SchedulerReviewOrder.valueOf(reviewOrder.name),
    juzPages = pageLayout.juzPages
)
