package com.hifzcompanion.recite

import android.content.Context
import androidx.activity.result.ActivityResultLauncher
import androidx.activity.result.IntentSenderRequest
import com.google.android.play.core.splitcompat.SplitCompat
import com.google.android.play.core.splitinstall.SplitInstallException
import com.google.android.play.core.splitinstall.SplitInstallManagerFactory
import com.google.android.play.core.splitinstall.SplitInstallRequest
import com.google.android.play.core.splitinstall.SplitInstallSessionState
import com.google.android.play.core.splitinstall.SplitInstallStateUpdatedListener
import com.google.android.play.core.splitinstall.model.SplitInstallErrorCode
import com.google.android.play.core.splitinstall.model.SplitInstallSessionStatus
import dagger.hilt.android.qualifiers.ApplicationContext
import javax.inject.Inject
import javax.inject.Singleton
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.channels.awaitClose
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.callbackFlow
import kotlinx.coroutines.flow.firstOrNull
import kotlinx.coroutines.tasks.await
import kotlinx.coroutines.withTimeoutOrNull

/** Brings the engine's module onto the phone and takes it off again. */
interface EngineDelivery {
    /** A question Google Play wants to ask before it goes on, such as for an app it didn't install. */
    val question: StateFlow<PlayQuestion?>

    /** Returns once the module can be used. Throws [DeliveryException], or [DeclinedException] if the user says no to Play. */
    suspend fun install(onProgress: (bytes: Long, total: Long) -> Unit)

    /** Stops a download of the module, and has Play remove the module when it next tidies up. */
    fun remove()
}

/** [ask] opens Google Play's own dialog. */
class PlayQuestion(val id: Int, val ask: (ActivityResultLauncher<IntentSenderRequest>) -> Unit)

class DeliveryException(val reason: ReciteProblem, cause: Throwable? = null) : Exception("The engine's module: $reason", cause)
class DeclinedException : Exception("The user said no to the download")

@Singleton
class PlayEngineDelivery @Inject constructor(@ApplicationContext private val context: Context) : EngineDelivery {
    private val manager by lazy { SplitInstallManagerFactory.create(context) }
    override val question = MutableStateFlow<PlayQuestion?>(null)

    override suspend fun install(onProgress: (bytes: Long, total: Long) -> Unit) {
        // Before the download, or the module would only count as installed after a restart.
        SplitCompat.install(context)
        val alreadyHere = MODULE in manager.installedModules
        try {
            // Asked for even if it's here, in case it is waiting to be removed, but then not waited for.
            if (alreadyHere) withTimeoutOrNull(10_000) { sessions().firstOrNull { isInstalled(it, onProgress) } }
            else sessions().firstOrNull { isInstalled(it, onProgress) }
        } catch (error: CancellationException) {
            throw error
        } catch (error: Exception) {
            // Without Google Play, as when run from Android Studio, having it is enough.
            if (!alreadyHere) throw error.asDelivery()
        } finally {
            question.value = null
        }
    }

    /** The module's session at Play as it goes on. Ends at once if there is nothing to download. */
    private fun sessions(): Flow<SplitInstallSessionState> = callbackFlow {
        val listener = SplitInstallStateUpdatedListener { if (MODULE in it.moduleNames()) trySend(it) }
        manager.registerListener(listener)
        // A download from before the app was closed goes on by itself.
        val running = manager.sessionStates.await().find { MODULE in it.moduleNames() && !it.hasTerminalStatus() }
        if (running != null) trySend(running)
        else if (manager.startInstall(SplitInstallRequest.newBuilder().addModule(MODULE).build()).await() == NOTHING_TO_DO) close()
        awaitClose { manager.unregisterListener(listener) }
    }

    private fun isInstalled(session: SplitInstallSessionState, onProgress: (Long, Long) -> Unit): Boolean {
        question.value = if (session.status() != SplitInstallSessionStatus.REQUIRES_USER_CONFIRMATION) null
        else PlayQuestion(session.sessionId()) { launcher -> manager.startConfirmationDialogForResult(session, launcher) }
        when (session.status()) {
            SplitInstallSessionStatus.INSTALLED -> return true
            SplitInstallSessionStatus.CANCELED -> throw DeclinedException()
            SplitInstallSessionStatus.FAILED -> throw DeliveryException(problem(session.errorCode()))
            else -> onProgress(session.bytesDownloaded(), session.totalBytesToDownload())
        }
        return false
    }

    override fun remove() {
        manager.sessionStates.addOnSuccessListener { sessions ->
            sessions.filter { MODULE in it.moduleNames() && !it.hasTerminalStatus() }.forEach { manager.cancelInstall(it.sessionId()) }
        }
        if (MODULE in manager.installedModules) manager.deferredUninstall(listOf(MODULE))
    }

    private fun Exception.asDelivery(): Exception = when (this) {
        is DeliveryException, is DeclinedException -> this
        is SplitInstallException -> DeliveryException(problem(errorCode), this)
        else -> DeliveryException(ReciteProblem.INTERRUPTED, this)
    }

    private fun problem(errorCode: Int) = when (errorCode) {
        SplitInstallErrorCode.INSUFFICIENT_STORAGE -> ReciteProblem.NO_SPACE
        SplitInstallErrorCode.PLAY_STORE_NOT_FOUND, SplitInstallErrorCode.API_NOT_AVAILABLE,
        SplitInstallErrorCode.MODULE_UNAVAILABLE, SplitInstallErrorCode.APP_NOT_OWNED -> ReciteProblem.NOT_ON_PLAY
        else -> ReciteProblem.INTERRUPTED
    }

    private companion object {
        /** The module's Gradle name. */
        const val MODULE = "reciteengine"

        /** What Play answers in place of a session's number when every module is already installed. */
        const val NOTHING_TO_DO = 0
    }
}
