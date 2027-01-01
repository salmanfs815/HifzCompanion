package ca.salmanfs.hifzcompanion.ui.pages

import ca.salmanfs.hifzcompanion.ui.components.dayCount
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * The everyday words for where a page is in the schedule. They follow the page's queue and not its
 * SchedulerStage, so a page's label always agrees with the list it is in.
 */

internal const val RECENTLY_MEMORIZED = "Recently memorized"
internal const val NEEDS_PRACTICE = "Needs practice"

/** The status on a page's details. */
internal val QueueType.status: String
    get() = when (this) {
        QueueType.NEW -> RECENTLY_MEMORIZED
        QueueType.LONG_TERM -> "In regular review"
        QueueType.RECOVERY_WEAK, QueueType.RECOVERY_FAILED -> NEEDS_PRACTICE
    }

/** The title of the list behind a dashboard card. */
internal fun queueTitle(filter: String): String = when (filter) {
    "NEW" -> RECENTLY_MEMORIZED
    "RECOVERY" -> NEEDS_PRACTICE
    "OVERDUE" -> "Overdue"
    "MEMORIZED" -> "Memorized"
    else -> "Today's Review"
}

/**
 * The line under a page in a list, or null for none. Everything in Today's Review is for today, so
 * only the pages that need special attention say why. The other lists say when a page is due.
 */
internal fun queueRowNote(page: Progress, filter: String, today: LocalDate): String? = when {
    filter != "DUE" -> dueLabel(page.nextReviewDate, today)
    page.queueType == QueueType.NEW -> "New"
    page.queueType == QueueType.LONG_TERM -> null
    else -> NEEDS_PRACTICE
}

/** "Due today", "Due tomorrow", "Due in 5 days" or "1 day overdue". */
internal fun dueLabel(due: LocalDate, today: LocalDate): String {
    val days = ChronoUnit.DAYS.between(today, due).toInt()
    return when {
        days < 0 -> "${dayCount(-days)} overdue"
        days == 0 -> "Due today"
        days == 1 -> "Due tomorrow"
        else -> "Due in ${dayCount(days)}"
    }
}

/** The kind of review, in a page's history and Today's activity. */
internal fun ReviewType.displayName(): String = when (this) {
    ReviewType.SCHEDULED -> "Scheduled"
    ReviewType.MANUAL -> "Manual"
    ReviewType.RECOVERY -> NEEDS_PRACTICE
    ReviewType.NEW -> "New"
}
