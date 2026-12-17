package ca.salmanfs.hifzcompanion

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.room.Room
import androidx.test.platform.app.InstrumentationRegistry
import com.hifzcompanion.backup.BackupManager
import com.hifzcompanion.backup.drive.BackupStorage
import com.hifzcompanion.core.data.database.AppDatabase
import com.hifzcompanion.core.data.entities.ReviewEventEntity
import com.hifzcompanion.core.data.entities.SchedulerStateEntity
import com.hifzcompanion.core.data.entities.UserPageEntity
import com.hifzcompanion.core.data.entities.UserSettingsEntity
import com.hifzcompanion.core.data.entities.WeeklySummaryEntity
import com.hifzcompanion.core.data.repository.BackupRepositoryImpl
import com.hifzcompanion.core.data.repository.UserSettingsRepositoryImpl
import com.hifzcompanion.core.domain.models.AppTheme
import com.hifzcompanion.core.domain.models.BackupSnapshot
import com.hifzcompanion.core.domain.models.ReviewOrder
import com.hifzcompanion.core.domain.models.SessionSortOrder
import com.hifzcompanion.core.domain.models.UserSettings
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Test
import java.io.ByteArrayInputStream
import java.io.File
import java.io.InputStream

/**
 * Backup and restore through the real database and settings store, starting from a backup that
 * version 1.1.2 made. Only Google Drive is replaced, by an in-memory store. Replaces the manual
 * backup and restore check in TESTING.md, apart from signing in to Google.
 */
class BackupRestoreTest {
    private val context = InstrumentationRegistry.getInstrumentation().targetContext
    private val testContext = InstrumentationRegistry.getInstrumentation().context
    private val installations = mutableListOf<Installation>()

    /** One phone's app data: a database and a settings file. */
    private inner class Installation(name: String) {
        private val scope = CoroutineScope(Dispatchers.IO + SupervisorJob())
        private val settingsFile = File(context.filesDir, "backup-test-$name.preferences_pb").also { it.delete() }
        val database: AppDatabase = Room.inMemoryDatabaseBuilder(context, AppDatabase::class.java).build()
        val dao = database.hifzDao()
        val settings = UserSettingsRepositoryImpl(PreferenceDataStoreFactory.create(scope = scope) { settingsFile })
        val backups = BackupRepositoryImpl(dao, settings)

        fun manager(storage: BackupStorage) = BackupManager(backups, storage)

        suspend fun contents() = Contents(
            pages = dao.getAllUserPagesSnapshot().sortedBy { it.pageId },
            events = dao.getAllReviewEventsSnapshot().sortedBy { it.id },
            states = dao.getAllSchedulerStateSnapshot(),
            settingsRows = dao.getAllUserSettingsSnapshot(),
            summaries = dao.getAllWeeklySummariesSnapshot().sortedBy { it.weekEnd },
            settings = settings.getUserSettings().first()
        )

        fun close() {
            database.close()
            scope.cancel()
            settingsFile.delete()
        }
    }

    private data class Contents(
        val pages: List<UserPageEntity>,
        val events: List<ReviewEventEntity>,
        val states: List<SchedulerStateEntity>,
        val settingsRows: List<UserSettingsEntity>,
        val summaries: List<WeeklySummaryEntity>,
        val settings: UserSettings
    )

    private fun installation(name: String) = Installation(name).also { installations += it }

    private val fixture: ByteArray by lazy {
        testContext.assets.open("backup-1.1.2.json").use { it.readBytes() }
    }

    private val summary = WeeklySummaryEntity(
        weekEnd = 20_431, weekStart = 20_425, healthScore = 83, pagesReviewed = 41,
        strong = 30, good = 7, weak = 3, failed = 1, newlyMemorized = 2, daysWithoutReviews = 1
    )

    @Before
    fun setUp() {
        installations.clear()
    }

    @After
    fun tearDown() {
        installations.forEach { it.close() }
    }

