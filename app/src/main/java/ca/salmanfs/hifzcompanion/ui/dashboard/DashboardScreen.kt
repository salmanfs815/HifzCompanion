package ca.salmanfs.hifzcompanion.ui.dashboard

import com.hifzcompanion.core.ui.FitText
import com.hifzcompanion.core.ui.WhenTooLong
import ca.salmanfs.hifzcompanion.ui.components.dayCount
import ca.salmanfs.hifzcompanion.ui.components.pageCount
import ca.salmanfs.hifzcompanion.ui.pages.NEEDS_PRACTICE
import ca.salmanfs.hifzcompanion.ui.pages.RECENTLY_MEMORIZED
import ca.salmanfs.hifzcompanion.ui.pages.START_SESSION
import ca.salmanfs.hifzcompanion.ui.pages.TODAYS_REVIEW
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import com.hifzcompanion.core.domain.usecase.DashboardStats
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalWindowInfo
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestion
import com.hifzcompanion.core.domain.usecase.NextPagesToday
import com.hifzcompanion.core.ui.LocalPageLayout
import ca.salmanfs.hifzcompanion.ui.summary.WeeklySummaryCardView

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DashboardScreen(
    viewModel: DashboardViewModel,
    onNavigateToReview: () -> Unit,
    onNavigateToManualLog: () -> Unit,
    onNavigateToActivityLog: () -> Unit,
    onNavigateToSettings: () -> Unit,
    onNavigateToStatistics: () -> Unit,
    onNavigateToGuide: () -> Unit,
    onNavigateToQueue: (String) -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val schedulerSuggestion by viewModel.schedulerSuggestion.collectAsStateWithLifecycle()
    val nextPages by viewModel.nextPages.collectAsStateWithLifecycle()
    val weeklySummary by viewModel.weeklySummary.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val layout by rememberUpdatedState(LocalPageLayout.current)
    LaunchedEffect(viewModel) {
        viewModel.markedPages.collect { undo ->
            val result = snackbarHostState.showSnackbar(
                message = "Page ${layout.numberOf(undo.page)} marked as memorized",
                actionLabel = "Undo",
                duration = SnackbarDuration.Long
            )
            if (result == SnackbarResult.ActionPerformed) viewModel.undoMarkMemorized(undo)
        }
    }
    val windowSize = LocalWindowInfo.current.containerSize
    val isExpanded = with(LocalDensity.current) { windowSize.width.toDp() >= 840.dp }

    Scaffold(
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            CenterAlignedTopAppBar(
                // With large text on a narrow phone the four buttons leave no room; the home screen can do without its title.
                title = { FitText("Dashboard", minScale = 0.7f, whenTooLong = WhenTooLong.Hide) },
                actions = {
                    IconButton(onClick = onNavigateToActivityLog) { Icon(Icons.Default.History, "Today's activity") }
                    IconButton(onClick = onNavigateToStatistics) { Icon(Icons.Default.BarChart, "Statistics") }
                    IconButton(onClick = onNavigateToGuide) { Icon(Icons.AutoMirrored.Outlined.HelpOutline, "App guide") }
                    IconButton(onClick = onNavigateToSettings) { Icon(Icons.Default.Settings, "Settings") }
                }
            )
        }
    ) { padding ->
        when (val state = uiState) {
            is DashboardUiState.Loading -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator()
                }
            }
            is DashboardUiState.Success -> {
                DashboardContent(
                    stats = state.stats,
                    isExpanded = isExpanded,
                    onNavigateToReview = onNavigateToReview,
                    onNavigateToManualLog = onNavigateToManualLog,
                    onNavigateToStatistics = onNavigateToStatistics,
                    onNavigateToQueue = onNavigateToQueue,
                    modifier = Modifier.padding(padding),
                    notices = {
                        weeklySummary?.let { card ->
                            WeeklySummaryCardView(card, onDismiss = { viewModel.dismissWeeklySummary(card) })
                        }
                        schedulerSuggestion?.let { suggestion ->
                            SchedulerSuggestionCard(
                                suggestion = suggestion,
                                onAccept = { viewModel.acceptSchedulerSuggestion(suggestion) },
                                onDismiss = { viewModel.dismissSchedulerSuggestion(suggestion) }
                            )
                        }
                    },
                    nextPages = {
                        nextPages?.let { NextToMemorizeCard(it, onMarkMemorized = viewModel::markMemorized) }
                    }
                )
            }
            is DashboardUiState.Error -> {
                Box(modifier = Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(state.message)
                }
            }
        }
    }
}

