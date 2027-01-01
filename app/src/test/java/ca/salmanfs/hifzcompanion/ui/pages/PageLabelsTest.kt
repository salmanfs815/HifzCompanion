package ca.salmanfs.hifzcompanion.ui.pages

import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.util.Locale

class PageLabelsTest {
    private val today = LocalDate.of(2026, 12, 31)

    private fun page(queue: QueueType, due: LocalDate = today) =
        Progress(1, queue, 0, due, null, null, dateMemorized = today.minusDays(30))

    @Test
    fun `today's review labels only new pages and those that need practice`() {
        assertNull(queueRowNote(page(QueueType.LONG_TERM), "DUE", today))
        assertNull(queueRowNote(page(QueueType.LONG_TERM, today.minusDays(3)), "DUE", today))
        assertEquals("New", queueRowNote(page(QueueType.NEW), "DUE", today))
        assertEquals("Needs practice", queueRowNote(page(QueueType.RECOVERY_WEAK), "DUE", today))
        assertEquals("Needs practice", queueRowNote(page(QueueType.RECOVERY_FAILED), "DUE", today))
    }

    @Test
    fun `the other lists say only when a page is due`() {
        for (filter in listOf("NEW", "RECOVERY", "OVERDUE", "MEMORIZED")) {
            for (queue in QueueType.entries) {
                assertEquals("Due tomorrow", queueRowNote(page(queue, today.plusDays(1)), filter, today))
            }
        }
    }

    @Test
    fun `due dates read naturally`() {
        assertEquals("12 days overdue", dueLabel(today.minusDays(12), today))
        assertEquals("2 days overdue", dueLabel(today.minusDays(2), today))
        assertEquals("1 day overdue", dueLabel(today.minusDays(1), today))
        assertEquals("Due today", dueLabel(today, today))
        // Across the new year.
        assertEquals("Due tomorrow", dueLabel(LocalDate.of(2027, 1, 1), today))
        assertEquals("Due in 2 days", dueLabel(today.plusDays(2), today))
        assertEquals("Due in 30 days", dueLabel(today.plusDays(30), today))
    }

    @Test
    fun `page details add the date when it says more than the words`() {
        val locale = Locale.getDefault()
        Locale.setDefault(Locale.US)
        try {
            assertEquals("Due today", dueDateLabel(today, today))
            assertEquals("Due tomorrow, on Jan 1, 2027", dueDateLabel(today.plusDays(1), today))
            assertEquals("3 days overdue, since Dec 28, 2026", dueDateLabel(today.minusDays(3), today))
        } finally {
            Locale.setDefault(locale)
        }
    }

    @Test
    fun `past reviews are only labelled when they were outside today's review`() {
        assertEquals(listOf(ReviewType.MANUAL), ReviewType.entries.filter { it.note != null })
    }

    /** The scheduler's stage can differ from the queue, so check every step a page can take. */
    @Test
    fun `a page's status is the title of the list it is in`() {
        val scheduler = HifzScheduler()
        var pages = QueueType.entries.map { page(it) }
        repeat(4) {
            pages = pages.flatMap { page -> ReviewResult.entries.map { scheduler.scheduleNext(page, it, today) } }.distinct()
            for (page in pages) {
                val lists = listOf("NEW", "RECOVERY").filter { listOf(page).inQueue(it, today).isNotEmpty() }
                val expected = lists.singleOrNull()?.let(::queueTitle) ?: "In regular review"
                assertEquals("$page", expected, page.queueType.status)
            }
        }
    }

    @Test
    fun `no label shows a scheduler name`() {
        val filters = listOf("DUE", "NEW", "RECOVERY", "OVERDUE", "MEMORIZED")
        val labels = QueueType.entries.map { it.status } + filters.map(::queueTitle) + filters.map(::queueEmptyText) +
            ReviewType.entries.mapNotNull { it.note }
        val schedulerWords = Regex("rotat|recover|stabili|long.?term|_", RegexOption.IGNORE_CASE)
        assertTrue("$labels", labels.none { schedulerWords.containsMatchIn(it) })
    }
}
