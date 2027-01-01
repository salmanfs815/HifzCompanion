package ca.salmanfs.hifzcompanion.ui.pages

import com.hifzcompanion.core.ui.FitText
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.semantics.semantics
import androidx.lifecycle.ViewModel
import ca.salmanfs.hifzcompanion.ui.activity.displayName
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.ui.LocalPageLayout
import com.hifzcompanion.scheduler.models.Progress
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import javax.inject.Inject

data class PageDetailState(val progress: Progress? = null, val history: List<ReviewRecord> = emptyList())

@HiltViewModel
class PageDetailViewModel @Inject constructor(private val repository: HifzRepository) : ViewModel() {
    fun state(pageId: Int): StateFlow<PageDetailState> = combine(
        repository.getProgress(pageId), repository.getReviewEvents(pageId)
    ) { progress, history -> PageDetailState(progress, history) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), PageDetailState())
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PageDetailScreen(viewModel: PageDetailViewModel, pageId: Int, onBack: () -> Unit) {
    val layout = LocalPageLayout.current
    val reference = remember(pageId, layout) { layout.referenceForPage(pageId) }
    val stateFlow = remember(pageId) { viewModel.state(pageId) }
    val state = stateFlow.collectAsStateWithLifecycle().value
    val today = LocalDate.now()
    Scaffold(topBar = {
        TopAppBar(
            title = { FitText("Page ${layout.numberOf(pageId)}", maxLines = 2) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
        )
    }) { padding ->
        LazyColumn(
            modifier = Modifier.fillMaxSize().padding(padding).widthIn(max = 720.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            item {
                val progress = state.progress
                ElevatedCard(Modifier.fillMaxWidth()) {
                    Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text("Juz ${reference.juz}", style = MaterialTheme.typography.titleMedium)
                        Text(reference.ayahLabel.orEmpty(), style = MaterialTheme.typography.bodyLarge)
                        HorizontalDivider()
                        Detail("Status", progress?.queueType?.status ?: "Not tracked")
                        Detail("Next review", progress?.let { dueDateLabel(it.nextReviewDate, today) } ?: "Not scheduled")
                        Detail("Last review", progress?.lastReviewDate?.let(::shortDate) ?: "None yet")
                        Detail("Memorized on", progress?.dateMemorized?.let(::shortDate) ?: "Not yet")
                        Detail("Strength", "${progress?.strength ?: 0}%", "Rises with Strong and Good ratings, and falls with Weak and Failed ones.")
                        progress?.notes?.takeIf { it.isNotBlank() }?.let { Detail("Notes", it) }
                    }
                }
            }
            item { Text("Review history", style = MaterialTheme.typography.titleLarge) }
            if (state.history.isEmpty()) item { Text("No reviews recorded yet.") }
            items(state.history, key = { it.id }) { event ->
                val date = Instant.ofEpochMilli(event.timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
                ListItem(
                    headlineContent = { Text(event.quality.displayName()) },
                    supportingContent = { Text(listOfNotNull(shortDate(date), event.reviewType.note).joinToString(" • ")) },
                    trailingContent = { if (event.durationSeconds > 0) Text("${event.durationSeconds}s") }
                )
                HorizontalDivider()
            }
        }
    }
}

/** One fact about the page, read out as one: its name over its value, with [explanation] if it needs one. */
@Composable
private fun Detail(label: String, value: String, explanation: String? = null) {
    Column(Modifier.fillMaxWidth().semantics(mergeDescendants = true) {}) {
        Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyLarge)
        explanation?.let {
            Text(it, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}
