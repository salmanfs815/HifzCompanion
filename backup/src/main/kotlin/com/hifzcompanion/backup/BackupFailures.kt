package com.hifzcompanion.backup

import java.time.LocalDate

/** Why the last automatic backup failed, as shown in Settings. */
data class BackupFailure(
    val at: Long,
    val reason: String,
    /** Google Drive needs the user to sign in again; retrying alone won't help. */
    val needsSignIn: Boolean,
    /** Days in a row whose automatic backup failed; reset by any successful backup. */
    val consecutiveFailedDays: Int
)

/** Thrown when Google Drive access can't be renewed without the user. */
class DriveSignInRequiredException(message: String) : IllegalStateException(message)

/**
 * Counts failed days and decides when to tell the user (docs/overnight-decisions.md, "Backup at a set time,
 * and failures"): after 3 failed days in a row, or at once when they need to sign in again.
 * One notification per run of failures, until a backup succeeds.
 */
object BackupFailurePolicy {
    const val DAYS_BEFORE_NOTIFYING = 3

    data class State(
        val failure: BackupFailure? = null,
        val lastFailedDay: LocalDate? = null,
        val notified: Boolean = false
    )

    data class Outcome(val state: State, val notify: Boolean)

    fun onFailure(state: State, at: Long, day: LocalDate, reason: String, needsSignIn: Boolean): Outcome {
        val previousDays = state.failure?.consecutiveFailedDays ?: 0
        val days = when (state.lastFailedDay) {
            day -> previousDays.coerceAtLeast(1)
            day.minusDays(1) -> previousDays + 1
            // A day without a recorded failure in between: the device may have been off, or the
            // job didn't run, so this is a new run of failures.
            else -> 1
        }
        val failure = BackupFailure(at, reason, needsSignIn, days)
        val shouldNotify = !state.notified && (needsSignIn || days >= DAYS_BEFORE_NOTIFYING)
        return Outcome(State(failure, day, state.notified || shouldNotify), shouldNotify)
    }

    fun onSuccess(): State = State()
}
