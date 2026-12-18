package com.hifzcompanion.core.ui

import androidx.compose.material3.LocalTextStyle
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.isSpecified

/** What [FitText] does when the text doesn't fit even at its smallest size. */
enum class WhenTooLong {
    /** One line, cut short with "…". */
    Ellipsis,

    /** Not drawn at all (screen readers still read it). For a title the screen can do without. */
    Hide
}

/**
 * Text that shrinks, down to [minScale] of its size, until it fits in [maxLines] lines without
 * breaking a word in two. For short labels and titles that would otherwise wrap mid-word
 * ("Dashbo / ard") with large text on a narrow phone. If it still doesn't fit, [whenTooLong]
 * decides; a word is never split across lines.
 */
@Composable
fun FitText(
    text: String,
    modifier: Modifier = Modifier,
    style: TextStyle = LocalTextStyle.current,
    color: Color = Color.Unspecified,
    fontWeight: FontWeight? = null,
    textAlign: TextAlign? = null,
    maxLines: Int = 1,
    minScale: Float = 0.5f,
    whenTooLong: WhenTooLong = WhenTooLong.Ellipsis
) {
    val base = style.fontSize.takeIf { it.isSpecified } ?: LocalTextStyle.current.fontSize
    var scale by remember(text, style) { mutableFloatStateOf(1f) }
    var ready by remember(text, style) { mutableStateOf(false) }
    var tooLong by remember(text, style) { mutableStateOf(false) }
    val ellipsis = tooLong && whenTooLong == WhenTooLong.Ellipsis
    Text(
        text = text,
        modifier = modifier.drawWithContent {
            if (ready && !(tooLong && whenTooLong == WhenTooLong.Hide)) drawContent()
        },
        color = color,
        fontWeight = fontWeight,
        textAlign = textAlign,
        maxLines = if (ellipsis) 1 else maxLines,
        softWrap = !ellipsis,
        overflow = if (ellipsis) TextOverflow.Ellipsis else TextOverflow.Clip,
        style = style.copy(
            fontSize = base * scale,
            lineHeight = if (style.lineHeight.isSpecified) style.lineHeight * scale else style.lineHeight
        ),
        onTextLayout = { layout ->
            if (tooLong) return@Text
            when {
                !layout.hasVisualOverflow && !layout.breaksWord(text) -> ready = true
                scale > minScale -> scale = (scale * 0.9f).coerceAtLeast(minScale)
                else -> {
                    tooLong = true
                    ready = true
                }
            }
        }
    )
}

/** Whether a line ends between two letters or digits, i.e. a word was split across lines. */
private fun TextLayoutResult.breaksWord(text: String): Boolean =
    (0 until lineCount - 1).any { line ->
        val end = getLineEnd(line)
        end in 1 until text.length && text[end - 1].isLetterOrDigit() && text[end].isLetterOrDigit()
    }
