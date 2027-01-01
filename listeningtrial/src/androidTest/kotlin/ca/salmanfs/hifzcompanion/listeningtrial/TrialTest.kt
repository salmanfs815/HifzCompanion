package ca.salmanfs.hifzcompanion.listeningtrial

import android.Manifest
import android.content.Context
import android.os.SystemClock
import android.util.Log
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.assertIsEnabled
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.platform.app.InstrumentationRegistry
import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withContext
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith

/**
 * The real engine and model on an emulator, reciting Tilawa's own test clip (Ya-Sin 1 to 5), which the workflow
 * fetches. Reports go to the log under TrialReport, and the workflow prints them.
 */
@RunWith(AndroidJUnit4::class)
class TrialTest {
    @get:Rule val compose = createAndroidComposeRule<MainActivity>()

    private val instrumentation = InstrumentationRegistry.getInstrumentation()
    private val trial by lazy { (instrumentation.targetContext.applicationContext as TrialApp).trial }
    private val yaSin = Pages.pageOf(36, 1)!!

    private val clip by lazy { wav("yasin-16k") }

    /** 16 kHz mono 16-bit, as the microphone delivers it; the header is 44 bytes. */
    private fun wav(name: String): FloatArray {
        val bytes = instrumentation.context.assets.open("$name.wav").use { it.readBytes() }
        val pcm = ByteBuffer.wrap(bytes, 44, bytes.size - 44).order(ByteOrder.LITTLE_ENDIAN).asShortBuffer()
        return FloatArray(pcm.remaining()) { pcm.get(it) / 32768f }
    }

    @Before fun ready() {
        instrumentation.uiAutomation.grantRuntimePermission(instrumentation.targetContext.packageName, Manifest.permission.RECORD_AUDIO)
        compose.waitUntil(300_000) { trial.phase == Phase.Ready || trial.phase == Phase.Failed }
        assertEquals(trial.status, Phase.Ready, trial.phase)
        Log.i("TrialReport", trial.savedResults.split("\n\n").last { it.startsWith("Start-up") })
    }

    private fun report(name: String, extra: String = "") = Log.i("TrialReport", "$name$extra | " + trial.savedResults.substringAfterLast("\n\n").replace("\n", " | "))

    private fun recite(name: String, told: Boolean, samples: FloatArray, realTime: Boolean = false, page: Int = yaSin, startOver: Boolean = true): Take = runBlocking {
        val listening = withContext(Dispatchers.Main) { trial.begin(page, told, startOver)!! }
        val t0 = SystemClock.elapsedRealtime()
        withContext(Dispatchers.Main) {
            for (a in samples.indices step 1600) {
                listening.hear(samples.copyOfRange(a, minOf(a + 1600, samples.size)))
                if (realTime) delay((t0 + a / 16 + 100 - SystemClock.elapsedRealtime()).coerceAtLeast(0))
            }
        }
        if (realTime) {
            // On the screen itself, while the take is still open.
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Following you").fetchSemanticsNodes().isNotEmpty() }
            compose.waitUntil(10_000) { compose.onAllNodesWithText("Page $yaSin, Ya-Sin ayah 5, word ", substring = true).fetchSemanticsNodes().isNotEmpty() }
            compose.onNodeWithText("Followed 5 of 12 ayahs on this page").assertIsDisplayed()
        }
        val cost = (SystemClock.elapsedRealtime() - t0) * 16_000 / samples.size
        withContext(Dispatchers.Main) { trial.finish() }
        report(name, if (realTime) "" else " ($cost ms per second of audio)")
        trial.take!!
    }

    @Test fun followsAPageItWasTold() {
        val take = recite("Told the page", told = true, clip, realTime = true)
        assertEquals(36 to 5, take.place!!.let { it.surah to it.ayah })
        assertEquals(5, take.followedOn(yaSin))
        // The passage runs on to the end of the surah: what wasn't recited yet must not count as skipped.
        assertEquals(emptyList<Mark>(), take.marks)
    }

