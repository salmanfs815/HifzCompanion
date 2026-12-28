package com.hifzcompanion.core.domain.quran

/**
 * The pages meant by the numbers typed as first and last page. One number alone means that page.
 * When the numbers don't name any pages, [pages] is empty and [problem] says why.
 */
data class TypedPages(val pages: List<Int>, val problem: Problem? = null) {
    enum class Problem { NOT_A_PAGE, LAST_BEFORE_FIRST }

    companion object {
        private val ALL_PAGES = 1..604

        fun of(first: String, last: String): TypedPages {
            val typed = listOf(first, last).filter { it.isNotBlank() }
            // A number too long for an Int isn't a page either.
            val numbers = typed.mapNotNull { it.toIntOrNull() }.filter { it in ALL_PAGES }
            return when {
                numbers.size < typed.size -> TypedPages(emptyList(), Problem.NOT_A_PAGE)
                numbers.isEmpty() -> TypedPages(emptyList())
                // Not swapped: on the way to typing 584 to 586, the last page reads 5, which would mean 580 pages.
                numbers.last() < numbers.first() -> TypedPages(emptyList(), Problem.LAST_BEFORE_FIRST)
                else -> TypedPages((numbers.first()..numbers.last()).toList())
            }
        }
    }
}
