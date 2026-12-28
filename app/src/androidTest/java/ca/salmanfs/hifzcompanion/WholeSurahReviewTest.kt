package ca.salmanfs.hifzcompanion

import androidx.compose.ui.test.assertIsOff
import androidx.compose.ui.test.assertIsOn
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import ca.salmanfs.hifzcompanion.ui.review.ReviewSessionScreen
import ca.salmanfs.hifzcompanion.ui.review.ReviewSessionViewModel
import ca.salmanfs.hifzcompanion.ui.theme.HifzCompanionTheme
import com.hifzcompanion.core.data.database.AppDatabase
import com.hifzcompanion.core.data.repository.HifzRepositoryImpl
import com.hifzcompanion.core.data.repository.TodayPlanRepositoryImpl
import com.hifzcompanion.core.data.repository.UserSettingsRepositoryImpl
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.TodayPlan
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.toSchedulerConfig
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.usecase.GetDailyReviewTasksUseCase
import com.hifzcompanion.core.domain.usecase.RecordReviewUseCase
import com.hifzcompanion.core.domain.usecase.TodayReview
import com.hifzcompanion.notifications.ReviewNotificationManager
import com.hifzcompanion.scheduler.HifzScheduler
import com.hifzcompanion.scheduler.models.Progress
import com.hifzcompanion.scheduler.models.QueueType
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.scheduler.models.SchedulerStage
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Rating a whole short surah in a review session, through the real database, settings store and screen. */
class WholeSurahReviewTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private val today = LocalDate.now()
    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var settingsFile: File
    private lateinit var database: AppDatabase
    private lateinit var repository: HifzRepositoryImpl
    private lateinit var settings: UserSettingsRepositoryImpl
    private lateinit var plans: TodayPlanRepositoryImpl

    @Before
    fun setUp() {
        val context = composeRule.activity
        settingsFile = File(context.filesDir, "whole-surah-test.preferences_pb").also { it.delete() }
        database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val store = PreferenceDataStoreFactory.create(scope = scope) { settingsFile }
        settings = UserSettingsRepositoryImpl(store)
        repository = HifzRepositoryImpl(database.hifzDao(), settings)
        plans = TodayPlanRepositoryImpl(store)
    }

    @After
    fun tearDown() {
        database.close()
        scope.cancel()
        settingsFile.delete()
    }

    /** Opens a session with [listed] on today's list, in that order; [others] are memorized and due in 5 days. */
    private fun openSession(listed: List<Int>, others: List<Int> = emptyList()) {
        runBlocking {
            val userSettings = UserSettings(onboardingCompleted = true, extraPagesExplained = true)
            settings.updateUserSettings(userSettings)
            for (page in listed + others) {
                repository.updateProgress(
                    Progress(
                        page, QueueType.LONG_TERM, 0, today.plusDays(if (page in listed) 0 else 5), today.minusDays(9),
                        ReviewResult.GOOD, SchedulerStage.ROTATING, dateMemorized = today.minusYears(1)
                    )
                )
            }
            val config = settings.getUserSettings().first().toSchedulerConfig()
            plans.save(TodayPlan(today, TodayReview.settingsKey(config, MushafType.MADINAH), listed))
        }
        val scheduler = HifzScheduler()
        val viewModel = ReviewSessionViewModel(
            GetDailyReviewTasksUseCase(repository, scheduler, settings, plans, TestSwitches.Off),
            RecordReviewUseCase(repository, scheduler, settings),
            repository,
            ReviewNotificationManager(composeRule.activity),
            settings
        )
        composeRule.setContent { HifzCompanionTheme { ReviewSessionScreen(viewModel, onFinished = {}) } }
        waitForText("1 / ${listed.size}")
    }

    private fun waitForText(text: String) =
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty() }

    private fun tap(text: String) = composeRule.onNodeWithText(text).performScrollTo().performClick()

    /** Today's reviews: page to rating and type. */
    private fun reviews() = runBlocking {
        repository.getAllReviewEvents().first().associate { it.pageId to (it.quality to it.reviewType) }
    }

    private fun lastReviewed(page: Int) = runBlocking { repository.getProgress(page).first()!!.lastReviewDate }

    @Test
    fun oneRatingCoversThePageOnTheListAndTheOneThatIsNot() {
        openSession(listed = listOf(578, 20), others = listOf(577))
        composeRule.onNodeWithText("Pages 577–578").performScrollTo()
        composeRule.onNodeWithText(CHOICE).assertIsOff()
        tap(CHOICE)
        composeRule.onNodeWithText(CHOICE).assertIsOn()
        tap("Strong")

        waitForText("2 / 2")
        composeRule.onNodeWithText("20").assertExists()
        composeRule.onNodeWithText("Rate all of", substring = true).assertDoesNotExist()
        assertEquals(
            mapOf(
                578 to (ReviewResult.STRONG to ReviewType.SCHEDULED),
                577 to (ReviewResult.STRONG to ReviewType.MANUAL)
            ),
            reviews()
        )
        assertEquals(today, lastReviewed(577))
    }

    @Test
    fun surahPagesLaterInTheSessionAreNotAskedAgain() {
        openSession(listed = listOf(577, 20, 578))
        tap(CHOICE)
        tap("Good")

        waitForText("3 / 3")
        composeRule.onNodeWithText("20").assertExists()
        assertEquals(setOf(577, 578), reviews().keys)
        tap("Strong")
        waitForText("Session Complete!")
    }

    @Test
    fun withoutTheTickOnlyThePageIsRated() {
        openSession(listed = listOf(578, 20), others = listOf(577))
        tap("Strong")
        waitForText("2 / 2")
        assertEquals(setOf(578), reviews().keys)
    }

    @Test
    fun theTickIsOffAgainOnTheNextPage() {
        openSession(listed = listOf(578, 564), others = listOf(577, 565, 566))
        tap(CHOICE)
        tap("Skip for now")
        waitForText("564")
        composeRule.onNodeWithText("Rate all of Al-Qalam").assertIsOff()
        tap("Rate all of Al-Qalam")
        tap("Weak")
        waitForText("2 / 2")
        composeRule.onNodeWithText(CHOICE).assertIsOff()
        assertEquals(setOf(564, 565, 566), reviews().keys)
    }

    @Test
    fun ifSavingFailsNoPageIsRatedAndTheRatingCanBeRepeated() {
        openSession(listed = listOf(578, 20), others = listOf(577))
        // The second page's review can't be saved, after the first one's was.
        val sqlite = database.openHelper.writableDatabase
        sqlite.execSQL(
            "CREATE TRIGGER refuse BEFORE INSERT ON review_events WHEN NEW.pageId = 577 " +
                "BEGIN SELECT RAISE(ABORT, 'refused by the test'); END"
        )
        tap(CHOICE)
        tap("Strong")

        waitForText("Couldn't save this rating. Tap it again to retry.")
        composeRule.onNodeWithText("1 / 2").assertExists()
        composeRule.onNodeWithText(CHOICE).assertIsOn()
        assertTrue(reviews().isEmpty())
        assertEquals(today.minusDays(9), lastReviewed(578))
        assertEquals(today.minusDays(9), lastReviewed(577))

        sqlite.execSQL("DROP TRIGGER refuse")
        tap("Strong")
        waitForText("2 / 2")
        assertEquals(setOf(577, 578), reviews().keys)
    }

    private companion object {
        const val CHOICE = "Rate all of Al-Qiyamah"
    }
}
