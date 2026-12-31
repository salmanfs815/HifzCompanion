package com.hifzcompanion.core.domain.usecase

import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.firstPageNumberIn
import com.hifzcompanion.core.domain.models.withLayout
import com.hifzcompanion.core.domain.quran.ConvertedPages
import com.hifzcompanion.core.domain.quran.LayoutConversion
import com.hifzcompanion.core.domain.quran.LayoutRecords
import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.core.domain.repository.HifzRepository
import com.hifzcompanion.core.domain.repository.UserSettingsRepository
import com.hifzcompanion.scheduler.models.Progress
import kotlinx.coroutines.flow.first
import javax.inject.Inject
import kotlin.math.roundToInt

/** What switching to [layout] would do, to confirm it first. */
data class LayoutSwitchPreview(
    val layout: MushafType,
    /** Memorized pages in the layout in use now. */
    val memorizedPages: Int,
    val converted: ConvertedPages,
    /** The number on Al-Fatihah's page in the user's copy; 0 for the layout's usual one. */
    val firstPageNumber: Int = 0
)

/**
 * Changes the page layout and carries the progress over ([LayoutConversion]). Each layout has its
 * own records: the ones of the layout switched from stay as they are, ready to be switched back to.
 */
class SwitchLayoutUseCase @Inject constructor(
    private val repository: HifzRepository,
    private val settingsRepository: UserSettingsRepository
) {
    /** [firstPageNumber]: the number on Al-Fatihah's page, or 0 to number the pages as when [layout] was last used. */
    suspend fun preview(layout: MushafType, firstPageNumber: Int = 0): LayoutSwitchPreview {
        val settings = settingsRepository.getUserSettings().first()
        val memorized = memorizedPages(repository.inLayout(settings.mushafType).getAllProgress().first())
        // The same changes as switching makes, since switching back only adds what happened in between.
        val changes = changes(settings.mushafType, layout)
        val kept = memorizedPages(repository.inLayout(layout).getAllProgress().first())
        val changed = changes.progress.associateBy { it.unitId }
        val after = (kept.filter { it !in changed } + memorizedPages(changes.progress)).toSortedSet()
        val direct = LayoutConversion(PageLayouts.of(settings.mushafType), PageLayouts.of(layout)).memorizedPages(memorized)
        return LayoutSwitchPreview(
            layout, memorized.size,
            ConvertedPages(after.toList(), direct.partlyNew.filter { it in after }, direct.leftOut.filter { it !in after }),
            firstPageNumber.takeIf { it > 0 } ?: settings.firstPageNumberIn(layout)
        )
    }

    /** [firstPageNumber] as in [preview]. */
    suspend operator fun invoke(layout: MushafType, firstPageNumber: Int = 0) {
        val settings = settingsRepository.getUserSettings().first()
        if (layout.supportedType == settings.mushafType.supportedType) return
        val memorizedBefore = repository.inLayout(settings.mushafType).memorizedPageCount().first()
        // The records first: if the app is closed before the setting is saved, the layout hasn't
        // changed, and switching again converts what is still missing.
        val target = repository.inLayout(layout)
        target.saveLayoutChanges(changes(settings.mushafType, layout))
        val memorizedAfter = target.memorizedPageCount().first()
        val switched = settings.inLayout(layout, memorizedBefore, memorizedAfter)
        settingsRepository.updateUserSettings(if (firstPageNumber > 0) switched.copy(firstPageNumber = firstPageNumber) else switched)
    }

    private suspend fun changes(from: MushafType, to: MushafType) =
        LayoutConversion(PageLayouts.of(from), PageLayouts.of(to)).convert(records(from), records(to))

    private suspend fun records(layout: MushafType) = repository.inLayout(layout).let {
        LayoutRecords(it.getAllProgress().first(), it.getAllReviewEvents().first())
    }

    private fun memorizedPages(progress: List<Progress>) =
        progress.filter { it.active && it.dateMemorized != null }.map { it.unitId }

    /**
     * The same amount of the Qur'an a day in the new pages: the review cycle stays, and the daily
     * goal, if one was chosen, and the page count it was chosen for change with the number of pages.
     */
    private fun UserSettings.inLayout(layout: MushafType, before: Int, after: Int): UserSettings {
        fun scaled(pages: Int) = if (before == 0) pages else (pages * after.toDouble() / before).roundToInt()
        return withLayout(layout).copy(
            dailyGoal = if (dailyGoal > 0) scaled(dailyGoal).coerceAtLeast(1) else 0,
            schedulerSettingsBasisPages = if (schedulerSettingsBasisPages >= 0) scaled(schedulerSettingsBasisPages) else -1,
            dismissedSchedulerSuggestion = ""
        )
    }
}
