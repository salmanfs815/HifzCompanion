package com.hifzcompanion.recite

import com.hifzcompanion.recite.ReciteChoice.Saved
import java.io.IOException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class ReciteDownloadTest {
    private val choice = FakeChoice()
    private val delivery = FakeDelivery()
    private val engine = FakeEngine()
    private val storage = FakeStorage()
    private val job = FakeJob()
    private val download = ReciteDownload(choice, delivery, { engine }, storage, job)

    @Test
    fun offUntilTurnedOnAndThenDownloadsBothParts() = runTest {
        assertEquals(ReciteState.Off, download.state.first())
        assertTrue(download.run(mayRetry = true))
        assertEquals("nothing downloads before it's turned on", 0, delivery.installs)

        download.turnOn()
        assertEquals(ReciteState.Waiting, download.state.first())
        assertEquals(1, job.started)

        assertTrue(download.run(mayRetry = true))
        assertEquals(1, delivery.installs)
        assertEquals(1, engine.downloads)
        assertEquals(ReciteState.Ready, download.state.first())
    }

    @Test
    fun progressCountsBothParts() = runTest {
        delivery.pause = CompletableDeferred()
        engine.pause = CompletableDeferred()
        download.turnOn()
        val run = launch { download.run(mayRetry = true) }
        runCurrent()
        assertEquals(ReciteState.Downloading(4, 10 + ReciteFiles.BYTES), download.state.first())

        delivery.pause!!.complete(Unit)
        runCurrent()
        assertEquals(ReciteState.Downloading(10 + 7, 10 + ReciteFiles.BYTES), download.state.first())

        engine.pause!!.complete(Unit)
        run.join()
        assertEquals(ReciteState.Ready, download.state.first())
    }

    @Test
    fun aLostConnectionIsTriedAgainBeforeGivingUp() = runTest {
        engine.failure = IOException("timeout")
        download.turnOn()
        assertFalse(download.run(mayRetry = true))
        assertEquals(ReciteState.Waiting, download.state.first())

        assertTrue(download.run(mayRetry = false))
        assertEquals(ReciteState.Failed(ReciteProblem.INTERRUPTED), download.state.first())

        engine.failure = null
        download.turnOn()
        assertTrue(download.run(mayRetry = true))
        assertEquals(ReciteState.Ready, download.state.first())
    }

    @Test
    fun aFullPhoneAndAMissingModuleAreSaidAtOnce() = runTest {
        delivery.failure = DeliveryException(ReciteProblem.NOT_ON_PLAY)
        download.turnOn()
        assertTrue(download.run(mayRetry = true))
        assertEquals(ReciteState.Failed(ReciteProblem.NOT_ON_PLAY), download.state.first())

        delivery.failure = null
        engine.failure = IOException("write failed")
        storage.low = true
        download.turnOn()
        assertTrue(download.run(mayRetry = true))
        assertEquals(ReciteState.Failed(ReciteProblem.NO_SPACE), download.state.first())
    }

    @Test
    fun sayingNoToGooglePlayTurnsItOff() = runTest {
        delivery.failure = DeclinedException()
        download.turnOn()
        assertTrue(download.run(mayRetry = true))
        assertEquals(ReciteState.Off, download.state.first())
    }

    @Test
    fun turningOffRemovesBothParts() = runTest {
        download.turnOn()
        download.run(mayRetry = true)
        download.turnOff()
        assertEquals(ReciteState.Off, download.state.first())
        assertEquals(1, job.canceled)
        assertEquals(1, delivery.removals)
        assertEquals(1, storage.deletions)
    }

    @Test
    fun turningOffHalfwayWaitsForTheDownloadToStopBeforeDeleting() = runTest {
        engine.pause = CompletableDeferred()
        download.turnOn()
        val run = launch { download.run(mayRetry = true) }
        runCurrent()
        val off = launch { download.turnOff() }
        runCurrent()
        assertEquals(ReciteState.Off, download.state.first())
        assertEquals("the download may still be writing", 0, storage.deletions)

        engine.pause!!.complete(Unit)
        run.join()
        off.join()
        assertEquals(ReciteState.Off, download.state.first())
        assertEquals(1, storage.deletions)
    }

    private class FakeChoice : ReciteChoice {
        override val saved = MutableStateFlow(Saved.OFF)
        override var problem = ReciteProblem.INTERRUPTED
        override fun save(value: Saved, problem: ReciteProblem) {
            this.problem = problem
            saved.value = value
        }
    }

    private class FakeDelivery : EngineDelivery {
        override val question = MutableStateFlow<PlayQuestion?>(null)
        var installs = 0
        var removals = 0
        var failure: Exception? = null
        var pause: CompletableDeferred<Unit>? = null

        override suspend fun install(onProgress: (bytes: Long, total: Long) -> Unit) {
            installs++
            failure?.let { throw it }
            onProgress(4, 10)
            pause?.await()
        }

        override fun remove() { removals++ }
    }

    private class FakeEngine : ReciteEngine {
        var downloads = 0
        var failure: Exception? = null
        var pause: CompletableDeferred<Unit>? = null

        override suspend fun download(onProgress: (bytes: Long) -> Unit) {
            downloads++
            failure?.let { throw it }
            onProgress(7)
            pause?.await()
        }
    }

    private class FakeStorage : ReciteStorage {
        var low = false
        var deletions = 0
        override fun isLow() = low
        override fun deleteFiles() { deletions++ }
    }

    private class FakeJob : DownloadJob {
        var started = 0
        var canceled = 0
        override fun start() { started++ }
        override fun cancel() { canceled++ }
    }
}
