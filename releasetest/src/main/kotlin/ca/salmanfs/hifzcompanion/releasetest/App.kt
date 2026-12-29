package ca.salmanfs.hifzcompanion.releasetest

import android.os.Build
import android.os.Bundle
import android.graphics.Rect
import android.os.SystemClock
import android.util.Log
import android.view.ViewConfiguration
import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.By
import androidx.test.uiautomator.BySelector
import androidx.test.uiautomator.Configurator
import androidx.test.uiautomator.UiDevice
import androidx.test.uiautomator.UiObject2
import androidx.test.uiautomator.Until
import org.junit.Assert.fail
import java.io.File

/**
 * Drives the installed app from outside, as a person would, by the text and labels on screen.
 *
 * Instrumentation arguments (`am instrument -e name value`):
 * - `run`: a name for this run's screenshots, such as `default` or `large`.
 * - `rotate`: `false` to skip the landscape check on each screen.
 * - `day_items`: `on` when release-ui.sh turned on the app's switch that shows the day-specific
 *   items (the weekly summary card, the scheduler suggestion and an Extra page) whatever the day;
 *   they must then be there.
 * - `dismiss_suggestion`: `false` to leave the scheduler suggestion for the next run.
 */
class App {
    val device: UiDevice = UiDevice.getInstance(InstrumentationRegistry.getInstrumentation())
    private val args: Bundle = InstrumentationRegistry.getArguments()
    private val runName = args.getString("run") ?: "default"
    val rotate = args.getString("rotate") != "false"
    val dayItems = args.getString("day_items") == "on"
    val dismissSuggestion = args.getString("dismiss_suggestion") != "false"
    private val screenshots = File(InstrumentationRegistry.getInstrumentation().targetContext.filesDir, "screenshots/$runName")
        .also { it.mkdirs() }
    private var shot = 0
    private val seen = mutableListOf<String>()

    fun shell(command: String): String = device.executeShellCommand(command)

    fun launch() {
        shell("am force-stop $PACKAGE")
        // The app asks for it once reminders are on; the system dialog would cover the screens.
        if (Build.VERSION.SDK_INT >= 33) shell("pm grant $PACKAGE android.permission.POST_NOTIFICATIONS")
        shell("am start -W -n $PACKAGE/$PACKAGE.MainActivity")
        device.wait(Until.hasObject(By.pkg(PACKAGE).depth(0)), TIMEOUT)
        assertInApp("after launching")
    }

    fun assertInApp(where: String) {
        if (device.currentPackageName != PACKAGE) {
            fail("The app is not in front $where (it may have crashed); ${device.currentPackageName} is")
        }
    }

    fun waitFor(selector: BySelector, what: String, timeout: Long = TIMEOUT): UiObject2 =
        device.wait(Until.findObject(selector), timeout) ?: run {
            screenshot("missing-$what")
            assertInApp("while waiting for $what")
            fail("$what was not shown. On screen: ${onScreen()}")
            throw AssertionError()
        }

    fun find(selector: BySelector): UiObject2? = device.findObject(selector)

    /** Waits for [selector], scrolling to it if it is further down, as after rotating to landscape. */
    fun reach(selector: BySelector, what: String): UiObject2 =
        device.wait(Until.findObject(selector), TIMEOUT / 2) ?: scrollTo(selector) ?: waitFor(selector, what)

    fun waitGone(selector: BySelector, what: String) {
        if (device.wait(Until.gone(selector), TIMEOUT) != true) fail("$what was still shown")
    }

    fun tap(selector: BySelector, what: String) {
        waitFor(selector, what)
        // A tap while one screen replaces another can land on the one that is leaving.
        settle()
        waitFor(selector, what).click()
        device.waitForIdle()
    }

    /**
     * Finds [text], scrolling each scrollable area on screen to its top and then to its bottom, and
     * looking after every move: Compose lists only hold the items on screen. It asks the
     * list itself to scroll, the way accessibility services do, and drags with the finger only if
     * the list doesn't take the request. `UiObject2.scroll` reported the end of the app's Compose
     * lists after one move.
     */
    fun scrollTo(text: String): UiObject2? = scrollTo(By.text(text))

    fun scrollTo(target: BySelector): UiObject2? {
        // A moment for a screen that is still opening.
        device.wait(Until.findObject(target), 2_000)?.let { return it }
        for (area in scrollables().indices) {
            var moves = 0
            while (moves++ < 100 && moveOrRetry(area, forward = false)) find(target)?.let { return it }
            moves = 0
            do {
                find(target)?.let { return it }
            } while (moves++ < 150 && moveOrRetry(area, forward = true))
        }
        return find(target)
    }