    @Test fun findsThePlaceByItself() {
        val take = recite("Not told the page", told = false, clip)
        assertEquals(36 to 5, take.place!!.let { it.surah to it.ayah })
    }

    @Test fun marksASkippedAyah() {
        val take = recite("Ayah 3 left out", told = true, clip.copyOfRange(0, 16 * 9_800) + clip.copyOfRange(16 * 15_900, clip.size))
        assertTrue(take.marks.toString(), take.marks.any { it.place.surah == 36 && it.place.ayah == 3 })
        assertEquals(4, take.followedOn(yaSin))
        val mark = take.marks.first { it.place.ayah == 3 }
        assertNotNull(trial.words!!.word(mark.place))
        compose.onNodeWithText("My slip").performScrollTo().performClick()
        compose.waitUntil(5_000) { "word ${mark.place.word}, ${Take.kindText(mark.kind)}: my slip" in trial.savedResults }
    }

    /** Ayahs one after another, as "57:1", with a breath between them. */
    private fun ayahs(vararg places: String) = places.map { place ->
        val (surah, ayah) = place.split(":").map(String::toInt)
        wav("%03d%03d".format(Locale.ROOT, surah, ayah)) + FloatArray(6_400)
    }.reduce(FloatArray::plus)

    /** Recited to Tilawa alone, for the report, then with the page kept, whose take is returned. */
    private fun onAlHadid(name: String, vararg places: String): Take {
        val samples = ayahs(*places)
        recite("Tilawa alone: $name", told = true, samples, page = alHadid, startOver = false)
        return recite("Page kept: $name", told = true, samples, page = alHadid)
    }

    private val alHadid = Pages.pageOf(57, 1)!!

    private fun Take.leftThePage() = "Page ${Pages.pageOf(59, 1)}:" in trial.savedResults.substringAfterLast("\n\n") ||
        "Page ${Pages.pageOf(64, 8)}:" in trial.savedResults.substringAfterLast("\n\n") || place?.surah != 57

    @Test fun aPageWithoutSlipsHasNoMarks() {
        val take = onAlHadid("57:1 to 57:6", "57:1", "57:2", "57:3", "57:4", "57:5", "57:6")
        assertEquals(6, take.followedOn(alHadid))
        assertEquals(emptyList<Mark>(), take.marks)
    }

    @Test fun repeatingFromTheStartStaysOnThePage() {
        val take = onAlHadid("57:1 to 57:3, then again from 57:1", "57:1", "57:2", "57:3", "57:1", "57:2", "57:3", "57:4")
        assertFalse(trial.savedResults, take.leftThePage())
        assertEquals(emptyList<Mark>(), take.marks)
    }

    /** From further on, where Tilawa's own check can go by the later place for a while. */
    @Test fun repeatingFromFurtherOnStaysOnThePage() {
        val take = onAlHadid(
            "57:1 to 57:6, then again from 57:1",
            "57:1", "57:2", "57:3", "57:4", "57:5", "57:6", "57:1", "57:2", "57:3", "57:4", "57:5", "57:6", "57:7",
        )
        assertFalse(trial.savedResults, take.leftThePage())
        assertEquals(emptyList<Mark>(), take.marks)
    }

    /** 59:1 opens and ends like 57:1, and has two words more. */
    @Test fun aSimilarAyahIsMarkedOnThePage() {
        val take = onAlHadid("59:1 for 57:1", "59:1", "57:2", "57:3", "57:4")
        assertFalse(trial.savedResults, take.leftThePage())
        assertTrue(trial.savedResults, take.marks.any { it.place.surah == 57 && it.place.ayah == 1 })
    }

    /** Tilawa doesn't mark a slip in words it already heard right in the same take, so this only has to stay. */
    @Test fun aSimilarAyahOnTheRepeatStaysOnThePage() {
        val take = onAlHadid("back to the start with 59:1 for 57:1", "57:1", "57:2", "57:3", "59:1", "57:2", "57:3", "57:4")
        assertFalse(trial.savedResults, take.leftThePage())
        assertEquals(4, take.followedOn(alHadid))
    }

