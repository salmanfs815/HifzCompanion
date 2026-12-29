package ca.salmanfs.hifzcompanion.ui.review

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.core.domain.models.SessionSortOrder
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.usecase.GetDailyReviewTasksUseCase
import com.hifzcompanion.core.domain.usecase.inSessionOrder
import com.hifzcompanion.core.domain.usecase.RecordReviewUseCase
import com.hifzcompanion.core.domain.usecase.WholeSurah
import com.hifzcompanion.core.domain.usecase.withReviewedTogether
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.notifications.ReviewNotificationManager
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import java.time.LocalDate
import javax.inject.Inject

sealed interface ReviewUiState {
    data object Loading : ReviewUiState
    data class Session(
        val tasks: List<Progress>,
        val currentIndex: Int,
        val isFinished: Boolean = false,
        val sortOrder: SessionSortOrder = SessionSortOrder.PRIORITY,
        val today: LocalDate = LocalDate.now(),
        /** Every tracked page, including those not on today's list, as of the last review saved. */
        val progressByPage: Map<Int, Progress> = emptyMap(),
        val layout: PageLayout = PageLayouts.madinah,
        /** Whether the next rating is for [wholeSurah] instead of the current page. Off again on every page. */
        val wholeSurahChosen: Boolean = false,
        /** Whether the app has the text of the user's mushaf, to peek at a page before reciting it. */
        val canPeek: Boolean = false,
        val saving: Boolean = false,
        val saveFailed: Boolean = false
    ) : ReviewUiState {
        val currentPageProgress: Progress? = if (currentIndex < tasks.size) tasks[currentIndex] else null

        /** Days until the current page is actually due; > 0 means it was pulled forward to meet the daily minimum. */
        val currentDaysAhead: Long = currentPageProgress
            ?.let { java.time.temporal.ChronoUnit.DAYS.between(today, it.nextReviewDate) }
            ?.coerceAtLeast(0) ?: 0

        /** The short surah the current page is part of, when it can be rated as a whole. */
        val wholeSurah: WholeSurah? = currentPageProgress
            ?.let { WholeSurah.forPage(it.unitId, progressByPage, today, layout) }
    }
}

