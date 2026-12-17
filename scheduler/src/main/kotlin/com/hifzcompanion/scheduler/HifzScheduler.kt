package com.hifzcompanion.scheduler

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min

class HifzScheduler {

    /**
     * Schedules the next review of [progress] after it was rated [result] on [today].
     *
     * Long-term pages rated Strong or Good, and pages graduating into long-term review, go on the
     * latest day in their window that still has room under the daily long-term target ([load]),
     * never later than [SchedulerConfig.rotationDays] after [today]. Without [load] every day has
     * room, so they go on the last day of the window.
     */
    fun scheduleNext(
        progress: Progress,
        result: ReviewResult,
        today: LocalDate,
        config: SchedulerConfig = SchedulerConfig(),
        load: DueLoad = DueLoad.NONE
    ): Progress {
        val scheduled = when (result) {
            ReviewResult.STRONG, ReviewResult.GOOD -> {
                val stepIncrement = if (result == ReviewResult.STRONG) 2 else 1
                val newStrength = (progress.strength + if (result == ReviewResult.STRONG) 10 else 4).coerceAtMost(100)
                val graduated = progress.copy(
                    queueType = QueueType.LONG_TERM,
                    stage = SchedulerStage.ROTATING,
                    currentStep = 0,
                    nextReviewDate = longTermDate(ReviewResult.STRONG, today, config, load),
                    lastReviewDate = today,
                    lastResult = result,
                    strength = newStrength,
                    consecutiveStrongReviews = 0
                )

                when (progress.queueType) {
                    QueueType.NEW -> {
                        val nextStep = progress.currentStep + stepIncrement
                        if (nextStep < config.newSchedule.size) {
                            progress.copy(
                                stage = SchedulerStage.STABILIZING,
                                currentStep = nextStep,
                                nextReviewDate = today.plusDays(config.newSchedule[nextStep].toLong()),
                                lastReviewDate = today,
                                lastResult = result,
                                strength = newStrength,
                                consecutiveStrongReviews = if (result == ReviewResult.STRONG) progress.consecutiveStrongReviews + 1 else 0
                            )
                        } else graduated
                    }
                    QueueType.RECOVERY_WEAK, QueueType.RECOVERY_FAILED -> {
                        val schedule = if (progress.queueType == QueueType.RECOVERY_WEAK) config.weakSchedule else config.failedSchedule
                        val strongCount = if (result == ReviewResult.STRONG) progress.consecutiveStrongReviews + 1 else 0
                        val nextStep = progress.currentStep + 1
                        if (strongCount < config.recoveryStrongReviewsRequired && nextStep < schedule.size) {
                            progress.copy(
                                stage = SchedulerStage.RECOVERY,
                                currentStep = nextStep,
                                nextReviewDate = today.plusDays(schedule[nextStep].toLong()),
                                lastReviewDate = today,
                                lastResult = result,
                                strength = newStrength,
                                consecutiveStrongReviews = strongCount
                            )
                        } else graduated
                    }
                    QueueType.LONG_TERM -> graduated.copy(
                        nextReviewDate = longTermDate(result, today, config, load)
                    )
                }
            }
            ReviewResult.WEAK -> {
                progress.copy(
                    queueType = QueueType.RECOVERY_WEAK,
                    stage = SchedulerStage.WEAK,
                    currentStep = 0,
                    nextReviewDate = today.plusDays(config.weakSchedule[0].toLong()),
                    lastReviewDate = today,
                    lastResult = result,
                    strength = (progress.strength - 15).coerceAtLeast(0),
                    consecutiveStrongReviews = 0
                )
            }
            ReviewResult.FAILED -> {
                progress.copy(
                    queueType = QueueType.RECOVERY_FAILED,
                    stage = SchedulerStage.RECOVERY,
                    currentStep = 0,
                    nextReviewDate = today.plusDays(config.failedSchedule[0].toLong()),
                    lastReviewDate = today,
                    lastResult = result,
                    strength = (progress.strength - 30).coerceAtLeast(0),
                    consecutiveStrongReviews = 0
                )
            }
        }

        // Reviewing a page ahead of time ("Extra") never pushes it out past the day it was due.
        val reviewedEarly = progress.queueType == QueueType.LONG_TERM &&
            progress.dateMemorized != null && progress.nextReviewDate > today
        return if (reviewedEarly && scheduled.nextReviewDate > progress.nextReviewDate) {
            scheduled.copy(nextReviewDate = progress.nextReviewDate)
        } else scheduled
    }

