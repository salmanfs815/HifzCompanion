package ca.salmanfs.hifzcompanion

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performScrollTo
import androidx.compose.ui.test.performSemanticsAction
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
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.repository.TestSwitches
import com.hifzcompanion.core.domain.usecase.GetDailyReviewTasksUseCase
import com.hifzcompanion.core.domain.usecase.RecordReviewUseCase
import com.hifzcompanion.core.ui.LocalPageLayout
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
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Page 20 holds other ayahs in each layout, and a review session must show those of the user's mushaf. */
class PeekLayoutTest {
    @get:Rule val composeRule = createAndroidComposeRule<ComposeTestActivity>()

    private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
    private lateinit var settingsFile: File
    private lateinit var database: AppDatabase

    @Before
    fun setUp() {
        settingsFile = File(composeRule.activity.filesDir, "peek-layout-test.preferences_pb").also { it.delete() }
        database = Room.inMemoryDatabaseBuilder(composeRule.activity, AppDatabase::class.java).build()
    }

    @After
    fun tearDown() {
        database.close()
        scope.cancel()
        settingsFile.delete()
    }

    /** Opens a review session of one page with [layout] chosen in the settings. */
    private fun openSession(layout: MushafType) {
        val store = PreferenceDataStoreFactory.create(scope = scope) { settingsFile }
        val settings = UserSettingsRepositoryImpl(store)
        val repository = HifzRepositoryImpl(database.hifzDao(), settings)
        val userSettings = UserSettings(onboardingCompleted = true, extraPagesExplained = true, mushafType = layout)
        val today = LocalDate.now()
        runBlocking {
            settings.updateUserSettings(userSettings)
            repository.updateProgress(
                Progress(
                    20, QueueType.LONG_TERM, 0, today, today.minusDays(9), ReviewResult.GOOD,
                    SchedulerStage.ROTATING, dateMemorized = today.minusYears(1)
                )
            )
        }
        val scheduler = HifzScheduler()
        val viewModel = ReviewSessionViewModel(
            GetDailyReviewTasksUseCase(repository, scheduler, settings, TodayPlanRepositoryImpl(store), TestSwitches.Off),
            RecordReviewUseCase(repository, scheduler, settings),
            repository,
            ReviewNotificationManager(composeRule.activity),
            settings
        )
        composeRule.setContent {
            HifzCompanionTheme {
                CompositionLocalProvider(LocalPageLayout provides userSettings.pageLayout) {
                    ReviewSessionScreen(viewModel, onFinished = {})
                }
            }
        }
        composeRule.waitUntil(10_000) { composeRule.onAllNodesWithText("1 / 1").fetchSemanticsNodes().isNotEmpty() }
        composeRule.onNodeWithText("Good").assertExists()
    }

    /** [words] are the start of the page's first line. */
    private fun peekShows(words: String) {
        composeRule.onNodeWithText("Hold to peek").performScrollTo().performSemanticsAction(SemanticsActions.OnClick)
        val page = hasText(words, substring = true)
        composeRule.waitUntil(10_000) { composeRule.onAllNodes(page).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun showsTheMadinahPage() {
        openSession(MushafType.MADINAH)
        composeRule.onNodeWithText("20").assertExists()
        // The start of its first line, in each mushaf's own spelling.
        peekShows("وَإِذْ يَرْفَعُ إِبْرَٰهِـۧمُ")
    }

    @Test
    fun showsTheIndoPak15LinePage() {
        openSession(MushafType.INDOPAK_15)
        // The number printed on the page, so the session is in this layout.
        composeRule.onNodeWithText("21").assertExists()
        peekShows("وَاِذْ يَرْفَعُ اِبْرٰهٖمُ")
    }

    @Test
    fun showsTheIndoPak13LinePage() {
        openSession(MushafType.INDOPAK_13)
        composeRule.onNodeWithText("21").assertExists()
        peekShows("اُنْزِلَ عَلَي الْمَلَكَيْنِ")
    }
}
