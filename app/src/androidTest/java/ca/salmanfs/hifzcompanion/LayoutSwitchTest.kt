package ca.salmanfs.hifzcompanion

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.hifzcompanion.core.data.database.AppDatabase
import com.hifzcompanion.core.data.repository.BackupRepositoryImpl
import com.hifzcompanion.core.data.repository.HifzRepositoryImpl
import com.hifzcompanion.core.data.repository.UserSettingsRepositoryImpl
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.ReviewType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.usecase.InitializeUserProgressUseCase
import com.hifzcompanion.core.domain.usecase.SwitchLayoutUseCase
import com.hifzcompanion.core.domain.usecase.UpdateMemorizationStatusUseCase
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
import org.junit.Test
import java.io.File
import java.time.LocalDate

/** Switching the mushaf layout and backing it up, through the real database and settings store. */
class LayoutSwitchTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val today = LocalDate.now()
    private val phones = mutableListOf<Phone>()

    private inner class Phone(name: String) {
        private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        private val settingsFile = File(context.filesDir, "layout-test-$name.preferences_pb").also { it.delete() }
        private val database = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = database.hifzDao()
        val settings = UserSettingsRepositoryImpl(PreferenceDataStoreFactory.create(scope = scope) { settingsFile })
        val repository = HifzRepositoryImpl(dao, settings)
        val switchLayout = SwitchLayoutUseCase(repository, settings)
        val backups = BackupRepositoryImpl(dao, settings)

        init { phones += this }

        fun failDeletingPage(page: Int) = database.openHelper.writableDatabase.execSQL(
            "CREATE TRIGGER fail_delete BEFORE DELETE ON user_pages WHEN OLD.pageId = $page BEGIN SELECT RAISE(ABORT, 'closed'); END"
        )
        fun allowDeletingPages() = database.openHelper.writableDatabase.execSQL("DROP TRIGGER fail_delete")

        suspend fun memorized() = repository.getAllProgress().first().filter { it.active }.map { it.unitId }.sorted()

        fun close() {
            database.close()
            scope.cancel()
            settingsFile.delete()
        }
    }

    @After
    fun tearDown() = phones.forEach { it.close() }

    private suspend fun Phone.memorizeJuzAmma() {
        settings.updateUserSettings(UserSettings(onboardingCompleted = true))
        for (page in 582..604) {
            repository.updateProgress(
                Progress(
                    page, QueueType.LONG_TERM, 0, today.plusDays(page % 7L), today.minusDays(3), ReviewResult.GOOD,
                    SchedulerStage.ROTATING, dateMemorized = today.minusYears(1)
                )
            )
        }
        repository.recordReview(590, ReviewResult.WEAK, today, ReviewType.SCHEDULED)
    }

    @Test
    fun eachLayoutKeepsItsOwnPagesAndReviews() = runBlocking {
        val phone = Phone("switch")
        phone.memorizeJuzAmma()
        val madinahPages = phone.dao.getAllUserPagesSnapshot()
        val madinahReviews = phone.dao.getAllReviewEventsSnapshot()
        // Madinah pages keep the ids they had before there were other layouts.
        assertEquals((582..604).toList(), madinahPages.map { it.pageId })
        assertEquals(listOf(590), madinahReviews.map { it.pageId })

        phone.switchLayout(MushafType.INDOPAK_13)
        val layout = phone.settings.getUserSettings().first().pageLayout
        assertEquals(layout.pagesForJuz(30), phone.memorized())
        val weak = phone.repository.getAllReviewEvents().first()
        assertTrue(weak.isNotEmpty())
        // Page 590 is Al-Buruj, and so is the page its rating moved to.
        for (review in weak) {
            assertEquals("Al-Buruj", layout.referenceForPage(review.pageId).surahs.single().name)
            assertEquals(ReviewResult.WEAK, review.quality)
            assertEquals(madinahReviews.single().timestamp, review.timestamp)
        }
        assertEquals(weak.map { it.pageId }.distinct().size, phone.repository.getReviewCountForDate(today).first())

        phone.repository.recordReview(layout.pageCount, ReviewResult.STRONG, today, ReviewType.MANUAL)
        assertEquals(madinahPages, phone.dao.getAllUserPagesSnapshot().filter { it.pageId <= 604 })
        assertEquals(madinahReviews, phone.dao.getAllReviewEventsSnapshot().filter { it.pageId <= 604 })

        phone.switchLayout(MushafType.MADINAH)
        assertEquals((582..604).toList(), phone.memorized())
        assertEquals(setOf(590, 604), phone.repository.getAllReviewEvents().first().map { it.pageId }.toSet())
        assertEquals(1, phone.repository.getReviewEventsSnapshot(590).size)
    }

    @Test
    fun aBackupHoldsEveryLayoutAndSaysItNeedsThisVersion() = runBlocking {
        val phone = Phone("source")
        phone.memorizeJuzAmma()
        // Only Madinah pages: the format of app versions before 1.4, so they can still restore it.
        assertEquals(2, phone.backups.createSnapshot().version)

        phone.switchLayout(MushafType.INDOPAK_15)
        phone.settings.updateUserSettings(phone.settings.getUserSettings().first().copy(firstPageNumber = 1))
        val snapshot = phone.backups.createSnapshot()
        assertEquals(3, snapshot.version)

        val other = Phone("destination")
        other.backups.restoreSnapshot(snapshot)
        assertEquals(phone.memorized(), other.memorized())
        val settings = other.settings.getUserSettings().first()
        assertEquals(MushafType.INDOPAK_15, settings.mushafType)
        assertEquals(1, settings.pageLayout.firstPageNumber)
        assertEquals(phone.dao.getAllUserPagesSnapshot(), other.dao.getAllUserPagesSnapshot())

        // Switched back, the IndoPak pages are still in the database, so older versions still can't read it.
        other.switchLayout(MushafType.MADINAH)
        assertEquals(3, other.backups.createSnapshot().version)
        assertEquals((582..604).toList(), other.memorized())

        // The numbering of the copy comes back too, here and from a backup made meanwhile.
        val third = Phone("third")
        third.backups.restoreSnapshot(other.backups.createSnapshot())
        for (restored in listOf(other, third)) {
            assertEquals(MushafType.MADINAH, restored.settings.getUserSettings().first().mushafType)
            restored.switchLayout(MushafType.INDOPAK_15)
            assertEquals(1, restored.settings.getUserSettings().first().pageLayout.firstPageNumber)
        }
        // Restoring a backup without it forgets it.
        third.settings.updateUserSettings(UserSettings(onboardingCompleted = true))
        assertEquals(emptyMap<MushafType, Int>(), third.settings.getUserSettings().first().otherFirstPageNumbers)
    }

    @Test
    fun setupReplacesPagesLeftFromOneThatWasInterrupted() = runBlocking {
        val phone = Phone("setup")
        val initialize = InitializeUserProgressUseCase(phone.repository, phone.settings, HifzScheduler())
        initialize(UserSettings(mushafType = MushafType.INDOPAK_13), (1..847).toList())
        assertEquals((1..847).toList(), phone.memorized())

        // As when the app was closed just before setup counted as finished, then other answers.
        phone.settings.updateUserSettings(UserSettings())
        initialize(UserSettings(), listOf(603, 604))
        assertEquals(listOf(603, 604), phone.memorized())
        assertEquals(listOf(603, 604), phone.dao.getAllUserPagesSnapshot().map { it.pageId })
        assertTrue(phone.settings.getUserSettings().first().onboardingCompleted)
    }

    @Test
    fun currentMemorizationIsSavedWholeOrNotAtAll() = runBlocking {
        val phone = Phone("memorization")
        phone.memorizeJuzAmma()
        val pages = phone.dao.getAllUserPagesSnapshot()
        val reviews = phone.dao.getAllReviewEventsSnapshot()
        val update = UpdateMemorizationStatusUseCase(phone.repository, phone.settings, HifzScheduler())

        // Saving fails at the last page it deletes, as if the app were closed there: nothing has changed.
        phone.failDeletingPage(604)
        assertTrue(runCatching { update((1..581).toList()) }.isFailure)
        assertEquals(pages, phone.dao.getAllUserPagesSnapshot())
        assertEquals(reviews, phone.dao.getAllReviewEventsSnapshot())

        phone.allowDeletingPages()
        update((1..581).toList())
        assertEquals((1..581).toList(), phone.memorized())
        assertTrue(phone.dao.getAllReviewEventsSnapshot().isEmpty())
    }
}
