package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.MemorizationDirection
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.quran.QuranMetadata

/** A page to memorize next and how to describe it, e.g. "Surah Al-Mulk, page 563 (2 of 3)". */
data class SuggestedPage(val page: Int, val label: String)

/** What new memorization looks like, inferred from the memorized pages. */
data class MemorizationPlan(val direction: MemorizationDirection, val memorizeBy: MemorizeBy)

/**
 * Suggests the next pages to memorize (docs/overnight-decisions.md, "Simpler onboarding and the next page to memorize").
 * Direction applies to units (surahs or juz); pages within a unit go front to back. A unit the
 * user is partway through comes first, then the first unit in the chosen direction that isn't
 * fully memorized.
 */
object NextPageSuggester {
    private const val HALF = 302

    /** Backward if most memorized pages are in the second half; juz by juz if they are whole juz. */
    fun infer(memorized: Collection<Int>): MemorizationPlan {
        val pages = memorized.filter { it in 1..604 }.toSet()
        if (pages.isEmpty()) return MemorizationPlan(MemorizationDirection.BACKWARD, MemorizeBy.SURAH)
        val secondHalf = pages.count { it > HALF }
        val direction = if (secondHalf * 2 > pages.size) MemorizationDirection.BACKWARD else MemorizationDirection.FORWARD
        val juzTouched = pages.map(QuranMetadata::juzForPage).toSet()
        val wholeJuz = juzTouched.all { juz -> pages.containsAll(QuranMetadata.pagesForJuz(juz)) }
        return MemorizationPlan(direction, if (wholeJuz) MemorizeBy.JUZ else MemorizeBy.SURAH)
    }

    /**
     * The next [count] pages to memorize, or an empty list once everything is memorized.
     * [recentlyMemorized] (the page most recently marked memorized, if known) decides which unit
     * the user is partway through when there are several.
     */
    fun suggest(
        memorized: Collection<Int>,
        direction: MemorizationDirection,
        memorizeBy: MemorizeBy,
        count: Int = 1,
        recentlyMemorized: Int? = null
    ): List<SuggestedPage> {
        val done = memorized.filter { it in 1..604 }.toMutableSet()
        val units = units(memorizeBy, direction)
        val result = mutableListOf<SuggestedPage>()
        repeat(count.coerceAtLeast(1)) {
            val unit = currentUnit(units, done, recentlyMemorized?.takeIf { result.isEmpty() } ?: result.lastOrNull()?.page)
                ?: return result
            val page = unit.pages.first { it !in done }
            result += SuggestedPage(page, label(unit, page))
            done += page
        }
        return result
    }

    private data class Unit(val kind: MemorizeBy, val number: Int, val pages: List<Int>)

    private fun units(memorizeBy: MemorizeBy, direction: MemorizationDirection): List<Unit> {
        val forward = when (memorizeBy) {
            MemorizeBy.SURAH -> QuranMetadata.surahs.map { surah ->
                Unit(MemorizeBy.SURAH, surah.number, surah.pageRange.filter { QuranMetadata.surahLinesOnPage(it, surah.number) > 0 })
            }
            MemorizeBy.JUZ -> (1..30).map { Unit(MemorizeBy.JUZ, it, QuranMetadata.pagesForJuz(it)) }
            MemorizeBy.PAGE -> (1..604).map { Unit(MemorizeBy.PAGE, it, listOf(it)) }
        }
        return if (direction == MemorizationDirection.FORWARD) forward else forward.reversed()
    }

    private fun currentUnit(units: List<Unit>, done: Set<Int>, recent: Int?): Unit? {
        val unfinished = units.filter { unit -> unit.pages.any { it !in done } }
        if (unfinished.isEmpty()) return null
        val started = unfinished.filter { unit -> unit.pages.any { it in done } && !unit.onlySharedPagesDone(done, units) }
        return started.firstOrNull { recent != null && recent in it.pages }
            ?: started.firstOrNull()
            ?: unfinished.first()
    }

    /**
     * A surah whose only memorized pages are ones it shares with a neighbour that is fully
     * memorized hasn't been started: memorizing An-Naba's page doesn't start the surah before it.
     */
    private fun Unit.onlySharedPagesDone(done: Set<Int>, all: List<Unit>): Boolean {
        if (kind != MemorizeBy.SURAH) return false
        return pages.filter { it in done }.all { page ->
            all.any { other -> other !== this && page in other.pages && other.pages.all { it in done } }
        }
    }

    private fun label(unit: Unit, page: Int): String {
        val surahsOnPage = QuranMetadata.referenceForPage(page).surahs
        val position = if (unit.pages.size > 1) " (${unit.pages.indexOf(page) + 1} of ${unit.pages.size})" else ""
        return when (unit.kind) {
            MemorizeBy.SURAH -> if (surahsOnPage.size > 1) {
                "Surahs ${surahsOnPage.joinToString(", ") { it.name }}, page $page$position"
            } else {
                "Surah ${surahsOnPage.first().name}, page $page$position"
            }
            MemorizeBy.JUZ -> "Juz ${unit.number}, page $page$position · ${surahsOnPage.joinToString(", ") { it.name }}"
            MemorizeBy.PAGE -> "Page $page · ${surahsOnPage.joinToString(", ") { it.name }}"
        }
    }

    fun describe(plan: MemorizationPlan, pagesPerDay: Int): String {
        val direction = if (plan.direction == MemorizationDirection.FORWARD) "forward" else "backward"
        val unit = when (plan.memorizeBy) {
            MemorizeBy.SURAH -> "surah by surah"
            MemorizeBy.JUZ -> "juz by juz"
            MemorizeBy.PAGE -> "page by page"
        }
        val perDay = if (pagesPerDay == 1) "1 page a day" else "$pagesPerDay pages a day"
        return "$direction, $unit, $perDay"
    }
}