    /** 64:8 opens like 57:7 and goes on with other words. */
    @Test fun aPhraseFromASimilarAyahIsMarkedOnThePage() {
        val take = onAlHadid("64:8 for 57:7", "57:4", "57:5", "57:6", "64:8", "57:8", "57:9")
        assertFalse(trial.savedResults, take.leftThePage())
        assertTrue(trial.savedResults, take.marks.any { it.place.surah == 57 && it.place.ayah in 6..7 })
        assertEquals(trial.savedResults, 57 to 9, take.place!!.let { it.surah to it.ayah })
    }

    /** 57:7 said as 64:8 twice, with the page found again in between: one place, one mark. */
    @Test fun goingWrongTwiceInOnePlaceIsOneMark() {
        val take = recite("Page kept: 64:8 for 57:7, twice", told = true, ayahs("57:5", "57:6", "64:8", "57:6", "64:8", "57:8", "57:9"), page = alHadid)
        assertFalse(trial.savedResults, take.leftThePage())
        val mark = take.marks.single { it.place.surah == 57 && it.place.ayah in 6..7 }
        assertEquals(trial.savedResults, 2, mark.times)
    }

    /** Al-Hashr's last ayahs, then on into the next surah: that is no slip. */
    @Test fun readingOnIntoTheNextSurahIsNoSlip() {
        val name = "59:22 to 60:1"
        val samples = ayahs("59:22", "59:23", "59:24", "60:1", "60:2")
        val take = recite("Page kept: $name", told = true, samples, page = Pages.pageOf(59, 22)!!)
        assertEquals(trial.savedResults, 60 to 2, take.place!!.let { it.surah to it.ayah })
        assertEquals(trial.savedResults, emptyList<Mark>(), take.marks)
    }

    /** About ten minutes of audio in one take: the cost of each second and the memory shouldn't grow with it. */
    @Test fun aLongTakeStaysSteady() {
        var long = clip
        repeat(19) { long += clip }
        recite("Clip 20 times", told = false, long)
    }

    @Test fun listensThroughTheMicrophoneAndSavesTheTake() {
        compose.onNodeWithText("Start reciting").performScrollTo().assertIsEnabled().performClick()
        compose.waitUntil(20_000) { trial.phase == Phase.Listening || trial.status.startsWith("Couldn't") }
        assertEquals(trial.status, Phase.Listening, trial.phase)
        compose.onNodeWithText("Slips it missed: 0").assertIsDisplayed()
        compose.onNodeWithText("+").performClick()
        compose.onNodeWithText("+").performClick()
        compose.onNodeWithText("Slips it missed: 2").assertIsDisplayed()
        compose.onNodeWithText("−").performClick()
        compose.onNodeWithText("Slips it missed: 1").assertIsDisplayed()
        Thread.sleep(3_000)
        compose.onNodeWithText("Stop").performScrollTo().performClick()
        compose.waitUntil(60_000) { trial.phase == Phase.Ready }
        report("Microphone")
        assertTrue(trial.savedResults, "Take on " in trial.savedResults)
        compose.onNodeWithText("Copy all results").performScrollTo().performClick()
        assertTrue(compose.onAllNodesWithText("Start-up:", substring = true).fetchSemanticsNodes().isNotEmpty())
    }

    /** Tilawa keeps the install id its usage counts need in these preferences, and only when counting is on. */
    @Test fun leavesNoIdForUsageCounts() {
        recite("Usage counts off", told = true, clip.copyOfRange(0, 16 * 5_000))
        val kept = instrumentation.targetContext.getSharedPreferences("dev.tilawa", Context.MODE_PRIVATE).all
        assertTrue(kept.toString(), kept.isEmpty())
        assertNull(trial.words!!.word(Place(36, 1, 99)))
    }
}
