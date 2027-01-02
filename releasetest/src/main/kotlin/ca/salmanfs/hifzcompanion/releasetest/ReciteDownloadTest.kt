package ca.salmanfs.hifzcompanion.releasetest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ca.salmanfs.hifzcompanion.releasetest.App.Companion.dashboard
import org.junit.After
import org.junit.Assert.assertNull
import org.junit.Assert.fail
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Turning reciting on and off on the release build, with its module delivered as Google Play would
 * and its files really downloaded. recite-download.sh runs these one at a time, in this order, on an
 * app that is already set up, and checks the files on the phone in between.
 */
@RunWith(AndroidJUnit4::class)
class ReciteDownloadTest {
    private val app = App()

    @Before
    fun openSettings() {
        app.launch()
        app.waitFor(dashboard, "the dashboard", timeout = 30_000)
        app.tap(By.desc("Settings"), "Settings")
        app.waitFor(By.text("Settings"), "Settings")
    }

    @After
    fun tearDown() = app.writeReport(javaClass.simpleName)

    @Test
    fun releasesDoNotShowItYet() {
        app.scrollTo("Reminders") ?: fail("Reminders wasn't shown in Settings. On screen: ${app.onScreen()}")
        assertNull("Recite aloud is shown without the test switch", app.scrollTo(SWITCH))
    }

    @Test
    fun turnOn() {
        app.scrollToAndTap(SWITCH)
        app.waitFor(By.text("Turn on Recite aloud?"), "what it costs")
        app.screenshot("recite-offer")
        app.tap(By.text("Download"), "Download")
        app.waitFor(By.text(Pattern.compile("Starting the download|Downloading.*|Almost ready|Ready.*")), "the download")
        app.screenshot("recite-downloading")
        val deadline = System.currentTimeMillis() + 8 * 60_000
        while (!app.device.wait(Until.hasObject(By.textStartsWith("Ready.")), 5_000)) {
            app.assertInApp("while downloading")
            // As a person would on a bad connection.
            app.find(By.text("Try again"))?.let {
                app.screenshot("recite-failed")
                app.note("the download failed once: ${app.onScreen()}")
                it.click()
            }
            if (System.currentTimeMillis() > deadline) fail("The download didn't finish. On screen: ${app.onScreen()}")
        }
        app.screenshot("recite-ready")
    }

    @Test
    fun staysOnAfterARestartAndTurnsOff() {
        app.reach(By.textStartsWith("Ready."), "Ready, after a restart")
        app.scrollToAndTap(SWITCH)
        app.waitFor(By.text("Stop using Recite aloud?"), "the question before removing it")
        app.tap(By.text("Turn off"), "Turn off")
        app.waitFor(By.textStartsWith("Recite a review from memory"), "the setting, off again")
        app.screenshot("recite-off")
    }

    private companion object {
        const val SWITCH = "Let the app listen"
    }
}