    /**
     * Days after a review that a long-term page may next come up. Strong: the second half of the
     * rotation. Good: slightly earlier.
     */
    fun longTermWindow(result: ReviewResult, rotationDays: Int): IntRange = when (result) {
        ReviewResult.GOOD -> {
            val first = max(1, Math.round(rotationDays * 0.35).toInt())
            val last = max(first, rotationDays - ceil(rotationDays / 4.0).toInt())
            first..last
        }
        else -> max(1, ceil(rotationDays / 2.0).toInt())..rotationDays
    }

    private fun longTermDate(result: ReviewResult, today: LocalDate, config: SchedulerConfig, load: DueLoad): LocalDate {
        val days = longTermWindow(result, config.rotationDays).map { today.plusDays(it.toLong()) }
        return days.lastOrNull { load.on(it) < load.dailyTarget }
            ?: days.reversed().minBy { load.on(it) }
    }

    /**
     * Today's review queue: recovery and new pages first, then due long-term pages up to the daily
     * long-term target (closest to their rotation deadline first; the rest wait for the next day,
     * except pages already at their deadline, which always come up), then, on light days,
     * long-term pages pulled forward up to the minimum ("Extra").
     */
    fun getDailyTasks(
        allProgress: List<Progress>,
        today: LocalDate,
        memorizedPagesCount: Int,
        config: SchedulerConfig = SchedulerConfig()
    ): List<Progress> {
        val memorized = allProgress.filter { it.active && it.dateMemorized != null }
        val dueTasks = memorized.filter { it.lastReviewDate != today && it.nextReviewDate <= today }

        val recovery = dueTasks.filter { it.queueType == QueueType.RECOVERY_WEAK || it.queueType == QueueType.RECOVERY_FAILED }
            .sortedBy { it.nextReviewDate }
        val newTasks = dueTasks.filter { it.queueType == QueueType.NEW }
            .sortedBy { it.nextReviewDate }

        val target = SchedulerSizing.longTermTarget(memorizedPagesCount, config)
        val longTermReviewedToday = memorized.count { it.lastReviewDate == today && it.wasLongTermReview() }
        val dueLongTerm = dueTasks.filter { it.queueType == QueueType.LONG_TERM }
        // Pages at their rotation deadline come up even past the target: the rotation is the
        // promise ("every page at least once every N days"), the target only spreads the rest.
        val atDeadline = dueLongTerm.count { it.rotationDeadline(config) <= today }
        val longTerm = dueLongTerm
            .sortedWith(compareBy<Progress> { it.rotationDeadline(config) }.thenBy { it.nextReviewDate }.thenBy { it.unitId })
            .take(max((target - longTermReviewedToday).coerceAtLeast(0), atDeadline))
            .inReviewOrder(config.reviewOrder)

        val maxCapacity = maximumDailyTasks(memorizedPagesCount, config)
        val scheduled = (recovery + newTasks + longTerm).distinctBy { it.unitId }.take(maxCapacity)

        // Minimum daily load: on light days, pull long-term pages forward so a routine is kept.
        // Pages reviewed today count toward the minimum, so the top-up doesn't refill after every
        // review. Pulled-forward pages keep their real nextReviewDate, so skipping them never makes
        // them overdue. Not while due long-term pages are being held back for tomorrow: pulling
        // other pages forward in their place would defeat the cap.
        if (dueLongTerm.size > longTerm.size) return scheduled
        val reviewedToday = memorized.count { it.lastReviewDate == today }
        val shortfall = min(
            SchedulerSizing.minimumPages(memorizedPagesCount, config) - reviewedToday - scheduled.size,
            maxCapacity - scheduled.size
        )
        if (shortfall <= 0) return scheduled

        val pullForward = memorized
            .filter { it.queueType == QueueType.LONG_TERM && it.lastReviewDate != today && it.nextReviewDate > today }
            .sortedWith(compareBy<Progress> { it.nextReviewDate }.thenBy { it.unitId })
            .take(shortfall)

        return scheduled + pullForward
    }

    /** Most reviews offered in a day, all queues together. */
    fun maximumDailyTasks(memorizedPages: Int, config: SchedulerConfig = SchedulerConfig()): Int =
        SchedulerSizing.dailyMaximum(memorizedPages, config)

    /** Long-term pages offered a day. */
    fun calculateLongTermPagesPerDay(memorizedPages: Int, config: SchedulerConfig = SchedulerConfig()): Int =
        SchedulerSizing.longTermTarget(memorizedPages, config)

