package com.hifzcompanion.core.domain.quran

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult

/** The pages tracked in one layout and their reviews. */
data class LayoutRecords(val progress: List<Progress>, val reviews: List<ReviewRecord>)

/** What changes in the records of the layout switched to. Nothing is ever deleted. */
data class LayoutChanges(
    /** Pages to add or replace. */
    val progress: List<Progress>,
    /** Reviews to add. Their ids belong to the other layout's reviews, so they get new ones. */
    val newReviews: List<ReviewRecord>,
    /** Ratings corrected in the other layout, by the id of the review here. */
    val correctedRatings: Map<Int, ReviewResult>
)

/** The memorized pages of one layout in another. */
data class ConvertedPages(
    val pages: List<Int>,
    /** Those of [pages] with some ayahs that weren't memorized. */
    val partlyNew: List<Int>,
    /** Pages left out although they hold some memorized ayahs, since most of the page isn't memorized. */
    val leftOut: List<Int>
)

/**
 * Carries progress from one page layout to another by the words on each page, so a rating never
 * ends up on ayahs it wasn't given for. The reasoning is in docs/overnight-decisions.md, "Mushaf layouts".
 */
class LayoutConversion(private val from: PageLayout, private val to: PageLayout) {
    /** For each page of [to], the pages of [from] with words on it, and how many. */
    private val sources: List<Map<Int, Int>>

    /** For each page of [from], the pages of [to] with words on it, and how many. */
    private val targets: List<Map<Int, Int>>
    private val fromWords = from.pages.map { page -> from.wordsOn(page).sumOf { it.count() } }
    private val toWords = to.pages.map { page -> to.wordsOn(page).sumOf { it.count() } }

    init {
        val pageOfWord = IntArray(AyahIndex.wordCount + 1)
        for (page in from.pages) for (words in from.wordsOn(page)) for (word in words) pageOfWord[word] = page
        sources = to.pages.map { page ->
            to.wordsOn(page).flatMap { it }.groupingBy { pageOfWord[it] }.eachCount()
        }
        val byTarget = from.pages.map { mutableMapOf<Int, Int>() }
        sources.forEachIndexed { index, shares -> for ((page, words) in shares) byTarget[page - 1][index + 1] = words }
        targets = byTarget
    }

    /** A page counts as memorized when at least half its words are on memorized pages. */
    fun memorizedPages(memorized: Collection<Int>): ConvertedPages {
        val known = memorized.toSet()
        val covered = to.pages.associateWith { page -> coveredWords(page, known) }.filterValues { it > 0 }
        val (pages, leftOut) = covered.keys.partition { isMostly(covered.getValue(it), it) }
        return ConvertedPages(pages, pages.filter { covered.getValue(it) < toWords[it - 1] }, leftOut)
    }

    /**
     * What to save in [to]'s records so that they say what [current], the records of [from], say now.
     *
     * The first time, everything is converted. After that [previous] holds [to]'s records from the
     * last time it was used, and only what happened since then changes them: a page without new
     * reviews keeps its own schedule and history exactly.
     */
    fun convert(current: LayoutRecords, previous: LayoutRecords): LayoutChanges {
        val nowKnown = current.progress.filter { it.isMemorized }.associateBy { it.unitId }
        val before = previous.progress.associateBy { it.unitId }
        val knownBefore = before.values.filter { it.isMemorized }.map { it.unitId }
        // The pages of [from] that would be memorized if nothing had changed since the last switch.
        val expected = if (knownBefore.isEmpty()) emptySet() else LayoutConversion(to, from).memorizedPages(knownBefore).pages.toSet()
        val addedOrRemoved = (nowKnown.keys - expected) + (expected - nowKnown.keys)

        val previousByTime = previous.reviews.groupBy { it.timestamp }
        // Reviews converted by an earlier switch have the same time on a page with the same ayahs.
        val newReviews = current.reviews.filter { review ->
            review.pageId in nowKnown &&
                previousByTime[review.timestamp].orEmpty().none { it.pageId in targets[review.pageId - 1] }
        }
        val corrected = correctedRatings(current, previous)

        val reviewedSources = newReviews.map { it.pageId }.toSet()
        val correctedPages = previous.reviews.filter { it.id in corrected }.map { it.pageId }.toSet()

        val knownNow = mutableSetOf<Int>()
        val progress = to.pages.mapNotNull { page ->
            val row = before[page]
            val wasKnown = row?.isMemorized == true
            val isKnown = if (sources[page - 1].keys.any { it in addedOrRemoved }) {
                isMostly(coveredWords(page, nowKnown.keys), page)
            } else {
                wasKnown
            }
            if (isKnown) knownNow += page
            when {
                isKnown && (!wasKnown || page in correctedPages || reviewedSources.any { isMainPartOf(it, page) }) ->
                    schedule(page, nowKnown) ?: row
                !isKnown && wasKnown -> row?.copy(active = false)
                else -> null
            }
        }
        return LayoutChanges(progress, newReviews.flatMap { place(it, knownNow) }, corrected)
    }

