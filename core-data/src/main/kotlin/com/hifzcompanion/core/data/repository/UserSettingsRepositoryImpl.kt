package com.hifzcompanion.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.doublePreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.AppTheme
import com.hifzcompanion.core.domain.models.ReviewOrder
import com.hifzcompanion.core.domain.models.MemorizationDirection
import com.hifzcompanion.core.domain.models.MemorizeBy
import com.hifzcompanion.core.domain.models.SessionSortOrder
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.map
import javax.inject.Inject

class UserSettingsRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : UserSettingsRepository {

    private object Keys {
        val ONBOARDING_COMPLETED = booleanPreferencesKey("onboarding_completed")
        val MUSHAF_TYPE = stringPreferencesKey("mushaf_type")
        val FIRST_PAGE_NUMBER = intPreferencesKey("first_page_number")
        /** Al-Fatihah's page number in the layouts used before; absent for the usual one. */
        val OTHER_FIRST_PAGE_NUMBERS = MushafType.supported.associateWith { intPreferencesKey("first_page_number_${it.name}") }
        /** No longer used; removed from saved settings on the next write. */
        val LEGACY_MEMORIZATION_ORDER = stringPreferencesKey("memorization_order")
        /** Settings the scheduler now derives itself; removed from saved settings on the next write. */
        val LEGACY_KEYS = listOf(
            intPreferencesKey("daily_target_pages"),
            booleanPreferencesKey("is_auto_target"),
            intPreferencesKey("daily_capacity"),
            intPreferencesKey("minimum_pages"),
            intPreferencesKey("maximum_overload_percent"),
            stringPreferencesKey("new_schedule"),
            stringPreferencesKey("weak_schedule"),
            stringPreferencesKey("failed_schedule"),
            intPreferencesKey("recovery_strong_reviews_required")
        )
        val REVIEW_ORDER = stringPreferencesKey("review_order")
        val ROTATION_DAYS = intPreferencesKey("rotation_days")
        val DAILY_GOAL = intPreferencesKey("daily_goal")
        val SCHEDULER_SETTINGS_BASIS_PAGES = intPreferencesKey("scheduler_settings_basis_pages")
        val SCHEDULER_SETTINGS_CHECKED_ON = stringPreferencesKey("scheduler_settings_checked_on")
        val DISMISSED_SCHEDULER_SUGGESTION = stringPreferencesKey("dismissed_scheduler_suggestion")
        val SCHEDULER_SETTINGS_CHANGED_ON = stringPreferencesKey("scheduler_settings_changed_on")
        val ROTATION_ADJUSTMENT = doublePreferencesKey("rotation_adjustment")
        val SCHEDULE_VERSION = intPreferencesKey("schedule_version")
        val EXTRA_PAGES_EXPLAINED = booleanPreferencesKey("extra_pages_explained")
        val NOTIFICATIONS_ENABLED = booleanPreferencesKey("notifications_enabled")
        val MORNING_NOTIFICATION_TIME = stringPreferencesKey("morning_notification_time")
        val EVENING_NOTIFICATION_TIME = stringPreferencesKey("evening_notification_time")
        val WEEKLY_NOTIFICATION_DAY = intPreferencesKey("weekly_notification_day")
        val AUTOMATIC_BACKUP_ENABLED = booleanPreferencesKey("automatic_backup_enabled")
        val BACKUP_TIME = stringPreferencesKey("backup_time")
        val DISMISSED_WEEKLY_SUMMARY = stringPreferencesKey("dismissed_weekly_summary")
        val MEMORIZATION_DIRECTION = stringPreferencesKey("memorization_direction")
        val MEMORIZE_BY = stringPreferencesKey("memorize_by")
        val NEW_PAGES_PER_DAY = intPreferencesKey("new_pages_per_day")
        val AUTO_ADVANCE = booleanPreferencesKey("auto_advance")
        val THEME = stringPreferencesKey("theme")
        val SESSION_SORT_ORDER = stringPreferencesKey("session_sort_order")
    }

