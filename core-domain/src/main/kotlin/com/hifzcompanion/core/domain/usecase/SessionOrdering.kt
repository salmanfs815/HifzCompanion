package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.SessionSortOrder
import com.hifzcompanion.scheduler.models.Progress

/**
 * Orders today's review pages for display. [this] must already be in scheduler priority order;
 * PAGE_NUMBER re-sorts by page while PRIORITY keeps the list as given.
 */
fun List<Progress>.inSessionOrder(order: SessionSortOrder): List<Progress> = when (order) {
    SessionSortOrder.PRIORITY -> this
    SessionSortOrder.PAGE_NUMBER -> sortedBy { it.unitId }
}

/**
 * The session's pages after [reviewed] were rated together, the first of them at [currentIndex]:
 * those still to come move up behind it, so the pages before the next one are the reviewed ones.
 * Pages in [reviewed] that aren't on the list are left out.
 */
fun List<Progress>.withReviewedTogether(currentIndex: Int, reviewed: Collection<Int>): List<Progress> {
    val (done, left) = drop(currentIndex).partition { it.unitId in reviewed }
    return take(currentIndex) + done + left
}
