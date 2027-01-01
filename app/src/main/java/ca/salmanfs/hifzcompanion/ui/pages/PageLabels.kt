package ca.salmanfs.hifzcompanion.ui.pages

import ca.salmanfs.hifzcompanion.ui.components.dayCount
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import java.time.temporal.ChronoUnit

/*
 * The everyday words for where a page is in the schedule. They follow the page's queue and not its
 * SchedulerStage, so a page's label always agrees with the list it is in.
 */

internal const val TODAYS_REVIEW = "Today's review"
internal const val RECENTLY_MEMORIZED = "Recently memorized"
internal const val NEEDS_PRACTICE = "Needs practice"
internal const val START_SESSION = "Start today's session"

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
    else -> TODAYS_REVIEW
}

/** What an empty list says: whether that's good news, and what would show up there. */
internal fun queueEmptyText(filter: String): String = when (filter) {
    "NEW" -> "No recently memorized pages. Pages you mark as memorized stay here until they settle."
    "RECOVERY" -> "No pages need practice. Pages you rate Weak or Failed show up here."
    "OVERDUE" -> "Nothing is overdue."
    "MEMORIZED" -> "No memorized pages yet."
    else -> "Nothing left to review today."
}

/**
 * The line under a page in a list, or null for none. Everything in Today's review is for today, so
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

/** "Due tomorrow", with the date when it says more: "Due in 5 days, on Jan 5, 2027". */
internal fun dueDateLabel(due: LocalDate, today: LocalDate): String {
    val label = dueLabel(due, today)
    return if (due == today) label else "$label, ${if (due < today) "since" else "on"} ${shortDate(due)}"
}

/** "Dec 31, 2026", in the order the phone's language uses. */
internal fun shortDate(date: LocalDate): String =
    date.format(DateTimeFormatter.ofLocalizedDate(FormatStyle.MEDIUM))

/**
 * Said of a past review only when it's out of the ordinary: logged by hand, or rated together with
 * the rest of its surah. Why the other pages were on that day's list no longer matters.
 */
internal val ReviewType.note: String?
    get() = if (this == ReviewType.MANUAL) "Outside today's review" else null