@Composable
fun DashboardContent(
    stats: DashboardStats,
    isExpanded: Boolean,
    onNavigateToReview: () -> Unit,
    onNavigateToManualLog: () -> Unit,
    onNavigateToStatistics: () -> Unit,
    onNavigateToQueue: (String) -> Unit,
    modifier: Modifier = Modifier,
    notices: @Composable ColumnScope.() -> Unit = {},
    nextPages: @Composable ColumnScope.() -> Unit = {}
) {
    // With large text on a small phone, the queues only had a sliver between the progress card and
    // the buttons. When the screen is short, the card and buttons scroll with the queues instead.
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val short = maxHeight < 480.dp
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            if (!short) TodayProgressCard(stats)

            val columns = if (isExpanded) 3 else 2
            LazyVerticalGrid(
                columns = GridCells.Fixed(columns),
                horizontalArrangement = Arrangement.spacedBy(12.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
                modifier = Modifier.weight(1f)
            ) {
                if (short) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        TodayProgressCard(stats)
                    }
                }
                // Notices come and go, and scroll with the queues so they never squeeze them off screen.
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { notices() }
                }
                item {
                    StatCard(TODAYS_REVIEW, stats.todayReviewCount.toString(), Icons.Default.Refresh) { onNavigateToQueue("DUE") }
                }
                item {
                    StatCard(RECENTLY_MEMORIZED, stats.newMemorizationCount.toString(), Icons.Default.AutoStories) { onNavigateToQueue("NEW") }
                }
                item {
                    StatCard(NEEDS_PRACTICE, stats.recoveryCount.toString(), Icons.Default.Warning) { onNavigateToQueue("RECOVERY") }
                }
                item {
                    StatCard("Overdue", stats.overdueCount.toString(), Icons.Default.EventBusy) { onNavigateToQueue("OVERDUE") }
                }
                item {
                    StatCard("Streak", dayCount(stats.currentStreak), Icons.Default.Whatshot, onNavigateToStatistics)
                }
                item {
                    // Nothing memorized yet has no health to score.
                    StatCard("Health score", if (stats.totalMemorizedPages == 0) "–" else "${stats.healthScore}%", Icons.Default.Favorite, onNavigateToStatistics)
                }
                // The next page to memorize sits under the queues, so the queues stay in view on small phones.
                item(span = { GridItemSpan(maxLineSpan) }) {
                    Column { nextPages() }
                }
                if (short) {
                    item(span = { GridItemSpan(maxLineSpan) }) {
                        SessionButtons(stats, onNavigateToReview, onNavigateToManualLog)
                    }
                }
            }

            if (!short) SessionButtons(stats, onNavigateToReview, onNavigateToManualLog)
        }
    }
}

@Composable
private fun SessionButtons(stats: DashboardStats, onNavigateToReview: () -> Unit, onNavigateToManualLog: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        if (stats.todayReviewCount > 0) {
            Button(onClick = onNavigateToReview, modifier = Modifier.fillMaxWidth()) { Text(START_SESSION) }
        } else if (stats.totalMemorizedPages > 0) {
            // News, not a button: there is nothing to tap once the day's pages are done.
            Row(
                Modifier.fillMaxWidth().heightIn(min = 48.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Icon(Icons.Default.CheckCircle, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                Text("All done for today", style = MaterialTheme.typography.titleMedium)
            }
        }
        OutlinedButton(onClick = onNavigateToManualLog, modifier = Modifier.fillMaxWidth()) {
            Icon(Icons.Default.PostAdd, contentDescription = null)
            Spacer(Modifier.width(8.dp))
            Text("Log memorization or extra review")
        }
    }
}

@Composable
private fun TodayProgressCard(stats: DashboardStats) {
    val current = stats.todayProgressPages
    val total = stats.totalProgressPages
    val progress = if (total > 0) current.toFloat() / total else 0f
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(modifier = Modifier.padding(16.dp)) {
            Text("Today's progress", style = MaterialTheme.typography.titleMedium)
            if (stats.totalMemorizedPages == 0 && total == 0) {
                // A new user's dashboard is all zeros; say what fills it.
                Spacer(modifier = Modifier.height(4.dp))
                Text(
                    "Nothing to review yet. Mark a page as memorized below, and its reviews start tomorrow.",
                    style = MaterialTheme.typography.bodyMedium
                )
                return@Column
            }
            Spacer(modifier = Modifier.height(8.dp))
            LinearProgressIndicator(
                progress = { progress },
                modifier = Modifier.fillMaxWidth()
            )
            Spacer(modifier = Modifier.height(4.dp))
            Text("$current of ${pageCount(total)} done", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
fun StatCard(label: String, value: String, icon: ImageVector, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth().heightIn(min = 112.dp)) {
        Column(
            modifier = Modifier.fillMaxSize().padding(12.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center
        ) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(modifier = Modifier.height(4.dp))
            FitText(label, style = MaterialTheme.typography.labelMedium, textAlign = androidx.compose.ui.text.style.TextAlign.Center, maxLines = 2)
            Text(value, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = androidx.compose.ui.text.style.TextAlign.Center)
        }
    }
}

@Composable
fun SchedulerSuggestionCard(suggestion: SchedulerSuggestion, onAccept: () -> Unit, onDismiss: () -> Unit) {
    Card(
        modifier = Modifier.fillMaxWidth(),
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.secondaryContainer)
    ) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text("Suggested review plan", style = MaterialTheme.typography.titleMedium)
            Text("${suggestion.reason} ${suggestion.changes}", style = MaterialTheme.typography.bodyMedium)
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
                TextButton(onClick = onDismiss) { Text("Not now") }
                TextButton(onClick = onAccept) { Text("Use these") }
            }
        }
    }
}

/** The next pages to memorize, from the memorization settings. Hidden once everything is memorized. */
@Composable
fun NextToMemorizeCard(next: NextPagesToday, onMarkMemorized: (Int) -> Unit) {
    if (next.pages.isEmpty() && next.upNext == null) return
    ElevatedCard(modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(
                if (next.pagesPerDay == 1) "Next to memorize" else "Next to memorize today",
                style = MaterialTheme.typography.titleMedium
            )
            if (next.pages.isEmpty()) {
                Text(
                    "Done for today. Next: ${next.upNext?.label}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            next.pages.forEach { page ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(page.label, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1f))
                    TextButton(onClick = { onMarkMemorized(page.page) }) { Text("Mark as memorized") }
                }
            }
        }
    }
}
