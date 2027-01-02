package com.hifzcompanion.core.domain.repository

/**
 * Switches for the release-build UI tests (docs/TESTING.md). Users can't turn them on: they
 * are files in the app's private storage that only `adb root` can create.
 */
interface TestSwitches {
    /**
     * Shows the items that depend on the day whatever the day: the weekly summary card, the
     * scheduler suggestion's monthly check and one Extra page in today's review. Only what is
     * shown changes; nothing is saved because of it.
     */
    val showDaySpecificItems: Boolean

    /** Shows reciting in Settings on a release build, before it is ready for everyone. */
    val showReciting: Boolean get() = false

    /** All off, for unit tests. */
    object Off : TestSwitches {
        override val showDaySpecificItems = false
    }
}