    override fun getUserSettings(): Flow<UserSettings> {
        return dataStore.data.map { preferences ->
            UserSettings(
                onboardingCompleted = preferences[Keys.ONBOARDING_COMPLETED] ?: false,
                mushafType = MushafType.valueOf(preferences[Keys.MUSHAF_TYPE] ?: MushafType.MADINAH.name),
                firstPageNumber = preferences[Keys.FIRST_PAGE_NUMBER] ?: 0,
                otherFirstPageNumbers = Keys.OTHER_FIRST_PAGE_NUMBERS.mapNotNull { (type, key) -> preferences[key]?.let { type to it } }.toMap(),
                reviewOrder = enumValueOrDefault(preferences[Keys.REVIEW_ORDER], ReviewOrder.OLDEST_FIRST),
                rotationDays = preferences[Keys.ROTATION_DAYS] ?: 14,
                dailyGoal = preferences[Keys.DAILY_GOAL] ?: 0,
                schedulerSettingsBasisPages = preferences[Keys.SCHEDULER_SETTINGS_BASIS_PAGES] ?: -1,
                schedulerSettingsCheckedOn = preferences[Keys.SCHEDULER_SETTINGS_CHECKED_ON] ?: "",
                dismissedSchedulerSuggestion = preferences[Keys.DISMISSED_SCHEDULER_SUGGESTION] ?: "",
                schedulerSettingsChangedOn = preferences[Keys.SCHEDULER_SETTINGS_CHANGED_ON] ?: "",
                rotationAdjustment = preferences[Keys.ROTATION_ADJUSTMENT] ?: 1.0,
                scheduleVersion = preferences[Keys.SCHEDULE_VERSION] ?: 0,
                extraPagesExplained = preferences[Keys.EXTRA_PAGES_EXPLAINED] ?: false,
                notificationsEnabled = preferences[Keys.NOTIFICATIONS_ENABLED] ?: true,
                morningNotificationTime = preferences[Keys.MORNING_NOTIFICATION_TIME] ?: "08:00",
                eveningNotificationTime = preferences[Keys.EVENING_NOTIFICATION_TIME] ?: "20:00",
                weeklyNotificationDay = preferences[Keys.WEEKLY_NOTIFICATION_DAY] ?: 7,
                automaticBackupEnabled = preferences[Keys.AUTOMATIC_BACKUP_ENABLED] ?: false,
                backupTime = preferences[Keys.BACKUP_TIME] ?: "02:00",
                dismissedWeeklySummary = preferences[Keys.DISMISSED_WEEKLY_SUMMARY] ?: "",
                memorizationDirection = enumValueOrDefault(preferences[Keys.MEMORIZATION_DIRECTION], MemorizationDirection.BACKWARD),
                memorizeBy = enumValueOrDefault(preferences[Keys.MEMORIZE_BY], MemorizeBy.SURAH),
                newPagesPerDay = preferences[Keys.NEW_PAGES_PER_DAY] ?: 1,
                autoAdvance = preferences[Keys.AUTO_ADVANCE] ?: true,
                theme = enumValueOrDefault(preferences[Keys.THEME], AppTheme.SYSTEM),
                sessionSortOrder = enumValueOrDefault(preferences[Keys.SESSION_SORT_ORDER], SessionSortOrder.PRIORITY)
            )
        }
    }

    override suspend fun updateUserSettings(settings: UserSettings) {
        dataStore.edit { preferences ->
            preferences[Keys.ONBOARDING_COMPLETED] = settings.onboardingCompleted
            preferences[Keys.MUSHAF_TYPE] = settings.mushafType.name
            preferences[Keys.FIRST_PAGE_NUMBER] = settings.firstPageNumber
            Keys.OTHER_FIRST_PAGE_NUMBERS.forEach { (type, key) ->
                settings.otherFirstPageNumbers[type]?.let { preferences[key] = it } ?: preferences.remove(key)
            }
            preferences.remove(Keys.LEGACY_MEMORIZATION_ORDER)
            Keys.LEGACY_KEYS.forEach { preferences.remove(it) }
            preferences[Keys.REVIEW_ORDER] = settings.reviewOrder.name
            preferences[Keys.ROTATION_DAYS] = settings.rotationDays
            preferences[Keys.DAILY_GOAL] = settings.dailyGoal
            preferences[Keys.SCHEDULER_SETTINGS_BASIS_PAGES] = settings.schedulerSettingsBasisPages
            preferences[Keys.SCHEDULER_SETTINGS_CHECKED_ON] = settings.schedulerSettingsCheckedOn
            preferences[Keys.DISMISSED_SCHEDULER_SUGGESTION] = settings.dismissedSchedulerSuggestion
            preferences[Keys.SCHEDULER_SETTINGS_CHANGED_ON] = settings.schedulerSettingsChangedOn
            preferences[Keys.ROTATION_ADJUSTMENT] = settings.rotationAdjustment
            preferences[Keys.SCHEDULE_VERSION] = settings.scheduleVersion
            preferences[Keys.EXTRA_PAGES_EXPLAINED] = settings.extraPagesExplained
            preferences[Keys.NOTIFICATIONS_ENABLED] = settings.notificationsEnabled
            preferences[Keys.MORNING_NOTIFICATION_TIME] = settings.morningNotificationTime
            preferences[Keys.EVENING_NOTIFICATION_TIME] = settings.eveningNotificationTime
            preferences[Keys.WEEKLY_NOTIFICATION_DAY] = settings.weeklyNotificationDay
            preferences[Keys.AUTOMATIC_BACKUP_ENABLED] = settings.automaticBackupEnabled
            preferences[Keys.BACKUP_TIME] = settings.backupTime
            preferences[Keys.DISMISSED_WEEKLY_SUMMARY] = settings.dismissedWeeklySummary
            preferences[Keys.MEMORIZATION_DIRECTION] = settings.memorizationDirection.name
            preferences[Keys.MEMORIZE_BY] = settings.memorizeBy.name
            preferences[Keys.NEW_PAGES_PER_DAY] = settings.newPagesPerDay
            preferences[Keys.AUTO_ADVANCE] = settings.autoAdvance
            preferences[Keys.THEME] = settings.theme.name
            preferences[Keys.SESSION_SORT_ORDER] = settings.sessionSortOrder.name
        }
    }

    private inline fun <reified T : Enum<T>> enumValueOrDefault(value: String?, default: T): T =
        value?.let { runCatching { enumValueOf<T>(it) }.getOrNull() } ?: default
}