    /**
     * First review dates for pages that have just been marked memorized (at onboarding or in the
     * memorization status screen), spread across the rotation instead of all due today. Pages are
     * placed in page order, filling each day up to the daily long-term target, so a day's pages
     * are mostly consecutive. [allProgress] is everything else already scheduled.
     */
    fun spreadFirstReviews(
        pageIds: Collection<Int>,
        allProgress: Collection<Progress>,
        today: LocalDate,
        config: SchedulerConfig = SchedulerConfig()
    ): Map<Int, LocalDate> {
        val pages = pageIds.distinct().sorted()
        if (pages.isEmpty()) return emptyMap()
        val pageSet = pages.toSet()
        val existing = allProgress.filter { it.unitId !in pageSet }
        val memorizedAfter = existing.count { it.active && it.dateMemorized != null } + pages.size
        val target = SchedulerSizing.longTermTarget(memorizedAfter, config)
        val load = DueLoad.from(existing, target)
        val days = (0 until config.rotationDays).map { today.plusDays(it.toLong()) }
        val result = LinkedHashMap<Int, LocalDate>()
        val remaining = ArrayDeque(pages)
        for (day in days) {
            while (remaining.isNotEmpty() && load.on(day) < target) {
                result[remaining.removeFirst()] = day
                load.add(day)
            }
        }
        // More pages than the rotation has room for: put each on the least busy day.
        while (remaining.isNotEmpty()) {
            val day = days.minBy { load.on(it) }
            result[remaining.removeFirst()] = day
            load.add(day)
        }
        return result
    }

    /**
     * Pages scheduled further out than the rotation allows (the old scheduler put Strong pages
     * `rotationDays * 2` days out), moved back inside it. Each goes on the latest day with room
     * before its rotation deadline; pages already past the deadline go on the least busy day in
     * the first half of the rotation, most overdue first. Returns only the pages that changed.
     */
    fun rebalanceBeyondRotation(
        allProgress: Collection<Progress>,
        today: LocalDate,
        config: SchedulerConfig = SchedulerConfig()
    ): List<Progress> {
        val memorized = allProgress.filter { it.active && it.dateMemorized != null }
        val target = SchedulerSizing.longTermTarget(memorized.size, config)
        fun Progress.deadline() = (lastReviewDate ?: dateMemorized!!).plusDays(config.rotationDays.toLong())
        val beyond = memorized
            .filter { it.queueType == QueueType.LONG_TERM && it.nextReviewDate > today && it.nextReviewDate > it.deadline() }
            .sortedWith(compareBy<Progress> { it.deadline() }.thenBy { it.unitId })
        if (beyond.isEmpty()) return emptyList()
        val beyondIds = beyond.map { it.unitId }.toSet()
        val load = DueLoad.from(memorized.filter { it.unitId !in beyondIds }, target)
        return beyond.map { page ->
            val deadline = page.deadline()
            val days = if (deadline >= today) {
                (0..ChronoUnit.DAYS.between(today, deadline)).map { today.plusDays(it) }
            } else {
                (0 until max(1, ceil(config.rotationDays / 2.0).toInt())).map { today.plusDays(it.toLong()) }
            }
            val date = if (deadline >= today) {
                days.lastOrNull { load.on(it) < target } ?: days.minBy { load.on(it) }
            } else days.minBy { load.on(it) }
            load.add(date)
            page.copy(nextReviewDate = date)
        }
    }

    /** The last day a long-term page can come up and still keep the rotation. */
    private fun Progress.rotationDeadline(config: SchedulerConfig): LocalDate =
        (lastReviewDate ?: dateMemorized!!).plusDays(config.rotationDays.toLong())

    /**
     * Whether a page reviewed today was a long-term review. A long-term page rated Weak or Failed
     * moves to a recovery queue at step 0, so those count too (as does a recovery page that was
     * rated Weak or Failed again, which is rare enough not to matter).
     */
    private fun Progress.wasLongTermReview() = queueType == QueueType.LONG_TERM ||
        ((queueType == QueueType.RECOVERY_WEAK || queueType == QueueType.RECOVERY_FAILED) &&
            currentStep == 0 && (lastResult == ReviewResult.WEAK || lastResult == ReviewResult.FAILED))

    private fun List<Progress>.inReviewOrder(order: SchedulerReviewOrder) = when (order) {
        SchedulerReviewOrder.OLDEST_FIRST -> sortedWith(compareBy<Progress> { it.dateMemorized }.thenBy { it.nextReviewDate })
        SchedulerReviewOrder.NEWEST_FIRST -> sortedWith(compareByDescending<Progress> { it.dateMemorized }.thenBy { it.nextReviewDate })
        SchedulerReviewOrder.PAGE_ORDER -> sortedBy { it.unitId }
    }
}
