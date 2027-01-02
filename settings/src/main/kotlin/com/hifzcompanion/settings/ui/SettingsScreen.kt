package com.hifzcompanion.settings.ui

import com.hifzcompanion.core.ui.FitText
import android.app.AlarmManager
import android.content.Context
import android.net.Uri
import android.os.Build
import android.provider.Settings
import android.app.PendingIntent
import android.content.Intent
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.rounded.ArrowBack
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.backup.BackupFailure
import com.hifzcompanion.backup.BackupFailureNotifier
import com.hifzcompanion.backup.BackupManager
import com.hifzcompanion.backup.auth.BackupSessionStore
import com.hifzcompanion.backup.auth.GoogleAuthManager
import com.hifzcompanion.backup.auth.DriveAuthorizationResult
import com.hifzcompanion.backup.auth.GoogleSession
import com.hifzcompanion.backup.worker.BackupWorker
import com.hifzcompanion.core.domain.models.AppTheme
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.ReviewOrder
import com.hifzcompanion.core.domain.models.MemorizationDirection
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.ui.ChoiceSetting
import com.hifzcompanion.core.ui.SamplePagesScreen
import com.hifzcompanion.core.ui.clockFormat
import com.hifzcompanion.core.ui.clockPattern
import com.hifzcompanion.core.ui.uses24HourClock
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.scheduling.ReviewHistoryStats
import com.hifzcompanion.core.domain.scheduling.SchedulerSuggestion
import com.hifzcompanion.core.domain.usecase.GetReviewHistoryStatsUseCase
import com.hifzcompanion.core.domain.usecase.GetSchedulerSuggestionUseCase
import com.hifzcompanion.core.domain.usecase.LayoutSwitchPreview
import com.hifzcompanion.core.domain.usecase.SwitchLayoutUseCase
import com.hifzcompanion.core.domain.usecase.UpdateSchedulerSettingsUseCase
import com.hifzcompanion.core.domain.usecase.memorizedPageCount
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.*
import kotlinx.coroutines.launch
import javax.inject.Inject
import java.time.LocalTime
import java.time.DayOfWeek
import java.time.format.DateTimeFormatter
import java.util.Locale

data class SettingsUiState(
    val settings: UserSettings = UserSettings(),
    val isBusy: Boolean = false,
    val message: String? = null,
    val lastSuccessfulBackup: Long? = null,
    val memorizedPages: Int = 0,
    val schedulerSuggestion: SchedulerSuggestion? = null,
    val lastBackupFailure: BackupFailure? = null,
    val reviewHistory: ReviewHistoryStats? = null,
    /** Signed in to Google Drive, without which an automatic backup can't run. */
    val driveConnected: Boolean = false
)

