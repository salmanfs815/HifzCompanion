package ca.salmanfs.hifzcompanion

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.map
import com.hifzcompanion.core.domain.models.UserSettings
import kotlinx.coroutines.flow.stateIn
import javax.inject.Inject
import com.hifzcompanion.core.domain.usecase.GetWeeklySummaryCardUseCase
import kotlinx.coroutines.launch

@HiltViewModel
class MainViewModel @Inject constructor(
    userSettingsRepository: UserSettingsRepository,
    private val weeklySummaryCard: GetWeeklySummaryCardUseCase
) : ViewModel() {
    init {
        // Saves the weekly summary while the app is open on summary day, whichever screen is showing.
        viewModelScope.launch { weeklySummaryCard.keepSaved() }
    }

    /** Opened from the weekly notification: show the card even if it was dismissed earlier today. */
    fun showWeeklySummary() {
        viewModelScope.launch { weeklySummaryCard.show() }
    }

    val userSettings: StateFlow<UserSettings?> = userSettingsRepository.getUserSettings()
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5000), null)

    val isOnboardingCompleted: StateFlow<Boolean?> = userSettingsRepository.getUserSettings()
        .map { it.onboardingCompleted }
        .stateIn(
            scope = viewModelScope,
            started = SharingStarted.WhileSubscribed(5000),
            initialValue = null
        )
}
