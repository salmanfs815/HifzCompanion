package com.hifzcompanion.core.domain.quran

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import kotlin.random.Random

/** Switching layouts: every rating stays with the ayahs it was given for, and nothing is lost. */
class LayoutConversionTest {
    private val today = LocalDate.of(2026, 12, 28)
    private val nothing = LayoutRecords(emptyList(), emptyList())
    private val pairs = MushafType.supported.flatMap { a -> MushafType.supported.filter { it != a }.map { a to it } }

    private fun layout(type: MushafType) = PageLayouts.of(type)
    private fun PageLayout.words(page: Int) = wordsOn(page).flatMap { it }.toSet()

    private fun page(id: Int, due: Long = 5, queue: QueueType = QueueType.LONG_TERM, strength: Int = 80) = Progress(
        id, queue, 0, today.plusDays(due), today.minusDays(3), ReviewResult.GOOD, SchedulerStage.ROTATING,
        dateMemorized = today.minusYears(1), strength = strength
    )

    private var nextId = 1
    private fun review(page: Int, time: Long, quality: ReviewResult = ReviewResult.STRONG, notes: String? = null) =
        ReviewRecord(nextId++, page, time, quality, ReviewType.SCHEDULED, 0, notes)

    /** What the app does with the changes. */
    private fun LayoutRecords.with(changes: LayoutChanges): LayoutRecords {
        val replaced = changes.progress.associateBy { it.unitId }
        return LayoutRecords(
            (progress.filter { it.unitId !in replaced } + changes.progress).sortedBy { it.unitId },
            reviews.map { r -> changes.correctedRatings[r.id]?.let { r.copy(quality = it) } ?: r } +
                changes.newReviews.map { it.copy(id = nextId++) }
        )
    }

    private val LayoutRecords.memorized get() = progress.filter { it.active && it.dateMemorized != null }.map { it.unitId }

    /** Some juz, some surahs and some loose pages, with ratings on various days. */
    private fun someProgress(layout: PageLayout, random: Random): LayoutRecords {
        val pages = (layout.pagesForJuz(random.nextInt(1, 31)) + layout.pagesForJuz(30) +
            layout.pagesForSurahs(List(3) { random.nextInt(1, 115) }) + List(5) { random.nextInt(1, layout.pageCount + 1) })
            .distinct().sorted()
        val progress = pages.map {
            page(it, random.nextLong(-3, 20), QueueType.entries.random(random), random.nextInt(0, 101))
        }
        var time = 1_000L
        val reviews = List(300) { review(pages.random(random), time++, ReviewResult.entries.random(random)) }
        return LayoutRecords(progress, reviews)
    }

    @Test
    fun theWholeQuranStaysTheWholeQuran() {
        for ((from, to) in pairs) {
            val converted = LayoutConversion(layout(from), layout(to)).memorizedPages(layout(from).pages.toList())
            assertEquals(ConvertedPages(layout(to).pages.toList(), emptyList(), emptyList()), converted)
        }
    }

    @Test
    fun aSurahOnPagesOfItsOwnStaysExactlyThatSurah() {
        for ((from, to) in pairs) for (surah in listOf(2, 18, 36, 67, 55)) {
            val pages = layout(from).surahs[surah - 1].pageRange.toList()
            val converted = LayoutConversion(layout(from), layout(to)).memorizedPages(pages)
            assertEquals("$surah, $from to $to", layout(to).surahs[surah - 1].pageRange.toList(), converted.pages)
            assertEquals(emptyList<Int>(), converted.partlyNew)
        }
    }

    /** A page counts when at least half its words were memorized, and the edges are reported. */
    @Test
    fun partlyMemorizedPages() {
        val from = layout(MushafType.MADINAH)
        val to = layout(MushafType.INDOPAK_13)
        val memorized = (1..50).toList() // Al-Fatihah to Ali 'Imran 9
        val converted = LayoutConversion(from, to).memorizedPages(memorized)
        val known = memorized.flatMap { from.words(it) }.toSet()
        for (page in to.pages) {
            val words = to.words(page)
            val share = words.count { it in known } / words.size.toDouble()
            assertEquals("page $page", share >= 0.5, page in converted.pages)
            assertEquals("page $page", share >= 0.5 && share < 1, page in converted.partlyNew)
            assertEquals("page $page", share > 0 && share < 0.5, page in converted.leftOut)
        }
        assertEquals(1, converted.partlyNew.size + converted.leftOut.size)
    }

    @Test
    fun everyReviewIsOnAPageWithAyahsItWasGivenFor() {
        for ((from, to) in pairs) {
            val records = someProgress(layout(from), Random(7))
            val converted = nothing.with(LayoutConversion(layout(from), layout(to)).convert(records, nothing))
            val byTime = converted.reviews.groupBy { it.timestamp }
            for (review in records.reviews) {
                val copies = byTime[review.timestamp].orEmpty()
                assertTrue("$from to $to lost the review of page ${review.pageId}", copies.isNotEmpty())
                for (copy in copies) {
                    assertTrue((layout(from).words(review.pageId) intersect layout(to).words(copy.pageId)).isNotEmpty())
                    assertEquals(review.quality, copy.quality)
                }
                assertEquals("a page twice", copies.size, copies.distinctBy { it.pageId }.size)
            }
        }
    }

