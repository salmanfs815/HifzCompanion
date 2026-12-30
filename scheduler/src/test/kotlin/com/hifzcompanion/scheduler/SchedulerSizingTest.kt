package com.hifzcompanion.scheduler

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SchedulerSizingTest {
    private fun config(pages: Int) = SchedulerSizing.recommended(pages).let { SchedulerConfig(it.rotationDays, it.dailyGoal) }

    @Test
    fun `small hifz cycles often with a small minimum`() {
        assertEquals(5, SchedulerSizing.recommendedRotationDays(10))
        assertEquals(5, SchedulerSizing.recommendedRotationDays(20))
        assertEquals(7, SchedulerSizing.recommendedRotationDays(40))
        val twoJuz = config(40)
        assertTrue(SchedulerSizing.minimumPages(40, twoJuz) in 3..5)
        assertTrue(SchedulerSizing.dailyMaximum(40, twoJuz) < 20)
    }

    @Test
    fun `middle hifz uses a 14-day rotation`() {
        assertEquals(14, SchedulerSizing.recommendedRotationDays(140))
        assertEquals(14, SchedulerSizing.recommendedRotationDays(300))
        assertEquals(14, SchedulerSizing.recommendedRotationDays(560))
    }

    @Test
    fun `whole Quran is about 40 pages a day over 15 days with a maximum of about 60`() {
        val whole = config(604)
        assertEquals(15, whole.rotationDays)
        assertEquals(41, SchedulerSizing.longTermTarget(604, whole))
        assertTrue(SchedulerSizing.dailyMaximum(604, whole) in 55..65)
        assertEquals(20, SchedulerSizing.minimumPages(604, whole))
    }

    @Test
    fun `long-term load never goes above about 40 a day and rotation never shrinks as pages grow`() {
        var previousRotation = 0
        for (pages in 0..604) {
            val config = config(pages)
            assertTrue(pages.toString(), SchedulerSizing.longTermTarget(pages, config) <= SchedulerSizing.MAX_LONG_TERM_PER_DAY)
            assertTrue(pages.toString(), config.rotationDays >= previousRotation)
            assertTrue(SchedulerSizing.dailyMaximum(pages, config) > SchedulerSizing.longTermTarget(pages, config))
            assertTrue(SchedulerSizing.minimumPages(pages, config) <= SchedulerSizing.longTermTarget(pages, config).coerceAtLeast(3))
            previousRotation = config.rotationDays
        }
    }

    @Test
    fun `daily goal and rotation imply each other`() {
        // 30 juz: 3 juz a day is a 10-day rotation; 20 pages a day is about 31 days.
        assertEquals(11, SchedulerSizing.rotationForDailyGoal(604, 60))
        assertEquals(31, SchedulerSizing.rotationForDailyGoal(604, 20))
        assertEquals(41, SchedulerSizing.minimumLongTermPerDay(604, 15))
    }

    /** 28 pages to a juz, as in a 13-line mushaf: the same rotation, at the same share of a juz a day. */
    @Test
    fun `the same amount in smaller pages gets the same plan`() {
        for (juz in 1..30) {
            val standard = SchedulerSizing.recommended(juz * 20)
            val smaller = SchedulerSizing.recommended(juz * 28, juzPages = 28)
            assertEquals("$juz juz", standard.rotationDays, smaller.rotationDays)
            val config = SchedulerConfig(standard.rotationDays, standard.dailyGoal)
            val smallerConfig = SchedulerConfig(smaller.rotationDays, smaller.dailyGoal, juzPages = 28)
            // Each is rounded to whole pages on the way, so they can be a few pages apart.
            fun assertSameAmount(pages: Int, smallerPages: Int) = assertEquals("$juz juz", pages * 1.4, smallerPages.toDouble(), 3.0)
            assertSameAmount(standard.dailyGoal, smaller.dailyGoal)
            assertSameAmount(SchedulerSizing.minimumPages(juz * 20, config), SchedulerSizing.minimumPages(juz * 28, smallerConfig))
            assertSameAmount(SchedulerSizing.dailyMaximum(juz * 20, config), SchedulerSizing.dailyMaximum(juz * 28, smallerConfig))
        }
    }

    @Test
    fun `whole Quran in 847 smaller pages is 57 a day over 15 days`() {
        val whole = SchedulerSizing.recommended(847, juzPages = 28)
        assertEquals(RecommendedSettings(rotationDays = 15, dailyGoal = 57), whole)
        val config = SchedulerConfig(whole.rotationDays, whole.dailyGoal, juzPages = 28)
        assertEquals(28, SchedulerSizing.minimumPages(847, config))
        assertEquals(86, SchedulerSizing.dailyMaximum(847, config))
        for (pages in 0..847) {
            assertTrue(pages.toString(), SchedulerSizing.recommended(pages, juzPages = 28).dailyGoal <= SchedulerSizing.maxLongTermPerDay(28))
        }
    }
}
