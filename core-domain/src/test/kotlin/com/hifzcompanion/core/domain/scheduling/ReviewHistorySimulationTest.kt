package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.scheduler.SchedulerConfig
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.simulation.RatingMix
import com.hifzcompanion.scheduler.simulation.Scenario
import com.hifzcompanion.scheduler.simulation.SettingsCheck
import com.hifzcompanion.scheduler.simulation.SimulatedReview
import com.hifzcompanion.scheduler.simulation.SimulationResult
import com.hifzcompanion.scheduler.simulation.Simulator
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.File
import java.time.LocalDate
import java.time.ZoneOffset

/**
 * The scheduler simulation with a user who accepts every review-history suggestion at the monthly
 * check (docs/review-history-suggestions.md, Testing). Writes a table to
 * build/simulation/history-summary.md for the CI run page.
 */
class ReviewHistorySimulationTest {
    private val zone = ZoneOffset.UTC

    /** What the app's card would offer every 4 weeks, accepted straight away. */
    private inner class AcceptHistorySuggestions(start: Scenario) : SettingsCheck {
        var settings = UserSettings(
            onboardingCompleted = true,
            rotationDays = start.config.rotationDays,
            dailyGoal = start.config.dailyGoal,
            schedulerSettingsBasisPages = start.memorizedPages
        )
        val checks = mutableListOf<HistoryCheck>()

        override fun check(today: LocalDate, reviews: List<SimulatedReview>, pages: Collection<Progress>, config: SchedulerConfig): SchedulerConfig? {
            val memorized = pages.count { it.active && it.dateMemorized != null }
            val stats = ReviewHistory.stats(reviews.toRecords(), pages.toList(), settings, memorized, today, zone)
            val check = SchedulerSuggestions.fromHistory(settings, memorized, stats)
            checks += check
            // Adding pages also brings suggestions from the memorized amount, as on the card.
            val changed = SchedulerSuggestions.isSignificantChange(settings.schedulerSettingsBasisPages, memorized, config.juzPages)
            val suggestion = (if (changed) SchedulerSuggestions.suggestion(settings, memorized, today, stats) else check.suggestion)
                ?: return null
            settings = SchedulerSuggestions.accept(settings, suggestion, today)
            return settings.toSchedulerConfig()
        }
    }

    private fun List<SimulatedReview>.toRecords() = mapIndexed { i, review ->
        ReviewRecord(
            id = i,
            pageId = review.page,
            timestamp = review.date.atStartOfDay(zone).plusHours(9).toInstant().toEpochMilli(),
            quality = review.result,
            reviewType = when {
                review.memorizationLog -> ReviewType.MANUAL
                review.queueType == QueueType.NEW -> ReviewType.NEW
                review.queueType == QueueType.LONG_TERM -> ReviewType.SCHEDULED
                else -> ReviewType.RECOVERY
            }
        )
    }

    private data class Outcome(val result: SimulationResult, val checks: List<HistoryCheck>) {
        /** Share of long-term reviews (with an earlier review) later than the cycle, over the last 4 weeks. */
        fun lateShareAtEnd(): Double {
            val from = result.days.last().date.minusDays(27)
            val late = result.days.zip(result.lateByDay).filter { it.first.date >= from }.sumOf { it.second }
            val measured = result.reviews.count { it.date >= from && it.queueType == QueueType.LONG_TERM }
            return if (measured == 0) 0.0 else late.toDouble() / measured
        }

        fun reviewsADayAtEnd(): Int = result.days.takeLast(28).filter { !it.missed }.map { it.reviewed }.average().toInt()

        fun lateShareFirstMonth(): Double {
            val until = result.days.first().date.plusDays(28 + 27)
            val from = until.minusDays(27)
            val late = result.days.zip(result.lateByDay).filter { it.first.date in from..until }.sumOf { it.second }
            val measured = result.reviews.count { it.date in from..until && it.queueType == QueueType.LONG_TERM }
            return if (measured == 0) 0.0 else late.toDouble() / measured
        }
    }

    private fun run(scenario: Scenario): Outcome {
        val accept = AcceptHistorySuggestions(scenario)
        val result = Simulator(scenario, accept).run()
        return Outcome(result, accept.checks)
    }

