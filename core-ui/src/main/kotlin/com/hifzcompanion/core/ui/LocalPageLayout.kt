package com.hifzcompanion.core.ui

import androidx.compose.runtime.compositionLocalOf
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.domain.quran.PageLayouts

/** The pages of the user's mushaf. Set from the settings, and during setup from the layout chosen there. */
val LocalPageLayout = compositionLocalOf<PageLayout> { PageLayouts.madinah }
