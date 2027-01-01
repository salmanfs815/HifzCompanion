package ca.salmanfs.hifzcompanion.releasetest

import androidx.test.ext.junit.runners.AndroidJUnit4
import androidx.test.uiautomator.By
import androidx.test.uiautomator.Until
import ca.salmanfs.hifzcompanion.releasetest.App.Companion.dashboard
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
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
    private val pageRow = By.text(Pattern.compile("Page \\d+ • .+ \\d+–\\d+"))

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
        otherMushafLayout()
        manualLogKeepsAHalfFilledForm()
        reviewSession()
    }

    /**
     * Cards that depend on the day and the data: listed in the report. With the app's switch on
     * (`day_items`) they must be there; otherwise they are exercised when shown.
     */
    private fun dashboardCards() {
        val suggestion = app.scrollTo("Suggested review plan")
        if (suggestion == null && app.dayItems) app.waitFor(By.text("Suggested review plan"), "the scheduler suggestion")
        if (suggestion != null) {
            app.note("scheduler suggestion")
            app.screenshot("scheduler-suggestion")
            if (app.dismissSuggestion) {
                app.scrollToAndTap("Not now")
                app.waitGone(By.text("Suggested review plan"), "The scheduler suggestion")
            }
        }
        val weekly = app.scrollTo(By.desc("Dismiss weekly summary"))
        if (weekly == null && app.dayItems) app.waitFor(By.desc("Dismiss weekly summary"), "the weekly summary card")
        if (weekly != null) {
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
        // Each list has the same name as its card.
        for (title in listOf("Today's Review", "Recently memorized", "Needs practice", "Overdue")) {
            app.scrollToAndTap(title)
            app.waitGone(dashboard, "The dashboard, after opening $title,")
            app.checkScreen("queue-$title", By.text(title))
            // The rows load a moment after the title, also after rotating back.
            app.waitFor(By.text(Pattern.compile("Page \\d+ • .+|No pages in this list\\.")), "Pages or an empty list in $title")
            val firstPage = app.find(pageRow)
            if (firstPage != null) {
                val label = firstPage.text.substringBefore(" •")
                firstPage.click()
                // Not the title: a page's details can show the same words as its status.
                app.waitGone(pageRow, "The $title list, after opening $label,")
                app.checkScreen("page-details", By.textStartsWith("Strength: "), By.text(label))
                app.back(pageRow, "the $title list")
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
                samplePages()
                app.scrollTo("Backup & restore") ?: app.waitFor(By.text("Backup & restore"), "the end of Settings")
                app.screenshot("settings-end")
                app.scrollToAndTap("Update current memorization")
                app.checkScreen("current-memorization", By.text("Current memorization"))
                app.back(By.text("Settings"), "Settings")
            }
            app.back(dashboard, "the dashboard")
        }
    }

    /** The sample pages of the mushaf layouts, from Settings. */
    private fun samplePages() {
        app.scrollToAndTap("Compare sample pages")
        val title = By.text("Does your page look like this?")
        app.checkScreen("mushaf-samples", title, By.desc("The first page of juz 30, Madinah, 15 lines"))
        app.tap(By.text("IndoPak, 13 lines"), "the 13-line tab")
        app.waitFor(By.desc("The first page of juz 30, IndoPak, 13 lines"), "the 13-line sample page")
        app.screenshot("mushaf-sample-indopak-13")
        app.reach(By.text("Page 818"), "the question under the sample page")
        app.back(By.text("Settings"), "Settings")
    }

    /**
     * Switches to the 13-line IndoPak layout and back with the upgraded data. The queues must then
     * list the same pages as before.
     */
    private fun otherMushafLayout() {
        val rows = memorizedRows()
        switchLayout(to = "IndoPak, 13 lines")
        val converted = memorizedRows()
        assertNotEquals("the pages after switching", rows, converted)
        app.screenshot("indopak-queue")
        switchLayout(to = "Madinah, 15 lines")
        assertEquals("the pages after switching back", rows, memorizedRows())
        app.note("switched the mushaf layout and back")
    }

    private fun switchLayout(to: String) {
        app.tap(By.desc("Settings"), "Settings")
        app.waitFor(By.text("Settings"), "Settings")
        app.scrollToAndTap("Mushaf layout")
        app.tap(By.text(to), to)
        app.waitFor(By.text("Switch to $to?"), "the question before switching")
        app.screenshot("switch-to-$to")
        app.tap(By.text("Switch"), "Switch")
        app.waitGone(By.text("Switch to $to?"), "The question before switching")
        app.reach(By.text(to), "$to in Settings")
        app.back(dashboard, "the dashboard")
    }

    /** The first rows of Overdue, or of Today's Review when nothing is overdue. */
    private fun memorizedRows(): List<String> {
        for (card in listOf("Overdue", "Today's Review")) {
            app.scrollToAndTap(card)
            app.waitGone(dashboard, "The dashboard, after opening $card,")
            app.waitFor(By.text(Pattern.compile("Page \\d+ • .+|No pages in this list\\.")), "Pages or an empty list in $card")
            val rows = app.device.findObjects(pageRow).map { it.text }
            app.back(dashboard, "the dashboard")
            if (rows.isNotEmpty()) return rows
        }
        return emptyList()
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
        extraExplanationShownByItself()
        // Wait for the session first, so the number isn't read off the dashboard on its way out.
        app.waitFor(By.text("Skip for now"), "the review session")
        val pageNumber = app.waitFor(By.text(Pattern.compile("\\d{1,3}")), "the page number").text
        app.checkScreen("review-session", By.text("Review Session"), By.text(pageNumber))
        peek()
        ratingsExplanation()
        extraPage()
        app.scrollToAndTap("Strong")
        assertEquals(App.PACKAGE, app.device.currentPackageName)
        app.screenshot("after-rating")
        app.tap(By.desc("Close"), "Close")
        app.back(dashboard, "the dashboard")
    }

    /** Opens the page's text as TalkBack does, with a tap instead of a hold, and closes it again. */
    private fun peek() {
        app.scrollTo("Hold to peek") ?: app.waitFor(By.text("Hold to peek"), "the peek button")
        app.accessibilityClick("Hold to peek")
        // Every page has the end of an ayah.
        val pageText = By.textContains("\u06DD")
        app.waitFor(pageText, "the page's text")
        app.screenshot("peek")
        app.waitFor(pageText, "the page's text").click()
        app.waitGone(pageText, "The page's text")
        app.note("peek at the page")
    }

    /** The info button by the rating question. The explanation stays open when the phone is turned. */
    private fun ratingsExplanation() {
        val title = By.text("What the ratings mean")
        app.reach(By.desc("What the ratings mean"), "the ratings' info button").click()
        app.checkScreen("ratings-explanation", title)
        app.tap(By.text("Got it"), "Got it")
        app.waitGone(title, "The explanation of the ratings")
    }

    /** The first Extra page explains itself in a dialog over the session. */
    private fun extraExplanationShownByItself() {
        val explanation = By.text("Extra pages")
        app.device.wait(Until.hasObject(By.text(Pattern.compile("Skip for now|Extra pages"))), App.TIMEOUT)
        if (app.find(explanation) == null) return
        app.note("extra pages explanation, shown by itself")
        app.screenshot("extra-explanation")
        app.tap(By.text("Got it"), "Got it")
        app.waitGone(explanation, "The Extra explanation")
    }

    /**
     * The Extra label opens the explanation. With the switch on, the session has an Extra page;
     * where depends on the sort order, so this skips pages until it comes up.
     */
    private fun extraPage() {
        val label = By.textStartsWith("Extra · due in")
        val explanation = By.text("Extra pages")
        if (app.dayItems) {
            val total = app.reach(By.text(Pattern.compile("\\d+ / \\d+")), "the session's page count").text.substringAfter("/ ").toInt()
            var skipped = 0
            while (app.find(label) == null && skipped++ < total) {
                app.scrollToAndTap("Skip for now")
                extraExplanationShownByItself()
            }
            app.reach(label, "an Extra page in the review session")
        }
        (app.find(label) ?: return).click()
        app.waitFor(explanation, "the Extra explanation")
        app.note("extra pages explanation, from the label")
        app.screenshot("extra-explanation-tapped")
        app.tap(By.text("Got it"), "Got it")
        app.waitGone(explanation, "The Extra explanation")
    }

    private companion object {
        const val NOTE = "Release test note"
    }
}
