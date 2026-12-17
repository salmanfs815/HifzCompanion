package com.hifzcompanion.backup

import com.hifzcompanion.backup.worker.BackupSchedule
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.Duration
import java.time.LocalDate
import java.time.LocalTime
import java.time.ZoneId
import java.time.ZonedDateTime

class BackupScheduleTest {
    private val zone = ZoneId.of("America/Vancouver")

    @Test
    fun startsAtTheNextOccurrenceOfTheChosenTime() {
        val evening = ZonedDateTime.of(2026, 12, 11, 22, 30, 0, 0, zone)
        assertEquals(Duration.ofHours(3).plusMinutes(30), BackupSchedule.initialDelay(evening, LocalTime.of(2, 0)))
        val earlyMorning = ZonedDateTime.of(2026, 12, 11, 1, 0, 0, 0, zone)
        assertEquals(Duration.ofHours(1), BackupSchedule.initialDelay(earlyMorning, LocalTime.of(2, 0)))
        val exactly = ZonedDateTime.of(2026, 12, 11, 2, 0, 0, 0, zone)
        assertEquals(Duration.ofDays(1), BackupSchedule.initialDelay(exactly, LocalTime.of(2, 0)))
    }

    @Test
    fun badValuesFallBackToTwoAm() {
        assertEquals(LocalTime.of(2, 0), BackupSchedule.parse("not a time"))
        assertEquals(LocalTime.of(23, 15), BackupSchedule.parse("23:15"))
    }

    @Test
    fun failedDaysAreCountedAndTheUserIsToldOnTheThirdDay() {
        val day1 = LocalDate.of(2026, 12, 1)
        var state = BackupFailurePolicy.State()
        val first = BackupFailurePolicy.onFailure(state, 1L, day1, "Network error", needsSignIn = false)
        assertFalse(first.notify)
        state = first.state
        // A second failure on the same day doesn't count as another day.
        state = BackupFailurePolicy.onFailure(state, 2L, day1, "Network error", needsSignIn = false).state
        assertEquals(1, state.failure!!.consecutiveFailedDays)
        state = BackupFailurePolicy.onFailure(state, 3L, day1.plusDays(1), "Network error", false).state
        val third = BackupFailurePolicy.onFailure(state, 4L, day1.plusDays(2), "Network error", false)
        assertTrue(third.notify)
        assertEquals(3, third.state.failure!!.consecutiveFailedDays)
        // Only once per run of failures.
        assertFalse(BackupFailurePolicy.onFailure(third.state, 5L, day1.plusDays(3), "Network error", false).notify)
    }

    @Test
    fun signInProblemsAreReportedAtOnce() {
        val outcome = BackupFailurePolicy.onFailure(
            BackupFailurePolicy.State(), 1L, LocalDate.of(2026, 12, 1), "Google Drive needs you to sign in again.", needsSignIn = true
        )
        assertTrue(outcome.notify)
        assertTrue(outcome.state.failure!!.needsSignIn)
    }

    @Test
    fun aGapStartsANewRunAndSuccessResetsEverything() {
        val day = LocalDate.of(2026, 12, 1)
        val twoDays = BackupFailurePolicy.onFailure(
            BackupFailurePolicy.onFailure(BackupFailurePolicy.State(), 1L, day, "x", false).state, 2L, day.plusDays(1), "x", false
        ).state
        assertEquals(2, twoDays.failure!!.consecutiveFailedDays)
        assertEquals(1, BackupFailurePolicy.onFailure(twoDays, 3L, day.plusDays(5), "x", false).state.failure!!.consecutiveFailedDays)
        assertEquals(BackupFailurePolicy.State(), BackupFailurePolicy.onSuccess())
    }
}
