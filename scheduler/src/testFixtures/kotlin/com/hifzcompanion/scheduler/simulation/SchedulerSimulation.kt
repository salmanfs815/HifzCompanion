package com.hifzcompanion.scheduler.simulation

import com.hifzcompanion.scheduler.DueLoad
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.SchedulerSizing
import com.hifzcompanion.scheduler.SchedulerConfig
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import java.io.File
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/**
 * Simulates months of daily reviews against [HifzScheduler] the way the app drives it,
 * to see how evenly reviews are spread over time. Run with `gradlew :scheduler:simulateScheduler`;
 * results go to `scheduler/build/simulation`.
 *
 * Mirrors the app:
 * - Scheduler settings come from the number of memorized pages ([SchedulerSizing.recommended]),
 *   as onboarding sets them, unless a scenario gives its own.
 * - Onboarding makes every memorized page LONG_TERM, with first reviews spread across the
 *   rotation ([HifzScheduler.spreadFirstReviews], InitializeUserProgressUseCase).
 * - Each review is scheduled with the current long-term load ([DueLoad]), as RecordReviewUseCase does.
 * - The queue is recomputed after every review, limited to the daily maximum minus reviews
 *   already done today (GetDailyReviewTasksUseCase), and the user reviews it in order.
 * - Newly memorized pages are logged manually: NEW queue, rated Good, due tomorrow at the
 *   earliest, and the log counts toward today's reviews (LogManualReviewUseCase).
 *
 * Simplifications: ratings are random with fixed odds, independent of page strength; a user
 * who opens the app reviews until the queue is empty (or [Scenario.sessionLimit]).
 *
 * With a [SettingsCheck], the simulated user is offered new settings every [SettingsCheck.everyDays]
 * days and accepts them (the review-history suggestions, in core-domain's tests).
 */
data class RatingMix(val strong: Double, val good: Double, val weak: Double) {
    init {
        require(strong + good + weak <= 1.0)
    }

    fun pick(random: Random): ReviewResult {
        val roll = random.nextDouble()
        return when {
            roll < strong -> ReviewResult.STRONG
            roll < strong + good -> ReviewResult.GOOD
            roll < strong + good + weak -> ReviewResult.WEAK
            else -> ReviewResult.FAILED
        }
    }

    companion object {
        val MOSTLY_STRONG = RatingMix(strong = 0.80, good = 0.15, weak = 0.04)
        val MIXED = RatingMix(strong = 0.40, good = 0.35, weak = 0.18)
    }
}

data class Scenario(
    val name: String,
    val memorizedPages: Int,
    val ratings: RatingMix,
    val missedDayChance: Double = 0.0,
    val newPagesPerDay: Int = 0,
    /** Most pages the user reviews in a day; null reviews until the queue is empty. */
    val sessionLimit: Int? = null,
    val days: Int = 180,
    /** Null uses the settings onboarding would set for [memorizedPages]. */
    val explicitConfig: SchedulerConfig? = null,
    /** Pages in a juz of the mushaf [memorizedPages] are counted in. */
    val juzPages: Int = SchedulerSizing.STANDARD_JUZ_PAGES,
    val seed: Long = 42
) {
    val config: SchedulerConfig get() = explicitConfig ?: SchedulerSizing.recommended(memorizedPages, juzPages)
        .let { SchedulerConfig(rotationDays = it.rotationDays, dailyGoal = it.dailyGoal, juzPages = juzPages) }
}

data class DayStats(
    val day: Int,
    val date: LocalDate,
    val missed: Boolean,
    val memorized: Int,
    /** Pages due (next review today or earlier) before the day's session. */
    val dueAtStart: Int,
    val longTermDueAtStart: Int,
    val queueAtStart: Int,
    val reviewedRecovery: Int,
    val reviewedNew: Int,
    val reviewedLongTermDue: Int,
    /** Long-term pages pulled forward before their due date ("Extra" in the app). */
    val reviewedExtra: Int,
    val newlyMemorized: Int,
    /** Pages still due after the session. */
    val overdueAfter: Int,
    /** Long-term pages not reviewed for more than rotationDays at the end of the day. */
    val pastRotation: Int
) {
    val reviewed get() = reviewedRecovery + reviewedNew + reviewedLongTermDue + reviewedExtra
}