    private val scenarios = listOf(
        Scenario("15juz-strong", 300, RatingMix.MOSTLY_STRONG, days = 252),
        Scenario("15juz-mixed", 300, RatingMix.MIXED, days = 252),
        Scenario("15juz-strong-missed", 300, RatingMix.MOSTLY_STRONG, missedDayChance = 0.15, days = 252),
        Scenario("30juz-strong", 604, RatingMix.MOSTLY_STRONG, days = 252),
        Scenario("30juz-mixed", 604, RatingMix.MIXED, days = 252),
        Scenario("30juz-strong-missed", 604, RatingMix.MOSTLY_STRONG, missedDayChance = 0.15, days = 252),
        Scenario("5juz-mixed", 100, RatingMix.MIXED, days = 252),
        Scenario("2juz-mixed", 40, RatingMix.MIXED, days = 252),
        // Users who stop at a number of pages a day, below the recommended goal.
        Scenario("30juz-strong-30aday", 604, RatingMix.MOSTLY_STRONG, sessionLimit = 30, days = 252),
        Scenario("30juz-mixed-50aday", 604, RatingMix.MIXED, sessionLimit = 50, days = 252),
        Scenario("15juz-strong-15aday", 300, RatingMix.MOSTLY_STRONG, sessionLimit = 15, days = 252),
        Scenario("15juz-mixed-25aday", 300, RatingMix.MIXED, sessionLimit = 25, days = 252),
        // Still memorizing: the goal and the daily maximum grow along the way.
        Scenario("15juz-mixed-learning", 300, RatingMix.MIXED, newPagesPerDay = 1, days = 252),
        Scenario("5juz-mixed-learning", 100, RatingMix.MIXED, newPagesPerDay = 1, days = 252),
        Scenario("15juz-strong-learning", 300, RatingMix.MOSTLY_STRONG, newPagesPerDay = 1, days = 252)
    )

    private val outcomes by lazy { scenarios.parallelStream().map { it.name to run(it) }.toList().toMap() }

    @Test
    fun usersWhoKeepUpAreLeftAlone() {
        listOf("15juz-strong", "30juz-strong", "15juz-strong-missed").forEach {
            assertEquals(it, 1, outcomes.getValue(it).result.configs.size)
        }
    }

    @Test
    fun aLongerCycleBringsLateReviewsDownForUsersWhoStopEarly() {
        listOf("30juz-strong-30aday", "15juz-strong-15aday").forEach {
            val outcome = outcomes.getValue(it)
            assertTrue("$it: ${outcome.lateShareAtEnd()}", outcome.lateShareAtEnd() < 0.05)
            assertTrue(it, outcome.result.configs.last().second.rotationDays > outcome.result.configs.first().second.rotationDays)
        }
    }

    /** These users finish everything they're offered. Reading that as stopping early took one to a 60-day cycle. */
    @Test
    fun addingPagesIsNotMistakenForStoppingEarly() {
        listOf("15juz-mixed-learning", "5juz-mixed-learning", "15juz-strong-learning").forEach {
            assertTrue(it, outcomes.getValue(it).checks.none { check -> check.rule == HistoryRule.CANT_KEEP_UP })
        }
    }

    @Test
    fun settingsDoNotSwingBackAndForth() {
        // A shorter cycle that turns out too much may be lengthened once; after that it stays.
        outcomes.values.forEach { outcome ->
            val cycles = outcome.result.configs.map { it.second.rotationDays }
            val directions = cycles.zipWithNext { a, b -> b.compareTo(a) }.filter { it != 0 }
            val turns = directions.zipWithNext().count { (a, b) -> a != b }
            assertTrue("${outcome.result.scenario.name}: $cycles", turns <= 1)
        }
    }

    @Test
    fun aShorterCycleStopsAtHalfTheRecommendedOne() {
        // 2 juz: 7 days recommended, never below 4.
        assertEquals(4, outcomes.getValue("2juz-mixed").result.configs.minOf { it.second.rotationDays })
    }

    @Test
    fun writeSummary() {
        val outcomes = scenarios.map { outcomes.getValue(it.name) }
        val table = buildString {
            appendLine("# Review-history suggestions, simulated")
            appendLine()
            appendLine("252 days per scenario. Every 28 days the simulated user accepts whatever the review-history rules suggest. Late: long-term reviews later than the review cycle in force, over 4 weeks.")
            appendLine()
            appendLine("| Scenario | Rules applied, by month | Settings (cycle / goal) | Late, days 29–56 | Late, last 4 weeks | Reviews a day, last 4 weeks |")
            appendLine("|---|---|---|---|---|---|")
            outcomes.forEach { o ->
                val rules = o.checks.joinToString(", ") { it.rule?.name?.lowercase() ?: "-" }
                val settings = o.result.configs.joinToString(" → ") { (_, c) -> "${c.rotationDays}/${if (c.dailyGoal == 0) "cycle" else c.dailyGoal}" }
                appendLine("| ${o.result.scenario.name} | $rules | $settings | ${pct(o.lateShareFirstMonth())} | ${pct(o.lateShareAtEnd())} | ${o.reviewsADayAtEnd()} |")
            }
        }
        File("build/simulation").apply { mkdirs() }.resolve("history-summary.md").writeText(table)
        println(table)
    }

    private fun pct(x: Double) = "${(x * 100).toInt()}%"
}
