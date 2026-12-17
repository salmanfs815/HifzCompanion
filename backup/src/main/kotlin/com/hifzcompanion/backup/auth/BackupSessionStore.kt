package com.hifzcompanion.backup.auth

import android.content.Context
import android.util.Base64
import androidx.core.content.edit
import com.hifzcompanion.backup.BackupFailure
import com.hifzcompanion.backup.BackupFailurePolicy
import com.hifzcompanion.backup.crypto.CryptoManager
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import java.time.LocalDate
import javax.inject.Inject
import javax.inject.Singleton

@Singleton
class BackupSessionStore @Inject constructor(
    @ApplicationContext context: Context,
    private val cryptoManager: CryptoManager
) {
    private val preferences = context.getSharedPreferences("backup_session", Context.MODE_PRIVATE)
    private val _lastSuccessfulBackup = MutableStateFlow(
        preferences.getLong(KEY_LAST_SUCCESSFUL_BACKUP, -1L).takeIf { it >= 0L }
    )
    val lastSuccessfulBackup: StateFlow<Long?> = _lastSuccessfulBackup
    private val _lastFailure = MutableStateFlow(readFailureState().failure)
    /** The last failed automatic backup, until a backup succeeds. */
    val lastFailure: StateFlow<BackupFailure?> = _lastFailure

    fun saveAccessToken(token: String) {
        val encrypted = cryptoManager.encrypt(token.toByteArray(Charsets.UTF_8))
        preferences.edit { putString(KEY_TOKEN, Base64.encodeToString(encrypted, Base64.NO_WRAP)) }
    }

    fun getAccessToken(): String? = runCatching {
        val value = preferences.getString(KEY_TOKEN, null) ?: return null
        String(cryptoManager.decrypt(Base64.decode(value, Base64.NO_WRAP)), Charsets.UTF_8)
    }.getOrNull()

    fun recordSuccessfulBackup(timestamp: Long = System.currentTimeMillis()) {
        preferences.edit { putLong(KEY_LAST_SUCCESSFUL_BACKUP, timestamp) }
        _lastSuccessfulBackup.value = timestamp
        writeFailureState(BackupFailurePolicy.onSuccess())
    }

    /** Records an automatic backup that gave up for the day; returns whether to notify the user. */
    @Synchronized
    fun recordFailedBackup(
        reason: String,
        needsSignIn: Boolean,
        timestamp: Long = System.currentTimeMillis(),
        day: LocalDate = LocalDate.now()
    ): Boolean {
        val outcome = BackupFailurePolicy.onFailure(readFailureState(), timestamp, day, reason, needsSignIn)
        writeFailureState(outcome.state)
        return outcome.notify
    }

    fun clear() {
        preferences.edit { clear() }
        _lastSuccessfulBackup.value = null
        _lastFailure.value = null
    }

    private fun readFailureState(): BackupFailurePolicy.State {
        val at = preferences.getLong(KEY_FAILURE_AT, -1L)
        if (at < 0) return BackupFailurePolicy.State()
        return BackupFailurePolicy.State(
            failure = BackupFailure(
                at = at,
                reason = preferences.getString(KEY_FAILURE_REASON, null).orEmpty(),
                needsSignIn = preferences.getBoolean(KEY_FAILURE_NEEDS_SIGN_IN, false),
                consecutiveFailedDays = preferences.getInt(KEY_FAILED_DAYS, 1)
            ),
            lastFailedDay = preferences.getLong(KEY_LAST_FAILED_DAY, -1L).takeIf { it >= 0 }?.let(LocalDate::ofEpochDay),
            notified = preferences.getBoolean(KEY_FAILURE_NOTIFIED, false)
        )
    }

    private fun writeFailureState(state: BackupFailurePolicy.State) {
        preferences.edit {
            val failure = state.failure
            if (failure == null) {
                listOf(KEY_FAILURE_AT, KEY_FAILURE_REASON, KEY_FAILURE_NEEDS_SIGN_IN, KEY_FAILED_DAYS, KEY_LAST_FAILED_DAY, KEY_FAILURE_NOTIFIED)
                    .forEach(::remove)
            } else {
                putLong(KEY_FAILURE_AT, failure.at)
                putString(KEY_FAILURE_REASON, failure.reason)
                putBoolean(KEY_FAILURE_NEEDS_SIGN_IN, failure.needsSignIn)
                putInt(KEY_FAILED_DAYS, failure.consecutiveFailedDays)
                state.lastFailedDay?.let { putLong(KEY_LAST_FAILED_DAY, it.toEpochDay()) }
                putBoolean(KEY_FAILURE_NOTIFIED, state.notified)
            }
        }
        _lastFailure.value = state.failure
    }

    private companion object {
        const val KEY_TOKEN = "encrypted_access_token"
        const val KEY_LAST_SUCCESSFUL_BACKUP = "last_successful_backup"
        const val KEY_FAILURE_AT = "last_failed_backup"
        const val KEY_FAILURE_REASON = "last_failed_backup_reason"
        const val KEY_FAILURE_NEEDS_SIGN_IN = "last_failed_backup_needs_sign_in"
        const val KEY_FAILED_DAYS = "consecutive_failed_backup_days"
        const val KEY_LAST_FAILED_DAY = "last_failed_backup_day"
        const val KEY_FAILURE_NOTIFIED = "failed_backup_notified"
    }
}
