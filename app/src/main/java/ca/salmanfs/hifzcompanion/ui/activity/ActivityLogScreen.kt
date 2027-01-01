package ca.salmanfs.hifzcompanion.ui.activity

import ca.salmanfs.hifzcompanion.ui.pages.note
import com.hifzcompanion.core.ui.clockFormat
import com.hifzcompanion.core.ui.FitText
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material.icons.rounded.Edit
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.core.domain.models.ReviewRecord
import com.hifzcompanion.core.ui.LocalPageLayout
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.usecase.EditReviewEventUseCase
import com.hifzcompanion.scheduler.models.ReviewResult
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import javax.inject.Inject

data class ActivityLogState(
    val events: List<ReviewRecord> = emptyList(),
    val savingEventId: Int? = null,
    /** The page whose rating was just changed. */
    val updatedPage: Int? = null,
    val saveFailed: Boolean = false
)

@HiltViewModel
class ActivityLogViewModel @Inject constructor(
    repository: HifzRepository,
    private val editReview: EditReviewEventUseCase
) : ViewModel() {
    private val savingEventId = MutableStateFlow<Int?>(null)
    private val outcome = MutableStateFlow<Outcome?>(null)

    /** How the last change went: the page it was for, and whether it was saved. */
    private data class Outcome(val page: Int, val saved: Boolean)

    val state: StateFlow<ActivityLogState> = combine(
        repository.getAllReviewEvents(), savingEventId, outcome, localDateFlow()
    ) { events, saving, last, today ->
        ActivityLogState(
            events = events.filter { it.localDate() == today }.sortedByDescending { it.timestamp },
            savingEventId = saving,
            updatedPage = last?.takeIf { it.saved }?.page,
            saveFailed = last?.saved == false
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityLogState())

    fun changeQuality(event: ReviewRecord, quality: ReviewResult) = viewModelScope.launch {
        savingEventId.value = event.id
        outcome.value = null
        runCatching { editReview(event, quality) }
            .onSuccess { outcome.value = Outcome(event.pageId, saved = true) }
            .onFailure { outcome.value = Outcome(event.pageId, saved = false) }
        savingEventId.value = null
    }

    private fun ReviewRecord.localDate(): LocalDate =
        Instant.ofEpochMilli(timestamp).atZone(ZoneId.systemDefault()).toLocalDate()
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ActivityLogScreen(viewModel: ActivityLogViewModel, onBack: () -> Unit) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val layout = LocalPageLayout.current
    val clock = clockFormat()
    var editingId by rememberSaveable { mutableStateOf<Int?>(null) }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { FitText("Today's activity", maxLines = 2) },
                navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        Column(Modifier.fillMaxSize().padding(padding).widthIn(max = 720.dp).padding(horizontal = 16.dp)) {
            val announced = Modifier.padding(vertical = 8.dp).semantics { liveRegion = LiveRegionMode.Polite }
            state.updatedPage?.let {
                Text("Page ${layout.numberOf(it)} updated and rescheduled.", color = MaterialTheme.colorScheme.primary, modifier = announced)
            }
            if (state.saveFailed) Text("Couldn't change this rating. Please try again.", color = MaterialTheme.colorScheme.error, modifier = announced)
            if (state.events.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text(textAlign = TextAlign.Center, text = "No reviews yet today. Pages you rate show up here, and you can correct a rating.")
                }
            } else {
                LazyColumn(Modifier.fillMaxSize(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    item {
                        Text(
                            "${state.events.size} review${if (state.events.size == 1) "" else "s"} today",
                            style = MaterialTheme.typography.titleMedium,
                            modifier = Modifier.padding(vertical = 8.dp)
                        )
                    }
                    items(state.events, key = { it.id }) { event ->
                        val reference = remember(event.pageId, layout) { layout.referenceForPage(event.pageId) }
                        val time = Instant.ofEpochMilli(event.timestamp).atZone(ZoneId.systemDefault()).format(clock)
                        val resultColor = event.quality.color()
                        val contentColor = event.quality.contentColor()
                        ElevatedCard(
                            Modifier.fillMaxWidth(),
                            colors = CardDefaults.elevatedCardColors(
                                containerColor = resultColor,
                                contentColor = contentColor
                            )
                        ) {
                            ListItem(
                                headlineContent = { Text("Page ${layout.numberOf(event.pageId)} • ${event.quality.displayName()}") },
                                supportingContent = {
                                    Text("Juz ${reference.juz} • ${reference.ayahLabel}\n" + listOfNotNull(time, event.reviewType.note).joinToString(" • "))
                                },
                                trailingContent = {
                                    if (state.savingEventId == event.id) {
                                        CircularProgressIndicator(Modifier.size(24.dp), color = contentColor)
                                    } else {
                                        IconButton(
                                            onClick = { editingId = event.id },
                                            colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor)
                                        ) { Icon(Icons.Rounded.Edit, "Change rating") }
                                    }
                                },
                                colors = ListItemDefaults.colors(
                                    containerColor = resultColor,
                                    headlineColor = contentColor,
                                    supportingColor = contentColor,
                                    trailingIconColor = contentColor
                                )
                            )
                        }
                    }
                }
            }
        }
    }

    state.events.find { it.id == editingId }?.let { event ->
        AlertDialog(
            onDismissRequest = { editingId = null },
            title = { Text("Change the rating of page ${layout.numberOf(event.pageId)}") },
            text = {
                Column(Modifier.selectableGroup()) {
                    ReviewResult.entries.forEach { quality ->
                        Row(
                            Modifier.fillMaxWidth().heightIn(min = 48.dp).selectable(
                                selected = event.quality == quality, role = Role.RadioButton
                            ) {
                                viewModel.changeQuality(event, quality)
                                editingId = null
                            },
                            horizontalArrangement = Arrangement.spacedBy(12.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = event.quality == quality, onClick = null)
                            Text(quality.displayName())
                        }
                    }
                }
            },
            confirmButton = { TextButton(onClick = { editingId = null }) { Text("Cancel") } }
        )
    }
}

internal fun ReviewResult.displayName() = name.lowercase().replaceFirstChar(Char::uppercase)

internal fun ReviewResult.color() = when (this) {
    ReviewResult.STRONG -> Color(0xFF81C784)
    ReviewResult.GOOD -> Color(0xFFFFF176)
    ReviewResult.WEAK -> Color(0xFFFFB74D)
    ReviewResult.FAILED -> Color(0xFFE57373)
}

/** Black on all four: white is too faint on colors this light, whatever the app's theme. */
internal fun ReviewResult.contentColor() = Color.Black

private fun localDateFlow(): Flow<LocalDate> = flow {
    while (currentCoroutineContext().isActive) {
        val now = ZonedDateTime.now()
        emit(now.toLocalDate())
        delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)).toMillis().coerceAtLeast(1L))
    }
}
