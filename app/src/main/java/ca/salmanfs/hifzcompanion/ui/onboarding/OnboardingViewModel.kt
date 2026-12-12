package ca.salmanfs.hifzcompanion.ui.onboarding

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.backup.BackupManager
import com.hifzcompanion.backup.auth.GoogleAuthManager
import com.hifzcompanion.core.domain.models.MemorizationDirection
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.scheduling.NextPageSuggester
import com.hifzcompanion.core.domain.scheduling.SuggestedPage
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.scheduling.describeReviewPlan
import com.hifzcompanion.core.domain.scheduling.withRecommendedScheduler
import com.hifzcompanion.core.domain.usecase.InitializeUserProgressUseCase
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import android.content.Context
import android.app.PendingIntent
import android.content.Intent
import com.hifzcompanion.backup.auth.DriveAuthorizationResult
import com.hifzcompanion.backup.auth.GoogleSession
import com.hifzcompanion.backup.auth.BackupSessionStore

data class OnboardingUiState(
    val currentStep: Int = 1,
    val memorizedPages: List<Int> = emptyList(),
    /** The review plan the selected pages give, e.g. "About 41 pages a day, all 30 juz every 15 days". */
    val reviewPlan: String = "",
    /** Inferred from the selected pages until the user changes it on the plan step. */
    val direction: MemorizationDirection = MemorizationDirection.BACKWARD,
    val memorizeBy: MemorizeBy = MemorizeBy.SURAH,
    val pagesPerDay: Int = 1,
    /** Set once the user picks a direction or unit themselves, so changing pages no longer overrides it. */
    val planChangedByUser: Boolean = false,
    /** The first page to memorize; null when every page is memorized. */
    val firstSuggestion: SuggestedPage? = NextPageSuggester.suggest(emptyList(), direction, memorizeBy).firstOrNull(),
    val isOnboardingComplete: Boolean = false,
    val isBusy: Boolean = false,
    val message: String? = null
)

@HiltViewModel
class OnboardingViewModel @Inject constructor(
    private val initializeUserProgressUseCase: InitializeUserProgressUseCase,
    private val authManager: GoogleAuthManager,
    private val backupManager: BackupManager,
    private val sessionStore: BackupSessionStore
) : ViewModel() {

    private val _uiState = MutableStateFlow(OnboardingUiState())
    val uiState: StateFlow<OnboardingUiState> = _uiState.asStateFlow()
    /** What to do once the user grants access; null if the app was closed while they were being asked. */
    private var pendingRestore: Boolean? = null

    fun connectGoogleDrive(
        context: Context,
        restore: Boolean,
        launchConsent: (PendingIntent) -> Unit
    ) {
        viewModelScope.launch {
            _uiState.update { it.copy(isBusy = true, message = null) }
            try {
                when (val authorization = authManager.beginDriveAuthorization(context)) {
                    is DriveAuthorizationResult.Granted -> finishGoogleDriveConnection(authorization.session, restore)
                    is DriveAuthorizationResult.RequiresConsent -> {
                        pendingRestore = restore
                        launchConsent(authorization.pendingIntent)
                    }
                }
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, message = e.message ?: "Google Drive connection failed") }
            }
        }
    }

    fun completeDriveAuthorization(data: Intent?) {
        viewModelScope.launch {
            if (data == null) {
                _uiState.update { it.copy(isBusy = false, message = "Google Drive connection was canceled.") }
                return@launch
            }
            val restore = pendingRestore ?: run {
                _uiState.update { it.copy(message = "Google Drive connection was interrupted. Please try again.") }
                return@launch
            }
            try {
                finishGoogleDriveConnection(authManager.completeDriveAuthorization(data), restore)
            } catch (e: Exception) {
                _uiState.update { it.copy(isBusy = false, message = e.message ?: "Google Drive connection failed") }
            }
        }
    }

    private suspend fun finishGoogleDriveConnection(session: GoogleSession, restore: Boolean) {
        sessionStore.saveAccessToken(session.accessToken)
        if (!restore) {
            _uiState.update { it.copy(isBusy = false) }
            nextStep()
            return
        }
        val result = backupManager.performRestore(session.accessToken)
        if (result.isSuccess) {
            _uiState.update { it.copy(isBusy = false, isOnboardingComplete = true) }
        } else {
            _uiState.update { it.copy(isBusy = false, message = result.exceptionOrNull()?.message ?: "Restore failed") }
        }
    }

    fun nextStep() {
        _uiState.update { it.copy(currentStep = (it.currentStep + 1).coerceAtMost(3)) }
    }

    fun previousStep() {
        _uiState.update { it.copy(currentStep = (it.currentStep - 1).coerceAtLeast(1)) }
    }

    fun setDirection(direction: MemorizationDirection) {
        _uiState.update { it.copy(direction = direction, planChangedByUser = true).withSuggestion() }
    }

    fun setMemorizeBy(memorizeBy: MemorizeBy) {
        _uiState.update { it.copy(memorizeBy = memorizeBy, planChangedByUser = true).withSuggestion() }
    }

    fun setPagesPerDay(pages: Int) {
        _uiState.update { it.copy(pagesPerDay = pages.coerceIn(1, MAX_PAGES_PER_DAY)) }
    }

    fun togglePage(pageId: Int) {
        _uiState.update { state ->
            val newList = if (state.memorizedPages.contains(pageId)) {
                state.memorizedPages - pageId
            } else {
                state.memorizedPages + pageId
            }
            state.withPages(newList)
        }
    }
    
    fun setMemorizedPages(pages: List<Int>) {
        _uiState.update { it.withPages(pages.filter { page -> page in 1..604 }.distinct().sorted()) }
    }

    fun completeOnboarding() {
        viewModelScope.launch {
            val state = _uiState.value
            initializeUserProgressUseCase(
                // Not asked at onboarding: the review cycle comes from the memorized pages, and
                // Madinah is the only supported layout.
                settings = UserSettings(
                    mushafType = MushafType.MADINAH,
                    memorizationDirection = state.direction,
                    memorizeBy = state.memorizeBy,
                    newPagesPerDay = state.pagesPerDay
                ).withRecommendedScheduler(state.memorizedPages.size),
                memorizedPageIds = state.memorizedPages
            )
            _uiState.update { it.copy(isOnboardingComplete = true) }
        }
    }

    private fun OnboardingUiState.withPages(pages: List<Int>): OnboardingUiState {
        val inferred = NextPageSuggester.infer(pages)
        return copy(
            memorizedPages = pages,
            reviewPlan = describeReviewPlan(pages.size, UserSettings().withRecommendedScheduler(pages.size)),
            direction = if (planChangedByUser) direction else inferred.direction,
            memorizeBy = if (planChangedByUser) memorizeBy else inferred.memorizeBy
        ).withSuggestion()
    }

    private fun OnboardingUiState.withSuggestion() = copy(
        firstSuggestion = NextPageSuggester.suggest(memorizedPages, direction, memorizeBy).firstOrNull()
    )

    companion object {
        const val MAX_PAGES_PER_DAY = 5
    }
}
