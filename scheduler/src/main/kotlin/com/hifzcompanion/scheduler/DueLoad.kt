package com.hifzcompanion.scheduler

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import java.time.LocalDate

/**
 * How many long-term pages are already due on each upcoming day, and how many a day the scheduler
 * aims for. [HifzScheduler.scheduleNext] uses it to put a review on a day with room.
 */
class DueLoad(counts: Map<LocalDate, Int>, val dailyTarget: Int) {
    private val counts = HashMap(counts)

    fun on(date: LocalDate): Int = counts[date] ?: 0

    /** Records one more page due on [date], for callers placing several pages in a row. */
    fun add(date: LocalDate) {
        counts[date] = on(date) + 1
    }

    companion object {
        /** No knowledge of the load: every day has room, so reviews go as late as allowed. */
        val NONE = DueLoad(emptyMap(), Int.MAX_VALUE)

        /** Long-term load from [allProgress], leaving out [excludingUnitId] (the page being rescheduled). */
        fun from(allProgress: Collection<Progress>, dailyTarget: Int, excludingUnitId: Int? = null): DueLoad =
            DueLoad(
                allProgress
                    .filter {
                        it.active && it.dateMemorized != null &&
                            it.queueType == QueueType.LONG_TERM && it.unitId != excludingUnitId
                    }
                    .groupingBy { it.nextReviewDate }
                    .eachCount(),
                dailyTarget
            )

        /**
         * Load for rescheduling [unitId] after a review: the long-term target comes from the number
         * of memorized pages in [allProgress] and [config].
         */
        fun forReview(allProgress: Collection<Progress>, config: SchedulerConfig, unitId: Int): DueLoad {
            val memorized = allProgress.count { it.active && it.dateMemorized != null }
            return from(allProgress, SchedulerSizing.longTermTarget(memorized, config), unitId)
        }
    }
}