/** One review the simulated user made. */
data class SimulatedReview(
    val page: Int,
    val date: LocalDate,
    val result: ReviewResult,
    val queueType: QueueType,
    /** The log made when a page is marked memorized. */
    val memorizationLog: Boolean = false
)

/** New settings to accept, given everything so far; null keeps the current ones. */
fun interface SettingsCheck {
    fun check(today: LocalDate, reviews: List<SimulatedReview>, pages: Collection<Progress>, config: SchedulerConfig): SchedulerConfig?

    val everyDays: Int get() = 28
}

data class SimulationResult(
    val scenario: Scenario,
    val days: List<DayStats>,
    /** Days since the previous review (or since memorized), for every long-term review. */
    val longTermGaps: List<Int>,
    val reviews: List<SimulatedReview> = emptyList(),
    /** Settings in force from each date (the first entry is the starting settings). */
    val configs: List<Pair<LocalDate, SchedulerConfig>> = emptyList(),
    /** Long-term reviews later than the review cycle in force that day, by day. */
    val lateByDay: List<Int> = emptyList()
)

class Simulator(private val scenario: Scenario, private val settingsCheck: SettingsCheck? = null) {
    private val scheduler = HifzScheduler()
    private var config = scenario.config
    private val random = Random(scenario.seed)

    fun run(start: LocalDate = LocalDate.of(2027, 1, 4)): SimulationResult {
        val pages = HashMap<Int, Progress>()
        val firstReviews = scheduler.spreadFirstReviews((1..scenario.memorizedPages).toList(), emptyList(), start, config)
        (1..scenario.memorizedPages).forEach { page ->
            pages[page] = Progress(
                unitId = page,
                queueType = QueueType.LONG_TERM,
                stage = SchedulerStage.ROTATING,
                currentStep = 0,
                nextReviewDate = firstReviews.getValue(page),
                lastReviewDate = null,
                lastResult = null,
                dateMemorized = start
            )
        }
        var nextNewPage = scenario.memorizedPages + 1
        val stats = mutableListOf<DayStats>()
        val gaps = mutableListOf<Int>()
        val reviews = mutableListOf<SimulatedReview>()
        val configs = mutableListOf(start to config)
        val lateByDay = mutableListOf<Int>()

        for (day in 0 until scenario.days) {
            val today = start.plusDays(day.toLong())
            if (settingsCheck != null && day > 0 && day % settingsCheck.everyDays == 0) {
                settingsCheck.check(today, reviews, pages.values, config)?.takeIf { it != config }?.let {
                    config = it
                    configs += today to it
                }
            }
            var late = 0
            val missed = day > 0 && random.nextDouble() < scenario.missedDayChance
            val dueAtStart = pages.values.count { it.isDue(today) }
            val longTermDueAtStart = pages.values.count { it.isDue(today) && it.queueType == QueueType.LONG_TERM }
            var recovery = 0
            var new = 0
            var longTermDue = 0
            var extra = 0
            var memorizedToday = 0
            var queueAtStart = 0

            if (!missed) {
                repeat(scenario.newPagesPerDay) {
                    if (nextNewPage <= 604) {
                        pages[nextNewPage] = logNewlyMemorized(nextNewPage, today)
                        reviews += SimulatedReview(nextNewPage, today, ReviewResult.GOOD, QueueType.NEW, memorizationLog = true)
                        nextNewPage++
                        memorizedToday++
                    }
                }
                var completed = memorizedToday
                val memorizedCount = pages.values.count { it.active && it.dateMemorized != null }
                val maxDaily = scheduler.maximumDailyTasks(memorizedCount, config)
                val target = scheduler.calculateLongTermPagesPerDay(memorizedCount, config)
                while (true) {
                    if (scenario.sessionLimit != null && completed - memorizedToday >= scenario.sessionLimit) break
                    val queue = scheduler.getDailyTasks(
                        allProgress = pages.values.toList(),
                        today = today,
                        memorizedPagesCount = memorizedCount,
                        config = config
                    ).take((maxDaily - completed).coerceAtLeast(0))
                    if (completed == memorizedToday) queueAtStart = queue.size
                    val page = queue.firstOrNull() ?: break
                    when {
                        page.queueType == QueueType.RECOVERY_WEAK || page.queueType == QueueType.RECOVERY_FAILED -> recovery++
                        page.queueType == QueueType.NEW -> new++
                        page.nextReviewDate > today -> extra++
                        else -> longTermDue++
                    }
                    if (page.queueType == QueueType.LONG_TERM) {
                        val gap = daysBetween(page.lastReviewDate ?: page.dateMemorized!!, today)
                        gaps += gap
                        if (page.lastReviewDate != null && gap > config.rotationDays) late++
                    }
                    val load = DueLoad.from(pages.values, target, excludingUnitId = page.unitId)
                    val result = scenario.ratings.pick(random)
                    reviews += SimulatedReview(page.unitId, today, result, page.queueType)
                    pages[page.unitId] = scheduler.scheduleNext(page, result, today, config, load)
                    completed++
                }
            }

            lateByDay += late
            stats += DayStats(
                day = day + 1,
                date = today,
                missed = missed,
                memorized = pages.size,
                dueAtStart = dueAtStart,
                longTermDueAtStart = longTermDueAtStart,
                queueAtStart = queueAtStart,
                reviewedRecovery = recovery,
                reviewedNew = new,
                reviewedLongTermDue = longTermDue,
                reviewedExtra = extra,
                newlyMemorized = memorizedToday,
                overdueAfter = pages.values.count { it.isDue(today) },
                pastRotation = pages.values.count {
                    it.queueType == QueueType.LONG_TERM &&
                        daysBetween(it.lastReviewDate ?: it.dateMemorized!!, today) > config.rotationDays
                }
            )
        }
        return SimulationResult(scenario, stats, gaps, reviews, configs, lateByDay)
    }

