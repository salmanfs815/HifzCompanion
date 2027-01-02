package com.hifzcompanion.core.data.repository

import android.content.Context
import com.hifzcompanion.core.domain.repository.TestSwitches
import dagger.hilt.android.qualifiers.ApplicationContext
import java.io.File
import javax.inject.Inject
import javax.inject.Singleton

/** [TestSwitches] read once per process from files in the app's private storage. */
@Singleton
class FileTestSwitches @Inject constructor(@ApplicationContext context: Context) : TestSwitches {
    override val showDaySpecificItems: Boolean by lazy { File(context.filesDir, SHOW_DAY_SPECIFIC_ITEMS).exists() }
    override val showReciting: Boolean by lazy { File(context.filesDir, SHOW_RECITING).exists() }

    companion object {
        /** Created by .github/scripts/release-ui.sh before the release UI tests. */
        const val SHOW_DAY_SPECIFIC_ITEMS = "test-show-day-specific-items"

        /** Created by .github/scripts/recite-download.sh before its tests. */
        const val SHOW_RECITING = "test-show-reciting"
    }
}
