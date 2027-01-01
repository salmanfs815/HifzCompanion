package ca.salmanfs.hifzcompanion.ui.components

import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.ReviewResult.FAILED
import com.hifzcompanion.scheduler.models.ReviewResult.GOOD
import com.hifzcompanion.scheduler.models.ReviewResult.STRONG
import com.hifzcompanion.scheduler.models.ReviewResult.WEAK
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.temporal.ChronoUnit.DAYS

/**
 * What [effect] tells people a rating does, checked against the scheduler. If one of these fails
 * because the scheduler changed, change the words too, and the table in docs/USER_GUIDE.md.
 */
class RatingInfoTest {
    private val scheduler = HifzScheduler()
    private val today = LocalDate.of(2026, 12, 28)

    private fun page(queue: QueueType) =
        Progress(1, queue, 0, today, today.minusDays(5), GOOD, dateMemorized = today.minusDays(60))

    /** Days between reviews when a page gets [ratings], each on the day it is due (tomorrow at the earliest). */
    private fun gaps(start: Progress, vararg ratings: ReviewResult): List<Long> {
        var page = start
        var day = today
        return ratings.map { rating ->
            page = scheduler.scheduleNext(page, rating, day)
            val next = maxOf(page.nextReviewDate, day.plusDays(1))
            DAYS.between(day, next).also { day = next }
        }
    }

    /** Days until a page stops being new or in Needs practice when it always gets [rating]. */
    private fun daysToLeave(start: Progress, rating: ReviewResult): Long {
        var page = start
        var day = today
        while (true) {
            page = scheduler.scheduleNext(page, rating, day)
            if (page.queueType == QueueType.LONG_TERM) return DAYS.between(today, day)
            day = maxOf(page.nextReviewDate, day.plusDays(1))
        }
    }

    @Test
    fun `strong long-term pages can wait until late in the cycle, good ones a little less`() {
        for (cycle in 5..60) {
            val strong = scheduler.longTermWindow(STRONG, cycle)
            val good = scheduler.longTermWindow(GOOD, cycle)
            assertEquals(cycle, strong.last)
            assertTrue("cycle of $cycle", good.last < strong.last && good.first <= strong.first)
        }
    }

    @Test
    fun `new pages settle faster when strong`() {
        assertTrue(daysToLeave(page(QueueType.NEW), STRONG) < daysToLeave(page(QueueType.NEW), GOOD))
    }

    @Test
    fun `two strong in a row end recovery`() {
        for (rating in listOf(WEAK, FAILED)) {
            val rated = scheduler.scheduleNext(page(QueueType.LONG_TERM), rating, today)
            val once = scheduler.scheduleNext(rated, STRONG, today.plusDays(1))
            val twice = scheduler.scheduleNext(once, STRONG, once.nextReviewDate)
            assertTrue(once.queueType != QueueType.LONG_TERM)
            assertEquals(QueueType.LONG_TERM, twice.queueType)
        }
    }

    @Test
    fun `weak and failed move any page to recovery until tomorrow`() {
        for (queue in QueueType.entries) {
            assertEquals(QueueType.RECOVERY_WEAK, scheduler.scheduleNext(page(queue), WEAK, today).queueType)
            assertEquals(QueueType.RECOVERY_FAILED, scheduler.scheduleNext(page(queue), FAILED, today).queueType)
            assertEquals(listOf(1L), gaps(page(queue), WEAK))
            assertEquals(listOf(1L), gaps(page(queue), FAILED))
        }
    }

    @Test
    fun `failed pages then come up more often than weak ones`() {
        val weak = gaps(page(QueueType.LONG_TERM), WEAK, GOOD, GOOD).drop(1)
        val failed = gaps(page(QueueType.LONG_TERM), FAILED, GOOD, GOOD).drop(1)
        assertTrue("weak $weak, failed $failed", failed.zip(weak).all { (f, w) -> f < w })
    }
}
