package ca.salmanfs.hifzcompanion.releasetest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ca.salmanfs.hifzcompanion.releasetest.App.Companion.dashboard
import org.junit.After
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * A new user with no network: clears the app's data, turns Wi-Fi and mobile data off, skips
 * Google Drive, sets up with Juz 30 (checking the plan step, in landscape too), marks the next page
 * memorized and undoes it, and completes a review. Clears the app's data, so CI runs it last.
 */
@RunWith(AndroidJUnit4::class)
class FreshInstallOfflineTest {
    private val app = App()

    @Before
    fun setUp() {
        app.device.setOrientationNatural()
        app.shell("pm clear ${App.PACKAGE}")
        app.shell("svc wifi disable")
        app.shell("svc data disable")
    }

    @After
    fun tearDown() {
        app.shell("svc wifi enable")
        app.shell("svc data enable")
        app.device.setOrientationNatural()
        app.writeReport(javaClass.simpleName)
    }

    @Test
    fun setUpAndReviewOffline() {
        app.launch()
        app.checkScreen("guide-first-run", By.text("About Hifz Companion"))
        app.tap(By.text("Skip"), "Skip on the introduction")

        val welcome = By.text("Welcome to Hifz Companion")
        app.waitFor(welcome, "setup")
        app.tap(By.text("Skip for now"), "Skip for now on the Google Drive step")

        app.waitFor(By.text("How much have you memorized?"), "the memorized pages step")
        app.tap(By.text("Juz"), "the Juz tab")
        app.scrollToAndTap("Juz 30")
        app.waitFor(By.text(Pattern.compile("2[0-9] pages selected")), "Juz 30 selected")
        app.checkScreen("setup-pages", welcome, By.text(Pattern.compile("2[0-9] pages selected")))
        app.tap(By.text("Next"), "Next")

        app.checkScreen("setup-plan", By.text("Your plan"))
        app.tap(By.text("Finish"), "Finish")

        app.waitFor(dashboard, "the dashboard after setup", timeout = 20_000)
        app.screenshot("dashboard-new-user")

        app.scrollToAndTap("Mark as memorized")
        app.tap(By.text("Undo"), "Undo after Mark as memorized")
        app.waitFor(By.text("Mark as memorized"), "Mark as memorized after Undo")
        app.note("mark as memorized and undo")

        if (app.scrollTo("Start Today's Session") != null) {
            app.scrollToAndTap("Start Today's Session")
            app.waitFor(By.text("Review Session"), "the review session")
            app.tap(By.text("Strong"), "the Strong rating")
            app.note("review completed in a session")
            app.screenshot("offline-review")
            app.tap(By.desc("Close"), "Close")
            app.back(dashboard, "the dashboard")
        } else {
            // Nothing due on the first day: log a review instead.
            app.scrollToAndTap("Log memorization or extra review")
            app.waitFor(By.text("Log memorization or review"), "the log screen")
            app.tap(By.text("Juz"), "the Juz tab")
            app.scrollToAndTap("Juz 30")
            app.scrollToAndTap("Strong")
            // When some of the pages were due today, a note says they were rescheduled.
            app.device.wait(Until.findObject(By.text("Back to dashboard")), 5_000)?.click()
            app.waitFor(dashboard, "the dashboard after logging")
            app.note("review logged by hand")
        }
        app.tap(By.desc("Today's activity"), "Today's activity")
        app.waitFor(By.textStartsWith("Page "), "the review in today's activity")
        app.screenshot("offline-activity")
        app.assertInApp("at the end")
    }
}
