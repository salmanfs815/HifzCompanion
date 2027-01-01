package ca.salmanfs.hifzcompanion.ui.memorization

import com.hifzcompanion.core.ui.FitText
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import ca.salmanfs.hifzcompanion.ui.components.pageCount
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.usecase.UpdateMemorizationStatusUseCase
import com.hifzcompanion.core.ui.MemorizationSelector
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject

data class MemorizationStatusState(
    val selectedPages: List<Int> = emptyList(),
    /** The pages memorized when the screen opened. */
    val memorizedPages: List<Int> = emptyList(),
    /** Pages Save would remove, while the user is asked to confirm; 0 when not asking. */
    val confirmRemoving: Int = 0,
    val loading: Boolean = true,
    val saving: Boolean = false,
    val saved: Boolean = false,
    val message: String? = null
) {
    /** Pages memorized before that are no longer selected: Save deletes them and their history. */
    val removedPages: Int get() = (memorizedPages.toSet() - selectedPages.toSet()).size
    val changed: Boolean get() = !loading && memorizedPages.toSet() != selectedPages.toSet()
}

@HiltViewModel
class MemorizationStatusViewModel @Inject constructor(
    repository: HifzRepository,
    private val updateStatus: UpdateMemorizationStatusUseCase
) : ViewModel() {
    private val _state = MutableStateFlow(MemorizationStatusState())
    val state = _state.asStateFlow()

    init {
        viewModelScope.launch {
            val selected = repository.getAllProgress().first()
                .filter { it.active && it.dateMemorized != null }
                .map { it.unitId }
                .sorted()
            _state.value = MemorizationStatusState(selectedPages = selected, memorizedPages = selected, loading = false)
        }
    }

    fun select(pages: List<Int>) = _state.update { it.copy(selectedPages = pages, message = null) }

    /** Saves, but first asks when that would delete pages and their review history. */
    fun save() {
        val removed = _state.value.removedPages
        if (removed > 0) _state.update { it.copy(confirmRemoving = removed) } else confirmSave()
    }

    fun cancelSave() = _state.update { it.copy(confirmRemoving = 0) }

    fun confirmSave() = viewModelScope.launch {
        _state.update { it.copy(saving = true, confirmRemoving = 0, message = null) }
        runCatching { updateStatus(_state.value.selectedPages) }
            .onSuccess { _state.update { it.copy(saved = true) } }
            .onFailure { error -> _state.update { it.copy(saving = false, message = error.message ?: "Could not update memorization") } }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemorizationStatusScreen(
    viewModel: MemorizationStatusViewModel,
    onBack: () -> Unit
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    LaunchedEffect(state.saved) {
        if (state.saved) onBack()
    }
    MemorizationStatusContent(
        state = state,
        onBack = onBack,
        onSelect = viewModel::select,
        onSave = viewModel::save,
        onConfirmSave = viewModel::confirmSave,
        onCancelSave = viewModel::cancelSave
    )
}

/** The screen without its view model, so it can be shown on its own in tests. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemorizationStatusContent(
    state: MemorizationStatusState,
    onBack: () -> Unit,
    onSelect: (List<Int>) -> Unit,
    onSave: () -> Unit,
    onConfirmSave: () -> Unit,
    onCancelSave: () -> Unit
) {
    var confirmLeaving by rememberSaveable { mutableStateOf(false) }
    val leave = { if (state.changed && !state.saving) confirmLeaving = true else onBack() }
    BackHandler(enabled = state.changed && !state.saving) { confirmLeaving = true }
    Scaffold(
        topBar = {
            TopAppBar(
                title = { FitText("Current memorization", maxLines = 2) },
                navigationIcon = { IconButton(onClick = leave) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
            )
        }
    ) { padding ->
        if (state.loading) {
            Box(Modifier.fillMaxSize().padding(padding), contentAlignment = androidx.compose.ui.Alignment.Center) { CircularProgressIndicator() }
        } else {
            Column(
                Modifier.fillMaxSize().padding(padding).widthIn(max = 720.dp).padding(16.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp)
            ) {
                Text("Choose every page you have memorized. Pages you remove lose their review history.")
                MemorizationSelector(state.selectedPages, onSelect, Modifier.weight(1f).fillMaxWidth())
                state.message?.let { Text(it, color = MaterialTheme.colorScheme.error) }
                Button(
                    onClick = onSave,
                    enabled = state.changed && !state.saving,
                    modifier = Modifier.fillMaxWidth()
                ) { Text(if (state.saving) "Saving…" else "Save changes") }
            }
        }
    }
    if (state.confirmRemoving > 0) {
        val pages = pageCount(state.confirmRemoving)
        AlertDialog(
            onDismissRequest = onCancelSave,
            title = { Text("Remove $pages?") },
            text = { Text("${if (state.confirmRemoving == 1) "Its" else "Their"} review history will be deleted too. This can't be undone.") },
            confirmButton = { TextButton(onClick = onConfirmSave) { Text("Remove") } },
            dismissButton = { TextButton(onClick = onCancelSave) { Text("Cancel") } }
        )
    }
    if (confirmLeaving) {
        AlertDialog(
            onDismissRequest = { confirmLeaving = false },
            title = { Text("Leave without saving?") },
            text = { Text("Your changes to the pages you've memorized won't be kept.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmLeaving = false
                    onBack()
                }) { Text("Leave") }
            },
            dismissButton = { TextButton(onClick = { confirmLeaving = false }) { Text("Keep editing") } }
        )
    }
}
