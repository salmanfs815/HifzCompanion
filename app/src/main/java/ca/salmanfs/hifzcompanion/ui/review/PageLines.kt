package ca.salmanfs.hifzcompanion.ui.review

import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.style.TextDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Density

/**
 * A page's rows, measured once at [EM] pixels and drawn at any size by scaling. Each word is placed by
 * itself, because a line has to be exactly as wide as the page and Compose can't stretch a single line.
 */
internal class PageLines(rows: List<PageRow>, measurer: TextMeasurer, density: Density, source: PageText) {
    private class Row(val kind: PageRow, val words: List<TextLayoutResult>, val height: Float) {
        val wordsWidth = words.sumOf { it.size.width }.toFloat()
        val centered = kind !is PageRow.Line || kind.centered

        /** The width it needs, with spaces as wide as they stay in a centered row or as narrow as they get in others. */
        val narrowest = wordsWidth + (if (centered) CENTERED_SPACE else NARROWEST_SPACE) * EM * (words.size - 1)
    }

    private val rows: List<Row> = run {
        val size = with(density) { EM.toSp() }
        val quran = TextStyle(fontFamily = FontFamily(Font(source.font)), fontSize = size, textDirection = TextDirection.Rtl)
        fun measure(text: String, style: TextStyle) =
            measurer.measure(text, style, overflow = TextOverflow.Visible, softWrap = false, maxLines = 1)
        rows.map { row ->
            when (row) {
                is PageRow.SurahTitle -> Row(row, row.words.map { measure(it, quran) }, TITLE_HEIGHT * EM)
                is PageRow.Line -> Row(row, row.words.map { measure(source.drawn(it), quran) }, LINE_HEIGHT * EM)
                is PageRow.PrintedPage ->
                    Row(row, listOf(measure("Page ${row.number}", TextStyle(fontSize = size * 0.5f))), DIVIDER_HEIGHT * EM)
            }
        }
    }

    /** As wide as the longest line needs. Pages 1 and 2 have only short lines, which would come out too large. */
    val width: Float = maxOf(this.rows.maxOf { it.narrowest }, NARROWEST_PAGE * EM)
    val widthInEms: Float get() = width / EM
    val height: Float = this.rows.sumOf { it.height.toDouble() }.toFloat()

    /**
     * How much to scale the page to fill [maxWidth]. It shrinks to fit [roomAbove], the space over the finger, but
     * not so far that it is hard to read: then its last lines run on behind the finger, down to [maxHeight].
     */
    fun scaleFor(maxWidth: Float, roomAbove: Float, maxHeight: Float): Float {
        val full = maxWidth / width
        val fit = maxOf(roomAbove / height, minOf(full * SMALLEST, maxHeight / height))
        return minOf(full, fit)
    }

    fun DrawScope.draw(text: Color, accent: Color, rule: Color) {
        var top = 0f
        for (row in rows) {
            when (row.kind) {
                is PageRow.SurahTitle -> {
                    drawRoundRect(
                        rule, Offset(0f, top + 0.12f * EM), Size(this@PageLines.width, row.height - 0.24f * EM),
                        CornerRadius(0.3f * EM), Stroke(0.04f * EM)
                    )
                    drawWords(row, top + 0.62f * row.height, text, accent)
                }
                is PageRow.Line -> drawWords(row, top + BASELINE * EM, text, accent)
                is PageRow.PrintedPage -> {
                    val label = row.words.single()
                    val middle = top + row.height / 2
                    val side = (this@PageLines.width - label.size.width) / 2
                    val gap = 0.4f * EM
                    drawLine(rule, Offset(0f, middle), Offset(side - gap, middle), 0.04f * EM)
                    drawLine(rule, Offset(side + label.size.width + gap, middle), Offset(this@PageLines.width, middle), 0.04f * EM)
                    drawText(label, text, Offset(side, middle - label.size.height / 2f))
                }
            }
            top += row.height
        }
    }

    private fun DrawScope.drawWords(row: Row, baseline: Float, text: Color, accent: Color) {
        val pageWidth = this@PageLines.width
        val lineWidth = if (row.centered || row.words.size == 1) row.narrowest else pageWidth
        val space = if (row.words.size == 1) 0f else (lineWidth - row.wordsWidth) / (row.words.size - 1)
        var right = (pageWidth + lineWidth) / 2
        val rowWords = (row.kind as? PageRow.Line)?.words
        for ((index, word) in row.words.withIndex()) {
            right -= word.size.width
            val color = if (rowWords?.get(index)?.startsWith(AYAH_END) == true) accent else text
            drawText(word, color, Offset(right, baseline - word.firstBaseline))
            right -= space
        }
    }

    private companion object {
        const val AYAH_END = '\u06DD'

        /** The font size words are measured at, in pixels: close to the size they are drawn at on most phones. */
        const val EM = 64f

        // Heights and widths below are in ems, so they grow and shrink with the text.
        /** Marks above and below neighbouring lines need up to 1.7 em on 98% of every mushaf's lines, and 1.98 on a few. */
        const val LINE_HEIGHT = 1.7f
        const val BASELINE = 1.12f
        const val TITLE_HEIGHT = 1.8f
        const val DIVIDER_HEIGHT = 0.9f
        const val NARROWEST_SPACE = 0.16f
        const val CENTERED_SPACE = 0.26f
        const val NARROWEST_PAGE = 14f

        /** The smallest a page gets to stay clear of the finger, compared with its full size. */
        const val SMALLEST = 0.75f
    }
}