    /** A list occasionally ignores one gesture, so it only counts as at its end after two misses. */
    private fun moveOrRetry(area: Int, forward: Boolean) = move(area, forward) || move(area, forward)

    /** Scrolls the [area]th scrollable area one screenful. Returns whether anything moved. */
    private fun move(area: Int, forward: Boolean): Boolean {
        val node = scrollables().getOrNull(area) ?: return false
        val before = appLayout()
        val bounds = Rect().also(node::getBoundsInScreen)
        // The list's own scroll moves one list height, which is very little for a list squeezed
        // into a corner of the screen; drag those instead.
        if (bounds.height() >= device.displayHeight / 4) {
            val action = if (forward) AccessibilityNodeInfo.ACTION_SCROLL_FORWARD else AccessibilityNodeInfo.ACTION_SCROLL_BACKWARD
            if (runCatching { node.performAction(action) }.getOrDefault(false)) {
                if (movedFrom(before)) {
                    scrollStats[0]++
                    return true
                }
            }
            scrollStats[1]++
        }
        // Most of the list's height plus the distance a finger moves before a list starts to
        // follow it, so even a small list moves, but by less than an item. Slowly, so it doesn't
        // fling. The finger may leave the list; it keeps scrolling. Moving it up shows what is below.
        // Never start on a slider: pressing one changes its setting.
        val sliders = sliders()
        val x = bounds.centerX()
        val y = (0..bounds.height() / 2 step 8).asSequence()
            .flatMap { sequenceOf(bounds.centerY() + it, bounds.centerY() - it) }
            .firstOrNull { candidate -> sliders.none { it.contains(x, candidate) } } ?: bounds.centerY()
        val slop = ViewConfiguration.get(InstrumentationRegistry.getInstrumentation().targetContext).scaledTouchSlop
        val distance = bounds.height() * 8 / 10 + 2 * slop
        if (forward) device.swipe(x, y, x, (y - distance).coerceAtLeast(1), 200)
        else device.swipe(x, y, x, (y + distance).coerceAtMost(device.displayHeight - 1), 200)
        val moved = movedFrom(before)
        scrollStats[if (moved) 2 else 3]++
        return moved
    }

    /** Scrolls by the list's own action that moved, that didn't, drags that moved, that didn't. */
    private val scrollStats = IntArray(4)

