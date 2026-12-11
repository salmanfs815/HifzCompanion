package com.hifzcompanion.scheduler

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** The scheduling-engine fix: rotation, load balancing, the daily cap, spreading and the upgrade. */
class HifzSchedulerRotationTest {
    private val scheduler = HifzScheduler()
    private val today = LocalDate.of(2027, 3, 1)

    private fun longTerm(id: Int, next: LocalDate, last: LocalDate? = today.minusDays(10)) =
        Progress(id, QueueType.LONG_TERM, 0, next, last, ReviewResult.GOOD, dateMemorized = today.minusDays(200))

    private fun days(from: LocalDate, to: LocalDate) = ChronoUnit.DAYS.between(from, to).toInt()

    @Test
    fun `a Strong long-term page comes back within the rotation, not twice it`() {
        val config = SchedulerConfig(rotationDays = 14)

        val next = scheduler.scheduleNext(longTerm(1, today), ReviewResult.STRONG, today, config)

        assertEquals(today.plusDays(14), next.nextReviewDate)
    }

    @Test
    fun `Strong and Good never schedule past the rotation`() {
        for (rotation in 1..40) {
            val config = SchedulerConfig(rotationDays = rotation)
            for (result in listOf(ReviewResult.STRONG, ReviewResult.GOOD)) {
                val window = scheduler.longTermWindow(result, rotation)
                assertTrue("$result $rotation $window", window.first >= 1 && window.last <= rotation && !window.isEmpty())
                // Even when every day is full.
                val load = DueLoad((0..rotation).associate { today.plusDays(it.toLong()) to 99 }, 1)
                val next = scheduler.scheduleNext(longTerm(1, today), result, today, config, load)
                assertTrue("$result $rotation", days(today, next.nextReviewDate) in 1..rotation)
            }
        }
    }

    @Test
    fun `Good comes back earlier than Strong`() {
        val strong = scheduler.longTermWindow(ReviewResult.STRONG, 14)
        val good = scheduler.longTermWindow(ReviewResult.GOOD, 14)

        assertEquals(7..14, strong)
        assertEquals(5..10, good)
    }

    @Test
    fun `a review goes on the latest day in its window with room`() {
        val config = SchedulerConfig(rotationDays = 14)
        // Days 14, 13 and 12 are full (3 a day); day 11 has room.
        val load = DueLoad((12..14).associate { today.plusDays(it.toLong()) to 3 } + (today.plusDays(11) to 2), 3)

        val next = scheduler.scheduleNext(longTerm(1, today), ReviewResult.STRONG, today, config, load)

        assertEquals(today.plusDays(11), next.nextReviewDate)
    }

    @Test
    fun `when every day is full the least busy one is used`() {
        val config = SchedulerConfig(rotationDays = 4) // Strong window: days 2 to 4
        val load = DueLoad(mapOf(today.plusDays(2) to 5, today.plusDays(3) to 4, today.plusDays(4) to 6), 3)

        val next = scheduler.scheduleNext(longTerm(1, today), ReviewResult.STRONG, today, config, load)

        assertEquals(today.plusDays(3), next.nextReviewDate)
    }

    @Test
    fun `pages leaving recovery or the new schedule also respect the rotation and load`() {
        val config = SchedulerConfig(rotationDays = 10)
        val load = DueLoad(mapOf(today.plusDays(10) to 9), 9)
        val recovering = Progress(1, QueueType.RECOVERY_WEAK, 2, today, today.minusDays(3), ReviewResult.STRONG, consecutiveStrongReviews = 1, dateMemorized = today.minusDays(90))

        val next = scheduler.scheduleNext(recovering, ReviewResult.STRONG, today, config, load)

        assertEquals(QueueType.LONG_TERM, next.queueType)
        assertEquals(today.plusDays(9), next.nextReviewDate)
    }

