package ca.salmanfs.hifzcompanion.ui.components

/** "1 day", "2 days"; with [capitalized], "1 Day", "2 Days". */
fun dayCount(days: Int, capitalized: Boolean = false): String {
    val unit = if (days == 1) "day" else "days"
    return "$days ${if (capitalized) unit.replaceFirstChar(Char::uppercase) else unit}"
}
