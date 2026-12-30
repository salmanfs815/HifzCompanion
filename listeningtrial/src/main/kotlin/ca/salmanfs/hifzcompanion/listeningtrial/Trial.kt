package ca.salmanfs.hifzcompanion.listeningtrial

import android.app.Application
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.BatteryManager
import android.os.Build
import android.os.Debug
import android.os.SystemClock
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import dev.tilawa.Microphone
import dev.tilawa.Passage
import dev.tilawa.SessionPolicy
import dev.tilawa.Tilawa
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaOptions
import dev.tilawa.TilawaSession
import dev.tilawa.WordRef
import java.io.File
import java.text.DateFormat
import java.util.Date
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

class TrialApp : Application() {
    /** One for the whole process: loading takes seconds, and a take must be able to finish after the screen has gone. */
    val trial by lazy { Trial(this) }
}

enum class Phase { Loading, Failed, Ready, Listening, Finishing }

/** The engine and the take under way. Used from the main thread only. */
class Trial(private val context: Context) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val results = File(context.filesDir, "results.txt")

    var phase by mutableStateOf(Phase.Loading)
        private set
    var status by mutableStateOf("")
        private set
    var take by mutableStateOf<Take?>(null)
        private set
    var savedResults by mutableStateOf(runCatching { results.readText() }.getOrDefault(""))
        private set
    var words by mutableStateOf<ReferenceWords?>(null)
        private set

    private var tilawa: Tilawa? = null
    private var session: TilawaSession? = null
    private var microphone: Microphone? = null
    private var collecting: Job? = null
    private var startedAt = 0L
    /** The finished take's report, rewritten when a mark is answered later. */
    private var finished: (() -> String)? = null
    private var resultsBefore = ""

    /** Tilawa's own files: the model and its reference, outside backups. */
    private val tilawaFiles = File(context.noBackupFilesDir, "tilawa")

    init {
        load()
    }

    fun load() {
        if (tilawa != null) return
        phase = Phase.Loading
        status = "Starting…"
        scope.launch {
            val downloaded = withContext(Dispatchers.IO) { tilawaFiles.walkTopDown().any { it.extension == "onnx" } }
            val t0 = SystemClock.elapsedRealtime()
            try {
                val loaded = Tilawa.create(
                    context,
                    TilawaOptions(
                        telemetry = false, // no usage counts leave the phone
                        onProgress = { p -> status = "Downloading ${p.key.substringAfterLast('/')}: ${100 * p.loaded / p.total}%" },
                    ),
                )
                val took = Take.seconds(SystemClock.elapsedRealtime() - t0)
                tilawa = loaded
                words = withContext(Dispatchers.IO) { ReferenceWords.load(tilawaFiles) }
                save("Start-up: $took " + if (downloaded) "(already downloaded)" else "(with the download)")
                status = "Ready in $took"
                phase = Phase.Ready
            } catch (e: CancellationException) {
                throw e
            } catch (e: Exception) {
                status = "Couldn't start: ${e.message}"
                phase = Phase.Failed
            }
        }
    }

    /** Needs the microphone permission. */
    fun listen(page: Int, tellThePage: Boolean) {
        scope.launch {
            val opened = begin(page, tellThePage) ?: return@launch
            try {
                microphone = opened.listen()
            } catch (e: Exception) {
                abandon("Couldn't use the microphone: ${e.message}")
            }
        }
    }

    /** Opens a take without a microphone; the test pushes its own audio into the session this returns. */
    suspend fun begin(page: Int, tellThePage: Boolean, stayOnPage: Boolean = tellThePage): TilawaSession? {
        val engine = tilawa ?: return null
        if (phase != Phase.Ready) return null
        phase = Phase.Listening
        status = "The screen stays on. Leaving this screen ends the take"
        finished = null
        val current = Take(page, tellThePage, battery())
        take = current
        return try {
            val opened = if (tellThePage) {
                val passage = Pages.passageFrom(page)
                engine.startMemorization(
                    Passage(passage.surah, passage.first, passage.last),
                    // The change build.gradle.kts makes to Tilawa's engine.
                    SessionPolicy(extra = mapOf("refinements" to mapOf("stayInPassage" to stayOnPage))),
                )
            } else {
                engine.startFreeRecitation()
            }
            session = opened
            startedAt = SystemClock.elapsedRealtime()
            // Undispatched: collecting has to start before the first audio.
            collecting = scope.launch(start = CoroutineStart.UNDISPATCHED) {
                try {
                    opened.events.collect { show(current, it) }
                } catch (e: CancellationException) {
                    throw e
                } catch (e: Exception) {
                    status = "Tilawa stopped: ${e.message}"
                }
            }
            opened
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            abandon("Couldn't start listening: ${e.message}")
            null
        }
    }

    private fun show(current: Take, event: TilawaEvent) {
        when (event) {
            is TilawaEvent.Position -> event.observed.firstOrNull().let { best ->
                current.onPosition(
                    SystemClock.elapsedRealtime() - startedAt, event.timeMs, event.state,
                    best?.word?.place(), best?.spanStart?.place(),
                )
                if (event.hold == "start") current.onMisfit(event.timeMs)
            }
            is TilawaEvent.Checker -> current.onChecker(event.id, event.state, event.due, event.errorClass, event.location.place())
            else -> {}
        }
    }

    fun stop() {
        scope.launch { finish() }
    }

    suspend fun finish() {
        if (phase != Phase.Listening) return
        val current = take ?: return
        val open = session ?: return
        phase = Phase.Finishing
        val recited = SystemClock.elapsedRealtime() - startedAt
        val problem = try {
            microphone?.stop() ?: open.end() // lets the audio still queued through first
            null
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            e.message
        }
        collecting?.join()
        open.dispose()
        val finishing = SystemClock.elapsedRealtime() - startedAt - recited
        val after = battery()
        val memory = withContext(Dispatchers.Default) { Debug.MemoryInfo().also(Debug::getMemoryInfo).totalPss / 1024 }
        val header = "Take on ${DateFormat.getDateTimeInstance(DateFormat.MEDIUM, DateFormat.SHORT).format(Date())}, " +
            "${Build.MANUFACTURER} ${Build.MODEL}, Android ${Build.VERSION.RELEASE}"
        resultsBefore = savedResults
        finished = {
            listOfNotNull(header, current.report(recited, finishing, after, memory), problem?.let { "Ended with an error: $it" }).joinToString("\n")
        }
        close()
        saveTake()
        status = "Saved. Ready for the next one"
        phase = Phase.Ready
    }

    private fun abandon(message: String) {
        session?.dispose()
        close()
        take = null
        status = message
        phase = Phase.Ready
    }

    private fun close() {
        session = null
        microphone = null
        collecting = null
    }

    fun judge(mark: Mark, verdict: Verdict) {
        take?.judge(mark.id, verdict)
        saveTake()
    }

    fun missedSlip(change: Int) {
        take?.let { it.missedSlips = (it.missedSlips + change).coerceAtLeast(0) }
        saveTake()
    }

    /** The take's report again, with the answers given since. */
    private fun saveTake() {
        val report = finished ?: return
        savedResults = resultsBefore
        save(report())
    }

    private fun save(entry: String) {
        savedResults = if (savedResults.isBlank()) entry else "$savedResults\n\n$entry"
        results.writeText(savedResults)
    }

    private fun battery(): Battery? {
        val now = context.registerReceiver(null, IntentFilter(Intent.ACTION_BATTERY_CHANGED)) ?: return null
        val counter = context.getSystemService(BatteryManager::class.java).getLongProperty(BatteryManager.BATTERY_PROPERTY_CHARGE_COUNTER)
        return Battery(
            percent = 100 * now.getIntExtra(BatteryManager.EXTRA_LEVEL, 0) / now.getIntExtra(BatteryManager.EXTRA_SCALE, 100).coerceAtLeast(1),
            microampHours = counter.takeIf { it > 0 }, // some phones don't report it
            celsius = now.getIntExtra(BatteryManager.EXTRA_TEMPERATURE, 0) / 10.0,
            pluggedIn = now.getIntExtra(BatteryManager.EXTRA_PLUGGED, 0) != 0,
        )
    }

    private fun WordRef.place() = Place(surah, ayah, word)
}
