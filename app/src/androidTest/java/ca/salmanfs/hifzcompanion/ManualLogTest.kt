package ca.salmanfs.hifzcompanion

import android.os.SystemClock
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performTextInput
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.espresso.Espresso
import ca.salmanfs.hifzcompanion.ui.review.ManualLogScreen
import ca.salmanfs.hifzcompanion.ui.review.ManualLogViewModel
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.data.database.AppDatabase
import com.hifzcompanion.core.data.repository.HifzRepositoryImpl
import com.hifzcompanion.core.data.repository.UserSettingsRepositoryImpl
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.usecase.LogManualReviewUseCase
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.ReviewResult
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File

/** Logging pages by number on the extra review screen, through the real database and settings store. */
class ManualLogTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var settingsFile: File
    private lateinit var database: AppDatabase
    private lateinit var repository: HifzRepositoryImpl

    @Before
    fun setUp() {
        val context = composeRule.activity
        settingsFile = File(context.filesDir, "manual-log-test.preferences_pb").also { it.delete() }
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val settings = UserSettingsRepositoryImpl(PreferenceDataStoreFactory.create(scope = scope) { settingsFile })
        repository = HifzRepositoryImpl(database.hifzDao(), settings)
        val viewModel = ManualLogViewModel(LogManualReviewUseCase(repository, settings, HifzScheduler()))
        composeRule.setContent { HifzCompanionTheme { ManualLogScreen(viewModel, onBack = {}) } }
    }

    @After
    fun tearDown() {
        database.close()
        scope.cancel()
        settingsFile.delete()
    }

    private fun type(label: String, number: String) =
        composeRule.onNodeWithText(label).performScrollTo().performTextInput(number)

    private fun waitForText(text: String) =
        composeRule.waitUntil(TIMEOUT) { composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun rate(rating: String) {
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithText(rating).performScrollTo()
        // On Android 8 the screen resizes a moment after the keyboard closes. A tap sent during
        // the resize can miss the button, so wait until the button has stopped moving.
        var last: Rect? = null
        var stillSince = 0L
        composeRule.waitUntil(TIMEOUT) {
            val bounds = composeRule.onNodeWithText(rating).fetchSemanticsNode().boundsInWindow
            val now = SystemClock.uptimeMillis()
            if (bounds != last) {
                last = bounds
                stillSince = now
            }
            now - stillSince >= STILL_MILLIS
        }
        composeRule.onNodeWithText(rating).performScrollTo().performClick()
    }

    /** Every review recorded: page, rating and type. */
    private fun reviews() = runBlocking {
        repository.getAllReviewEvents().first().map { Triple(it.pageId, it.quality, it.reviewType) }.sortedBy { it.first }
    }

    @Test
    fun theSamePageTypedAsFirstAndLastIsLogged() {
        type("First page", "584")
        type("Last page", "584")
        waitForText("1 page selected")
        rate("Good")
        waitForText("Progress updated")
        assertEquals(listOf(Triple(584, ReviewResult.GOOD, ReviewType.MANUAL)), reviews())
    }

    @Test
    fun onePageNumberIsEnough() {
        type("First page", "584")
        waitForText("1 page selected")
        rate("Good")
        waitForText("Progress updated")
        assertEquals(listOf(584), reviews().map { it.first })
    }

    @Test
    fun aTypedRangeIsLogged() {
        type("First page", "510")
        type("Last page", "512")
        waitForText("3 pages selected")
        rate("Strong")
        waitForText("Progress updated")
        assertEquals(listOf(510, 511, 512), reviews().map { it.first })
    }

    @Test
    fun numbersThatAreNotPagesLogNothing() {
        type("First page", "600")
        type("Last page", "610")
        waitForText("Pages go from 1 to 604.")
        rate("Good")
        waitForText("Select at least one page, Surah, or Juz.")
        assertEquals(emptyList<Int>(), reviews().map { it.first })
    }

    @Test
    fun theRatingsAreExplainedWithoutLoggingAnything() {
        type("First page", "584")
        Espresso.closeSoftKeyboard()
        composeRule.onNodeWithContentDescription("What the ratings mean").performScrollTo().performClick()
        waitForText("Needed prompting or hesitated repeatedly.")
        composeRule.onNodeWithText("Got it").performClick()
        // The typed page is still selected, and nothing was logged.
        waitForText("1 page selected")
        assertEquals(emptyList<Int>(), reviews().map { it.first })
        rate("Good")
        waitForText("Progress updated")
        assertEquals(listOf(584), reviews().map { it.first })
    }

    private companion object {
        const val TIMEOUT = 10_000L
        const val STILL_MILLIS = 500L
    }
}
