package com.hifzcompanion.core.ui

import android.graphics.BitmapFactory
import androidx.activity.compose.BackHandler
import androidx.annotation.DrawableRes
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.ZoomIn
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.PageLayouts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * The first page of juz 30 in this layout, written by tools/mushaf_samples.py. The same passage in
 * each, so only the script and the lines differ.
 */
@get:DrawableRes
private val MushafType.samplePage: Int
    get() = when (supportedType) {
        MushafType.INDOPAK_15 -> R.drawable.mushaf_sample_indopak_15
        MushafType.INDOPAK_13 -> R.drawable.mushaf_sample_indopak_13
        else -> R.drawable.mushaf_sample_madinah
    }

/** Width to height of the sample pages. */
private const val SAMPLE_RATIO = 1080f / 1640f

/** A sample page on its paper color. [reduction] 2 loads it at half its size, for a small one. */
@Composable
private fun SamplePage(layout: MushafType, contentDescription: String?, modifier: Modifier = Modifier, reduction: Int = 1) {
    val resources = LocalContext.current.resources
    var page by remember(layout) { mutableStateOf<ImageBitmap?>(null) }
    LaunchedEffect(layout) {
        page = withContext(Dispatchers.IO) {
            val options = BitmapFactory.Options().apply {
                inSampleSize = reduction
                inScaled = false
            }
            BitmapFactory.decodeResource(resources, layout.samplePage, options)?.asImageBitmap()
        }
    }
    Box(modifier.semantics { if (contentDescription != null) this.contentDescription = contentDescription }) {
        page?.let {
            // A white page glares on a dark screen.
            val dark = MaterialTheme.colorScheme.surface.luminance() < 0.5f
            Image(
                it, contentDescription = null, Modifier.fillMaxSize(), Alignment.TopCenter, ContentScale.Fit,
                colorFilter = if (dark) ColorFilter.tint(DIMMED, BlendMode.Modulate) else null
            )
        }
    }
}

private val DIMMED = Color(0xFFDADADA)

@Composable
internal fun SampleThumbnail(layout: MushafType, isSelected: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val shape = RoundedCornerShape(6.dp)
    Box(
        modifier
            .fillMaxWidth()
            .aspectRatio(SAMPLE_RATIO)
            .clip(shape)
            .clickable(role = Role.Button, onClickLabel = "see it large", onClick = onClick)
            .border(if (isSelected) BorderStroke(3.dp, colors.primary) else BorderStroke(1.dp, colors.outlineVariant), shape)
    ) {
        SamplePage(layout, "Sample page, ${layout.label}", Modifier.fillMaxSize().padding(if (isSelected) 3.dp else 1.dp), reduction = 2)
        Surface(Modifier.align(Alignment.BottomEnd).padding(6.dp), shape = CircleShape, color = colors.primary) {
            Icon(Icons.Default.ZoomIn, contentDescription = null, Modifier.padding(4.dp).size(16.dp))
        }
    }
}

/**
 * The sample pages, large, to compare with the user's own copy: tabs or a swipe go from one layout to
 * the next, starting at [first].
 *
 * IndoPak copies of the same print are numbered in two ways. Naming one number would tell people with the
 * other that the layout isn't theirs, so it asks which number is on the page. [onChoose] gets the layout
 * together with the number on Al-Fatihah's page that follows from the answer.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun SamplePagesScreen(
    first: MushafType,
    selected: MushafType,
    firstPageNumber: Int,
    onChoose: (MushafType, Int) -> Unit,
    onClose: () -> Unit
) {
    BackHandler(onBack = onClose)
    val layouts = MushafType.supported
    val pager = rememberPagerState(initialPage = layouts.indexOf(first.supportedType)) { layouts.size }
    val scope = rememberCoroutineScope()
    Scaffold(topBar = {
        TopAppBar(
            title = { FitText("Does your page look like this?", maxLines = 2) },
            navigationIcon = { IconButton(onClick = onClose) { Icon(Icons.Default.Close, "Close") } }
        )
    }) { padding ->
        Column(Modifier.fillMaxSize().padding(padding), horizontalAlignment = Alignment.CenterHorizontally) {
            PrimaryTabRow(selectedTabIndex = pager.currentPage) {
                layouts.forEachIndexed { index, layout ->
                    Tab(selected = pager.currentPage == index, onClick = { scope.launch { pager.animateScrollToPage(index) } }) {
                        LayoutName(layout, Modifier.padding(horizontal = 4.dp, vertical = 8.dp))
                    }
                }
            }
            BoxWithConstraints(Modifier.weight(1f).widthIn(max = 560.dp)) {
                // The question stays in view under the page where there's room for both. Otherwise the page
                // keeps a size that can be read, and the question comes after it.
                val questionHeight = 96.dp + 112.dp * LocalDensity.current.fontScale
                val roomy = maxHeight - questionHeight >= 340.dp
                Column(if (roomy) Modifier.fillMaxSize() else Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    HorizontalPager(pager, if (roomy) Modifier.weight(1f) else Modifier) { index ->
                        val layout = layouts[index]
                        SamplePage(
                            layout, "The first page of juz 30, ${layout.label}",
                            Modifier
                                .padding(horizontal = 12.dp, vertical = 10.dp)
                                .then(if (roomy) Modifier.fillMaxSize() else Modifier.fillMaxWidth().aspectRatio(SAMPLE_RATIO))
                        )
                    }
                    val shown = layouts[pager.currentPage]
                    SampleQuestion(
                        shown,
                        chosenNumber = firstPageNumber.takeIf { shown == selected.supportedType },
                        onChoose = { onChoose(shown, it) },
                        Modifier.padding(start = 16.dp, end = 16.dp, bottom = 16.dp)
                    )
                }
            }
        }
    }
}

/** [chosenNumber]: the number on Al-Fatihah's page when [layout] is the one in use. */
@Composable
private fun SampleQuestion(layout: MushafType, chosenNumber: Int?, onChoose: (Int) -> Unit, modifier: Modifier = Modifier) {
    fun juz30(firstPageNumber: Int) = PageLayouts.of(layout, firstPageNumber).juz30Number
    val asksNumber = layout.usualFirstPageNumber != 1
    // Two lines each, so that the page above keeps its size from one layout to the next.
    Column(modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (asksNumber) "If it does, find this page in your copy. It's where juz 30 starts. What number is on it?"
            else "If it does, juz 30 starts on page ${juz30(1)} in your copy, and this is that page.",
            style = MaterialTheme.typography.bodyMedium,
            minLines = 2
        )
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            if (asksNumber) {
                listOf(1, layout.usualFirstPageNumber).forEach { number ->
                    AnswerButton("Page ${juz30(number)}", chosenNumber == number, Modifier.weight(1f)) { onChoose(number) }
                }
            } else {
                AnswerButton(
                    if (chosenNumber != null) "Keep this mushaf" else "Use this mushaf",
                    isChosen = true, Modifier.weight(1f)
                ) { onChoose(1) }
            }
        }
        Text(
            if (asksNumber) "If it's neither number, your copy is a different print. Compare the other samples."
            else "Borders and ornaments differ between copies.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            minLines = 2
        )
    }
}

@Composable
private fun AnswerButton(label: String, isChosen: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Button(
        onClick = onClick,
        modifier = modifier,
        colors = if (isChosen) ButtonDefaults.buttonColors() else ButtonDefaults.filledTonalButtonColors()
    ) { Text(label) }
}
