package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.scheduler.RecommendedSettings
import com.hifzcompanion.scheduler.SchedulerConfig
import com.hifzcompanion.scheduler.SchedulerSizing
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/** New values for the two scheduler settings, and why. */
data class SchedulerSuggestion(
    val rotationDays: Int,
    val dailyGoal: Int,
    val currentRotationDays: Int,
    val currentDailyGoal: Int,
    val memorizedPages: Int,
    val reason: String,
    /** For a suggestion from review history, the [UserSettings.rotationAdjustment] it sets; null keeps it. */
    val rotationAdjustment: Double? = null
) {
    val key: String get() = "$rotationDays/$dailyGoal"

    /** Only what changes, e.g. "Review cycle: 14 → 15 days. Daily goal: 44 → 41 pages." */
    val changes: String get() = buildList {
        if (rotationDays != currentRotationDays) add("Review cycle: $currentRotationDays → $rotationDays days.")
        if (dailyGoal != currentDailyGoal) add("Daily goal: $currentDailyGoal → $dailyGoal pages a day.")
    }.joinToString(" ")
}

/** Which review-history rule applied (docs/review-history-suggestions.md). */
enum class HistoryRule {
    /** Rule 1: reviews come late and the goal is usually missed. */
    CANT_KEEP_UP,
    /** Reviews come late, but because of missed days: no settings change helps. */
    MISSED_DAYS,
    /** Rule 2: many long-term reviews rated Weak or Failed. */
    STRUGGLING,
    /** Rule 3: well over the goal on most days, without slipping. */
    DOING_MORE
}

/** The rule that applied, if any, and what it suggests; null when nothing should change. */
data class HistoryCheck(val rule: HistoryRule?, val suggestion: SchedulerSuggestion?) {
    companion object {
        val NONE = HistoryCheck(null, null)
    }
}

/**
 * When to suggest scheduler settings: from the number of memorized pages (docs/overnight-decisions.md) and from
 * review history (docs/review-history-suggestions.md). Always a suggestion: nothing here changes
 * settings by itself.
 */
object SchedulerSuggestions {
    const val MONTHLY_CHECK_DAYS = 30

    /** Longest review cycle a suggestion goes to. */
    const val MAX_ROTATION_DAYS = 60

    /** Rule 1: share of long-term reviews later than the review cycle. */
    const val LATE_SHARE = 0.20

    /** Rule 1: slipping comes from missed days, not the settings, at this share of missed days. */
    const val MISSED_DAYS_SHARE = 0.25

    /** Rule 2: share of long-term reviews rated Weak or Failed. */
    const val WEAK_OR_FAILED_SHARE = 0.15

    /** Rule 2: how much shorter the suggested cycle is. */
    const val STRUGGLING_CYCLE_FACTOR = 0.8

    /** "Most days": share of days with reviews (rules 1 and 3). */
    const val MOST_DAYS = 0.60

    /** A juz ([juzPages]) or 10% of the memorized total, whichever is larger. */
    fun isSignificantChange(basisPages: Int, memorizedPages: Int, juzPages: Int): Boolean =
        abs(memorizedPages - basisPages) >= max(juzPages, ceil(basisPages * 0.10).toInt())

    /** Long-term pages a day the scheduler actually offers with these settings. */
    internal fun longTermTarget(memorizedPages: Int, config: SchedulerConfig): Int =
        SchedulerSizing.longTermTarget(memorizedPages, config)

    /**
     * The recommended values whenever they differ from the current ones, whatever the timing or any
     * dismissal. Settings shows it as a quiet line, so the recommended plan can always be asked for.
     */
    fun recommendation(settings: UserSettings, memorizedPages: Int): SchedulerSuggestion? {
        if (!settings.onboardingCompleted || memorizedPages <= 0) return null
        val recommended = recommendedFor(memorizedPages, settings.rotationAdjustment, settings.pageLayout.juzPages)
        val config = settings.toSchedulerConfig()
        val currentGoal = longTermTarget(memorizedPages, config)
        if (recommended.rotationDays == config.rotationDays && recommended.dailyGoal == currentGoal) return null
        return SchedulerSuggestion(
            rotationDays = recommended.rotationDays,
            dailyGoal = recommended.dailyGoal,
            currentRotationDays = config.rotationDays,
            currentDailyGoal = currentGoal,
            memorizedPages = memorizedPages,
            reason = "Recommended for ${pages(memorizedPages)}."
        )
    }

