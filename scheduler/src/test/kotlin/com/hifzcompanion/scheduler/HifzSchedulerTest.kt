package com.hifzcompanion.scheduler

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class HifzSchedulerTest {

    private val scheduler = HifzScheduler()
    private val today = LocalDate.now()

    @Test
    fun `scheduleNext should move NEW to next step on GOOD`() {
        val progress = Progress(
            unitId = 1,
            queueType = QueueType.NEW,
            currentStep = 0,
            nextReviewDate = today,
            lastReviewDate = null,
            lastResult = null
        )

        val next = scheduler.scheduleNext(progress, ReviewResult.GOOD, today)

        assertEquals(1, next.currentStep)
        assertEquals(today.plusDays(1), next.nextReviewDate)
        assertEquals(QueueType.NEW, next.queueType)
    }

    @Test
    fun `scheduleNext should skip a step on STRONG`() {
        val progress = Progress(
            unitId = 1,
            queueType = QueueType.NEW,
            currentStep = 0,
            nextReviewDate = today,
            lastReviewDate = null,
            lastResult = null
        )

        val next = scheduler.scheduleNext(progress, ReviewResult.STRONG, today)

        assertEquals(2, next.currentStep)
        // Interval list: 0, 1, 2, 3...
        // Step 2 is 2 days.
        assertEquals(today.plusDays(2), next.nextReviewDate)
        assertEquals(QueueType.NEW, next.queueType)
    }

    @Test
    fun `scheduleNext should move to LONG_TERM when NEW intervals completed`() {
        val progress = Progress(
            unitId = 1,
            queueType = QueueType.NEW,
            currentStep = Intervals.NEW_MEMORIZATION.size - 1,
            nextReviewDate = today,
            lastReviewDate = null,
            lastResult = null
        )

        val next = scheduler.scheduleNext(progress, ReviewResult.GOOD, today)

        assertEquals(QueueType.LONG_TERM, next.queueType)
        assertEquals(0, next.currentStep)
    }

    @Test
    fun `scheduleNext should enter failed recovery on FAILED`() {
        val progress = Progress(
            unitId = 1,
            queueType = QueueType.NEW,
            currentStep = 5,
            nextReviewDate = today,
            lastReviewDate = null,
            lastResult = null
        )

        val next = scheduler.scheduleNext(progress, ReviewResult.FAILED, today)

        assertEquals(QueueType.RECOVERY_FAILED, next.queueType)
        assertEquals(SchedulerStage.RECOVERY, next.stage)
        assertEquals(0, next.currentStep)
        assertEquals(today.plusDays(0), next.nextReviewDate)
    }

    @Test
    fun `getDailyTasks should prioritize Recovery over New`() {
        val recoveryTask = Progress(1, QueueType.RECOVERY_FAILED, 0, today, null, null, dateMemorized = today)
        val newTask = Progress(2, QueueType.NEW, 0, today, null, null, dateMemorized = today)
        val longTermTask = Progress(3, QueueType.LONG_TERM, 0, today, null, null, dateMemorized = today)

        val tasks = scheduler.getDailyTasks(listOf(longTermTask, newTask, recoveryTask), today, 0)

        assertEquals(3, tasks.size)
        assertEquals(1, tasks[0].unitId)
        assertEquals(2, tasks[1].unitId)
        assertEquals(3, tasks[2].unitId)
    }

    @Test
    fun `getDailyTasks should limit by capacity`() {
        val manyTasks = (1..20).map { Progress(it, QueueType.NEW, 0, today, null, null, dateMemorized = today) }
        
        val tasks = scheduler.getDailyTasks(manyTasks, today, 0)

        // Nothing memorized long-term: a 1-page target plus room for 10 new or recovery reviews.
        assertEquals(11, scheduler.maximumDailyTasks(0))
        assertEquals(11, tasks.size)
    }

    @Test
    fun `calculateLongTermPagesPerDay should follow the formula`() {
        assertEquals(8, scheduler.calculateLongTermPagesPerDay(100)) // 100/14 = 7.1 -> 8
        assertEquals(15, scheduler.calculateLongTermPagesPerDay(200)) // 200/14 = 14.3 -> 15
        assertEquals(44, scheduler.calculateLongTermPagesPerDay(604)) // 604/14 = 43.1 -> 44
        // A higher daily goal is used as is; a lower one can't break the rotation.
        assertEquals(20, scheduler.calculateLongTermPagesPerDay(100, SchedulerConfig(dailyGoal = 20)))
        assertEquals(44, scheduler.calculateLongTermPagesPerDay(604, SchedulerConfig(dailyGoal = 20)))
    }

    @Test
    fun `custom schedules and rotation are honored`() {
        val config = SchedulerConfig(
            rotationDays = 21,
            newSchedule = listOf(0, 4, 9),
            weakSchedule = listOf(2, 5),
            failedSchedule = listOf(0, 2, 6)
        )
        val progress = Progress(1, QueueType.NEW, 0, today, null, null)

        val next = scheduler.scheduleNext(progress, ReviewResult.GOOD, today, config)

        assertEquals(today.plusDays(4), next.nextReviewDate)
        assertEquals(SchedulerStage.STABILIZING, next.stage)
    }

    @Test
    fun `weak result enters recovery and reduces strength`() {
        val progress = Progress(1, QueueType.LONG_TERM, 0, today, today.minusDays(14), ReviewResult.GOOD, strength = 70)

        val next = scheduler.scheduleNext(progress, ReviewResult.WEAK, today)

        assertEquals(QueueType.RECOVERY_WEAK, next.queueType)
        assertEquals(SchedulerStage.WEAK, next.stage)
        assertEquals(55, next.strength)
    }

    @Test
    fun `recovery requires configured consecutive strong reviews`() {
        val config = SchedulerConfig(recoveryStrongReviewsRequired = 2)
        val progress = Progress(1, QueueType.RECOVERY_WEAK, 0, today, today.minusDays(1), ReviewResult.WEAK)

        val first = scheduler.scheduleNext(progress, ReviewResult.STRONG, today, config)
        val second = scheduler.scheduleNext(first, ReviewResult.STRONG, today.plusDays(3), config)

        assertEquals(QueueType.RECOVERY_WEAK, first.queueType)
        assertEquals(QueueType.LONG_TERM, second.queueType)
        assertEquals(SchedulerStage.ROTATING, second.stage)
    }

    @Test
    fun `long-term pages stop at the daily target, most overdue first`() {
        val config = SchedulerConfig(rotationDays = 10) // 50 pages: 5 a day
        // Reviewed 3 to 9 days ago, so none is at its 10-day rotation deadline yet.
        val overdue = (1..50).map {
            Progress(it, QueueType.LONG_TERM, 0, today.minusDays(1), today.minusDays(3L + it % 7), ReviewResult.GOOD, dateMemorized = today.minusDays(100))
        }

        val tasks = scheduler.getDailyTasks(overdue, today, overdue.size, config)

        assertEquals(5, tasks.size)
        assertEquals(setOf(6, 13, 20, 27, 34), tasks.map { it.unitId }.toSet()) // reviewed longest ago
    }

    @Test
    fun `pages at their rotation deadline come up even past the target`() {
        val config = SchedulerConfig(rotationDays = 10) // 50 pages: 5 a day
        val atDeadline = (1..8).map {
            Progress(it, QueueType.LONG_TERM, 0, today, today.minusDays(10), ReviewResult.GOOD, dateMemorized = today.minusDays(100))
        }
        val waiting = (9..50).map {
            Progress(it, QueueType.LONG_TERM, 0, today, today.minusDays(4), ReviewResult.GOOD, dateMemorized = today.minusDays(100))
        }

        val tasks = scheduler.getDailyTasks(atDeadline + waiting, today, 50, config)

        assertEquals((1..8).toSet(), tasks.map { it.unitId }.toSet())
    }

    @Test
    fun `long-term pages reviewed today count toward the target`() {
        val config = SchedulerConfig(rotationDays = 10) // 50 pages: 5 a day
        val reviewed = (1..3).map { longTerm(it, today.plusDays(8), last = today) }
        val weakToday = Progress(4, QueueType.RECOVERY_WEAK, 0, today.plusDays(1), today, ReviewResult.WEAK, dateMemorized = today.minusDays(100))
        val due = (5..50).map { longTerm(it, today, last = today.minusDays(4)) }

        val tasks = scheduler.getDailyTasks(reviewed + weakToday + due, today, 50, config)

        assertEquals(1, tasks.size)
    }

    @Test
    fun `inactive and future pages are excluded`() {
        val inactive = Progress(1, QueueType.NEW, 0, today, null, null, active = false)
        val future = Progress(2, QueueType.NEW, 0, today.plusDays(1), null, null, dateMemorized = today)

        assertEquals(emptyList<Progress>(), scheduler.getDailyTasks(listOf(inactive, future), today, 0))
    }

    @Test
    fun `not yet memorized and already reviewed pages are excluded`() {
        val suggestion = Progress(1, QueueType.NEW, 0, today, null, null, dateMemorized = null)
        val reviewed = Progress(2, QueueType.LONG_TERM, 0, today, today, ReviewResult.GOOD, dateMemorized = today.minusDays(30))

        assertEquals(emptyList<Progress>(), scheduler.getDailyTasks(listOf(suggestion, reviewed), today, 1))
    }

    private fun longTerm(id: Int, next: LocalDate, last: LocalDate? = today.minusDays(14)) =
        Progress(id, QueueType.LONG_TERM, 0, next, last, ReviewResult.GOOD, dateMemorized = today.minusDays(100))

    @Test
    fun `light day is topped up to minimum with soonest-due pages`() {
        val config = SchedulerConfig(dailyGoal = 10) // minimum 5
        val due = listOf(longTerm(1, today), longTerm(2, today.minusDays(1)))
        val future = (3..10).map { longTerm(it, today.plusDays((11 - it).toLong())) } // id 10 is soonest

        val tasks = scheduler.getDailyTasks(due + future, today, 10, config)

        assertEquals(5, tasks.size)
        assertEquals(setOf(1, 2), tasks.take(2).map { it.unitId }.toSet())
        assertEquals(listOf(10, 9, 8), tasks.drop(2).map { it.unitId })
    }

    @Test
    fun `pages reviewed today count toward the minimum`() {
        val config = SchedulerConfig(dailyGoal = 10) // minimum 5
        val reviewed = (1..4).map { longTerm(it, today.plusDays(14), last = today) }
        val future = (5..10).map { longTerm(it, today.plusDays(it.toLong())) }

        val tasks = scheduler.getDailyTasks(reviewed + future, today, 10, config)

        assertEquals(listOf(5), tasks.map { it.unitId })
    }

    @Test
    fun `no top-up when due pages already meet the minimum`() {
        val config = SchedulerConfig(dailyGoal = 4) // minimum 3
        val due = listOf(longTerm(1, today), longTerm(2, today), longTerm(3, today))
        val future = listOf(longTerm(4, today.plusDays(1)))

        assertEquals(listOf(1, 2, 3), scheduler.getDailyTasks(due + future, today, 4, config).map { it.unitId })
    }

    @Test
    fun `new and recovery pages are never pulled forward`() {
        val config = SchedulerConfig(dailyGoal = 10)
        val newPage = Progress(1, QueueType.NEW, 1, today.plusDays(1), today.minusDays(1), ReviewResult.GOOD, dateMemorized = today.minusDays(2))
        val weakPage = Progress(2, QueueType.RECOVERY_WEAK, 0, today.plusDays(1), today.minusDays(1), ReviewResult.WEAK, dateMemorized = today.minusDays(50))

        assertEquals(emptyList<Progress>(), scheduler.getDailyTasks(listOf(newPage, weakPage), today, 2, config))
    }

    @Test
    fun `review order is configurable`() {
        val old = Progress(1, QueueType.LONG_TERM, 0, today, today.minusDays(10), ReviewResult.GOOD, dateMemorized = today.minusDays(100))
        val new = Progress(2, QueueType.LONG_TERM, 0, today, today.minusDays(10), ReviewResult.GOOD, dateMemorized = today.minusDays(5))

        val tasks = scheduler.getDailyTasks(
            listOf(new, old), today, 2,
            SchedulerConfig(dailyGoal = 5, reviewOrder = SchedulerReviewOrder.OLDEST_FIRST)
        )

        assertEquals(listOf(1, 2), tasks.map { it.unitId })
    }
}
