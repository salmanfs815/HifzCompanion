package ca.salmanfs.hifzcompanion.ui.dashboard

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.core.domain.usecase.DashboardStats
import com.hifzcompanion.core.domain.usecase.GetDashboardStatsUseCase
import com.hifzcompanion.notifications.ReviewNotificationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestion
import com.hifzcompanion.core.domain.usecase.GetSchedulerSuggestionUseCase
import com.hifzcompanion.core.domain.usecase.UpdateSchedulerSettingsUseCase
import com.hifzcompanion.core.domain.usecase.GetNextPagesUseCase
import com.hifzcompanion.core.domain.usecase.MarkPageMemorizedUseCase
import com.hifzcompanion.core.domain.usecase.NextPagesToday
import kotlinx.coroutines.channels.Channel
import com.hifzcompanion.core.domain.summary.WeeklySummaryCard
import com.hifzcompanion.core.domain.usecase.GetWeeklySummaryCardUseCase
import javax.inject.Inject

sealed interface DashboardUiState {
    data object Loading : DashboardUiState
    data class Success(val stats: DashboardStats) : DashboardUiState
    data class Error(val message: String) : DashboardUiState
}

@HiltViewModel
class DashboardViewModel @Inject constructor(
    getDashboardStatsUseCase: GetDashboardStatsUseCase,
    notificationManager: ReviewNotificationManager,
    getSchedulerSuggestion: GetSchedulerSuggestionUseCase,
    private val schedulerSettings: UpdateSchedulerSettingsUseCase,
    getNextPages: GetNextPagesUseCase,
    private val markPageMemorized: MarkPageMemorizedUseCase,
    private val weeklySummaryCard: GetWeeklySummaryCardUseCase
) : ViewModel() {

    /** The weekly summary, on the summary day only. */
    val weeklySummary: StateFlow<WeeklySummaryCard?> = weeklySummaryCard()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun dismissWeeklySummary(card: WeeklySummaryCard) {
        viewModelScope.launch { weeklySummaryCard.dismiss(card) }
    }

    /** Today's suggested new pages; null while loading. */
    val nextPages: StateFlow<NextPagesToday?> = getNextPages()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    private val _markedPages = Channel<MarkPageMemorizedUseCase.Undo>(Channel.BUFFERED)
    /** A page just marked memorized, for the snackbar that offers Undo. */
    val markedPages: Flow<MarkPageMemorizedUseCase.Undo> = _markedPages.receiveAsFlow()

    fun markMemorized(page: Int) {
        viewModelScope.launch { _markedPages.send(markPageMemorized(page)) }
    }

    fun undoMarkMemorized(undo: MarkPageMemorizedUseCase.Undo) {
        viewModelScope.launch { markPageMemorized.undo(undo) }
    }

    /** A suggested review plan when the memorized pages have changed a lot, or at the monthly check. */
    val schedulerSuggestion: StateFlow<SchedulerSuggestion?> = getSchedulerSuggestion()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    fun acceptSchedulerSuggestion(suggestion: SchedulerSuggestion) {
        viewModelScope.launch { schedulerSettings.accept(suggestion) }
    }

    fun dismissSchedulerSuggestion(suggestion: SchedulerSuggestion) {
        viewModelScope.launch { schedulerSettings.dismiss(suggestion) }
    }

    val uiState: StateFlow<DashboardUiState> = getDashboardStatsUseCase()
        .onEach { if (it.todayReviewCount == 0) notificationManager.dismissDailyReminders() }
        .map { DashboardUiState.Success(it) }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = DashboardUiState.Loading
        )
}
