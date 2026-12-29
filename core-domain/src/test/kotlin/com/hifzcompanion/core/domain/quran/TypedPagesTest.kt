package com.hifzcompanion.core.domain.quran

import com.hifzcompanion.core.domain.quran.TypedPages.Problem
import org.junit.Assert.assertEquals
import org.junit.Test

class TypedPagesTest {
    private fun assertPages(expected: List<Int>, first: String, last: String) =
        assertEquals(TypedPages(expected), TypedPages.of(first, last, PageLayouts.madinah))

    private fun assertProblem(expected: Problem, first: String, last: String) =
        assertEquals(TypedPages(emptyList(), expected), TypedPages.of(first, last, PageLayouts.madinah))

    @Test fun `one number in either field is that page`() {
        assertPages(listOf(584), "584", "")
        assertPages(listOf(584), "", "584")
    }

    @Test fun `the same number twice is one page`() = assertPages(listOf(584), "584", "584")

    @Test fun `two numbers include both ends`() = assertPages(listOf(510, 511, 512), "510", "512")

    @Test fun `the first and last page of the mushaf are accepted`() = assertPages((1..604).toList(), "1", "604")

    @Test fun `nothing typed is no pages and no problem`() = assertPages(emptyList(), "", "")

    @Test fun `numbers that aren't pages select nothing, even beside one that is`() {
        assertProblem(Problem.NOT_A_PAGE, "0", "")
        assertProblem(Problem.NOT_A_PAGE, "605", "")
        assertProblem(Problem.NOT_A_PAGE, "600", "610")
        assertProblem(Problem.NOT_A_PAGE, "99999999999999", "")
    }

    @Test fun `a last page before the first, as when it is half typed, selects nothing`() {
        assertProblem(Problem.LAST_BEFORE_FIRST, "584", "5")
        assertProblem(Problem.LAST_BEFORE_FIRST, "584", "58")
    }
}