    /**
     * The schedule of [page] from the memorized pages it shares ayahs with: the one that needs work
     * most, due as soon as the first of them.
     */
    private fun schedule(page: Int, known: Map<Int, Progress>): Progress? {
        val shares = sources[page - 1].filterKeys { it in known }
        val main = shares.keys.filter { isMainPartOf(it, page) }.ifEmpty { listOfNotNull(shares.maxByOrNull { it.value }?.key) }
        val rows = main.map(known::getValue)
        val base = rows.minWithOrNull(compareBy({ it.queueType.urgency }, { it.nextReviewDate }, { it.strength })) ?: return null
        return base.copy(
            unitId = page,
            nextReviewDate = rows.minOf { it.nextReviewDate },
            notes = base.notes ?: rows.firstNotNullOfOrNull { it.notes }
        )
    }

    /**
     * The review on the pages that show it in [to]: every page that gets most of its ayahs from the
     * reviewed page, and always the page that shares most with it.
     */
    private fun place(review: ReviewRecord, known: Set<Int>): List<ReviewRecord> {
        val shares = targets[review.pageId - 1]
        val closest = (shares.filterKeys { it in known }.ifEmpty { shares }).maxByOrNull { it.value }?.key
        val pages = shares.keys.filter { it in known && mainSource(it) == review.pageId } + listOfNotNull(closest)
        return pages.distinct().sorted().map { review.copy(pageId = it) }
    }

    /** Ratings that were corrected in [current] after they were converted from [previous], or the other way round. */
    private fun correctedRatings(current: LayoutRecords, previous: LayoutRecords): Map<Int, ReviewResult> {
        val currentByTime = current.reviews.groupBy { it.timestamp }
        return previous.reviews.mapNotNull { review ->
            val shares = sources[review.pageId - 1]
            val now = currentByTime[review.timestamp].orEmpty().filter { it.pageId in shares }
                .maxByOrNull { shares.getValue(it.pageId) } ?: return@mapNotNull null
            if (now.quality == review.quality) null else review.id to now.quality
        }.toMap()
    }

    private fun coveredWords(page: Int, known: Set<Int>): Int = sources[page - 1].entries.sumOf { (source, words) -> if (source in known) words else 0 }

    private fun isMostly(words: Int, page: Int) = words * 2 >= toWords[page - 1]

    private fun mainSource(page: Int): Int? = sources[page - 1].maxByOrNull { it.value }?.key

    /** Whether [source] shares enough with [page] to say how well it is known: a quarter of the smaller page. */
    private fun isMainPartOf(source: Int, page: Int): Boolean {
        val shared = sources[page - 1][source] ?: return false
        return shared * 4 >= minOf(fromWords[source - 1], toWords[page - 1])
    }

    private val Progress.isMemorized get() = active && dateMemorized != null

    private val QueueType.urgency get() = when (this) {
        QueueType.RECOVERY_FAILED -> 0
        QueueType.RECOVERY_WEAK -> 1
        QueueType.NEW -> 2
        QueueType.LONG_TERM -> 3
    }
}
