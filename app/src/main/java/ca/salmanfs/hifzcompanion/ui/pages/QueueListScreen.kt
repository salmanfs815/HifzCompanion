package ca.salmanfs.hifzcompanion.ui.pages

import com.hifzcompanion.core.ui.FitText
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.salmanfs.hifzcompanion.ui.components.SortOrderMenu
import com.hifzcompanion.core.domain.models.SessionSortOrder
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.ui.LocalPageLayout
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.usecase.GetDailyReviewTasksUseCase
import com.hifzcompanion.core.domain.usecase.inSessionOrder
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

@HiltViewModel
class QueueListViewModel @Inject constructor(
    repository: HifzRepository,
    getDailyReviewTasksUseCase: GetDailyReviewTasksUseCase,
    private val settingsRepository: UserSettingsRepository
) : ViewModel() {
    val pages = repository.getAllProgress().stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    val sortOrder = settingsRepository.getUserSettings()
        .map { it.sessionSortOrder }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SessionSortOrder.PRIORITY)

    /** Exactly the pages in today's review session, in the chosen order. */
    val todayTasks = combine(getDailyReviewTasksUseCase(), sortOrder) { tasks, order -> tasks.inSessionOrder(order) }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), emptyList())

    fun setSortOrder(order: SessionSortOrder) {
        viewModelScope.launch {
            val settings = settingsRepository.getUserSettings().first()
            settingsRepository.updateUserSettings(settings.copy(sessionSortOrder = order))
        }
    }
}

/** Memorized pages belonging to the dashboard queue [filter], soonest due first. */
internal fun List<Progress>.inQueue(filter: String, today: LocalDate): List<Progress> =
    // dateMemorized is null only on next-page suggestions left by older versions.
    filter { it.active && it.dateMemorized != null }
        .filter {
            when (filter) {
                "NEW" -> it.queueType == QueueType.NEW
                "RECOVERY" -> it.queueType == QueueType.RECOVERY_WEAK || it.queueType == QueueType.RECOVERY_FAILED
                "OVERDUE" -> it.nextReviewDate < today
                "MEMORIZED" -> true
                else -> it.nextReviewDate <= today
            }
        }
        .sortedBy { it.nextReviewDate }

/** "Page 578 • Al-Qiyamah 20–40", with every surah on the page as in a review session. */
internal fun queueRowTitle(page: Int, layout: PageLayout) =
    "Page ${layout.numberOf(page)} • ${layout.ayahLabelForPage(page)}"

/** One page in a list, with [note] under it if there is one. */
@Composable
internal fun QueueRow(page: Progress, note: String?, onClick: () -> Unit) {
    ListItem(
        // One line. Without the usual letter spacing even pages 601 to 604, with three surahs each,
        // need little or no shrinking.
        headlineContent = {
            FitText(queueRowTitle(page.unitId, LocalPageLayout.current), style = LocalTextStyle.current.copy(letterSpacing = 0.sp))
        },
        supportingContent = note?.let { { Text(it) } },
        modifier = Modifier.clickable(onClick = onClick)
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun QueueListScreen(viewModel: QueueListViewModel, filter: String, onBack: () -> Unit, onPage: (Int) -> Unit) {
    val isToday = filter == "DUE"
    val all = viewModel.pages.collectAsStateWithLifecycle().value
    val todayTasks = viewModel.todayTasks.collectAsStateWithLifecycle().value
    val sortOrder = viewModel.sortOrder.collectAsStateWithLifecycle().value
    val today = LocalDate.now()
    val listState = rememberLazyListState()
    // The list is keyed by page, so a reorder would keep the same page in view. Once the
    // reordered list arrives, jump to the top so the new order is obvious.
    var reorderedFrom by remember { mutableStateOf<List<Progress>?>(null) }
    LaunchedEffect(todayTasks) {
        if (reorderedFrom != null && todayTasks != reorderedFrom) {
            reorderedFrom = null
            listState.animateScrollToItem(0)
        }
    }
    val pages = if (isToday) todayTasks else all.inQueue(filter, today)
    Scaffold(topBar = {
        TopAppBar(
            title = { FitText(maxLines = 2, text = queueTitle(filter)) },
            navigationIcon = { IconButton(onClick = onBack) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } },
            actions = { if (isToday) SortOrderMenu(selected = sortOrder, onSelect = { order ->
                if (order != sortOrder) reorderedFrom = todayTasks
                viewModel.setSortOrder(order)
            }) }
        )
    }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding), state = listState) {
            if (pages.isEmpty()) item { Text("No pages in this list.", Modifier.padding(24.dp)) }
            items(pages, key = Progress::unitId) { page ->
                QueueRow(page, queueRowNote(page, filter, today), onClick = { onPage(page.unitId) })
                HorizontalDivider()
            }
        }
    }
}
