package com.hifzcompanion.core.data.entities

import com.hifzcompanion.core.domain.models.MushafType

/**
 * How the pages of each layout share the database's `pageId` column. Every layout has a block of ids
 * of its own, so one layout's records can't be read as another's, and all of them are kept, and
 * backed up, side by side. Madinah pages keep the ids they have always had, 1 to 604.
 */
enum class StoredPages(private val offset: Int) {
    MADINAH(0), INDOPAK_15(10_000), INDOPAK_13(20_000);

    val first: Int get() = offset
    val last: Int get() = offset + BLOCK - 1

    /** The id in the database of [page] of this layout. */
    fun id(page: Int): Int = offset + page

    /** The page of this layout with [id]. */
    fun page(id: Int): Int = id - offset

    companion object {
        private const val BLOCK = 10_000

        fun of(layout: MushafType): StoredPages = when (layout.supportedType) {
            MushafType.INDOPAK_15 -> INDOPAK_15
            MushafType.INDOPAK_13 -> INDOPAK_13
            else -> MADINAH
        }

        /** Whether app versions from before there were other layouts can read this id. */
        fun isMadinah(id: Int): Boolean = id <= MADINAH.last
    }
}
