package ca.salmanfs.hifzcompanion.ui.summary

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ArrowDownward
import androidx.compose.material.icons.filled.ArrowUpward
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.hifzcompanion.core.domain.summary.Trend
import com.hifzcompanion.core.domain.summary.WeeklySummaryCard

/**
 * The week's revision against the week before. Shown on the dashboard on the weekly summary day,
 * with [onDismiss], and in Statistics without it. The first week has no arrows.
 */
@Composable
fun WeeklySummaryCardView(card: WeeklySummaryCard, modifier: Modifier = Modifier, onDismiss: (() -> Unit)? = null) {
    val summary = card.summary
    fun pages(count: Int) = if (count == 1) "1 page" else "$count pages"
    fun days(count: Int) = if (count == 1) "1 day" else "$count days"
    Card(
        modifier = modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.primaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(card.heading, style = MaterialTheme.typography.titleMedium, modifier = Modifier.weight(1f))
                if (onDismiss != null) {
                    IconButton(onClick = onDismiss) { Icon(Icons.Default.Close, contentDescription = "Dismiss weekly summary") }
                }
            }
            SummaryLine("Health score", "${summary.healthScore}%", card.healthTrend, higherIsBetter = true)
            if (summary.reviews > 0) {
                SummaryLine("Strong", "${summary.strongPercent}%", card.strongTrend, higherIsBetter = true)
                SummaryLine("Weak", "${summary.weakPercent}%", card.weakTrend, higherIsBetter = false)
                SummaryLine("Failed", "${summary.failedPercent}%", card.failedTrend, higherIsBetter = false)
            }
            Text(
                pages(summary.pagesReviewed) + " reviewed" + (card.pagesReviewedLastWeek?.let { " (last week $it)" } ?: ""),
                style = MaterialTheme.typography.bodyMedium
            )
            Text("${pages(summary.newlyMemorized)} newly memorized", style = MaterialTheme.typography.bodyMedium)
            Text(
                if (summary.daysWithoutReviews == 0) "Reviewed every day" else "${days(summary.daysWithoutReviews)} with no reviews",
                style = MaterialTheme.typography.bodyMedium
            )
        }
    }
}

@Composable
private fun SummaryLine(label: String, value: String, trend: Trend?, higherIsBetter: Boolean) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
        Text(value, style = MaterialTheme.typography.bodyMedium)
        when (trend) {
            Trend.UP, Trend.DOWN -> {
                val better = (trend == Trend.UP) == higherIsBetter
                Icon(
                    if (trend == Trend.UP) Icons.Default.ArrowUpward else Icons.Default.ArrowDownward,
                    contentDescription = if (trend == Trend.UP) "up from last week" else "down from last week",
                    tint = if (better) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.error,
                    modifier = Modifier.padding(start = 4.dp).size(16.dp)
                )
            }
            Trend.SAME, null -> Unit
        }
    }
}
