package ca.salmanfs.hifzcompanion.ui.pages

import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

class QueueListFilterTest {
    private val today = LocalDate.of(2026, 12, 4)
    private val overdue = page(1, QueueType.LONG_TERM, due = today.minusDays(2))
    private val recovery = page(2, QueueType.RECOVERY_WEAK, due = today.minusDays(5))
    private val new = page(3, QueueType.NEW, due = today.plusDays(1))
    private val suggestion = page(501, QueueType.NEW, due = today.minusDays(9)).copy(dateMemorized = null)
    private val removed = page(4, QueueType.LONG_TERM, due = today.minusDays(9)).copy(active = false)
    private val all = listOf(overdue, recovery, new, suggestion, removed)

    private fun page(id: Int, queue: QueueType, due: LocalDate) =
        Progress(id, queue, 0, due, null, null, dateMemorized = today.minusDays(30))

    private fun idsIn(filter: String) = all.inQueue(filter, today).map { it.unitId }

    @Test
    fun `each queue lists its memorized pages, soonest due first`() {
        assertEquals(listOf(2, 1), idsIn("OVERDUE"))
        assertEquals(listOf(2), idsIn("RECOVERY"))
        assertEquals(listOf(3), idsIn("NEW"))
    }

    @Test
    fun `pages never memorized or no longer memorized are in no queue`() {
        listOf("NEW", "RECOVERY", "OVERDUE", "MEMORIZED", "OTHER").forEach { filter ->
            assertEquals(emptyList<Int>(), idsIn(filter).filter { it == 501 || it == 4 })
        }
    }
}
