package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.TodayPlan
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.SchedulerConfig
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import java.time.LocalDate

/**
 * Today's review pages are worked out once a day and then kept: a page leaves the list only when it
 * is reviewed. Pages reviewed that weren't on the list (an extra review, logged by hand) come on top
 * of the day's pages instead of pushing one of them to tomorrow.
 *
 * Without this the list was worked out again after every review, with every page reviewed today
 * counted against the daily goal and the daily maximum. Those two limits drop pages in different
 * orders (the goal keeps the pages closest to the end of their review cycle, the maximum cuts from
 * the end of the list), so logging pages that weren't on the list could take a page off the list and
 * later put it back.
 *
 * The plan is worked out again on a new day, or when the review cycle, daily goal, review order or
 * page layout changes. Pages memorized today that come due today are added to it, since they weren't
 * memorized when it was worked out.
 */
object TodayReview {
    /** The settings a plan depends on; a plan saved with other settings is worked out again. */
    fun settingsKey(config: SchedulerConfig, layout: MushafType): String {
        val scheduler = "${config.rotationDays}/${config.dailyGoal}/${config.reviewOrder}"
        // Without a name for Madinah, a plan saved before there were other layouts still counts.
        return if (layout.supportedType == MushafType.MADINAH) scheduler else "$scheduler/${layout.name}"
    }

    /**
     * @property newPlan the plan to save when [tasks] were worked out afresh; null when the saved
     * plan was used.
     */
    data class Tasks(val tasks: List<Progress>, val newPlan: TodayPlan?)

    /**
     * Today's review pages from [plan] when it was worked out today with [config], otherwise afresh,
     * capped by the daily maximum less the [reviewedToday] pages already reviewed today.
     */
    fun tasks(
        allProgress: List<Progress>,
        plan: TodayPlan?,
        today: LocalDate,
        config: SchedulerConfig,
        reviewedToday: Int,
        scheduler: HifzScheduler,
        layout: MushafType
    ): Tasks {
        val key = settingsKey(config, layout)
        if (plan != null && plan.date == today && plan.settingsKey == key) {
            return Tasks(remaining(plan, allProgress, today), newPlan = null)
        }
        val memorized = allProgress.count { it.active && it.dateMemorized != null }
        val allowance = (scheduler.maximumDailyTasks(memorized, config) - reviewedToday).coerceAtLeast(0)
        val tasks = scheduler.getDailyTasks(
            allProgress = allProgress,
            today = today,
            memorizedPagesCount = memorized,
            config = config
        ).take(allowance)
        return Tasks(tasks, TodayPlan(today, key, tasks.map { it.unitId }))
    }

    private fun remaining(plan: TodayPlan, allProgress: List<Progress>, today: LocalDate): List<Progress> {
        val byPage = allProgress.associateBy { it.unitId }
        val planned = plan.pageIds.toSet()
        val kept = plan.pageIds.mapNotNull { byPage[it] }.filter { it.isOpen(today) }
        val memorizedToday = allProgress
            .filter { it.unitId !in planned && it.dateMemorized == today && it.nextReviewDate <= today && it.isOpen(today) }
            .sortedBy { it.unitId }
        return kept + memorizedToday
    }

    private fun Progress.isOpen(today: LocalDate) = active && dateMemorized != null && lastReviewDate != today

    /**
     * For the test switch ([com.hifzcompanion.core.domain.repository.TestSwitches]): puts one
     * long-term page that isn't due yet at the top of the list, so a review session shows the
     * Extra label, unless the list already has one. It isn't saved in the day's plan.
     */
    fun withOneExtraPage(tasks: List<Progress>, allProgress: List<Progress>, today: LocalDate): List<Progress> {
        if (tasks.any { it.nextReviewDate > today }) return tasks
        val extra = allProgress
            .filter { it.active && it.dateMemorized != null && it.queueType == QueueType.LONG_TERM }
            .filter { it.lastReviewDate != today && it.nextReviewDate > today && tasks.none { t -> t.unitId == it.unitId } }
            // The lowest page, so it comes early when the session is sorted by page number.
            .minByOrNull { it.unitId } ?: return tasks
        return listOf(extra) + tasks
    }
}
