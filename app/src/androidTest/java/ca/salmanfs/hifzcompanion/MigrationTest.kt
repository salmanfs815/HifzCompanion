package ca.salmanfs.hifzcompanion

import androidx.room.Room
import androidx.room.testing.MigrationTestHelper
import androidx.test.platform.app.InstrumentationRegistry
import com.hifzcompanion.core.data.database.AppDatabase
import com.hifzcompanion.core.data.database.MIGRATION_1_2
import com.hifzcompanion.core.data.database.MIGRATION_2_3
import com.hifzcompanion.core.data.entities.WeeklySummaryEntity
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test

/**
 * Upgrades a database from the previous release (version 2, as 1.1.2 ships it) and checks that
 * nothing is lost and the result matches what the current entities expect. A mismatch here would
 * crash the app on launch for everyone who updates.
 *
 * When the database version goes up: build once so Room exports the new schema to
 * core-data/schemas, commit it, and add a test for the new migration here.
 */
class MigrationTest {
    private val name = "migration-test"

    @get:Rule
    val helper = MigrationTestHelper(InstrumentationRegistry.getInstrumentation(), AppDatabase::class.java)

    @Test
    fun version2KeepsProgressHistoryAndSettings() {
        helper.createDatabase(name, 2).use { db ->
            db.execSQL(
                "INSERT INTO user_pages (pageId, strength, queueType, currentStep, nextReviewDate, lastReviewDate, lastResult, " +
                    "stage, dateMemorized, consecutiveStrongReviews, active, notes) " +
                    "VALUES (582, 80, 'LONG_TERM', 0, 1765000000000, 1764000000000, 'STRONG', 'LONG_TERM', 1760000000000, 2, 1, 'tricky ending')"
            )
            db.execSQL(
                "INSERT INTO review_events (pageId, timestamp, result, difficulty, reviewType, durationSeconds, notes) " +
                    "VALUES (582, 1764000000000, 'STRONG', 0, 'SCHEDULED', 90, NULL)"
            )
        }

        // Fails if the migrated tables differ from the version 3 schema the entities produce.
        helper.runMigrationsAndValidate(name, 3, true, MIGRATION_2_3).close()

        val database = Room.databaseBuilder(InstrumentationRegistry.getInstrumentation().targetContext, AppDatabase::class.java, name)
            .addMigrations(MIGRATION_1_2, MIGRATION_2_3)
            .build()
        try {
            runBlocking {
                val dao = database.hifzDao()
                val page = dao.getAllUserPagesSnapshot().single()
                assertEquals(582, page.pageId)
                assertEquals("tricky ending", page.notes)
                assertEquals(2, page.consecutiveStrongReviews)
                val event = dao.getAllReviewEventsSnapshot().single()
                assertEquals(90, event.durationSeconds)

                // The new table works.
                dao.upsertWeeklySummary(WeeklySummaryEntity(20428, 20422, 81, 40, 30, 8, 2, 0, 1, 0))
                assertEquals(81, dao.getAllWeeklySummariesSnapshot().single().healthScore)
            }
        } finally {
            database.close()
        }
    }
}