    private fun Progress.isDue(today: LocalDate) =
        active && dateMemorized != null && lastReviewDate != today && nextReviewDate <= today

    private fun logNewlyMemorized(page: Int, today: LocalDate): Progress {
        val starting = Progress(
            unitId = page,
            queueType = QueueType.NEW,
            stage = SchedulerStage.NEW,
            currentStep = 0,
            nextReviewDate = today,
            lastReviewDate = null,
            lastResult = null,
            dateMemorized = today
        )
        val scheduled = scheduler.scheduleNext(starting, ReviewResult.GOOD, today, config)
        return if (scheduled.nextReviewDate <= today) scheduled.copy(nextReviewDate = today.plusDays(1)) else scheduled
    }

    private fun daysBetween(from: LocalDate, to: LocalDate) = ChronoUnit.DAYS.between(from, to).toInt()
}

val defaultScenarios = listOf(
    Scenario("2juz-strong", 40, RatingMix.MOSTLY_STRONG),
    Scenario("2juz-mixed", 40, RatingMix.MIXED),
    Scenario("2juz-strong-missed", 40, RatingMix.MOSTLY_STRONG, missedDayChance = 0.15),
    Scenario("2juz-strong-learning", 40, RatingMix.MOSTLY_STRONG, newPagesPerDay = 1),
    Scenario("15juz-strong", 300, RatingMix.MOSTLY_STRONG),
    Scenario("15juz-mixed", 300, RatingMix.MIXED),
    Scenario("15juz-strong-missed", 300, RatingMix.MOSTLY_STRONG, missedDayChance = 0.15),
    Scenario("30juz-strong", 604, RatingMix.MOSTLY_STRONG),
    Scenario("30juz-mixed", 604, RatingMix.MIXED),
    Scenario("30juz-strong-missed", 604, RatingMix.MOSTLY_STRONG, missedDayChance = 0.15),
    Scenario("1juz-strong", 20, RatingMix.MOSTLY_STRONG),
    Scenario("5juz-mixed", 100, RatingMix.MIXED),
    Scenario("15juz-strong-learning", 300, RatingMix.MOSTLY_STRONG, newPagesPerDay = 1),
    // The same amounts as 2juz and 30juz above, in the smaller pages of a 13-line mushaf.
    Scenario("2juz-strong-13lines", 56, RatingMix.MOSTLY_STRONG, juzPages = 28),
    Scenario("30juz-strong-13lines", 847, RatingMix.MOSTLY_STRONG, juzPages = 28),
    Scenario("30juz-mixed-13lines", 847, RatingMix.MIXED, juzPages = 28),
    // The old fixed default rotation, for comparison with the size-based one.
    Scenario("2juz-strong-14day", 40, RatingMix.MOSTLY_STRONG, explicitConfig = SchedulerConfig(rotationDays = 14)),
    Scenario("30juz-mixed-14day", 604, RatingMix.MIXED, explicitConfig = SchedulerConfig(rotationDays = 14))
)

