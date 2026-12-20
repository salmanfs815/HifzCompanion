package com.hifzcompanion.core.data.repository

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.Preferences
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.stringPreferencesKey
import com.hifzcompanion.core.domain.models.TodayPlan
import com.hifzcompanion.core.domain.repository.TodayPlanRepository
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import java.time.LocalDate
import javax.inject.Inject

/**
 * Keeps today's plan in the settings store under keys of its own. It isn't part of
 * [com.hifzcompanion.core.domain.models.UserSettings], so backups leave it out.
 */
class TodayPlanRepositoryImpl @Inject constructor(
    private val dataStore: DataStore<Preferences>
) : TodayPlanRepository {

    private object Keys {
        val DATE = stringPreferencesKey("today_plan_date")
        val SETTINGS = stringPreferencesKey("today_plan_settings")
        val PAGES = stringPreferencesKey("today_plan_pages")
    }

    override fun plan(): Flow<TodayPlan?> = dataStore.data.map { preferences ->
        val date = preferences[Keys.DATE]?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return@map null
        TodayPlan(
            date = date,
            settingsKey = preferences[Keys.SETTINGS] ?: "",
            pageIds = preferences[Keys.PAGES].orEmpty().split(',').mapNotNull { it.trim().toIntOrNull() }
        )
    }.distinctUntilChanged()

    override suspend fun save(plan: TodayPlan) {
        dataStore.edit { preferences ->
            preferences[Keys.DATE] = plan.date.toString()
            preferences[Keys.SETTINGS] = plan.settingsKey
            preferences[Keys.PAGES] = plan.pageIds.joinToString(",")
        }
    }
}
