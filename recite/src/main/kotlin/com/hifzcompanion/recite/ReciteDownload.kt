package com.hifzcompanion.recite

import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/** Why the download gave up. */
enum class ReciteProblem {
    INTERRUPTED,
    NO_SPACE,

    /** Google Play isn't on the phone, or doesn't have the module for it. */
    NOT_ON_PLAY
}

/** Whether reciting is on, and how far its download is. */
sealed interface ReciteState {
    data object Off : ReciteState

    /** Turned on, and about to download or waiting for a connection. */
    data object Waiting : ReciteState
    data class Downloading(val bytes: Long, val total: Long) : ReciteState
    data class Failed(val problem: ReciteProblem) : ReciteState
    data object Ready : ReciteState
}

/** What the user chose and what came of it, kept on this phone and never backed up. */
interface ReciteChoice {
    enum class Saved { OFF, WANTED, FAILED, READY }

    val saved: StateFlow<Saved>
    val problem: ReciteProblem
    fun save(value: Saved, problem: ReciteProblem = ReciteProblem.INTERRUPTED)
}

/** Runs [ReciteDownload.run] in the background, once there is a connection. */
interface DownloadJob {
    fun start()
    fun cancel()
}

interface ReciteStorage {
    fun isLow(): Boolean
    fun deleteFiles()
}

/**
 * Turning reciting on downloads two parts: the engine's module from Google Play and then the
 * engine's own files. Turning it off removes both.
 */
@Singleton
class ReciteDownload @Inject constructor(
    private val choice: ReciteChoice,
    private val delivery: EngineDelivery,
    private val engine: EngineProvider,
    private val storage: ReciteStorage,
    private val job: DownloadJob
) {
    private val progress = MutableStateFlow<ReciteState.Downloading?>(null)
    private val oneAtATime = Mutex()

    val question: StateFlow<PlayQuestion?> = delivery.question

    val state: Flow<ReciteState> = combine(choice.saved, progress) { saved, downloading ->
        when (saved) {
            ReciteChoice.Saved.OFF -> ReciteState.Off
            ReciteChoice.Saved.WANTED -> downloading ?: ReciteState.Waiting
            ReciteChoice.Saved.FAILED -> ReciteState.Failed(choice.problem)
            ReciteChoice.Saved.READY -> ReciteState.Ready
        }
    }.distinctUntilChanged()

    fun turnOn() {
        choice.save(ReciteChoice.Saved.WANTED)
        job.start()
    }

    suspend fun turnOff() {
        choice.save(ReciteChoice.Saved.OFF)
        job.cancel()
        delivery.remove()
        // A download that is stopping may still be writing.
        oneAtATime.withLock { if (choice.saved.value == ReciteChoice.Saved.OFF) storage.deleteFiles() }
    }

    /** Downloads what is missing. Returns false if it's worth trying again in a while, which only happens with [mayRetry]. */
    suspend fun run(mayRetry: Boolean): Boolean = oneAtATime.withLock {
        if (choice.saved.value != ReciteChoice.Saved.WANTED) return true
        try {
            var module = 0L
            progress.value = ReciteState.Downloading(0, MODULE_BYTES + ReciteFiles.BYTES)
            delivery.install { bytes, total ->
                // Play gives the size once it has looked it up.
                if (total > 0) module = total
                progress.value = ReciteState.Downloading(bytes, (if (total > 0) total else MODULE_BYTES) + ReciteFiles.BYTES)
            }
            engine.engine().download { bytes ->
                progress.value = ReciteState.Downloading(module + bytes, module + ReciteFiles.BYTES)
            }
            // Unless it was turned off meanwhile.
            if (choice.saved.value == ReciteChoice.Saved.WANTED) choice.save(ReciteChoice.Saved.READY)
        } catch (error: CancellationException) {
            throw error
        } catch (_: DeclinedException) {
            if (choice.saved.value == ReciteChoice.Saved.WANTED) choice.save(ReciteChoice.Saved.OFF)
        } catch (error: Throwable) {
            // Errors too: a library of the engine that can't be loaded is one.
            val problem = when {
                storage.isLow() -> ReciteProblem.NO_SPACE
                error is DeliveryException -> error.reason
                else -> ReciteProblem.INTERRUPTED
            }
            if (problem == ReciteProblem.INTERRUPTED && mayRetry) return false
            if (choice.saved.value == ReciteChoice.Saved.WANTED) choice.save(ReciteChoice.Saved.FAILED, problem)
        } finally {
            progress.value = null
        }
        true
    }

    companion object {
        /** About what Play downloads for the engine's module on a phone, until it gives the size. */
        const val MODULE_BYTES = 14_300_000L

        /** Both parts, as the app says it before downloading. */
        const val MEGABYTES = 56
    }
}
