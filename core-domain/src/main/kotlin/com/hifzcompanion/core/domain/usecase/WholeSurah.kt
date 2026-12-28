package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.domain.quran.SurahInfo
import com.hifzcompanion.scheduler.models.Progress
import java.time.LocalDate

/**
 * The pages one rating covers when a short surah is reviewed whole.
 *
 * @property pages the pages that get the rating, including the one on screen.
 * @property reviewedToday the surah's other pages, which already have a rating today and keep it.
 */
data class WholeSurah(
    val surah: SurahInfo,
    val pages: List<Int>,
    val reviewedToday: List<Int>
) {
    companion object {
        /** Longer surahs are reviewed page by page. */
        const val MAX_PAGES = 4

        /**
         * The whole surah to offer while [page] is reviewed, or null when there is nothing to add to
         * rating the page: the surah is on one page (as are all surahs that share a page) or on more
         * than [MAX_PAGES], a page of it isn't memorized, or its other pages were all reviewed today.
         */
        fun forPage(page: Int, progressByPage: Map<Int, Progress>, today: LocalDate, layout: PageLayout): WholeSurah? {
            val surah = layout.referenceForPage(page).surahs.singleOrNull() ?: return null
            val surahPages = surah.pageRange.toList()
            if (surahPages.size !in 2..MAX_PAGES) return null
            val progress = surahPages.map { progressByPage[it] ?: return null }
            if (progress.any { !it.active || it.dateMemorized == null }) return null
            val reviewed = progress.filter { it.unitId != page && it.lastReviewDate == today }.map { it.unitId }
            val pages = surahPages - reviewed.toSet()
            return if (pages.size > 1) WholeSurah(surah, pages, reviewed) else null
        }
    }
}