    /**
     * True when the user chose a higher daily goal than recommended, by hand: with a higher goal, or a
     * shorter cycle, which raises the goal too. Told from the settings alone: at the pages they were
     * set for, they give more pages a day than the recommendation for those pages.
     */
    fun higherGoalSetByHand(settings: UserSettings): Boolean {
        val basis = settings.schedulerSettingsBasisPages
        if (basis <= 0) return false
        return longTermTarget(basis, settings.toSchedulerConfig()) >
            recommendedFor(basis, settings.rotationAdjustment, settings.pageLayout.juzPages).dailyGoal
    }

    /**
     * The recommended settings for [memorizedPages], with the review cycle scaled by an accepted
     * review-history adjustment. A shorter cycle never needs more than the usual most long-term
     * pages a day, and a longer one stops at [MAX_ROTATION_DAYS].
     */
    fun recommendedFor(memorizedPages: Int, adjustment: Double, juzPages: Int): RecommendedSettings {
        val base = SchedulerSizing.recommended(memorizedPages, juzPages)
        if (adjustment == 1.0 || !(adjustment > 0.0) || adjustment.isInfinite()) return base
        val shortest = max(1, ceilDiv(memorizedPages.coerceAtLeast(0), SchedulerSizing.maxLongTermPerDay(juzPages)))
        val rotation = (base.rotationDays * adjustment).roundToInt()
            .coerceAtMost(max(MAX_ROTATION_DAYS, base.rotationDays))
            .coerceAtLeast(shortest)
        return RecommendedSettings(rotation, SchedulerSizing.minimumLongTermPerDay(memorizedPages, rotation))
    }

    /**
     * What the last 4 weeks of reviews suggest, by the first rule that applies. Only rule 1 may
     * lower the daily goal. Nothing applies without enough history.
     */
    fun fromHistory(settings: UserSettings, memorizedPages: Int, history: ReviewHistoryStats?): HistoryCheck {
        if (history == null || !history.isEnough || memorizedPages <= 0) return HistoryCheck.NONE
        val config = settings.toSchedulerConfig()
        val currentGoal = longTermTarget(memorizedPages, config)
        val recommendedRotation = SchedulerSizing.recommendedRotationDays(memorizedPages, config.juzPages)
        fun change(rotation: Int, goal: Int, reason: String) =
            if (rotation == config.rotationDays && goal == currentGoal) null
            else SchedulerSuggestion(
                rotationDays = rotation,
                dailyGoal = goal,
                currentRotationDays = config.rotationDays,
                currentDailyGoal = currentGoal,
                memorizedPages = memorizedPages,
                reason = reason,
                rotationAdjustment = rotation.toDouble() / recommendedRotation
            )

        val slipping = history.lateShare >= LATE_SHARE
        if (slipping) {
            val counted = history.reviewDays + history.missedDays
            if (counted > 0 && history.missedDays >= counted * MISSED_DAYS_SHARE) return HistoryCheck(HistoryRule.MISSED_DAYS, null)
            if (history.belowTargetShare >= MOST_DAYS) {
                val load = history.typicalLongTermLoad.coerceAtLeast(1)
                val rotation = max(config.rotationDays, min(MAX_ROTATION_DAYS, ceilDiv(memorizedPages, load)))
                val goal = SchedulerSizing.minimumLongTermPerDay(memorizedPages, rotation)
                val reason = if (rotation > config.rotationDays) {
                    "On a typical day you review about ${pages(load)}, so a $rotation-day cycle fits better than ${config.rotationDays}."
                } else {
                    "On a typical day you review about ${pages(load)}, so a goal of $goal fits better than $currentGoal."
                }
                return HistoryCheck(HistoryRule.CANT_KEEP_UP, change(rotation, goal, reason))
            }
        }
        if (history.weakOrFailedShare >= WEAK_OR_FAILED_SHARE) {
            // A cycle lengthened because the goal was usually missed isn't shortened again: the
            // next month would only bring rule 1 back, and the settings would swing every month.
            if (settings.rotationAdjustment > 1.0) return HistoryCheck(HistoryRule.STRUGGLING, null)
            // Never below half the recommended cycle, however many months the ratings stay low.
            val shortest = (recommendedRotation + 1) / 2
            val rotation = min(config.rotationDays - 1, (config.rotationDays * STRUGGLING_CYCLE_FACTOR).roundToInt())
                .coerceAtLeast(shortest)
            val need = SchedulerSizing.minimumLongTermPerDay(memorizedPages, rotation)
            val oneIn = (1 / history.weakOrFailedShare).roundToInt().coerceAtLeast(2)
            val suggestion = if (rotation < config.rotationDays && need <= SchedulerSizing.maxLongTermPerDay(config.juzPages)) {
                change(
                    rotation, max(need, currentGoal),
                    "About 1 in $oneIn long-term reviews came back Weak or Failed, so reviewing pages more often should help."
                )
            } else null
            return HistoryCheck(HistoryRule.STRUGGLING, suggestion)
        }
        if (!slipping && history.wellOverTargetShare >= MOST_DAYS) {
            val goal = history.typicalLongTermLoad
            val suggestion = if (goal > currentGoal) {
                val rotation = SchedulerSizing.rotationForDailyGoal(memorizedPages, goal).coerceAtMost(config.rotationDays)
                change(rotation, goal, "You've been reviewing about ${pages(goal)} a day, more than your goal of $currentGoal.")
            } else null
            return HistoryCheck(HistoryRule.DOING_MORE, suggestion)
        }
        return HistoryCheck.NONE
    }

