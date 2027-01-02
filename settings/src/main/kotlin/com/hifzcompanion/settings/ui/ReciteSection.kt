package com.hifzcompanion.settings.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.hifzcompanion.recite.ReciteAvailability
import com.hifzcompanion.recite.ReciteDownload
import com.hifzcompanion.recite.ReciteProblem
import com.hifzcompanion.recite.ReciteState
import dagger.hilt.android.lifecycle.HiltViewModel
import javax.inject.Inject
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

@HiltViewModel
class ReciteViewModel @Inject constructor(
    private val download: ReciteDownload,
    availability: ReciteAvailability
) : ViewModel() {
    val isOffered = availability.isOffered
    val state = download.state.stateIn(viewModelScope, SharingStarted.WhileSubscribed(5_000), null)
    val question = download.question

    fun turnOn() = download.turnOn()

    // To the end even if Settings is closed meanwhile, so nothing is left on the phone.
    fun turnOff() = viewModelScope.launch { withContext(Dispatchers.IO + NonCancellable) { download.turnOff() } }
}

/** Turning reciting on and off. Nothing at all in builds that don't offer it yet. */
@Composable
internal fun ReciteSection(viewModel: ReciteViewModel = hiltViewModel()) {
    if (!viewModel.isOffered) return
    val state = viewModel.state.collectAsStateWithLifecycle().value ?: return
    val question = viewModel.question.collectAsStateWithLifecycle().value
    // Play's answer arrives as the download's next state, so there's nothing to do with the result.
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.StartIntentSenderForResult()) { }
    var asked by rememberSaveable { mutableIntStateOf(-1) }
    LaunchedEffect(question) {
        if (question != null && question.id != asked) {
            asked = question.id
            question.ask(launcher)
        }
    }
    HorizontalDivider()
    Text("Recite aloud", style = MaterialTheme.typography.titleLarge)
    ReciteSetting(
        state = state,
        onTurnOn = viewModel::turnOn,
        onTurnOff = { viewModel.turnOff() },
        // For when Play's dialog was closed without an answer.
        onAnswerPlay = question?.let { { it.ask(launcher) } }
    )
}

@Composable
fun ReciteSetting(
    state: ReciteState,
    onTurnOn: () -> Unit,
    onTurnOff: () -> Unit,
    onAnswerPlay: (() -> Unit)? = null
) {
    var offering by rememberSaveable { mutableStateOf(false) }
    var removing by rememberSaveable { mutableStateOf(false) }
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(
            Modifier.fillMaxWidth().heightIn(min = 48.dp).toggleable(
                value = state != ReciteState.Off,
                role = Role.Switch,
                onValueChange = { on ->
                    when {
                        on -> offering = true
                        // Only a finished download is worth asking about.
                        state == ReciteState.Ready -> removing = true
                        else -> onTurnOff()
                    }
                }
            ),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Column(Modifier.weight(1f).padding(end = 12.dp)) {
                Text("Let the app listen")
                Text(
                    state.summary(),
                    Modifier.semantics { liveRegion = LiveRegionMode.Polite },
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            // The row handles taps and accessibility, so the switch itself is display-only.
            Switch(state != ReciteState.Off, onCheckedChange = null)
        }
        when (state) {
            is ReciteState.Downloading -> {
                LinearProgressIndicator(
                    progress = { if (state.total > 0) (state.bytes.toFloat() / state.total).coerceIn(0f, 1f) else 0f },
                    modifier = Modifier.fillMaxWidth()
                )
                DownloadSize(state)
                if (onAnswerPlay != null) OutlinedButton(onClick = onAnswerPlay) { Text("Continue in Google Play") }
            }
            is ReciteState.Failed -> OutlinedButton(onClick = onTurnOn) { Text("Try again") }
            else -> Unit
        }
    }
    if (offering) OfferDialog(
        onDownload = {
            offering = false
            onTurnOn()
        },
        onDismiss = { offering = false }
    )
    if (removing) AlertDialog(
        onDismissRequest = { removing = false },
        title = { Text("Stop using Recite aloud?") },
        text = { Text("This frees the space its download takes. To turn it on again, you'd download ${ReciteDownload.MEGABYTES} MB again.") },
        confirmButton = {
            TextButton(onClick = {
                removing = false
                onTurnOff()
            }) { Text("Turn off") }
        },
        dismissButton = { TextButton(onClick = { removing = false }) { Text("Cancel") } }
    )
}

@Composable
private fun ReciteState.summary(): String = when (this) {
    ReciteState.Off -> "Recite a review from memory and the app follows along. Off unless you turn it on."
    ReciteState.Waiting -> {
        // Usually it starts at once.
        var waiting by remember { mutableStateOf(false) }
        LaunchedEffect(Unit) {
            delay(3_000)
            waiting = true
        }
        if (waiting) "Waiting for a connection. The download starts by itself." else "Starting the download"
    }
    is ReciteState.Downloading -> if (bytes >= total) "Almost ready" else "Downloading. You can leave this screen."
    is ReciteState.Failed -> when (problem) {
        ReciteProblem.INTERRUPTED -> "The download didn't finish. Check your connection, then try again."
        ReciteProblem.NO_SPACE -> "There isn't enough space on this phone. Free up about 150 MB, then try again."
        ReciteProblem.NOT_ON_PLAY -> "Google Play couldn't provide this download for this phone."
    }
    ReciteState.Ready -> "Ready. Works offline, and your voice stays on this phone."
}

/** Apart from the summary, which TalkBack reads out at every change. */
@Composable
private fun DownloadSize(state: ReciteState.Downloading) {
    if (state.bytes >= state.total) return
    Text(
        "${megabytes(state.bytes)} of ${megabytes(state.total)} MB",
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

private fun megabytes(bytes: Long) = (bytes + 500_000) / 1_000_000

/** What it does, costs and can't do, before anything is downloaded. */
@Composable
private fun OfferDialog(onDownload: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Turn on Recite aloud?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                Text("Recite a page from memory. The app follows, then shows places to check before you rate it.")
                Text("It downloads ${ReciteDownload.MEGABYTES} MB once. After that it works offline.")
                Text("Your voice stays on this phone and isn't saved.")
                Text("It misses some mistakes and can mark words you said correctly. It works best for adults reciting Hafs at a moderate pace.")
            }
        },
        confirmButton = { TextButton(onClick = onDownload) { Text("Download") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Not now") } }
    )
}

/** Whose engine and text the listening uses (docs/CREDITS.md). */
@Composable
internal fun ReciteCredit(viewModel: ReciteViewModel = hiltViewModel()) {
    if (!viewModel.isOffered) return
    val style = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            append("Recite aloud listens with ")
            withLink(LinkAnnotation.Url("https://tilawa.dev", style)) { append("Tilawa") }
            append(", which compares what it hears with the Qur'an text of ")
            withLink(LinkAnnotation.Url("https://tanzil.net", style)) { append("Tanzil") }
            append(".")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
