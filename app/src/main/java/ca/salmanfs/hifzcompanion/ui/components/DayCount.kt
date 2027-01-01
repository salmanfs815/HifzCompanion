package ca.salmanfs.hifzcompanion.ui.components

/** "1 day", "2 days". */
fun dayCount(days: Int): String = if (days == 1) "1 day" else "$days days"

/** "1 page", "2 pages". */
fun pageCount(pages: Int): String = if (pages == 1) "1 page" else "$pages pages"
