package ca.salmanfs.hifzcompanion.ui.statistics

import com.hifzcompanion.core.ui.FitText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.core.domain.usecase.GetDashboardStatsUseCase
import com.hifzcompanion.core.domain.usecase.HealthBreakdown
import com.hifzcompanion.core.domain.usecase.GetLatestWeeklySummaryUseCase
import ca.salmanfs.hifzcompanion.ui.summary.WeeklySummaryCardView
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import com.hifzcompanion.analytics.HifzAnalytics
import ca.salmanfs.hifzcompanion.ui.components.dayCount
import ca.salmanfs.hifzcompanion.ui.components.pageCount

@HiltViewModel
class StatisticsViewModel @Inject constructor(
    getStats: GetDashboardStatsUseCase,
    getLatestWeeklySummary: GetLatestWeeklySummaryUseCase
) : ViewModel() {
    val stats = getStats().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    /** The latest saved week, kept here after the summary day. */
    val weeklySummary = getLatestWeeklySummary().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun StatisticsScreen(viewModel: StatisticsViewModel, onBack: () -> Unit) {
    val stats = viewModel.stats.collectAsStateWithLifecycle().value
    val weeklySummary = viewModel.weeklySummary.collectAsStateWithLifecycle().value
    val locale = LocalConfiguration.current.locales[0]
    Scaffold(topBar = {
        TopAppBar(
            title = { FitText("Statistics", maxLines = 2) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
        )
    }) { padding ->
        if (stats == null) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
        } else {
            val reviewed = stats.averageQuality > 0
            val values = listOf(
                Stat("Pages memorized", stats.totalMemorizedPages.toString()),
                Stat("Overdue pages", stats.backlogCount.toString()),
                Stat("Current streak", dayCount(stats.currentStreak)),
                Stat("Longest streak", dayCount(stats.longestStreak)),
                Stat("Days without a review", stats.missedReviewDays.toString(), "Since your first review"),
                Stat("Pages a day", String.format(locale, "%.1f", stats.averageReviewsPerDay), "On average"),
                Stat("Typical rating", HifzAnalytics.qualityLabel(stats.averageQuality).takeIf { reviewed } ?: "–", if (reviewed) null else "No reviews yet")
            )
            LazyVerticalGrid(
                columns = GridCells.Adaptive(160.dp),
                modifier = Modifier.fillMaxSize().padding(padding).padding(16.dp),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                // First, since the dashboard's Health score card opens this screen.
                if (stats.totalMemorizedPages > 0) item(span = { GridItemSpan(maxLineSpan) }) { HealthCard(stats.health) }
                items(values) { (label, value, detail) ->
                    ElevatedCard { Column(Modifier.fillMaxWidth().padding(16.dp).semantics(mergeDescendants = true) {}) {
                        Text(label, style = MaterialTheme.typography.labelLarge)
                        Text(value, style = MaterialTheme.typography.headlineSmall)
                        if (detail != null) Text(detail, style = MaterialTheme.typography.bodySmall)
                    } }
                }
                weeklySummary?.let { card ->
                    item(span = { GridItemSpan(maxLineSpan) }) { WeeklySummaryCardView(card) }
                }
            }
        }
    }
}

private data class Stat(val label: String, val value: String, val detail: String? = null)

@Composable
private fun HealthCard(health: HealthBreakdown) {
    val tips = healthTips(health)
    OutlinedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.semantics(mergeDescendants = true) {}) {
                Text("Health score", style = MaterialTheme.typography.labelLarge)
                Text("${health.score}%", style = MaterialTheme.typography.headlineMedium)
                Text(HifzAnalytics.healthLabel(health.score), style = MaterialTheme.typography.titleMedium)
            }
            Text(healthMessage(health.score), style = MaterialTheme.typography.bodyMedium)
            HealthPart("On schedule", health.onSchedule, HealthBreakdown.SCHEDULE_POINTS)
            HealthPart("Recall strength", health.recall, HealthBreakdown.RECALL_POINTS)
            HealthPart("Daily consistency", health.consistency, HealthBreakdown.CONSISTENCY_POINTS)
            if (tips.isNotEmpty()) {
                Text("How to improve", style = MaterialTheme.typography.labelLarge)
                tips.forEach { tip -> Text("• $tip", style = MaterialTheme.typography.bodyMedium) }
            }
        }
    }
}

@Composable
private fun HealthPart(label: String, fraction: Double, points: Int) {
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            Text(label, style = MaterialTheme.typography.bodyMedium)
            Text("${(fraction * points).toInt()} / $points", style = MaterialTheme.typography.bodyMedium)
        }
        LinearProgressIndicator(progress = { fraction.toFloat() }, modifier = Modifier.fillMaxWidth())
    }
}

private fun healthMessage(score: Int): String = when {
    score >= 90 -> "MashaAllah, your revision is in excellent shape. Keep up the steady routine."
    score >= 75 -> "Good, steady work. A little attention to the points below will take you to excellent."
    score >= 60 -> "Your memorization needs some attention. Small, steady steps will bring it back."
    else -> "Every hafiz goes through difficult stretches. Start small today: consistency rebuilds strength."
}

/** Tips for the parts losing at least two points, the costliest first. */
private fun healthTips(health: HealthBreakdown): List<String> {
    return listOf(
        (1 - health.onSchedule) * HealthBreakdown.SCHEDULE_POINTS to
            "${pageCount(health.overduePages)} overdue. Clear a few extra each day, oldest first, rather than all at once.",
        (1 - health.recall) * HealthBreakdown.RECALL_POINTS to
            "${pageCount(health.weakPages + health.failedPages)} last rated Weak or Failed. Give them extra attention " +
            "before your regular review; they return to it after two Strong ratings in a row.",
        (1 - health.consistency) * HealthBreakdown.CONSISTENCY_POINTS to
            "You reviewed on ${health.reviewDays} of the last ${health.windowDays} days. A short session every day " +
            "counts for more than a long one now and then. Reminders in Settings can help."
    ).filter { it.first >= 2 }.sortedByDescending { it.first }.map { it.second }
}
