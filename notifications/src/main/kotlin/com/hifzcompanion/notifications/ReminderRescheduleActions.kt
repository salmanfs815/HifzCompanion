package com.hifzcompanion.notifications

internal object ReminderRescheduleActions {
    const val BOOT_COMPLETED = "android.intent.action.BOOT_COMPLETED"
    const val MY_PACKAGE_REPLACED = "android.intent.action.MY_PACKAGE_REPLACED"
    const val TIME_SET = "android.intent.action.TIME_SET"
    const val TIMEZONE_CHANGED = "android.intent.action.TIMEZONE_CHANGED"
    const val EXACT_ALARM_PERMISSION_CHANGED = "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED"

    private val all = setOf(BOOT_COMPLETED, MY_PACKAGE_REPLACED, TIME_SET, TIMEZONE_CHANGED, EXACT_ALARM_PERMISSION_CHANGED)

    fun contains(action: String?): Boolean = action in all
}
