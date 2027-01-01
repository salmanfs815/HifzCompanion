package ca.salmanfs.hifzcompanion.listeningtrial

import android.os.SystemClock
import dev.tilawa.Passage
import dev.tilawa.Tilawa
import dev.tilawa.TilawaEvent
import dev.tilawa.TilawaSession
import dev.tilawa.WordRef

/**
 * One take's way through Tilawa: a session, and a new one on the same page each time Tilawa leaves it ([PageKeeper]).
 * Tilawa itself is unchanged. Used from the main thread only.
 */
class Listening private constructor(
    private val engine: Tilawa,
    private val take: Take,
    private val keeper: PageKeeper?,
    private var session: TilawaSession,
) {
    private val startedAt = SystemClock.elapsedRealtime()
    private var sessions = 1
    private var samples = 0L

    /** When the session began, on the clock of the whole take. */
    private var sessionStartMs = 0L

    /** 16 kHz mono. Returns once Tilawa has heard it. */
    suspend fun hear(audio: FloatArray) {
        val events = session.pushAudio(audio)
        samples += audio.size
        if (!show(events)) startOver()
    }

    suspend fun end() {
        try {
            show(session.end(), ending = true)
        } finally {
            session.dispose()
        }
    }

    fun dispose() = session.dispose()

    private suspend fun startOver() {
        val old = session
        // What it decides about the page still counts, but not where it is now.
        show(old.end().filter { it is TilawaEvent.Checker }, ending = true)
        old.dispose()
        session = open(engine, keeper!!.passage)
        sessions++
        sessionStartMs = samples / 16
    }

    /** False when Tilawa has left the page. Its later places from the same audio are left out. */
    private fun show(events: List<TilawaEvent>, ending: Boolean = false): Boolean {
        var here = true
        for (event in events) when (event) {
            is TilawaEvent.Position -> if (here) {
                val best = event.observed.firstOrNull()
                val heardMs = sessionStartMs + event.timeMs
                val place = best?.word?.place()
                if (keeper != null && place != null && event.state == "locked") {
                    if (ending && place.surah !in keeper.surahs) continue
                    when (keeper.follow(place, heardMs)) {
                        PageKeeper.Move.Away -> {
                            take.onAway(keeper.slip(), place, heardMs, keeper.isNewSlip)
                            here = false
                            continue
                        }
                        PageKeeper.Move.OnToNextAfterAll -> take.wasReadingOn()
                        else -> {}
                    }
                }
                take.onPosition(SystemClock.elapsedRealtime() - startedAt, heardMs, event.state, place, best?.spanStart?.place())
            }
            is TilawaEvent.Checker -> if (keeper == null || event.location.surah in keeper.surahs) {
                take.onChecker("$sessions/${event.id}", event.state, event.due, event.errorClass, event.location.place())
            }
            else -> {}
        }
        return here
    }

    private fun WordRef.place() = Place(surah, ayah, word)

    companion object {
        /** [startOver] false leaves a take that was told the page to Tilawa alone, for comparison. */
        suspend fun start(engine: Tilawa, take: Take, startOver: Boolean): Listening {
            val passage = if (take.toldThePage) Pages.passageFrom(take.startPage) else null
            return Listening(engine, take, passage?.takeIf { startOver }?.let(::PageKeeper), open(engine, passage))
        }

        private suspend fun open(engine: Tilawa, passage: AyahRange?): TilawaSession =
            if (passage == null) engine.startFreeRecitation()
            else engine.startMemorization(Passage(passage.surah, passage.first, passage.last))
    }
}
