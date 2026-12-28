package com.hifzcompanion.core.domain.models

import kotlinx.serialization.Serializable

@Serializable
data class BackupSnapshot(
    /** 3 when there are pages of another layout than Madinah, which app versions up to 1.3.0 don't know. */
    val version: Int = 2,
    val timestamp: Long,
    val quranPages: List<String>, // JSON serialized entities to avoid circular dependency
    val userPages: List<String>,
    val reviewEvents: List<String>,
    val schedulerStates: List<String>,
    val userSettingsEntities: List<String>,
    val userSettingsDataStore: UserSettings,
    /** Added after version 2 without changing it: older backups have none, and older app versions ignore it. */
    val weeklySummaries: List<String> = emptyList()
)
