package com.hifzcompanion.core.domain.quran

import com.hifzcompanion.core.domain.models.MushafType
import java.util.concurrent.ConcurrentHashMap

/** The page layouts the app knows. Each is read the first time it is used. */
object PageLayouts {
    private val madinahContent by lazy {
        PageContent(MadinahPages.starts, MadinahPages.SHARED_LINES, MadinahPages.juzStarts, linesPerPage = 15)
    }

    private val indoPak15Content by lazy {
        PageContent(IndoPakPages.FIFTEEN_LINES_STARTS, IndoPakPages.FIFTEEN_LINES_SHARED_LINES, INDOPAK_15_JUZ, linesPerPage = 15)
    }

    private val indoPak13Content by lazy {
        PageContent(IndoPakPages.THIRTEEN_LINES_STARTS, IndoPakPages.THIRTEEN_LINES_SHARED_LINES, INDOPAK_13_JUZ, linesPerPage = 13)
    }

    private val layouts = ConcurrentHashMap<Pair<MushafType, Int>, PageLayout>()

    /** The 604-page Madinah mushaf. */
    val madinah: PageLayout get() = of(MushafType.MADINAH)

    /**
     * The pages of [type]. [firstPageNumber] is the number printed on Al-Fatihah's page, for a copy
     * numbered differently from most.
     */
    fun of(type: MushafType, firstPageNumber: Int = type.usualFirstPageNumber): PageLayout {
        val supported = type.supportedType
        return layouts.getOrPut(supported to firstPageNumber) {
            PageLayout(
                when (supported) {
                    MushafType.INDOPAK_15 -> indoPak15Content
                    MushafType.INDOPAK_13 -> indoPak13Content
                    else -> madinahContent
                },
                firstPageNumber
            )
        }
    }

    // IndoPak prints divide seven of the juz a few ayahs away from Madinah prints, and every juz
    // starts at the top of a page. The ayahs are in PageLayoutsTest; from Open 13-line Mushaf by
    // Mikroserv (CC BY 4.0), which read them from the print.
    private val INDOPAK_15_JUZ = intArrayOf(
        1, 22, 42, 62, 82, 102, 122, 142, 162, 182, 202, 222, 242, 262, 282,
        302, 322, 342, 362, 382, 402, 422, 442, 462, 482, 502, 522, 542, 562, 586
    )
    private val INDOPAK_13_JUZ = intArrayOf(
        1, 28, 56, 84, 112, 140, 168, 196, 224, 252, 280, 308, 336, 364, 392,
        420, 448, 476, 504, 532, 558, 586, 612, 640, 666, 696, 726, 756, 786, 818
    )
}
