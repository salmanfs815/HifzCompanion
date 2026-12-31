package ca.salmanfs.hifzcompanion.listeningtrial

import android.annotation.SuppressLint
import android.media.AudioFormat
import android.media.AudioRecord
import android.media.MediaRecorder
import kotlin.concurrent.thread
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.channels.ReceiveChannel

/**
 * The microphone, recorded the way Tilawa's own does it. Tilawa's is tied to one session, and a take that starts over
 * needs the next session to go on with the same recording: what is said meanwhile waits here.
 */
@SuppressLint("MissingPermission") // the screen asks for it before a take
class Recorder {
    private val heard = Channel<FloatArray>(Channel.UNLIMITED)
    val audio: ReceiveChannel<FloatArray> = heard

    @Volatile private var running = true
    private val record = AudioRecord(
        MediaRecorder.AudioSource.VOICE_RECOGNITION, RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT,
        maxOf(AudioRecord.getMinBufferSize(RATE, AudioFormat.CHANNEL_IN_MONO, AudioFormat.ENCODING_PCM_16BIT), RATE),
    )

    init {
        if (record.state != AudioRecord.STATE_INITIALIZED) {
            record.release()
            error("it could not be opened")
        }
        record.startRecording()
        thread(name = "microphone") {
            val pcm = ShortArray(RATE / 10)
            while (running) {
                val n = record.read(pcm, 0, pcm.size)
                if (n < 0) break
                heard.trySend(FloatArray(n) { pcm[it] / 32768f })
            }
            record.stop()
            record.release()
            heard.close()
        }
    }

    /** Within one read of 100 ms. What was recorded can still be received, then [audio] ends. */
    fun stop() {
        running = false
    }

    private companion object {
        const val RATE = 16_000
    }
}