    /** Never due later than the pages its ayahs came from, and in recovery if one of them was. */
    @Test
    fun aPageGetsTheScheduleOfTheAyahsOnIt() {
        val from = layout(MushafType.INDOPAK_13)
        val to = layout(MushafType.MADINAH)
        val records = LayoutRecords(
            from.pages.map { page(it, due = 10) }.map {
                when (it.unitId) {
                    400 -> it.copy(queueType = QueueType.RECOVERY_WEAK, nextReviewDate = today.plusDays(2), strength = 30, notes = "Slow here")
                    401 -> it.copy(nextReviewDate = today)
                    else -> it
                }
            }, emptyList()
        )
        val converted = LayoutConversion(from, to).convert(records, nothing).progress.associateBy { it.unitId }
        val weak = converted.values.filter { it.queueType == QueueType.RECOVERY_WEAK }
        assertTrue(weak.isNotEmpty())
        for (page in weak) {
            assertTrue((from.words(400) intersect to.words(page.unitId)).isNotEmpty())
            assertEquals("Slow here", page.notes)
            assertTrue(page.nextReviewDate <= today.plusDays(2))
        }
        val both = to.pages.single { p -> listOf(400, 401).all { (from.words(it) intersect to.words(p)).size > 40 } }
        assertEquals(today, converted.getValue(both).nextReviewDate)
        assertEquals(QueueType.RECOVERY_WEAK, converted.getValue(both).queueType)
    }

    @Test
    fun switchingBackChangesNothingWhenNothingHappened() {
        for ((from, to) in pairs) for (seed in 1..5) {
            val original = someProgress(layout(from), Random(seed))
            val there = nothing.with(LayoutConversion(layout(from), layout(to)).convert(original, nothing))
            val back = LayoutConversion(layout(to), layout(from)).convert(there, original)
            assertEquals("$from to $to and back", LayoutChanges(emptyList(), emptyList(), emptyMap()), back)
            // And going there again.
            assertEquals(LayoutChanges(emptyList(), emptyList(), emptyMap()), LayoutConversion(layout(from), layout(to)).convert(original, there))
        }
    }

    @Test
    fun reviewsDoneInTheOtherLayoutComeBack() {
        val a = layout(MushafType.MADINAH)
        val b = layout(MushafType.INDOPAK_13)
        val original = LayoutRecords(a.pagesForJuz(30).map { page(it) }, listOf(review(590, 1), review(604, 2)))
        val there = nothing.with(LayoutConversion(a, b).convert(original, nothing))
        val reviewed = there.memorized[10]
        val later = there.copy(
            progress = there.progress.map {
                if (it.unitId == reviewed) it.copy(queueType = QueueType.RECOVERY_FAILED, nextReviewDate = today.plusDays(1), strength = 5) else it
            },
            reviews = there.reviews + review(reviewed, 50, ReviewResult.FAILED, "Forgot the ending")
        )
        val changes = LayoutConversion(b, a).convert(later, original)

        assertTrue(changes.newReviews.isNotEmpty())
        for (new in changes.newReviews) {
            assertEquals(ReviewResult.FAILED to "Forgot the ending", new.quality to new.notes)
            assertTrue((b.words(reviewed) intersect a.words(new.pageId)).isNotEmpty())
        }
        assertTrue(changes.progress.isNotEmpty())
        for (page in changes.progress) assertEquals(QueueType.RECOVERY_FAILED, page.queueType)
        // Every other page keeps its schedule, and the old reviews aren't added a second time.
        assertTrue(changes.progress.size <= 2)
        assertEquals(setOf(50L), changes.newReviews.map { it.timestamp }.toSet())
    }

    @Test
    fun pagesMemorizedAndRemovedInTheOtherLayout() {
        val a = layout(MushafType.MADINAH)
        val b = layout(MushafType.INDOPAK_15)
        val original = LayoutRecords(a.pagesForSurahs(listOf(67, 78)).map { page(it) }, listOf(review(582, 1)))
        val there = nothing.with(LayoutConversion(a, b).convert(original, nothing))
        val naba = b.surahs[77].pageRange
        val changed = LayoutRecords(
            there.progress.filter { it.unitId !in naba } + b.surahs[35].pageRange.map { page(it) },
            there.reviews.filter { it.pageId !in naba }
        )
        val back = original.with(LayoutConversion(b, a).convert(changed, original))
        assertEquals(a.pagesForSurahs(listOf(36, 67)), back.memorized)
        // The page removed there is no longer reviewed here, but its history isn't deleted.
        assertFalse(back.progress.single { it.unitId == a.surahs[77].pageRange.first }.active)
        assertEquals(1, back.reviews.count { it.pageId == 582 })
    }

    @Test
    fun aRatingCorrectedInTheOtherLayoutIsCorrectedHere() {
        val a = layout(MushafType.MADINAH)
        val b = layout(MushafType.INDOPAK_15)
        val original = LayoutRecords(listOf(page(300)), listOf(review(300, 1, ReviewResult.STRONG)))
        val there = nothing.with(LayoutConversion(a, b).convert(original, nothing))
        val corrected = there.copy(
            progress = there.progress.map { it.copy(queueType = QueueType.RECOVERY_WEAK, strength = 30) },
            reviews = there.reviews.map { it.copy(quality = ReviewResult.WEAK) }
        )
        val changes = LayoutConversion(b, a).convert(corrected, original)
        assertEquals(mapOf(original.reviews.single().id to ReviewResult.WEAK), changes.correctedRatings)
        assertEquals(emptyList<ReviewRecord>(), changes.newReviews)
        assertEquals(QueueType.RECOVERY_WEAK, changes.progress.single().queueType)
    }
}
