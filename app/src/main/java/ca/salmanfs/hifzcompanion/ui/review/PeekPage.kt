package ca.salmanfs.hifzcompanion.ui.review

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.hifzcompanion.core.ui.LocalPageLayout
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** The page being peeked at, if any. It names the page, so that a press can't go on to show the next one. */
@Stable
internal class PeekState {
    /** The page whose button has a finger on it. */
    var held by mutableStateOf<Int?>(null)

    /** The page opened with a tap that can't be held: from TalkBack, Switch Access or a keyboard. */
    var pinned by mutableStateOf<Int?>(null)

    fun shows(page: Int) = held == page || pinned == page

    // Where the screen and the button start, in pixels from the top of the window.
    var screenTop by mutableFloatStateOf(0f)
    var buttonTop by mutableFloatStateOf(0f)

    /** The space over the button, where the finger on it doesn't cover the page. */
    val roomAbove: Dp @Composable get() = with(LocalDensity.current) { (buttonTop - screenTop).toDp() }
}

/** Shows [page] for as long as it is held. */
@Composable
internal fun PeekButton(page: Int, peek: PeekState, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shown = peek.shows(page)
    val pinned = peek.pinned == page
    Surface(
        color = if (shown) colors.secondaryContainer else Color.Transparent,
        contentColor = if (shown) colors.onSecondaryContainer else colors.primary,
        shape = CircleShape,
        border = BorderStroke(1.dp, colors.outline),
        modifier = modifier
            .fillMaxWidth()
            .onGloballyPositioned { peek.buttonTop = it.positionInRoot().y }
            .clip(CircleShape)
            // The hold below uses up every touch, so only taps from TalkBack, Switch Access and keyboards get here.
            .clickable(role = Role.Button, onClickLabel = if (pinned) "hide the page" else "show the page") {
                peek.pinned = if (pinned) null else page
            }
            .pointerInput(page) {
                awaitEachGesture {
                    awaitFirstDown().consume()
                    peek.held = page
                    try {
                        do {
                            val event = awaitPointerEvent()
                            // Used up here, so that a finger that moves doesn't scroll the screen and end the hold.
                            event.changes.forEach { it.consume() }
                        } while (event.changes.any { it.pressed })
                    } finally {
                        peek.held = null
                        peek.pinned = null
                    }
                }
            }
    ) {
        Box(Modifier.heightIn(min = 48.dp).padding(horizontal = 16.dp, vertical = 8.dp), contentAlignment = Alignment.Center) {
            Text(if (pinned) "Hide page" else "Hold to peek", style = MaterialTheme.typography.labelLarge)
        }
    }
}

/**
 * The text of [page] while [peek] shows it, with the lines of the mushaf [source] is of. It takes [roomAbove] the button
 * if it can be read at that size, and otherwise more ([PageLines.scaleFor]).
 */
@Composable
internal fun PeekedPage(page: Int, source: PageText, peek: PeekState, roomAbove: Dp, modifier: Modifier = Modifier) {
    val context = LocalContext.current.applicationContext
    // Loaded with the page and not when the button is pressed, so there is nothing to wait for.
    var loaded by remember(page, source) { mutableStateOf(emptyList<PageRow>()) }
    LaunchedEffect(page, source) { loaded = withContext(Dispatchers.IO) { source.load(context, page) } }
    // Pages are named by the numbers in the user's copy.
    val layout = LocalPageLayout.current
    val rows = remember(loaded, layout) {
        loaded.map { if (it is PageRow.PrintedPage) PageRow.PrintedPage(layout.numberOf(it.number)) else it }
    }
    if (!peek.shows(page) || rows.isEmpty()) return
    MushafPage(
        rows,
        roomAbove,
        source,
        modifier
            .semantics {
                text = AnnotatedString(PageText.spoken(rows), SpanStyle(localeList = LocaleList("ar")))
                liveRegion = LiveRegionMode.Polite
            }
            // A long page can cover the button, so the page itself can be tapped to hide it too.
            .clickable(enabled = peek.pinned == page, onClickLabel = "hide the page") { peek.pinned = null }
    )
}

@Composable
internal fun MushafPage(rows: List<PageRow>, roomAbove: Dp, source: PageText, modifier: Modifier = Modifier) {
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer(cacheSize = 0)
    val lines = remember(rows, density, source) { PageLines(rows, measurer, density, source) }
    Surface(
        modifier = modifier,
        color = MaterialTheme.colorScheme.surfaceContainerHigh,
        shape = RoundedCornerShape(bottomStart = 20.dp, bottomEnd = 20.dp),
        shadowElevation = 6.dp
    ) {
        BoxWithConstraints(
            Modifier.fillMaxWidth().padding(horizontal = 12.dp, vertical = MARGIN),
            contentAlignment = Alignment.TopCenter
        ) {
            val scale = with(density) {
                lines.scaleFor(minOf(maxWidth, 560.dp).toPx(), (roomAbove - MARGIN * 2).toPx(), maxHeight.toPx())
            }
            val text = MaterialTheme.colorScheme.onSurface
            val accent = MaterialTheme.colorScheme.primary
            val rule = MaterialTheme.colorScheme.outline
            Canvas(with(density) { Modifier.size((lines.width * scale).toDp(), (lines.height * scale).toDp()) }) {
                scale(scale, pivot = Offset.Zero) { with(lines) { draw(text, accent, rule) } }
            }
        }
    }
}

private val MARGIN = 8.dp