    @Test
    fun `reviewing a page early never pushes it out past its due date`() {
        val config = SchedulerConfig(rotationDays = 14)
        val extra = longTerm(1, today.plusDays(3), last = today.minusDays(9))

        val next = scheduler.scheduleNext(extra, ReviewResult.STRONG, today, config)

        assertEquals(today.plusDays(3), next.nextReviewDate)
        assertEquals(today, next.lastReviewDate)
    }

    @Test
    fun `an early review that goes badly still moves the page to recovery`() {
        val extra = longTerm(1, today.plusDays(3))

        val next = scheduler.scheduleNext(extra, ReviewResult.WEAK, today, SchedulerConfig())

        assertEquals(QueueType.RECOVERY_WEAK, next.queueType)
        assertEquals(today.plusDays(1), next.nextReviewDate)
    }

    @Test
    fun `no Extra pages are pulled forward while due pages are held back`() {
        val config = SchedulerConfig(rotationDays = 10) // 20 pages: 2 a day, minimum 3
        val due = (1..5).map { longTerm(it, today, last = today.minusDays(3)) }
        val future = (6..20).map { longTerm(it, today.plusDays(5)) }

        val tasks = scheduler.getDailyTasks(due + future, today, 20, config)

        assertEquals(2, tasks.size)
        assertTrue(tasks.all { it.nextReviewDate <= today })
    }

    @Test
    fun `new pages are spread across the rotation in page order`() {
        val config = SchedulerConfig(rotationDays = 15)

        val dates = scheduler.spreadFirstReviews((1..604).toList(), emptyList(), today, config)

        assertEquals(604, dates.size)
        val perDay = dates.values.groupingBy { it }.eachCount()
        assertEquals(15, perDay.size)
        assertTrue(perDay.keys.all { days(today, it) in 0..14 })
        assertTrue(perDay.values.all { it <= 41 })
        assertEquals(today, dates[1])
        assertEquals(today, dates[41])
        assertEquals(today.plusDays(1), dates[42])
    }

    @Test
    fun `added pages fill around what is already due`() {
        val config = SchedulerConfig(rotationDays = 5)
        // 10 existing pages, all due today; adding 10 more makes 20, so 4 a day.
        val existing = (1..10).map { longTerm(it, today) }

        val dates = scheduler.spreadFirstReviews((11..20).toList(), existing, today, config)

        assertTrue(dates.values.none { it == today })
        assertTrue(dates.values.groupingBy { it }.eachCount().values.all { it <= 4 })
    }

    @Test
    fun `upgrade moves pages scheduled past the rotation back inside it`() {
        val config = SchedulerConfig(rotationDays = 14)
        // Old rule: Strong 2 days ago -> due in 26 days.
        val tooFar = (1..30).map { longTerm(it, today.plusDays(26), last = today.minusDays(2)) }
        // Reviewed 20 days ago, due in 8 days: already past its rotation deadline.
        val pastDeadline = (31..40).map { longTerm(it, today.plusDays(8), last = today.minusDays(20)) }
        val fine = (41..60).map { longTerm(it, today.plusDays(5), last = today.minusDays(5)) }

        val changed = scheduler.rebalanceBeyondRotation(tooFar + pastDeadline + fine, today, config).associateBy { it.unitId }

        assertEquals((1..40).toSet(), changed.keys)
        (1..30).forEach { assertTrue(days(today, changed.getValue(it).nextReviewDate) in 0..12) }
        (31..40).forEach { assertTrue(days(today, changed.getValue(it).nextReviewDate) in 0..6) }
        // Spread, not one wave: 60 pages over 14 days is 5 a day.
        assertTrue(changed.values.groupingBy { it.nextReviewDate }.eachCount().values.all { it <= 5 })
    }

    @Test
    fun `upgrade leaves a schedule that is already inside the rotation alone`() {
        val pages = (1..20).map { longTerm(it, today.plusDays((it % 10).toLong() + 1), last = today.minusDays(3)) }

        assertEquals(emptyList<Progress>(), scheduler.rebalanceBeyondRotation(pages, today, SchedulerConfig(rotationDays = 14)))
    }
}
