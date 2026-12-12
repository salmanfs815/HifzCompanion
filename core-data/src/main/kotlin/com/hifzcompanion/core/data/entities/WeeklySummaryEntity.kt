package com.hifzcompanion.core.data.entities

import androidx.room.Entity
import androidx.room.PrimaryKey
import com.hifzcompanion.core.domain.models.WeeklySummary
import kotlinx.serialization.Serializable
import java.time.LocalDate

/** A saved week; dates are epoch days. Included in backups, since its health score can't be worked out again. */
@Entity(tableName = "weekly_summary")
@Serializable
data class WeeklySummaryEntity(
    @PrimaryKey val weekEnd: Long,
    val weekStart: Long,
    val healthScore: Int,
    val pagesReviewed: Int,
    val strong: Int,
    val good: Int,
    val weak: Int,
    val failed: Int,
    val newlyMemorized: Int,
    val daysWithoutReviews: Int
) {
    fun toDomain() = WeeklySummary(
        weekStart = LocalDate.ofEpochDay(weekStart),
        weekEnd = LocalDate.ofEpochDay(weekEnd),
        healthScore = healthScore,
        pagesReviewed = pagesReviewed,
        strong = strong,
        good = good,
        weak = weak,
        failed = failed,
        newlyMemorized = newlyMemorized,
        daysWithoutReviews = daysWithoutReviews
    )

    companion object {
        fun from(summary: WeeklySummary) = WeeklySummaryEntity(
            weekEnd = summary.weekEnd.toEpochDay(),
            weekStart = summary.weekStart.toEpochDay(),
            healthScore = summary.healthScore,
            pagesReviewed = summary.pagesReviewed,
            strong = summary.strong,
            good = summary.good,
            weak = summary.weak,
            failed = summary.failed,
            newlyMemorized = summary.newlyMemorized,
            daysWithoutReviews = summary.daysWithoutReviews
        )
    }
}