    /**
     * The card, after a significant change in memorized pages or at the monthly check. Review
     * history ([fromHistory]) wins over the memorized amount when a rule applies; when the pages
     * also changed, the card gives both reasons.
     */
    fun suggestion(
        settings: UserSettings,
        memorizedPages: Int,
        today: LocalDate,
        history: ReviewHistoryStats? = null
    ): SchedulerSuggestion? {
        if (!settings.onboardingCompleted || memorizedPages <= 0) return null
        val basis = settings.schedulerSettingsBasisPages
        val juzPages = settings.pageLayout.juzPages
        val significant = basis < 0 || isSignificantChange(basis, memorizedPages, juzPages)
        if (!significant && !isMonthlyCheckDue(settings, today)) return null

        val fromHistory = fromHistory(settings, memorizedPages, history)
        val amountReason = amountReason(basis, memorizedPages, juzPages)
        val chosen = when {
            fromHistory.suggestion != null -> fromHistory.suggestion.copy(
                reason = if (significant && basis >= 0) "$amountReason ${fromHistory.suggestion.reason}" else fromHistory.suggestion.reason
            )
            // A rule applied but nothing should change: the monthly check doesn't pull the other way.
            fromHistory.rule != null && !significant -> return null
            else -> fromAmount(settings, memorizedPages)?.copy(reason = amountReason) ?: return null
        }
        if (!significant && chosen.key == settings.dismissedSchedulerSuggestion) return null
        return chosen
    }

    /** The monthly check is due when nothing was set, suggested or checked for [MONTHLY_CHECK_DAYS]. */
    fun isMonthlyCheckDue(settings: UserSettings, today: LocalDate): Boolean {
        val checkedOn = runCatching { LocalDate.parse(settings.schedulerSettingsCheckedOn) }.getOrNull()
        return checkedOn == null || ChronoUnit.DAYS.between(checkedOn, today) >= MONTHLY_CHECK_DAYS
    }

    /** Whether the card could show today, so review history is only worked out when it's needed. */
    fun isCheckDue(settings: UserSettings, memorizedPages: Int, today: LocalDate): Boolean {
        if (!settings.onboardingCompleted || memorizedPages <= 0) return false
        val basis = settings.schedulerSettingsBasisPages
        return basis < 0 || isSignificantChange(basis, memorizedPages, settings.pageLayout.juzPages) ||
            isMonthlyCheckDue(settings, today)
    }

    private fun fromAmount(settings: UserSettings, memorizedPages: Int): SchedulerSuggestion? {
        val recommended = recommendation(settings, memorizedPages) ?: return null
        // Someone who chose to do more isn't asked to do less; if it turns out to be too much, the
        // review-history suggestions catch it.
        if (recommended.dailyGoal < recommended.currentDailyGoal && higherGoalSetByHand(settings)) return null
        return recommended
    }