@HiltViewModel
class ReviewSessionViewModel @Inject constructor(
    private val getDailyReviewTasksUseCase: GetDailyReviewTasksUseCase,
    private val recordReviewUseCase: RecordReviewUseCase,
    private val repository: HifzRepository,
    private val notificationManager: ReviewNotificationManager,
    private val settingsRepository: UserSettingsRepository
) : ViewModel() {

    /** Today's tasks as the scheduler prioritised them, used to restore PRIORITY order. */
    private var priorityTasks: List<Progress> = emptyList()

    private val _uiState = MutableStateFlow<ReviewUiState>(ReviewUiState.Loading)
    val uiState: StateFlow<ReviewUiState> = _uiState.asStateFlow()

    private val _extraExplanationVisible = MutableStateFlow(false)
    /** The "Extra" pages explanation: shown by itself once, then when the Extra label is tapped. */
    val extraExplanationVisible: StateFlow<Boolean> = _extraExplanationVisible.asStateFlow()

    init {
        viewModelScope.launch {
            getDailyReviewTasksUseCase().collect { tasks ->
                if (_uiState.value is ReviewUiState.Loading) {
                    val settings = settingsRepository.getUserSettings().first()
                    val order = settings.sessionSortOrder
                    priorityTasks = tasks
                    _uiState.value = ReviewUiState.Session(
                        tasks = tasks.inSessionOrder(order),
                        currentIndex = 0,
                        isFinished = tasks.isEmpty(),
                        sortOrder = order,
                        progressByPage = allProgress(),
                        layout = settings.pageLayout,
                        canPeek = settings.mushafType.hasPageText
                    )
                    if (tasks.isEmpty()) notificationManager.dismissDailyReminders()
                    explainExtraPagesIfFirstTime()
                }
            }
        }
    }

    private suspend fun allProgress() = repository.getAllProgress().first().associateBy { it.unitId }

    /** Whether the next rating is for the whole surah; it goes back to the page alone after each rating or skip. */
    fun chooseWholeSurah(chosen: Boolean) {
        val currentState = _uiState.value as? ReviewUiState.Session ?: return
        if (currentState.saving || currentState.wholeSurah == null) return
        _uiState.value = currentState.copy(wholeSurahChosen = chosen)
    }

    /** Rates the current page, or the whole surah if chosen, and moves on to the next page not rated yet. */
    fun submitRating(result: ReviewResult) {
        val currentState = _uiState.value as? ReviewUiState.Session ?: return
        val currentProgress = currentState.currentPageProgress ?: return
        // A second tap before the first is saved would rate the same pages twice.
        if (currentState.saving) return
        _uiState.value = currentState.copy(saving = true, saveFailed = false)

        val pages = currentState.wholeSurah?.takeIf { currentState.wholeSurahChosen }?.pages
            ?: listOf(currentProgress.unitId)
        val listed = currentState.tasks.drop(currentState.currentIndex).filter { it.unitId in pages }
        val extra = (pages - listed.map { it.unitId }.toSet()).mapNotNull { currentState.progressByPage[it] }

        viewModelScope.launch {
            runCatching { recordReviewUseCase(listed, result, extra) }.onFailure {
                _uiState.value = currentState.copy(saveFailed = true)
                return@launch
            }

            val nextIndex = currentState.currentIndex + listed.size
            val nextState = currentState.copy(
                tasks = currentState.tasks.withReviewedTogether(currentState.currentIndex, pages),
                currentIndex = nextIndex,
                progressByPage = allProgress(),
                wholeSurahChosen = false,
                saveFailed = false
            )
            if (nextIndex < currentState.tasks.size) {
                _uiState.value = nextState
                explainExtraPagesIfFirstTime()
            } else {
                _uiState.value = nextState.copy(isFinished = true)
                notificationManager.dismissDailyReminders()
            }
        }
    }

    fun skipCurrentPage() {
        val currentState = _uiState.value as? ReviewUiState.Session ?: return
        if (currentState.saving || currentState.isFinished || currentState.currentIndex >= currentState.tasks.lastIndex) return
        val current = currentState.tasks[currentState.currentIndex]
        val reordered = currentState.tasks.toMutableList().apply {
            removeAt(currentState.currentIndex)
            add(current)
        }
        _uiState.value = currentState.copy(tasks = reordered, wholeSurahChosen = false, saveFailed = false)
        viewModelScope.launch { explainExtraPagesIfFirstTime() }
    }

    fun showExtraExplanation() {
        _extraExplanationVisible.value = true
    }

    fun dismissExtraExplanation() {
        _extraExplanationVisible.value = false
        viewModelScope.launch {
            val settings = settingsRepository.getUserSettings().first()
            if (!settings.extraPagesExplained) {
                settingsRepository.updateUserSettings(settings.copy(extraPagesExplained = true))
            }
        }
    }

    private suspend fun explainExtraPagesIfFirstTime() {
        val session = _uiState.value as? ReviewUiState.Session ?: return
        if (session.isFinished || session.currentDaysAhead <= 0) return
        if (!settingsRepository.getUserSettings().first().extraPagesExplained) {
            _extraExplanationVisible.value = true
        }
    }

    /** Re-orders only the pages not yet reviewed and remembers the choice. */
    fun setSortOrder(order: SessionSortOrder) {
        val currentState = _uiState.value as? ReviewUiState.Session ?: return
        if (currentState.saving || currentState.sortOrder == order) return
        val reviewed = currentState.tasks.take(currentState.currentIndex)
        val remainingIds = currentState.tasks.drop(currentState.currentIndex).map { it.unitId }.toSet()
        val remaining = priorityTasks.filter { it.unitId in remainingIds }.inSessionOrder(order)
        _uiState.value = currentState.copy(
            tasks = reviewed + remaining, sortOrder = order, wholeSurahChosen = false, saveFailed = false
        )
        viewModelScope.launch {
            val settings = settingsRepository.getUserSettings().first()
            settingsRepository.updateUserSettings(settings.copy(sessionSortOrder = order))
        }
    }
}
