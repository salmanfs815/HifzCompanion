package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.MemorizationDirection.BACKWARD
import com.hifzcompanion.core.domain.models.MemorizationDirection.FORWARD
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.quran.PageLayouts
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class NextPageSuggesterTest {
    private val layout = PageLayouts.madinah
    private val juzAmma = layout.pagesForJuz(30)
    private val mulk = layout.surahs[66].pageRange.toList()

    @Test
    fun nothingMemorizedStartsBackwardFromAnNasSurahBySurah() {
        assertEquals(MemorizationPlan(BACKWARD, MemorizeBy.SURAH), NextPageSuggester.infer(emptyList(), layout))
        val first = NextPageSuggester.suggest(emptyList(), BACKWARD, MemorizeBy.SURAH, layout).single()
        assertEquals(604, first.page)
        assertTrue(first.label, first.label.contains("An-Nas"))
    }

    @Test
    fun wholeJuzFromTheBackInfersBackwardJuzByJuz() {
        assertEquals(MemorizationPlan(BACKWARD, MemorizeBy.JUZ), NextPageSuggester.infer(juzAmma, layout))
        val next = NextPageSuggester.suggest(juzAmma, BACKWARD, MemorizeBy.JUZ, layout).single()
        assertEquals(layout.pagesForJuz(29).first(), next.page)
        assertTrue(next.label, next.label.startsWith("Juz 29, page ${next.page} (1 of "))
    }

    @Test
    fun firstPagesOfAlBaqarahInferForwardSurahBySurah() {
        assertEquals(MemorizationPlan(FORWARD, MemorizeBy.SURAH), NextPageSuggester.infer((1..10).toList(), layout))
        assertEquals(11, NextPageSuggester.suggest((1..10).toList(), FORWARD, MemorizeBy.SURAH, layout).single().page)
    }

    @Test
    fun finishesTheSurahInProgressThenGoesOnInDirectionWithPagesFrontToBack() {
        val memorized = juzAmma + mulk.first()
        val next = NextPageSuggester.suggest(memorized, BACKWARD, MemorizeBy.SURAH, layout, count = mulk.size)
        assertEquals(mulk.drop(1), next.take(mulk.size - 1).map { it.page })
        assertEquals("Surah Al-Mulk, page ${mulk[1]} (2 of ${mulk.size})", next.first().label)
    }

    @Test
    fun fillsGapsBeforeLaterUnits() {
        // Juz 'Amma and Al-Mulk memorized, Al-Qalam to Al-Mursalat missing: going backward, the first
        // surah not fully memorized is Al-Mursalat, even though Al-Mulk further on is done.
        val next = NextPageSuggester.suggest(juzAmma + mulk, BACKWARD, MemorizeBy.SURAH, layout).single()
        assertEquals("Surah Al-Mursalat, page ${layout.surahs[76].pageRange.first()} (1 of 2)", next.label)
    }

    @Test
    fun sharedPagesNameEverySurahOnThem() {
        val page604 = NextPageSuggester.suggest(emptyList(), BACKWARD, MemorizeBy.SURAH, layout).single()
        assertTrue(page604.label, page604.label.startsWith("Surahs "))
        assertTrue(page604.label.contains("Al-Falaq"))
    }

    @Test
    fun suggestsPagesPerDayAndNothingOnceEverythingIsMemorized() {
        assertEquals(listOf(604, 603), NextPageSuggester.suggest(emptyList(), BACKWARD, MemorizeBy.PAGE, layout, count = 2).map { it.page })
        assertTrue(NextPageSuggester.suggest((1..604).toList(), FORWARD, MemorizeBy.SURAH, layout).isEmpty())
    }

    @Test
    fun planLine() {
        assertEquals("backward, surah by surah, 1 page a day", NextPageSuggester.describe(MemorizationPlan(BACKWARD, MemorizeBy.SURAH), 1))
    }
}
