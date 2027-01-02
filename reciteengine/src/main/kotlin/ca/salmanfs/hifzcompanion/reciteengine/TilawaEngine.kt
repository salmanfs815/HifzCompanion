package ca.salmanfs.hifzcompanion.reciteengine

import android.content.Context
import android.system.Os
import com.hifzcompanion.recite.ReciteEngine
import com.hifzcompanion.recite.ReciteFiles
import dev.tilawa.Tilawa
import dev.tilawa.TilawaOptions
import java.io.IOException
import java.util.concurrent.ConcurrentHashMap
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job

/** [ReciteEngine] with Tilawa's own Android kit, unchanged. `InstalledEngine` starts it by name. */
class TilawaEngine(private val context: Context) : ReciteEngine {
    override suspend fun download(onProgress: (bytes: Long) -> Unit) {
        // ONNX Runtime reports to Microsoft unless it's told not to before it loads. The manifest
        // also leaves out the part of it that sends.
        Os.setenv("ORT_DISABLE_TELEMETRY", "1", true)

        // Right after the module arrives, Android can't find a library that another one needs by
        // itself, so ONNX Runtime's has to be loaded before the kit loads the one that needs it.
        System.loadLibrary("onnxruntime")

        val caller = currentCoroutineContext().job
        // Files from a download that stopped halfway are kept and not fetched again.
        val kept = ReciteFiles.finishedBytes(context)
        val fetched = ConcurrentHashMap<String, Long>()
        val tilawa = Tilawa.create(
            context,
            TilawaOptions(
                // No usage counts: the app promises no tracking.
                telemetry = false,
                onProgress = {
                    // The kit finishes the file it is on when it is cancelled. This stops it at once.
                    if (!caller.isActive) throw IOException("The download was stopped")
                    fetched[it.key] = it.loaded
                    onProgress(kept + fetched.values.sum())
                }
            )
        )
        tilawa.dispose()
    }
}
