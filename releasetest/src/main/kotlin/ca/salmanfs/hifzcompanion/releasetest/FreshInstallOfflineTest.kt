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
 * A new user with no network (release-ui.sh turns Wi-Fi and mobile data off): clears the app's data, skips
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
    }

    @After
    fun tearDown() {
        app.device.setOrientationNatural()
        app.writeReport(javaClass.simpleName)
    }

    @Test
    fun setUpAndReviewOffline() {
        app.launch()
        app.checkScreen("guide-first-run", By.text("App guide"))
        app.tap(By.text("Skip"), "Skip on the introduction")

        app.waitFor(By.text("Setup: step 1 of 4"), "setup")
        app.tap(By.text("Skip for now"), "Skip for now on the Google Drive step")

        val mushaf = By.text("Which mushaf (printed Quran) do you use?")
        app.checkScreen("setup-mushaf", mushaf)
        app.scrollToAndTap("IndoPak, 15 lines")
        // On a small screen this is a scroll away from the step's title.
        val indoPakNumbers = By.textEndsWith("juz 30 starts on page 587.")
        app.reach(indoPakNumbers, "the IndoPak page numbers")
        app.checkScreen("setup-mushaf-indopak", indoPakNumbers)
        // The sample page asks which number is on it. This copy is numbered from 1.
        app.reach(By.desc("Sample page, IndoPak, 15 lines"), "the IndoPak sample page").click()
        app.checkScreen("setup-mushaf-sample", By.text("Does your page look like this?"))
        app.scrollToAndTap("Page 586")
        app.reach(By.textEndsWith("juz 30 starts on page 586."), "the numbers of a copy numbered from 1")
        app.scrollToAndTap("Madinah, 15 lines")
        app.reach(By.textEndsWith("juz 30 starts on page 582."), "the Madinah page numbers")
        app.tap(By.text("Next"), "Next")

        app.waitFor(By.text("How much have you memorized?"), "the memorized pages step")
        app.tap(By.text("Juz"), "the Juz tab")
        app.scrollToAndTap("Juz 30")
        app.waitFor(By.text(Pattern.compile("2[0-9] pages selected")), "Juz 30 selected")
        app.checkScreen("setup-pages", By.text("Setup: step 3 of 4"), By.text(Pattern.compile("2[0-9] pages selected")))
        app.tap(By.text("Next"), "Next")

        app.checkScreen("setup-plan", By.text("Your plan"))
        app.tap(By.text("Finish"), "Finish")

        app.waitFor(dashboard, "the dashboard after setup", timeout = 20_000)
        app.screenshot("dashboard-new-user")

        app.scrollToAndTap("Mark as memorized")
        app.tap(By.text("Undo"), "Undo after Mark as memorized")
        app.reach(By.text("Mark as memorized"), "Mark as memorized after Undo")
        app.note("mark as memorized and undo")

        if (app.scrollTo("Start today's session") != null) {
            app.scrollToAndTap("Start today's session")
            app.waitFor(By.text("Review session"), "the review session")
            rateAWholeSurah()
            app.scrollToAndTap("Strong")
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
    /**
     * Setup puts the first pages of Juz 30 on day 1, among them both pages of An-Nazi'at (583 and
     * 584). One rating covers both.
     */
    private fun rateAWholeSurah() {
        val position = Pattern.compile("\\d+ / \\d+")
        val total = app.reach(By.text(position), "the session's page count").text.substringAfter("/ ").toInt()
        val wholeSurah = "Rate all of An-Nazi'at"
        val pageNumber = Pattern.compile("\\d{3}")
        // Waits for the next page after each skip: looking too early sees the page that is leaving,
        // and the next tap then skips past 583.
        for (skip in 1..total) {
            val page = app.reach(By.text(pageNumber), "the page number").text
            if (page == "583") break
            app.scrollToAndTap("Skip for now")
            app.waitGone(By.text(page), "Page $page, after skipping it,")
        }
        app.scrollToAndTap(wholeSurah)
        app.waitFor(By.text("Pages 583–584"), "the pages of the surah")
        app.screenshot("whole-surah")
        app.scrollToAndTap("Strong")
        app.reach(By.text("3 / $total"), "the session after rating two pages at once")
        app.note("a whole surah rated in a session")
    }
}