fun SimulationResult.toCsv(): String = buildString {
    appendLine(
        "day,date,missed,memorized,due_at_start,long_term_due_at_start,queue_at_start," +
            "reviewed,recovery,new,long_term_due,extra,newly_memorized,overdue_after,past_rotation"
    )
    days.forEach {
        appendLine(
            listOf(
                it.day, it.date, it.missed, it.memorized, it.dueAtStart, it.longTermDueAtStart, it.queueAtStart,
                it.reviewed, it.reviewedRecovery, it.reviewedNew, it.reviewedLongTermDue, it.reviewedExtra,
                it.newlyMemorized, it.overdueAfter, it.pastRotation
            ).joinToString(",")
        )
    }
}

/** One Markdown table row of headline numbers, for days after [warmUpDays]. */
fun SimulationResult.summaryRow(warmUpDays: Int = 30): String {
    val steady = days.drop(warmUpDays).filter { !it.missed }
    val reviewed = steady.map { it.reviewed }
    val extraOnly = steady.count { it.reviewed > 0 && it.reviewedExtra == it.reviewed }
    val mostlyExtra = steady.count { it.reviewed > 0 && it.reviewedExtra * 2 > it.reviewed }
    val target = HifzScheduler().calculateLongTermPagesPerDay(scenario.memorizedPages, scenario.config)
    val sortedGaps = longTermGaps.sorted()
    val overRotation = longTermGaps.count { it > scenario.config.rotationDays }
    fun pct(n: Int, of: Int) = if (of == 0) "-" else "${(100.0 * n / of).toInt()}%"
    return listOf(
        scenario.name,
        scenario.config.rotationDays,
        target,
        "%.1f".format(reviewed.average()),
        "${reviewed.minOrNull()}–${reviewed.maxOrNull()}",
        "${steady.minOf { it.longTermDueAtStart }}–${steady.maxOf { it.longTermDueAtStart }}",
        "$extraOnly / ${steady.size}",
        "$mostlyExtra / ${steady.size}",
        days.maxOf { it.overdueAfter },
        days.indexOfFirst { it.overdueAfter == 0 }.let { if (it < 0) "never" else "${it + 1}" },
        sortedGaps.getOrNull(sortedGaps.size / 2) ?: "-",
        sortedGaps.lastOrNull() ?: "-",
        pct(overRotation, longTermGaps.size)
    ).joinToString(" | ", prefix = "| ", postfix = " |")
}

const val SUMMARY_HEADER =
    "| Scenario | Rotation | Target/day | Avg reviewed | Reviewed range | Long-term due at start | Extra-only days | Mostly-Extra days " +
        "| Max backlog | Backlog cleared on day | Median gap | Max gap | Long-term reviews past rotation |\n" +
        "|---|---|---|---|---|---|---|---|---|---|---|---|---|"

fun main(args: Array<String>) {
    val outDir = File(args.firstOrNull() ?: "build/simulation").apply { mkdirs() }
    val results = defaultScenarios.map { Simulator(it).run() }
    results.forEach { File(outDir, "${it.scenario.name}.csv").writeText(it.toCsv()) }
    val summary = buildString {
        appendLine("# Scheduler simulation")
        appendLine()
        appendLine("180 days per scenario, with the settings onboarding sets for that many memorized pages unless noted. Columns after \"Rotation\" cover days 31–180 the user opened the app, except backlog, which covers every day. Gaps are days between reviews of a long-term page.")
        appendLine()
        appendLine(SUMMARY_HEADER)
        results.forEach { appendLine(it.summaryRow()) }
    }
    File(outDir, "summary.md").writeText(summary)
    println(summary)
    println("CSV files written to ${outDir.absolutePath}")
}
