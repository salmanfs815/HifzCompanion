package ca.salmanfs.hifzcompanion.releasetest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import ca.salmanfs.hifzcompanion.releasetest.App.Companion.dashboard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Test
import org.junit.runner.RunWith
import java.util.regex.Pattern

/**
 * Opens every screen of the installed release build with the 1.1.2 data that the upgrade test
 * leaves behind (dark theme, about 300 memorized pages, two months of history), checks each one
 * in landscape too, and saves screenshots. CI runs it once as is and once with large text and
 * display size, where reaching each button is the check.
 */
@RunWith(AndroidJUnit4::class)
class EveryScreenTest {
    private val app = App()
    private val pageRow = By.text(Pattern.compile("Page \\d+"))

    @Before
    fun setUp() {
        app.device.setOrientationNatural()
        app.launch()
        app.waitFor(dashboard, "the dashboard")
    }

    @After
    fun tearDown() {
        app.device.setOrientationNatural()
        app.writeReport(javaClass.simpleName)
    }

    @Test
    fun everyScreen() {
        app.checkScreen("dashboard", dashboard)
        dashboardCards()
        queues()
        topBarScreens()
        manualLogKeepsAHalfFilledForm()
        reviewSession()
    }

    /** Cards that depend on the day and the data: exercised when shown, and listed in the report. */
    private fun dashboardCards() {
        app.scrollTo("Suggested review plan")?.let {
            app.note("scheduler suggestion")
            app.screenshot("scheduler-suggestion")
            app.scrollToAndTap("Not now")
            app.waitGone(By.text("Suggested review plan"), "The scheduler suggestion")
        }
        app.find(By.desc("Dismiss weekly summary"))?.let {
            app.note("weekly summary card")
            app.screenshot("weekly-summary")
        }
        if (app.scrollTo("Mark as memorized") != null) {
            // The page the card offers, e.g. "Surah Al-Kahf, page 294 (1 of 11)": Undo must bring it back.
            val nextPage = app.find(By.text(Pattern.compile(".*page \\d+ \\(\\d+ of \\d+\\)")))?.text
            app.scrollToAndTap("Mark as memorized")
            app.tap(By.text("Undo"), "Undo after Mark as memorized")
            if (nextPage != null) app.reach(By.text(nextPage), "the same next page after Undo")
            else app.reach(By.text("Mark as memorized"), "Mark as memorized after Undo")
            app.note("mark as memorized and undo")
        }
    }

    private fun queues() {
        app.noteListRoom("dashboard")
        for ((card, title) in listOf(
            "Today's Review" to "Today's Review",
            "New Memorization" to "New",
            "Recovery" to "Recovery",
            "Overdue" to "Overdue"
        )) {
            app.scrollToAndTap(card)
            app.waitGone(dashboard, "The dashboard, after opening $card,")
            app.checkScreen("queue-$title", By.text(title))
            val firstPage = app.find(pageRow)
            if (firstPage == null) {
                app.waitFor(By.text("No pages in this list."), "Pages or an empty list in $title")
            } else {
                val label = firstPage.text
                firstPage.click()
                app.waitGone(By.text(title), "The $title list, after opening $label,")
                app.checkScreen("page-details", By.textStartsWith("Strength: "), By.text(label))
                app.back(By.text(title), "the $title list")
            }
            app.back(dashboard, "the dashboard")
        }
    }

    private fun topBarScreens() {
        for ((button, title) in listOf(
            "Statistics" to "Statistics",
            "About Hifz Companion" to "About Hifz Companion",
            "Today's activity" to "Today's activity",
            "Settings" to "Settings"
        )) {
            app.tap(By.desc(button), button)
            app.checkScreen(button, By.text(title))
            if (button == "Settings") {
                app.scrollTo("Backup & restore") ?: app.waitFor(By.text("Backup & restore"), "the end of Settings")
                app.screenshot("settings-end")
                app.scrollToAndTap("Update current memorization")
                app.checkScreen("current-memorization", By.text("Current memorization"))
                app.back(By.text("Settings"), "Settings")
            }
            app.back(dashboard, "the dashboard")
        }
    }

    private fun manualLogKeepsAHalfFilledForm() {
        app.scrollToAndTap("Log memorization or extra review")
        val title = By.text("Log memorization or review")
        app.waitFor(title, "the log screen")
        app.tap(By.text("Juz"), "the Juz tab")
        app.tap(By.text("Juz 1"), "Juz 1")
        val selectedCount = By.text(Pattern.compile("[1-9]\\d* pages selected"))
        val selected = app.waitFor(selectedCount, "the selected page count").text
        app.scrollTo("Notes (optional)")
        val notes = app.waitFor(By.clazz("android.widget.EditText"), "the notes field")
        notes.text = NOTE
        app.waitFor(By.text(NOTE), "the typed note")
        app.checkScreen("manual-log", title)
        // Rotating recreates the screen; the selection and the note must still be there.
        app.scrollTo(NOTE) ?: app.waitFor(By.text(NOTE), "the note after rotating")
        app.scrollTo(selected) ?: app.waitFor(By.text(selected), "the same selection after rotating")
        app.screenshot("manual-log-kept")
        app.back(dashboard, "the dashboard")
    }

    private fun reviewSession() {
        if (app.scrollTo("Start Today's Session") == null) {
            app.waitFor(By.text("All Done for Today!"), "the session button")
            app.note("no review session: nothing due")
            return
        }
        app.scrollToAndTap("Start Today's Session")
        // Wait for the session first, so the number isn't read off the dashboard on its way out.
        app.waitFor(By.text("How was your recitation?"), "the review session")
        val pageNumber = app.waitFor(By.text(Pattern.compile("\\d{1,3}")), "the page number").text
        app.checkScreen("review-session", By.text("Review Session"), By.text(pageNumber))
        app.find(By.textStartsWith("Extra · due in"))?.let {
            it.click()
            app.waitFor(By.text("Extra pages"), "the Extra explanation")
            app.note("extra pages explanation")
            app.screenshot("extra-explanation")
            app.tap(By.text("Got it"), "Got it")
        }
        app.scrollToAndTap("Strong")
        assertEquals(App.PACKAGE, app.device.currentPackageName)
        app.screenshot("after-rating")
        app.tap(By.desc("Close"), "Close")
        app.back(dashboard, "the dashboard")
    }

    private companion object {
        const val NOTE = "Release test note"
    }
}
