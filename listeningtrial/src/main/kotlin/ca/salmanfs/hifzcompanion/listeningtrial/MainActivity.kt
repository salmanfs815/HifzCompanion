package ca.salmanfs.hifzcompanion.listeningtrial

import android.Manifest
import android.content.ClipData
import android.content.ClipboardManager
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.FilterChip
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp

class MainActivity : ComponentActivity() {
    private val trial get() = (application as TrialApp).trial

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            MaterialTheme(if (isSystemInDarkTheme()) darkColorScheme() else lightColorScheme()) {
                Surface(Modifier.fillMaxSize()) { TrialScreen(trial, ::copy) }
            }
            // The screen going off would end the take.
            LaunchedEffect(trial.phase) {
                if (trial.phase == Phase.Listening) window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
                else window.clearFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
            }
        }
    }

    /** Leaving the screen ends the take and saves it, so the microphone is only ever open while this is in view. */
    override fun onStop() {
        super.onStop()
        trial.stop()
    }

    private fun copy(text: String) {
        getSystemService(ClipboardManager::class.java).setPrimaryClip(ClipData.newPlainText("Listening trial", text))
    }
}

@Composable
private fun TrialScreen(trial: Trial, copy: (String) -> Unit) {
    var pageText by rememberSaveable { mutableStateOf("582") }
    var tellThePage by rememberSaveable { mutableStateOf(true) }
    var needsMicrophone by rememberSaveable { mutableStateOf(false) }
    val page = pageText.toIntOrNull()?.takeIf { it in 1..Pages.LAST }
    val askForMicrophone = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { allowed ->
        needsMicrophone = !allowed
        if (allowed && page != null) trial.listen(page, tellThePage)
    }

    Column(
        Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(16.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Listening trial", style = MaterialTheme.typography.headlineSmall)
        Text(trial.status, style = MaterialTheme.typography.bodyMedium)

        when (trial.phase) {
            Phase.Loading, Phase.Finishing -> {}
            Phase.Failed -> Button(onClick = trial::load) { Text("Try again") }
            Phase.Ready -> {
                OutlinedTextField(
                    value = pageText,
                    onValueChange = { pageText = it.filter(Char::isDigit).take(3) },
                    label = { Text("Page to start from") },
                    supportingText = { Text(page?.let(Pages::label) ?: "A page from 1 to ${Pages.LAST}") },
                    isError = page == null,
                    singleLine = true,
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                    modifier = Modifier.fillMaxWidth(),
                )
                Row(
                    Modifier.fillMaxWidth().toggleable(tellThePage, role = Role.Switch) { tellThePage = it },
                    horizontalArrangement = Arrangement.spacedBy(12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Column(Modifier.weight(1f)) {
                        Text("Tell Tilawa the page")
                        Text("Off: it has to find the place by itself", style = MaterialTheme.typography.bodySmall)
                    }
                    Switch(checked = tellThePage, onCheckedChange = null)
                }
                if (needsMicrophone) Text("Allow the microphone to start. If Android no longer asks, turn it on in the app's settings.", color = MaterialTheme.colorScheme.error)
                Button(onClick = { askForMicrophone.launch(Manifest.permission.RECORD_AUDIO) }, enabled = page != null, modifier = Modifier.fillMaxWidth()) {
                    Text("Start reciting")
                }
            }
            Phase.Listening -> {}
        }

        val take = trial.take
        if (take != null) TakeView(trial, take, trial.changes)

        if (trial.savedResults.isNotEmpty() && trial.phase == Phase.Ready) {
            OutlinedButton(onClick = { copy(trial.savedResults) }, modifier = Modifier.fillMaxWidth()) { Text("Copy all results") }
            Text(trial.savedResults, style = MaterialTheme.typography.bodySmall)
        }
        Text(
            "Your recitation is never saved or sent. Results stay on this phone until you copy them. Quran text: Tanzil.net, through Tilawa.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun TakeView(trial: Trial, take: Take, @Suppress("UNUSED_PARAMETER") changes: Int) {
    val listening = trial.phase == Phase.Listening
    if (listening || trial.phase == Phase.Finishing) {
        val place = take.place
        val page = place?.let { Pages.pageOf(it.surah, it.ayah) }
        Text(
            when {
                !listening -> "Finishing…"
                take.state == "locked" -> "Following you"
                take.state == "ambiguous" -> "Not sure where you are"
                take.state == "lost" -> "Lost your place"
                else -> "Listening for your place…"
            },
            style = MaterialTheme.typography.titleLarge,
        )
        if (place != null && page != null) {
            Text("Page $page, ${Pages.surahName(place.surah)} ayah ${place.ayah}, word ${place.word}", style = MaterialTheme.typography.titleMedium)
            Text("Followed ${take.followedOn(page)} of ${Pages.ayahsOn(page)} ayahs on this page")
        }
        if (listening) Button(onClick = trial::stop, modifier = Modifier.fillMaxWidth()) { Text("Stop") }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalAlignment = Alignment.CenterVertically) {
        Text("Slips it missed: ${take.missedSlips}", Modifier.weight(1f))
        OutlinedButton(onClick = { trial.missedSlip(-1) }, enabled = take.missedSlips > 0) { Text("−") }
        OutlinedButton(onClick = { trial.missedSlip(1) }) { Text("+") }
    }
    if (take.marks.isEmpty()) {
        Text("Nothing marked")
    } else {
        Text("Marked as possible mistakes", style = MaterialTheme.typography.titleMedium)
    }
    for (mark in take.marks) {
        Card(Modifier.fillMaxWidth()) {
            Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text("${Pages.surahName(mark.place.surah)} ayah ${mark.place.ayah}, word ${mark.place.word}: ${Take.kindText(mark.kind)}")
                trial.words?.word(mark.place)?.let { Text(it, fontSize = 26.sp, lineHeight = 44.sp) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    FilterChip(mark.verdict == Verdict.MySlip, { trial.judge(mark, Verdict.MySlip) }, { Text("My slip") })
                    FilterChip(mark.verdict == Verdict.SaidRight, { trial.judge(mark, Verdict.SaidRight) }, { Text("I said it right") })
                }
            }
        }
    }
}