    @Test
    fun backupFrom112RestoresEverything() = runBlocking {
        val phone = installation("restore")

        phone.manager(InMemoryBackupStorage(fixture)).performRestore("token").getOrThrow()

        val restored = phone.contents()
        assertEquals((582..593).toList(), restored.pages.map { it.pageId })
        val pages = restored.pages.associateBy { it.pageId }
        assertEquals("Similar ending to p. 588", pages.getValue(590).notes)
        assertEquals("RECOVERY_WEAK", pages.getValue(585).queueType)
        assertEquals(35, pages.getValue(585).strength)
        // Values the backup leaves out because they were the defaults then.
        assertEquals("NEW", pages.getValue(593).stage)
        assertTrue(pages.values.all { it.active })

        val events = restored.events
        assertEquals(24, events.size)
        assertEquals("Hesitated at the last line", events.single { it.notes != null }.notes)
        assertEquals("SCHEDULED", events.first { it.pageId == 582 }.reviewType)
        assertEquals("NEW", events.first { it.pageId == 593 }.reviewType)
        assertEquals(25, restored.states.single().dailyCapacity)
        // 1.1.2 backed up no weekly summaries.
        assertEquals(emptyList<WeeklySummaryEntity>(), restored.summaries)

        val settings = restored.settings
        assertTrue(settings.onboardingCompleted)
        assertEquals(20, settings.rotationDays)
        assertEquals(ReviewOrder.PAGE_ORDER, settings.reviewOrder)
        assertEquals(SessionSortOrder.PAGE_NUMBER, settings.sessionSortOrder)
        assertEquals(AppTheme.DARK, settings.theme)
        assertEquals("07:30", settings.morningNotificationTime)
        assertEquals("21:15", settings.eveningNotificationTime)
        assertEquals(5, settings.weeklyNotificationDay)
        assertEquals(false, settings.notificationsEnabled)
        assertEquals(false, settings.autoAdvance)
        // An older backup's schedule is upgraded once after the restore.
        assertEquals(0, settings.scheduleVersion)
    }

    @Test
    fun backingUpTwiceGivesTheSameBackupAndItRestoresOnAnotherPhone() = runBlocking {
        val phone = installation("source")
        phone.manager(InMemoryBackupStorage(fixture)).performRestore("token").getOrThrow()
        phone.dao.upsertWeeklySummary(summary)

        val first = InMemoryBackupStorage()
        val second = InMemoryBackupStorage()
        phone.manager(first).performBackup("token").getOrThrow()
        phone.manager(second).performBackup("token").getOrThrow()
        assertEquals(withoutTimestamp(first.text()), withoutTimestamp(second.text()))
        val backup = Json.parseToJsonElement(first.text()).jsonObject
        assertEquals(JsonPrimitive(2), backup["version"])
        assertEquals(1, backup.getValue("weeklySummaries").jsonArray.size)

        val newPhone = installation("destination")
        newPhone.manager(first).performRestore("token").getOrThrow()

        assertEquals(phone.contents(), newPhone.contents())
        assertEquals(listOf(summary), newPhone.dao.getAllWeeklySummariesSnapshot())
    }

    @Test
    fun aBrokenBackupChangesNothing() = runBlocking {
        val phone = installation("broken")
        phone.manager(InMemoryBackupStorage(fixture)).performRestore("token").getOrThrow()
        phone.dao.upsertWeeklySummary(summary)
        val before = phone.contents()
        val good = InMemoryBackupStorage()
        phone.manager(good).performBackup("token").getOrThrow()
        val backup = good.text()

        val broken = mapOf(
            "not JSON" to "not valid json",
            "cut short" to backup.take(backup.length / 2),
            "from a newer version" to backup.replace("\"version\":2", "\"version\":99"),
            "a broken page" to backup.replace("\"userPages\":[\"", "\"userPages\":[\"{oops\",\""),
            "a broken weekly summary" to backup.replace("\"weeklySummaries\":[\"", "\"weeklySummaries\":[\"{oops\",\"")
        )
        for ((what, text) in broken) {
            assertTrue("$what was not changed", text != backup)
            val result = phone.manager(InMemoryBackupStorage(text.toByteArray())).performRestore("token")
            assertTrue("restoring a backup with $what should fail", result.isFailure)
            assertEquals("restoring a backup with $what changed the data", before, phone.contents())
        }
    }

    @Test
    fun noBackupChangesNothing() = runBlocking {
        val phone = installation("missing")
        phone.manager(InMemoryBackupStorage(fixture)).performRestore("token").getOrThrow()
        val before = phone.contents()

        val result = phone.manager(InMemoryBackupStorage()).performRestore("token")

        assertEquals("Backup not found", result.exceptionOrNull()?.message)
        assertEquals(before, phone.contents())
    }

    private fun withoutTimestamp(text: String): JsonObject {
        val json = Json.parseToJsonElement(text).jsonObject
        assertTrue(json.containsKey("timestamp"))
        return JsonObject(json - "timestamp")
    }
}

private class InMemoryBackupStorage(var bytes: ByteArray? = null) : BackupStorage {
    fun text(): String = bytes?.toString(Charsets.UTF_8).orEmpty()

    override suspend fun uploadBackup(accessToken: String, inputStream: InputStream, fileName: String): String {
        bytes = inputStream.readBytes()
        return "in-memory"
    }

    override suspend fun downloadBackup(accessToken: String, fileName: String): InputStream? =
        bytes?.let(::ByteArrayInputStream)
}
