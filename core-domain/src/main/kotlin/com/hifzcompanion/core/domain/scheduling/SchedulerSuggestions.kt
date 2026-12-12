package com.hifzcompanion.core.domain.scheduling

import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.scheduler.SchedulerConfig
import com.hifzcompanion.scheduler.SchedulerSizing
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.max

/** New values for the two scheduler settings, and why. */
data class SchedulerSuggestion(
    val rotationDays: Int,
    val dailyGoal: Int,
    val currentRotationDays: Int,
    val currentDailyGoal: Int,
    val memorizedPages: Int,
    val reason: String
) {
    val key: String get() = "$rotationDays/$dailyGoal"

    /** Only what changes, e.g. "Review cycle: 14 → 15 days. Daily goal: 44 → 41 pages." */
    val changes: String get() = buildList {
        if (rotationDays != currentRotationDays) add("Review cycle: $currentRotationDays → $rotationDays days.")
        if (dailyGoal != currentDailyGoal) add("Daily goal: $currentDailyGoal → $dailyGoal pages a day.")
    }.joinToString(" ")
}

/**
 * When to suggest scheduler settings from the number of memorized pages (docs/ROADMAP.md, "Set
 * scheduler settings from how much is memorized"). Always a suggestion: nothing here changes
 * settings by itself.
 */
object SchedulerSuggestions {
    const val MONTHLY_CHECK_DAYS = 30

    /** A juz (20 pages) or 10% of the memorized total, whichever is larger. */
    fun isSignificantChange(basisPages: Int, memorizedPages: Int): Boolean =
        abs(memorizedPages - basisPages) >= max(20, ceil(basisPages * 0.10).toInt())

    /** Long-term pages a day the scheduler actually offers with these settings. */
    internal fun longTermTarget(memorizedPages: Int, config: SchedulerConfig): Int =
        SchedulerSizing.longTermTarget(memorizedPages, config)

    /**
     * The recommended values whenever they differ from the current ones, whatever the timing or any
     * dismissal. Settings shows it as a quiet line, so the recommended plan can always be asked for.
     */
    fun recommendation(settings: UserSettings, memorizedPages: Int): SchedulerSuggestion? {
        if (!settings.onboardingCompleted || memorizedPages <= 0) return null
        val recommended = SchedulerSizing.recommended(memorizedPages)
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
        return longTermTarget(basis, settings.toSchedulerConfig()) > SchedulerSizing.recommended(basis).dailyGoal
    }

    /** The card: [recommendation], but only after a significant change or at the monthly check. */
    fun suggestion(settings: UserSettings, memorizedPages: Int, today: LocalDate): SchedulerSuggestion? {
        val recommended = recommendation(settings, memorizedPages) ?: return null
        // Someone who chose to do more isn't asked to do less; if it turns out to be too much, the
        // review-history suggestions catch it.
        if (recommended.dailyGoal < recommended.currentDailyGoal && higherGoalSetByHand(settings)) return null

        val basis = settings.schedulerSettingsBasisPages
        val significant = basis < 0 || isSignificantChange(basis, memorizedPages)
        if (!significant && recommended.key == settings.dismissedSchedulerSuggestion) return null
        val checkedOn = runCatching { LocalDate.parse(settings.schedulerSettingsCheckedOn) }.getOrNull()
        val monthlyDue = checkedOn == null || ChronoUnit.DAYS.between(checkedOn, today) >= MONTHLY_CHECK_DAYS
        if (!significant && !monthlyDue) return null

        val change = memorizedPages - basis
        val reason = when {
            basis < 0 -> "Based on the ${pages(memorizedPages)} you've memorized."
            change >= 20 && change % 20 == 0 -> "You've memorized ${change / 20} more juz since these were set."
            change > 0 -> "You've memorized ${pages(change)} more since these were set."
            change < 0 -> "You have ${pages(-change)} fewer memorized than when these were set."
            else -> "Based on the ${pages(memorizedPages)} you've memorized."
        }
        return recommended.copy(reason = reason)
    }

    /**
     * The suggested daily goal is always what the review cycle needs, so it is saved as 0 ("what
     * the cycle needs") and keeps up as pages are added.
     */
    fun accept(settings: UserSettings, suggestion: SchedulerSuggestion, today: LocalDate) = settings.copy(
        rotationDays = suggestion.rotationDays,
        dailyGoal = 0,
        schedulerSettingsBasisPages = suggestion.memorizedPages,
        schedulerSettingsCheckedOn = today.toString(),
        dismissedSchedulerSuggestion = ""
    )

    fun dismiss(settings: UserSettings, suggestion: SchedulerSuggestion, today: LocalDate) = settings.copy(
        schedulerSettingsBasisPages = suggestion.memorizedPages,
        schedulerSettingsCheckedOn = today.toString(),
        dismissedSchedulerSuggestion = suggestion.key
    )

    /** Settings changed by hand count as "set" for the next significant-change check. */
    fun setByHand(settings: UserSettings, memorizedPages: Int, today: LocalDate) = settings.copy(
        schedulerSettingsBasisPages = memorizedPages,
        schedulerSettingsCheckedOn = today.toString()
    )

    /** The matching review cycle for a daily goal the user just chose. */
    fun rotationFor(memorizedPages: Int, dailyGoal: Int): Int =
        SchedulerSizing.rotationForDailyGoal(memorizedPages, dailyGoal)

    /** The matching daily goal for a review cycle the user just chose. */
    fun dailyGoalFor(memorizedPages: Int, rotationDays: Int): Int =
        SchedulerSizing.minimumLongTermPerDay(memorizedPages, rotationDays)

    private fun pages(n: Int) = if (n == 1) "1 page" else "$n pages"
}

/** Settings for a new install with [memorizedPages] selected at onboarding. */
fun UserSettings.withRecommendedScheduler(memorizedPages: Int): UserSettings =
    copy(rotationDays = SchedulerSizing.recommendedRotationDays(memorizedPages), dailyGoal = 0)

/** Long-term pages a day these settings give for [memorizedPages]. */
fun UserSettings.effectiveDailyGoal(memorizedPages: Int): Int =
    SchedulerSuggestions.longTermTarget(memorizedPages, toSchedulerConfig())

fun describeReviewPlan(memorizedPages: Int, settings: UserSettings): String =
    reviewPlanLine(memorizedPages, settings.toSchedulerConfig())

/** One line describing the review plan, e.g. "About 41 pages a day, all 30 juz every 15 days". */
internal fun reviewPlanLine(memorizedPages: Int, config: SchedulerConfig): String {
    if (memorizedPages <= 0) return "Nothing to review yet"
    val goal = SchedulerSizing.longTermTarget(memorizedPages, config)
    val everything = if (memorizedPages >= 604) "all 30 juz" else "all $memorizedPages pages"
    val perDay = if (goal == 1) "1 page" else "$goal pages"
    val days = if (config.rotationDays == 1) "every day" else "every ${config.rotationDays} days"
    return "About $perDay a day, $everything $days"
}
