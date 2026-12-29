package ca.salmanfs.hifzcompanion.ui.navigation

import kotlinx.serialization.Serializable
import androidx.navigation3.runtime.NavKey

@Serializable
sealed interface Route : NavKey {
    /** Whether the open screen holds page ids of its own, which mean other pages once the layout changes. */
    val holdsPages: Boolean
        get() = this is ReviewSession || this is ManualLog || this is MemorizationStatus || this is PageDetail

    @Serializable
    data object Onboarding : Route
    @Serializable
    data object Dashboard : Route
    @Serializable
    data object ReviewSession : Route
    @Serializable
    data object ManualLog : Route
    @Serializable
    data object ActivityLog : Route
    @Serializable
    data object Settings : Route
    @Serializable
    data object MemorizationStatus : Route
    @Serializable
    data object Statistics : Route
    @Serializable
    data object Guide : Route
    @Serializable
    data class PageDetail(val pageId: Int) : Route
    @Serializable
    data class QueueList(val filter: String) : Route
}