    private fun sliders(): List<Rect> {
        val found = mutableListOf<Rect>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.rangeInfo != null || node.className?.contains("SeekBar") == true) found += Rect().also(node::getBoundsInScreen)
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(automation().rootInActiveWindow)
        return found
    }

    private fun automation() =
        InstrumentationRegistry.getInstrumentation().getUiAutomation(Configurator.getInstance().uiAutomationFlags)

    /**
     * Whether the layout changes from [before], waiting for it to settle if so. The app reports a
     * scroll up to a second or so after it happens on a slow emulator. Taking that for "didn't
     * move" and scrolling again skips a screenful unseen, so give it time.
     */
    private fun movedFrom(before: List<String>): Boolean {
        val deadline = SystemClock.uptimeMillis() + 2_000
        while (appLayout() == before) {
            if (SystemClock.uptimeMillis() > deadline) return false
            SystemClock.sleep(100)
        }
        settle()
        return true
    }

    /** Waits until the layout stops changing, as while a list scrolls or a screen opens. */
    private fun settle() {
        device.waitForIdle()
        val deadline = SystemClock.uptimeMillis() + 5_000
        var last = appLayout()
        do {
            SystemClock.sleep(300)
            val now = appLayout()
            if (now == last) return
            last = now
        } while (SystemClock.uptimeMillis() < deadline)
    }

    /** The scrollable areas on screen, in the order they appear in the window. */
    private fun scrollables(): List<AccessibilityNodeInfo> {
        val automation = automation()
        val found = mutableListOf<AccessibilityNodeInfo>()
        fun walk(node: AccessibilityNodeInfo?) {
            if (node == null) return
            if (node.isScrollable) found += node
            for (i in 0 until node.childCount) walk(node.getChild(i))
        }
        walk(automation.rootInActiveWindow)
        return found
    }

    /** The app's own text and where it is, to tell whether a drag moved anything. */
    private fun appLayout(): List<String> {
        val out = java.io.ByteArrayOutputStream()
        runCatching { device.dumpWindowHierarchy(out) }
        return Regex("<node [^>]*>").findAll(out.toString(Charsets.UTF_8.name()))
            .map { it.value }
            .filter { "package=\"$PACKAGE\"" in it }
            .map { node -> listOf("text", "content-desc", "bounds").joinToString("|") { Regex("$it=\"([^\"]*)\"").find(node)?.groupValues?.get(1).orEmpty() } }
            .toList()
    }

    fun scrollToAndTap(text: String) {
        val target = scrollTo(text) ?: run {
            screenshot("missing-$text")
            fail("\"$text\" could not be reached by scrolling. On screen: ${onScreen()}")
            throw AssertionError()
        }
        target.click()
        device.waitForIdle()
    }

    /** Taps [text] through its accessibility action, as TalkBack does, and not with a touch. */
    fun accessibilityClick(text: String) {
        // Compose doesn't answer findAccessibilityNodeInfosByText, so look through the nodes.
        fun find(node: AccessibilityNodeInfo?): AccessibilityNodeInfo? =
            if (node == null || node.text?.toString() == text) node
            else (0 until node.childCount).firstNotNullOfOrNull { find(node.getChild(it)) }
        val clicked = generateSequence(find(automation().rootInActiveWindow)) { it.parent }
            .firstOrNull { it.isClickable }?.performAction(AccessibilityNodeInfo.ACTION_CLICK) == true
        if (!clicked) fail("\"$text\" didn't take a tap from accessibility. On screen: ${onScreen()}")
        device.waitForIdle()
    }

    /**
     * Checks a screen: its [title] is shown, a screenshot is saved, and, unless rotation is off, it
     * survives a real rotation to landscape and back with [kept] still on screen.
     */
    fun checkScreen(name: String, title: BySelector, kept: BySelector = title) {
        waitFor(title, "the $name screen")
        assertInApp("on the $name screen")
        screenshot(name)
        seen += name
        if (!rotate) return
        device.setOrientationLeft()
        reach(kept, "the $name screen in landscape")
        screenshot("$name-landscape")
        device.setOrientationNatural()
        reach(kept, "the $name screen after rotating back")
        assertInApp("after rotating the $name screen")
    }

    /** Records how much room the lists on [screen] have, as screens with large text can squeeze them. */
    fun noteListRoom(screen: String) {
        val heights = scrollables().map { Rect().also(it::getBoundsInScreen).height() }
        note("$screen: list height $heights px of ${device.displayHeight} px")
    }

    fun note(item: String) {
        seen += item
    }

    /**
     * Goes back until [until] is shown. The second press is for a keyboard that took the first. It
     * waits long enough before that: pressing again while the dashboard is only slow to open would
     * leave the app.
     */
    fun back(until: BySelector, what: String) {
        settle()
        repeat(3) {
            if (find(until) != null) return
            device.pressBack()
            if (device.wait(Until.hasObject(until), TIMEOUT) == true) {
                settle()
                return
            }
        }
        waitFor(until, what)
    }

    /** The texts and labels on screen, for failure messages, since CI's screenshots are in an artifact. */
    fun onScreen(): String {
        val out = java.io.ByteArrayOutputStream()
        runCatching { device.dumpWindowHierarchy(out) }
        val xml = out.toString(Charsets.UTF_8.name())
        val items = Regex("""(text|content-desc)="([^"]+)"""").findAll(xml).map { it.groupValues[2] }.toList()
        val lists = scrollables().map { Rect().also(it::getBoundsInScreen).toShortString() }
        val (scrolled, refused, dragged, stuck) = scrollStats.toList()
        return items.joinToString(" | ", limit = 60) +
            " (scrollable: ${lists.joinToString()} on a ${device.displayWidth}x${device.displayHeight} screen;" +
            " list scrolls $scrolled moved, $refused didn't; drags $dragged moved, $stuck didn't)"
    }

    fun screenshot(name: String) {
        shot++
        val file = File(screenshots, "%02d-%s.png".format(shot, name.replace(Regex("[^A-Za-z0-9-]+"), "-")))
        if (!device.takeScreenshot(file)) Log.w(TAG, "Couldn't save $file")
    }

    /** What this run reached, for the CI summary. */
    fun writeReport(test: String) {
        File(screenshots, "$test.txt").writeText(seen.joinToString("\n", postfix = "\n"))
    }

    companion object {
        const val PACKAGE = "ca.salmanfs.hifzcompanion"
        const val TIMEOUT = 10_000L
        private const val TAG = "ReleaseTest"
        val dashboard: BySelector = By.text("Dashboard")
    }
}