@HiltViewModel
class SettingsViewModel @Inject constructor(
    private val repository: UserSettingsRepository,
    private val authManager: GoogleAuthManager,
    private val sessionStore: BackupSessionStore,
    private val backupManager: BackupManager,
    private val failureNotifier: BackupFailureNotifier,
    hifzRepository: HifzRepository,
    getSchedulerSuggestion: GetSchedulerSuggestionUseCase,
    getReviewHistoryStats: GetReviewHistoryStatsUseCase,
    private val schedulerSettings: UpdateSchedulerSettingsUseCase,
    private val switchLayout: SwitchLayoutUseCase
) : ViewModel() {
    private val busy = MutableStateFlow(false)
    private val message = MutableStateFlow<String?>(null)
    private val scheduler = combine(hifzRepository.memorizedPageCount(), getSchedulerSuggestion(), getReviewHistoryStats()) {
            pages, suggestion, history ->
        Triple(pages, suggestion, history)
    }
    private val backupStatus = combine(sessionStore.lastSuccessfulBackup, sessionStore.lastFailure) { success, failure ->
        success to failure
    }
    val state = combine(repository.getUserSettings(), busy, message, backupStatus, scheduler) {
            settings, isBusy, status, (lastBackup, lastFailure), (pages, suggestion, history) ->
        SettingsUiState(settings, isBusy, status, lastBackup, pages, suggestion, lastFailure, history, sessionStore.getAccessToken() != null)
    }
        .stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), SettingsUiState())

    fun acceptSchedulerSuggestion(suggestion: SchedulerSuggestion) = viewModelScope.launch { schedulerSettings.accept(suggestion) }
    fun dismissSchedulerSuggestion(suggestion: SchedulerSuggestion) = viewModelScope.launch { schedulerSettings.dismiss(suggestion) }
    fun setRotationDays(days: Int) = viewModelScope.launch { schedulerSettings.setRotationDays(days) }
    fun setDailyGoal(pages: Int) = viewModelScope.launch { schedulerSettings.setDailyGoal(pages) }

    private val _layoutSwitch = MutableStateFlow<LayoutSwitchPreview?>(null)
    /** A layout chosen but not switched to yet, while the user is asked. */
    val layoutSwitch: StateFlow<LayoutSwitchPreview?> = _layoutSwitch.asStateFlow()

    /** Asks first, unless there is no progress to convert. */
    fun chooseLayout(layout: MushafType, firstPageNumber: Int = 0) = viewModelScope.launch {
        val preview = switchLayout.preview(layout, firstPageNumber)
        if (preview.memorizedPages == 0 && preview.converted.pages.isEmpty()) switchLayout(layout, firstPageNumber) else _layoutSwitch.value = preview
    }

    fun confirmLayoutSwitch() {
        val preview = _layoutSwitch.value ?: return
        _layoutSwitch.value = null
        viewModelScope.launch { switchLayout(preview.layout, preview.firstPageNumber) }
    }

    fun cancelLayoutSwitch() { _layoutSwitch.value = null }

    fun update(transform: (UserSettings) -> UserSettings) = viewModelScope.launch {
        repository.updateUserSettings(transform(state.value.settings))
    }

    /** What to do once the user grants access; null if the app was closed while they were being asked. */
    private var pendingRestore: Boolean? = null

    fun backup(context: Context, launchConsent: (PendingIntent) -> Unit) = beginBackupAction(context, restore = false, launchConsent)
    fun restore(context: Context, launchConsent: (PendingIntent) -> Unit) = beginBackupAction(context, restore = true, launchConsent)

    private fun beginBackupAction(context: Context, restore: Boolean, launchConsent: (PendingIntent) -> Unit) = viewModelScope.launch {
        busy.value = true
        message.value = null
        try {
            when (val authorization = authManager.beginDriveAuthorization(context)) {
                is DriveAuthorizationResult.Granted -> performBackupAction(context, authorization.session, restore)
                is DriveAuthorizationResult.RequiresConsent -> {
                    pendingRestore = restore
                    launchConsent(authorization.pendingIntent)
                }
            }
        } catch (error: Exception) {
            message.value = error.message ?: "Google Drive operation failed"
            busy.value = false
        }
    }

    fun completeAuthorization(context: Context, data: Intent?) = viewModelScope.launch {
        if (data == null) {
            message.value = "Google Drive connection was canceled."
            busy.value = false
            return@launch
        }
        // Never guess: backing up when the user asked to restore would replace their backup.
        val restore = pendingRestore ?: run {
            message.value = "Google Drive connection was interrupted. Please try again."
            return@launch
        }
        try {
            performBackupAction(context, authManager.completeDriveAuthorization(data), restore)
        } catch (error: Exception) {
            message.value = error.message ?: "Google Drive authorization failed"
            busy.value = false
        }
    }

    private suspend fun performBackupAction(context: Context, session: GoogleSession, restore: Boolean) {
        sessionStore.saveAccessToken(session.accessToken)
        val result = if (restore) {
            backupManager.performRestore(session.accessToken)
        } else {
            backupManager.performBackup(session.accessToken)
        }
        message.value = if (result.isSuccess) {
            if (restore) "Restore complete" else "Backup complete"
        } else result.exceptionOrNull()?.message ?: "Operation failed"
        if (!restore && result.isSuccess) sessionStore.recordSuccessfulBackup()
        if (!restore && result.isSuccess) failureNotifier.dismiss()
        if (!restore && result.isSuccess && state.value.settings.automaticBackupEnabled) {
            BackupWorker.schedule(context, state.value.settings.backupTime)
        }
        busy.value = false
    }

    fun setAutomaticBackup(context: Context, enabled: Boolean) {
        update { it.copy(automaticBackupEnabled = enabled) }
        if (enabled && sessionStore.getAccessToken() != null) {
            BackupWorker.schedule(context, state.value.settings.backupTime)
        } else BackupWorker.cancel(context)
    }

    fun setBackupTime(context: Context, time: String) {
        update { it.copy(backupTime = time) }
        if (state.value.settings.automaticBackupEnabled && sessionStore.getAccessToken() != null) {
            BackupWorker.schedule(context, time)
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SettingsScreen(
    onBackClick: () -> Unit,
    onEditMemorization: () -> Unit,
    launchAuthorization: (PendingIntent) -> Unit,
    viewModel: SettingsViewModel = hiltViewModel(),
    /** Opened from the "backups are failing" notification. */
    scrollToBackup: Boolean = false
) {
    val state = viewModel.state.collectAsStateWithLifecycle().value
    val settings = state.settings
    val context = LocalContext.current
    val scroll = rememberScrollState()
    var samplesOpen by rememberSaveable { mutableStateOf(false) }
    var shownBackup by rememberSaveable { mutableStateOf(false) }
    var confirmRestore by rememberSaveable { mutableStateOf(false) }
    if (confirmRestore) {
        AlertDialog(
            onDismissRequest = { confirmRestore = false },
            title = { Text("Restore from Google Drive?") },
            text = { Text("Your last backup replaces the pages, reviews and settings on this phone. This can't be undone.") },
            confirmButton = {
                TextButton(onClick = {
                    confirmRestore = false
                    viewModel.restore(context, launchAuthorization)
                }) { Text("Restore") }
            },
            dismissButton = { TextButton(onClick = { confirmRestore = false }) { Text("Cancel") } }
        )
    }
    if (samplesOpen) {
        SamplePagesScreen(
            first = settings.mushafType,
            selected = settings.mushafType,
            firstPageNumber = settings.pageLayout.firstPageNumber,
            onChoose = { layout, firstPageNumber ->
                samplesOpen = false
                // Another number on the same pages changes nothing else, so there's nothing to ask.
                if (layout == settings.mushafType.supportedType) viewModel.update { it.copy(firstPageNumber = firstPageNumber) }
                else viewModel.chooseLayout(layout, firstPageNumber)
            },
            onClose = { samplesOpen = false }
        )
        return
    }
    Scaffold(topBar = {
        TopAppBar(
            title = { FitText("Settings", maxLines = 2) },
            navigationIcon = { IconButton(onClick = onBackClick) { Icon(Icons.AutoMirrored.Rounded.ArrowBack, "Back") } }
        )
    }) { padding ->
        Column(
            Modifier.fillMaxSize().padding(padding).consumeWindowInsets(padding).imePadding().verticalScroll(scroll).widthIn(max = 720.dp).padding(16.dp),
            verticalArrangement = Arrangement.spacedBy(16.dp)
        ) {
            Text("Mushaf (Quran print layout)", style = MaterialTheme.typography.titleLarge)
            MushafLayoutSection(
                settings = settings,
                onLayout = { viewModel.chooseLayout(it) },
                onFirstPageNumber = { number -> viewModel.update { it.copy(firstPageNumber = number) } },
                onOpenSamples = { samplesOpen = true }
            )
            viewModel.layoutSwitch.collectAsStateWithLifecycle().value?.let { preview ->
                LayoutSwitchDialog(
                    preview = preview,
                    from = settings.mushafType,
                    onConfirm = viewModel::confirmLayoutSwitch,
                    onDismiss = viewModel::cancelLayoutSwitch
                )
            }

            HorizontalDivider()
            Text("Memorization", style = MaterialTheme.typography.titleLarge)
            Text("Add or remove pages you've memorized.", style = MaterialTheme.typography.bodySmall)
            OutlinedButton(onClick = onEditMemorization, modifier = Modifier.fillMaxWidth()) {
                Text("Update current memorization")
            }
            Text("The dashboard suggests the next pages to memorize using these.", style = MaterialTheme.typography.bodySmall)
            ChoiceSetting(
                label = "Direction",
                selected = settings.memorizationDirection,
                options = MemorizationDirection.entries,
                optionLabel = { it.label },
                onSelect = { direction -> viewModel.update { it.copy(memorizationDirection = direction) } }
            )
            ChoiceSetting(
                label = "Memorize",
                selected = settings.memorizeBy,
                options = MemorizeBy.entries,
                optionLabel = { it.label },
                onSelect = { unit -> viewModel.update { it.copy(memorizeBy = unit) } }
            )
            ChoiceSetting(
                label = "New pages a day",
                selected = settings.newPagesPerDay,
                options = (1..5).toList(),
                optionLabel = { if (it == 1) "1 page" else "$it pages" },
                onSelect = { pages -> viewModel.update { it.copy(newPagesPerDay = pages) } }
            )

            HorizontalDivider()
            Text("Review plan", style = MaterialTheme.typography.titleLarge)
            SchedulerSettingsSection(
                settings = settings,
                memorizedPages = state.memorizedPages,
                suggestion = state.schedulerSuggestion,
                history = state.reviewHistory,
                onAcceptSuggestion = { viewModel.acceptSchedulerSuggestion(it) },
                onDismissSuggestion = { viewModel.dismissSchedulerSuggestion(it) },
                onRotationDays = { viewModel.setRotationDays(it) },
                onDailyGoal = { viewModel.setDailyGoal(it) }
            )
            Column {
                ChoiceSetting(
                    label = "Review order",
                    selected = settings.reviewOrder,
                    options = ReviewOrder.entries,
                    optionLabel = { it.label },
                    onSelect = { order -> viewModel.update { it.copy(reviewOrder = order) } }
                )
                Text(
                    "For the pages in regular review. Those that need practice and new ones come before them.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            ReciteSection()

            HorizontalDivider()
            Text("Reminders", style = MaterialTheme.typography.titleLarge)
            SwitchSetting("Remind me to review", settings.notificationsEnabled) { viewModel.update { s -> s.copy(notificationsEnabled = it) } }
            if (settings.notificationsEnabled) {
                TimeField("Morning reminder", settings.morningNotificationTime) { viewModel.update { s -> s.copy(morningNotificationTime = it) } }
                TimeField("Evening reminder", settings.eveningNotificationTime) { viewModel.update { s -> s.copy(eveningNotificationTime = it) } }
                ExactAlarmPrompt()
            }
            // Also decides when the dashboard shows the summary, so it's here with reminders off too.
            WeeklyDaySetting(settings.weeklyNotificationDay) { viewModel.update { s -> s.copy(weeklyNotificationDay = it) } }

            HorizontalDivider()
            Text("Appearance", style = MaterialTheme.typography.titleLarge)
            SingleChoiceSegmentedButtonRow(Modifier.fillMaxWidth()) {
                AppTheme.entries.forEachIndexed { index, theme ->
                    SegmentedButton(
                        selected = settings.theme == theme,
                        onClick = { viewModel.update { it.copy(theme = theme) } },
                        shape = SegmentedButtonDefaults.itemShape(index, AppTheme.entries.size)
                    ) { FitText(theme.name.lowercase().replaceFirstChar(Char::uppercase)) }
                }
            }

            HorizontalDivider()
            val backupSection = remember { BringIntoViewRequester() }
            // Once, and not again when the sample pages close.
            if (scrollToBackup && !shownBackup) {
                LaunchedEffect(Unit) {
                    withFrameNanos { }
                    backupSection.bringIntoView()
                    shownBackup = true
                }
            }
            Text("Backup & restore", style = MaterialTheme.typography.titleLarge, modifier = Modifier.bringIntoViewRequester(backupSection))
            val clock = clockPattern(uses24HourClock())
            Text(
                state.lastSuccessfulBackup?.let { timestamp ->
                    "Last successful backup: " + java.time.Instant.ofEpochMilli(timestamp)
                        .atZone(java.time.ZoneId.systemDefault())
                        .format(DateTimeFormatter.ofPattern("MMM d, yyyy 'at' $clock", Locale.getDefault()))
                } ?: "Not backed up yet",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            state.lastBackupFailure?.let { failure ->
                BackupFailureNote(failure, enabled = !state.isBusy) { viewModel.backup(context, launchAuthorization) }
            }
            SwitchSetting("Automatic daily backup", settings.automaticBackupEnabled) { viewModel.setAutomaticBackup(context, it) }
            if (settings.automaticBackupEnabled && !state.driveConnected && state.lastBackupFailure == null) {
                Text(
                    "Tap Back up to Google Drive once to sign in. Daily backups start after that.",
                    style = MaterialTheme.typography.bodyMedium
                )
            }
            if (settings.automaticBackupEnabled) {
                TimeField("Back up at", settings.backupTime) { viewModel.setBackupTime(context, it) }
                Text(
                    "Android may run the backup somewhat later than this, for example when the phone has no connection or its battery is low.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Button(
                onClick = { viewModel.backup(context, launchAuthorization) },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Back up to Google Drive") }
            Text(
                "Each backup replaces the one before it.",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            OutlinedButton(
                onClick = { confirmRestore = true },
                enabled = !state.isBusy,
                modifier = Modifier.fillMaxWidth()
            ) { Text("Restore from Google Drive") }
            if (state.isBusy || state.message != null) BackupStatus(state.isBusy, state.message)

            HorizontalDivider()
            Text("Credits", style = MaterialTheme.typography.titleLarge)
            PageDataCredit()
            PageTextCredit()
            ReciteCredit()
        }
    }
}

@Composable private fun BackupFailureNote(failure: BackupFailure, enabled: Boolean, onRetry: () -> Unit) {
    val locale = LocalConfiguration.current.locales[0]
    val time = java.time.Instant.ofEpochMilli(failure.at)
        .atZone(java.time.ZoneId.systemDefault())
        .format(DateTimeFormatter.ofPattern("MMM d 'at' ${clockPattern(uses24HourClock())}", locale))
    Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer)) {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("Last backup failed", style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            Text(
                "$time. ${failure.reason}".trim(),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onErrorContainer
            )
            if (failure.consecutiveFailedDays > 1) {
                Text(
                    "Automatic backups have failed ${failure.consecutiveFailedDays} days in a row.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onErrorContainer
                )
            }
            Button(onClick = onRetry, enabled = enabled) { Text(if (failure.needsSignIn) "Sign in again" else "Back up now") }
        }
    }
}

/** Sits below the backup buttons, which are often at the screen's edge, so it scrolls itself into view. */
@OptIn(ExperimentalFoundationApi::class)
@Composable private fun BackupStatus(isBusy: Boolean, message: String?) {
    val requester = remember { BringIntoViewRequester() }
    LaunchedEffect(isBusy, message) {
        withFrameNanos { } // Wait until the new content has been laid out.
        requester.bringIntoView()
    }
    Column(
        Modifier.fillMaxWidth().bringIntoViewRequester(requester).padding(bottom = 16.dp).semantics { liveRegion = LiveRegionMode.Polite },
        verticalArrangement = Arrangement.spacedBy(16.dp)
    ) {
        if (isBusy) LinearProgressIndicator(Modifier.fillMaxWidth())
        message?.let { Text(it, color = MaterialTheme.colorScheme.primary) }
    }
}

/** Offers the "Alarms & reminders" permission, without which reminders may come up to an hour late. */
@Composable private fun ExactAlarmPrompt() {
    if (Build.VERSION.SDK_INT < 31) return
    val context = LocalContext.current
    val alarmManager = remember { context.getSystemService(AlarmManager::class.java) }
    var allowed by remember { mutableStateOf(alarmManager.canScheduleExactAlarms()) }
    LifecycleResumeEffect(Unit) {
        allowed = alarmManager.canScheduleExactAlarms()
        onPauseOrDispose { }
    }
    if (allowed) return
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(
            "Reminders may arrive up to an hour late. Allow alarms & reminders to get them on time.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        OutlinedButton(onClick = {
            val intent = Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.fromParts("package", context.packageName, null))
            runCatching { context.startActivity(intent) }
        }) { Text("Allow on-time reminders") }
    }
}

@Composable private fun SwitchSetting(label: String, checked: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(value = checked, role = Role.Switch, onValueChange = onChange),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, Modifier.weight(1f).padding(end = 12.dp))
        // The row handles taps and accessibility, so the switch itself is display-only.
        Switch(checked, onCheckedChange = null)
    }
}

@Composable private fun WeeklyDaySetting(isoDay: Int, onChange: (Int) -> Unit) {
    Column {
        ChoiceSetting(
            label = "Weekly summary day",
            selected = DayOfWeek.of(isoDay.coerceIn(1, 7)),
            options = SUNDAY_FIRST,
            optionLabel = { it.displayName() },
            onSelect = { onChange(it.value) }
        )
        Text(
            "The dashboard shows how your week went on this day. With reminders on, you're told too.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

private val SUNDAY_FIRST = listOf(DayOfWeek.SUNDAY) + DayOfWeek.entries.minus(DayOfWeek.SUNDAY)

private val ReviewOrder.label: String
    get() = when (this) {
        ReviewOrder.OLDEST_FIRST -> "Memorized longest ago first"
        ReviewOrder.NEWEST_FIRST -> "Memorized most recently first"
        ReviewOrder.PAGE_ORDER -> "In page order"
    }

private fun DayOfWeek.displayName(): String = name.lowercase().replaceFirstChar(Char::uppercase)

@OptIn(ExperimentalMaterial3Api::class)
@Composable private fun TimeField(label: String, value: String, onChange: (String) -> Unit) {
    val parsed = remember(value) { runCatching { LocalTime.parse(value) }.getOrDefault(LocalTime.NOON) }
    var showPicker by rememberSaveable { mutableStateOf(false) }
    val clock = clockFormat()
    val display = remember(parsed, clock) { parsed.format(clock) }
    OutlinedButton(onClick = { showPicker = true }, modifier = Modifier.fillMaxWidth()) {
        Column(Modifier.fillMaxWidth()) {
            Text(label, style = MaterialTheme.typography.labelSmall)
            Text(display, style = MaterialTheme.typography.titleMedium)
        }
    }
    if (showPicker) {
        val pickerState = rememberTimePickerState(initialHour = parsed.hour, initialMinute = parsed.minute, is24Hour = uses24HourClock())
        AlertDialog(
            onDismissRequest = { showPicker = false },
            title = { Text(label) },
            text = { TimePicker(state = pickerState) },
            confirmButton = {
                TextButton(onClick = {
                    onChange("%02d:%02d".format(Locale.US, pickerState.hour, pickerState.minute))
                    showPicker = false
                }) { Text("Save") }
            },
            dismissButton = { TextButton(onClick = { showPicker = false }) { Text("Cancel") } }
        )
    }
}