    private fun amountReason(basis: Int, memorizedPages: Int, juzPages: Int): String {
        val change = memorizedPages - basis
        return when {
            basis < 0 -> "Based on the ${pages(memorizedPages)} you've memorized."
            change >= juzPages && change % juzPages == 0 -> "You've memorized ${change / juzPages} more juz since these were set."
            change > 0 -> "You've memorized ${pages(change)} more since these were set."
            change < 0 -> "You have ${pages(-change)} fewer memorized than when these were set."
            else -> "Based on the ${pages(memorizedPages)} you've memorized."
        }
    }

    /**
     * A suggested daily goal that is what the review cycle needs is saved as 0 ("what the cycle
     * needs"), so it keeps up as pages are added.
     */
    fun accept(settings: UserSettings, suggestion: SchedulerSuggestion, today: LocalDate) = settings.copy(
        rotationDays = suggestion.rotationDays,
        // A goal above what the cycle needs (from review history) is kept as a number.
        dailyGoal = if (suggestion.dailyGoal > SchedulerSizing.minimumLongTermPerDay(suggestion.memorizedPages, suggestion.rotationDays)) {
            suggestion.dailyGoal
        } else 0,
        schedulerSettingsBasisPages = suggestion.memorizedPages,
        schedulerSettingsCheckedOn = today.toString(),
        schedulerSettingsChangedOn = today.toString(),
        dismissedSchedulerSuggestion = "",
        rotationAdjustment = suggestion.rotationAdjustment ?: settings.rotationAdjustment
    )

    fun dismiss(settings: UserSettings, suggestion: SchedulerSuggestion, today: LocalDate) = settings.copy(
        schedulerSettingsBasisPages = suggestion.memorizedPages,
        schedulerSettingsCheckedOn = today.toString(),
        dismissedSchedulerSuggestion = suggestion.key
    )

    /** Settings changed by hand count as "set" for the next significant-change check. */
    fun setByHand(settings: UserSettings, memorizedPages: Int, today: LocalDate) = settings.copy(
        schedulerSettingsBasisPages = memorizedPages,
        schedulerSettingsCheckedOn = today.toString(),
        schedulerSettingsChangedOn = today.toString()
    )

    /** The matching review cycle for a daily goal the user just chose. */
    fun rotationFor(memorizedPages: Int, dailyGoal: Int): Int =
        SchedulerSizing.rotationForDailyGoal(memorizedPages, dailyGoal)

    /** The matching daily goal for a review cycle the user just chose. */
    fun dailyGoalFor(memorizedPages: Int, rotationDays: Int): Int =
        SchedulerSizing.minimumLongTermPerDay(memorizedPages, rotationDays)

    private fun pages(n: Int) = if (n == 1) "1 page" else "$n pages"

    private fun ceilDiv(a: Int, b: Int) = (a + b - 1) / b
}

/** Settings for a new install with [memorizedPages] selected at onboarding. */
fun UserSettings.withRecommendedScheduler(memorizedPages: Int): UserSettings =
    copy(
        rotationDays = SchedulerSuggestions.recommendedFor(memorizedPages, rotationAdjustment, pageLayout.juzPages).rotationDays,
        dailyGoal = 0
    )

/** Long-term pages a day these settings give for [memorizedPages]. */
fun UserSettings.effectiveDailyGoal(memorizedPages: Int): Int =
    SchedulerSuggestions.longTermTarget(memorizedPages, toSchedulerConfig())

fun describeReviewPlan(memorizedPages: Int, settings: UserSettings): String =
    reviewPlanLine(memorizedPages, settings.toSchedulerConfig(), settings.pageLayout.pageCount)

/** One line describing the review plan, e.g. "About 41 pages a day, all 30 juz every 15 days". */
internal fun reviewPlanLine(memorizedPages: Int, config: SchedulerConfig, allPages: Int): String {
    if (memorizedPages <= 0) return "Nothing to review yet"
    val goal = SchedulerSizing.longTermTarget(memorizedPages, config)
    val everything = if (memorizedPages >= allPages) "all 30 juz" else "all $memorizedPages pages"
    val perDay = if (goal == 1) "1 page" else "$goal pages"
    val days = if (config.rotationDays == 1) "every day" else "every ${config.rotationDays} days"
    return "About $perDay a day, $everything $days"
}
