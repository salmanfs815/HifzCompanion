package ca.salmanfs.hifzcompanion.ui.activity

import ca.salmanfs.hifzcompanion.ui.pages.displayName
import com.hifzcompanion.core.ui.FitText
import androidx.compose.foundation.clickable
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
import java.time.format.DateTimeFormatter
import java.time.Duration
import java.time.ZonedDateTime
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import javax.inject.Inject

data class ActivityLogState(
    val events: List<ReviewRecord> = emptyList(),
    val savingEventId: Int? = null,
    val message: String? = null
)

@HiltViewModel
class ActivityLogViewModel @Inject constructor(
    repository: HifzRepository,
    private val editReview: EditReviewEventUseCase
) : ViewModel() {
    private val savingEventId = MutableStateFlow<Int?>(null)
    private val message = MutableStateFlow<String?>(null)
    val state: StateFlow<ActivityLogState> = combine(
        repository.getAllReviewEvents(), savingEventId, message, localDateFlow()
    ) { events, saving, status, today ->
        ActivityLogState(
            events = events.filter { it.localDate() == today }.sortedByDescending { it.timestamp },
            savingEventId = saving,
            message = status
        )
    }.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), ActivityLogState())

    fun changeQuality(event: ReviewRecord, quality: ReviewResult) = viewModelScope.launch {
        savingEventId.value = event.id
        message.value = null
        runCatching { editReview(event, quality) }
            .onSuccess { message.value = "Page ${event.pageId} updated and rescheduled." }
            .onFailure { message.value = it.message ?: "Could not update this review." }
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
            state.message?.let { Text(it, color = MaterialTheme.colorScheme.primary, modifier = Modifier.padding(vertical = 8.dp)) }
            if (state.events.isEmpty()) {
                Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                    Text("No reviews have been recorded today.")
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
                        val time = remember(event.timestamp) {
                            Instant.ofEpochMilli(event.timestamp).atZone(ZoneId.systemDefault())
                                .format(DateTimeFormatter.ofPattern("h:mm a"))
                        }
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
                                    Text("Juz ${reference.juz} • ${reference.ayahLabel}\n$time • ${event.reviewType.displayName()}")
                                },
                                trailingContent = {
                                    if (state.savingEventId == event.id) {
                                        CircularProgressIndicator(Modifier.size(24.dp), color = contentColor)
                                    } else {
                                        IconButton(
                                            onClick = { editingId = event.id },
                                            colors = IconButtonDefaults.iconButtonColors(contentColor = contentColor)
                                        ) { Icon(Icons.Rounded.Edit, "Change revision strength") }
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
            title = { Text("Change page ${layout.numberOf(event.pageId)} strength") },
            text = {
                Column {
                    ReviewResult.entries.forEach { quality ->
                        Row(
                            Modifier.fillMaxWidth().clickable {
                                viewModel.changeQuality(event, quality)
                                editingId = null
                            }.padding(vertical = 8.dp),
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

internal fun ReviewResult.contentColor() = when (this) {
    ReviewResult.GOOD -> Color.Black
    else -> Color.White
}

private fun localDateFlow(): Flow<LocalDate> = flow {
    while (currentCoroutineContext().isActive) {
        val now = ZonedDateTime.now()
        emit(now.toLocalDate())
        delay(Duration.between(now, now.toLocalDate().plusDays(1).atStartOfDay(now.zone)).toMillis().coerceAtLeast(1L))
    }
}
