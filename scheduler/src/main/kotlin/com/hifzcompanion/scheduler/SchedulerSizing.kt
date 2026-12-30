package com.hifzcompanion.scheduler

import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** Recommended scheduler settings for a number of memorized pages. */
data class RecommendedSettings(val rotationDays: Int, val dailyGoal: Int)

/**
 * Derives every scheduler number from the number of memorized pages, so nothing depends on fixed
 * defaults that only suit a middle-sized hifz.
 *
 * Reference points (docs/overnight-decisions.md): a small hifz cycles every 5–7 days with a minimum of 3–5
 * pages; a middle one every 14 days; the whole Quran every 15 days at about 40 long-term pages a
 * day with a daily maximum of about 60. Long-term load tops out at about 40 pages a day: above that
 * the rotation gets longer instead.
 *
 * The fixed numbers here are amounts of Quran, in pages of which 20 make a juz. A mushaf with smaller
 * pages has more of them for the same amount, so `juzPages` ([SchedulerConfig.juzPages]) converts
 * between the two. Every page count passed in or returned is in the user's own pages.
 */
object SchedulerSizing {
    /** Pages in a juz for the fixed numbers here. */
    const val STANDARD_JUZ_PAGES = 20

    /** Most long-term standard pages a day before the rotation is lengthened instead ("about 40"). */
    const val MAX_LONG_TERM_PER_DAY = 41

    /** (memorized standard pages, rotation days) points; linear in between, flat after the last one. */
    private val rotationCurve = listOf(0 to 5, 20 to 5, 40 to 7, 80 to 10, 140 to 14)

    /** The user's own pages, [juzPages] to a juz, that hold as much as [standardPages]. */
    private fun ownPages(standardPages: Int, juzPages: Int): Int = standardPages * juzPages / STANDARD_JUZ_PAGES

    /** [MAX_LONG_TERM_PER_DAY] in the user's own pages. */
    fun maxLongTermPerDay(juzPages: Int): Int = ownPages(MAX_LONG_TERM_PER_DAY, juzPages)

    fun recommendedRotationDays(memorizedPages: Int, juzPages: Int = STANDARD_JUZ_PAGES): Int {
        val pages = memorizedPages.coerceAtLeast(0)
        val standardPages = pages * STANDARD_JUZ_PAGES.toDouble() / juzPages
        val base = rotationCurve.zipWithNext().firstOrNull { (_, upper) -> standardPages <= upper.first }
            ?.let { (lower, upper) ->
                val fraction = (standardPages - lower.first) / (upper.first - lower.first)
                (lower.second + fraction * (upper.second - lower.second)).roundToInt()
            }
            ?: rotationCurve.last().second
        return max(base, ceilDiv(pages, maxLongTermPerDay(juzPages)))
    }

    fun recommended(memorizedPages: Int, juzPages: Int = STANDARD_JUZ_PAGES): RecommendedSettings {
        val rotation = recommendedRotationDays(memorizedPages, juzPages)
        return RecommendedSettings(rotation, minimumLongTermPerDay(memorizedPages, rotation))
    }

    /** Fewest long-term pages a day that still bring every page up within [rotationDays]. */
    fun minimumLongTermPerDay(memorizedPages: Int, rotationDays: Int): Int =
        max(1, ceilDiv(memorizedPages.coerceAtLeast(0), rotationDays))

    /** The rotation a daily goal implies: how many days it takes to get through every page. */
    fun rotationForDailyGoal(memorizedPages: Int, dailyGoal: Int): Int =
        max(1, ceilDiv(memorizedPages.coerceAtLeast(1), dailyGoal.coerceAtLeast(1)))

    /** Long-term pages offered a day: the daily goal, but never fewer than the rotation needs. */
    fun longTermTarget(memorizedPages: Int, config: SchedulerConfig): Int =
        max(config.dailyGoal, minimumLongTermPerDay(memorizedPages, config.rotationDays))

    /**
     * On days with fewer pages than this, long-term pages are pulled forward ("Extra"). About half
     * the daily long-term target: 3 standard pages for a small hifz, 20 for the whole Quran.
     */
    fun minimumPages(memorizedPages: Int, config: SchedulerConfig): Int {
        val target = longTermTarget(memorizedPages, config)
        val halfTarget = ((target + 1) / 2).coerceIn(ownPages(3, config.juzPages), ownPages(20, config.juzPages))
        return min(max(1, memorizedPages), halfTarget)
    }

    /**
     * Most reviews offered in a day, all queues together. Sits above the long-term target to leave
     * room for new pages (which come up on many of their first 30 days) and recovery reviews.
     */
    fun dailyMaximum(memorizedPages: Int, config: SchedulerConfig): Int {
        val target = longTermTarget(memorizedPages, config)
        return target + max(ownPages(10, config.juzPages), (target + 1) / 2)
    }

    private fun ceilDiv(a: Int, b: Int) = (a + b - 1) / b
}
