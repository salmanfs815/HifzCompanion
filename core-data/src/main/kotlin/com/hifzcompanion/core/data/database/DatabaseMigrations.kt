package com.hifzcompanion.core.data.database

import androidx.room.migration.Migration
import androidx.sqlite.db.SupportSQLiteDatabase

val MIGRATION_1_2 = object : Migration(1, 2) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL("ALTER TABLE user_pages ADD COLUMN stage TEXT NOT NULL DEFAULT 'NEW'")
        db.execSQL("ALTER TABLE user_pages ADD COLUMN dateMemorized INTEGER")
        db.execSQL("ALTER TABLE user_pages ADD COLUMN consecutiveStrongReviews INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE user_pages ADD COLUMN active INTEGER NOT NULL DEFAULT 1")
        db.execSQL("ALTER TABLE user_pages ADD COLUMN notes TEXT")
        db.execSQL("ALTER TABLE review_events ADD COLUMN reviewType TEXT NOT NULL DEFAULT 'SCHEDULED'")
        db.execSQL("ALTER TABLE review_events ADD COLUMN durationSeconds INTEGER NOT NULL DEFAULT 0")
        db.execSQL("ALTER TABLE review_events ADD COLUMN notes TEXT")
    }
}

/** Adds the saved weekly summaries. */
val MIGRATION_2_3 = object : Migration(2, 3) {
    override fun migrate(db: SupportSQLiteDatabase) {
        db.execSQL(
            "CREATE TABLE IF NOT EXISTS `weekly_summary` (" +
                "`weekEnd` INTEGER NOT NULL, `weekStart` INTEGER NOT NULL, `healthScore` INTEGER NOT NULL, " +
                "`pagesReviewed` INTEGER NOT NULL, `strong` INTEGER NOT NULL, `good` INTEGER NOT NULL, " +
                "`weak` INTEGER NOT NULL, `failed` INTEGER NOT NULL, `newlyMemorized` INTEGER NOT NULL, " +
                "`daysWithoutReviews` INTEGER NOT NULL, PRIMARY KEY(`weekEnd`))"
        )
    }
}
