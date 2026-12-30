package com.hifzcompanion.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Slider
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.scheduling.ReviewHistoryStats
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestion
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestions
import com.hifzcompanion.core.domain.scheduling.describeReviewPlan
import com.hifzcompanion.core.domain.scheduling.effectiveDailyGoal
import kotlin.math.roundToInt

/**
 * The two scheduler settings a user thinks in, linked: review cycle and daily goal. Everything else
 * (daily maximum, minimum pages, step lists) is derived by the scheduler.
 */
@Composable
fun SchedulerSettingsSection(
    settings: UserSettings,
    memorizedPages: Int,
    suggestion: SchedulerSuggestion?,
    onAcceptSuggestion: (SchedulerSuggestion) -> Unit,
    onDismissSuggestion: (SchedulerSuggestion) -> Unit,
    onRotationDays: (Int) -> Unit,
    onDailyGoal: (Int) -> Unit,
    history: ReviewHistoryStats? = null
) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(
            describeReviewPlan(memorizedPages, settings) + ".",
            style = MaterialTheme.typography.bodyMedium
        )
        history?.let { historyLine(it) }?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
        suggestion?.let { SchedulerSuggestionCard(it, onAcceptSuggestion, onDismissSuggestion) }

        val effectiveGoal = settings.effectiveDailyGoal(memorizedPages)
        CommittedSlider(
            label = { "Review cycle: ${days(it)}" },
            description = "Every memorized page comes up for review at least once in this many days, whatever its last rating.",
            value = settings.rotationDays,
            range = 3..60,
            onCommit = onRotationDays
        )
        CommittedSlider(
            label = { "Daily goal: ${pages(it)}" },
            description = "Long-term pages to review each day. The review cycle sets the least this can be: " +
                "${pages(SchedulerSuggestions.dailyGoalFor(memorizedPages, settings.rotationDays))} a day for ${days(settings.rotationDays)}.",
            value = effectiveGoal,
            // Up to 3 juz a day: 60 pages, or 84 of the smaller 13-line pages.
            range = 1..maxOf(3 * settings.pageLayout.juzPages, effectiveGoal),
            onCommit = onDailyGoal
        )
        LinkedSettingHint(settings, memorizedPages, effectiveGoal, onRotationDays)
        // The card above offers the same values, so the quiet line waits until it's gone.
        if (suggestion == null) {
            SchedulerSuggestions.recommendation(settings, memorizedPages)?.let { RecommendedPlanLine(it, onAcceptSuggestion) }
        }
    }
}

/**
 * What the review-history suggestions go by, so it's clear why nothing is suggested, e.g. "Last 4
 * weeks: about 38 long-term pages on a typical day, 3% late, 6% Weak or Failed." Null until there
 * are enough reviews to mean something.
 */
internal fun historyLine(history: ReviewHistoryStats): String? {
    if (!history.hasEnoughReviews) return null
    fun percent(share: Double) = "${(share * 100).roundToInt()}%"
    val load = history.typicalLongTermLoad
    return "Last 4 weeks: about $load long-term ${if (load == 1) "page" else "pages"} on a typical day, " +
        "${percent(history.lateShare)} late, ${percent(history.weakOrFailedShare)} Weak or Failed."
}

/** The recommended values, always available but never pushed: no card, no notification. */
@Composable
private fun RecommendedPlanLine(recommended: SchedulerSuggestion, onAccept: (SchedulerSuggestion) -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(
            "Recommended for ${pages(recommended.memorizedPages)}: ${recommended.rotationDays}-day cycle, " +
                "${pages(recommended.dailyGoal)} a day",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.weight(1f)
        )
        TextButton(onClick = { onAccept(recommended) }) { Text("Use these") }
    }
}

/** After a daily goal is chosen by hand, offers the review cycle that matches it. */
@Composable
private fun LinkedSettingHint(settings: UserSettings, memorizedPages: Int, effectiveGoal: Int, onRotationDays: (Int) -> Unit) {
    if (memorizedPages <= 0 || settings.dailyGoal <= 0) return
    val matching = SchedulerSuggestions.rotationFor(memorizedPages, settings.dailyGoal).coerceIn(1, 365)
    if (matching == settings.rotationDays) return
    val text = if (settings.dailyGoal < effectiveGoal) {
        "A ${days(settings.rotationDays)} cycle still needs ${pages(effectiveGoal)} a day. " +
            "To review ${pages(settings.dailyGoal)} a day, use a ${days(matching)} cycle."
    } else {
        "At ${pages(settings.dailyGoal)} a day, everything is reviewed in about ${days(matching)}. " +
            "A matching cycle avoids days of \"Extra\" pages."
    }
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceVariant)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(text, style = MaterialTheme.typography.bodyMedium)
            TextButton(onClick = { onRotationDays(matching) }) { Text("Use a ${days(matching)} cycle") }
        }
    }
}

@Composable
private fun SchedulerSuggestionCard(
    suggestion: SchedulerSuggestion,
    onAccept: (SchedulerSuggestion) -> Unit,
    onDismiss: (SchedulerSuggestion) -> Unit
) {
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Suggested review plan", style = MaterialTheme.typography.titleMedium)
            Text(suggestion.reason, style = MaterialTheme.typography.bodyMedium)
            Text(
                suggestion.changes,
                style = MaterialTheme.typography.bodyMedium
            )
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = { onDismiss(suggestion) }) { Text("Not now") }
                TextButton(onClick = { onAccept(suggestion) }) { Text("Use these") }
            }
        }
    }
}

/** A slider that saves when released, so the linked hint doesn't flicker while dragging. */
@Composable
private fun CommittedSlider(
    label: (Int) -> String,
    description: String,
    value: Int,
    range: IntRange,
    onCommit: (Int) -> Unit
) {
    var dragging by remember(value) { mutableFloatStateOf(value.toFloat()) }
    val shown = dragging.roundToInt().coerceIn(range)
    Column {
        Text(label(shown))
        Text(description, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Slider(
            value = dragging.coerceIn(range.first.toFloat(), range.last.toFloat()),
            onValueChange = { dragging = it },
            onValueChangeFinished = { if (shown != value) onCommit(shown) },
            valueRange = range.first.toFloat()..range.last.toFloat()
        )
    }
}

private fun days(n: Int) = if (n == 1) "1 day" else "$n days"
private fun pages(n: Int) = if (n == 1) "1 page" else "$n pages"
