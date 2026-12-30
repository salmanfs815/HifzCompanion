package ca.salmanfs.hifzcompanion.ui.review

import com.hifzcompanion.core.ui.FitText
import androidx.compose.animation.*
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import ca.salmanfs.hifzcompanion.ui.components.RatingQuestion
import ca.salmanfs.hifzcompanion.ui.components.RatingsExplanation
import ca.salmanfs.hifzcompanion.ui.components.SortOrderMenu
import com.hifzcompanion.scheduler.models.ReviewResult
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.ui.LocalPageLayout
import com.hifzcompanion.core.domain.usecase.WholeSurah

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ReviewSessionScreen(
    viewModel: ReviewSessionViewModel,
    onFinished: () -> Unit
) {
    val uiState by viewModel.uiState.collectAsStateWithLifecycle()
    val extraExplanationVisible by viewModel.extraExplanationVisible.collectAsStateWithLifecycle()

    val extraSession = uiState as? ReviewUiState.Session
    if (extraExplanationVisible && extraSession != null && extraSession.currentDaysAhead > 0) {
        ExtraPagesExplanation(
            daysAhead = extraSession.currentDaysAhead,
            dueDate = extraSession.currentPageProgress?.nextReviewDate,
            onDismiss = viewModel::dismissExtraExplanation
        )
    }

    Scaffold(
        topBar = {
            CenterAlignedTopAppBar(
                title = { FitText("Review Session", maxLines = 2) },
                navigationIcon = {
                    IconButton(onClick = onFinished) {
                        Icon(Icons.Rounded.Close, contentDescription = "Close")
                    }
                },
                actions = {
                    (uiState as? ReviewUiState.Session)?.takeUnless { it.isFinished }?.let { session ->
                        SortOrderMenu(selected = session.sortOrder, onSelect = viewModel::setSortOrder)
                    }
                }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier.padding(padding).fillMaxSize(),
            contentAlignment = Alignment.Center
        ) {
            when (val state = uiState) {
                is ReviewUiState.Loading -> {
                    CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                }
                is ReviewUiState.Session -> {
                    if (state.isFinished) {
                        SessionFinishedContent(onFinished)
                    } else {
                        state.currentPageProgress?.let { progress ->
                            ReviewContent(
                                pageId = progress.unitId,
                                current = state.currentIndex + 1,
                                total = state.tasks.size,
                                daysAhead = state.currentDaysAhead,
                                onRate = viewModel::submitRating,
                                onSkip = viewModel::skipCurrentPage,
                                onExtraLabel = viewModel::showExtraExplanation,
                                wholeSurah = state.wholeSurah,
                                wholeSurahChosen = state.wholeSurahChosen,
                                onChooseWholeSurah = viewModel::chooseWholeSurah,
                                saveFailed = state.saveFailed,
                                pageText = state.pageText
                            )
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun ReviewContent(
    pageId: Int,
    current: Int,
    total: Int,
    daysAhead: Long,
    onRate: (ReviewResult) -> Unit,
    onSkip: () -> Unit,
    onExtraLabel: () -> Unit = {},
    wholeSurah: WholeSurah? = null,
    wholeSurahChosen: Boolean = false,
    onChooseWholeSurah: (Boolean) -> Unit = {},
    saveFailed: Boolean = false,
    pageText: PageText? = null
) {
    val peek = remember { PeekState() }
    // Kept here, above the portrait and landscape layouts, so turning the phone doesn't close it.
    var explainRatings by rememberSaveable { mutableStateOf(false) }
    if (explainRatings) RatingsExplanation(onDismiss = { explainRatings = false })

    val rating: @Composable () -> Unit = {
        if (pageText != null) PeekButton(pageId, peek, Modifier.padding(vertical = 12.dp))
        if (wholeSurah != null) WholeSurahChoice(wholeSurah, wholeSurahChosen, onChooseWholeSurah)
        RatingButtons(onRate, onExplainRatings = { explainRatings = true }, saveFailed)
    }
    BoxWithConstraints(
        Modifier.fillMaxSize().onGloballyPositioned { peek.screenTop = it.positionInRoot().y },
        contentAlignment = Alignment.TopCenter
    ) {
        val sideways = maxWidth >= 600.dp && maxHeight < 560.dp
        if (sideways) {
            // A phone held sideways: too short to stack everything.
            Row(
                modifier = Modifier.fillMaxSize().padding(horizontal = 24.dp),
                horizontalArrangement = Arrangement.spacedBy(24.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { PageToReview(pageId, current, total, daysAhead, onSkip, onExtraLabel) }
                Column(
                    modifier = Modifier.weight(1f).verticalScroll(rememberScrollState()),
                    horizontalAlignment = Alignment.CenterHorizontally
                ) { rating() }
            }
        } else {
            Column(
                modifier = Modifier
                    .widthIn(max = 720.dp)
                    .verticalScroll(rememberScrollState())
                    .heightIn(min = maxHeight)
                    .fillMaxWidth()
                    .padding(24.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // On a short screen, a smaller number makes up for the peek button, so the ratings stay in view.
                val small = pageText != null && this@BoxWithConstraints.maxHeight < 616.dp
                PageToReview(pageId, current, total, daysAhead, onSkip, onExtraLabel, if (small) 64.sp else 120.sp)
                Spacer(modifier = Modifier.weight(1f))
                rating()
                Spacer(modifier = Modifier.height(32.dp))
            }
        }
        if (pageText != null) {
            // Over everything above the button, or beside it when the phone is held sideways.
            PeekedPage(
                page = pageId,
                source = pageText,
                peek = peek,
                roomAbove = if (sideways) maxHeight else peek.roomAbove,
                modifier = if (sideways) Modifier.align(Alignment.TopStart).fillMaxWidth(0.5f) else Modifier.widthIn(max = 720.dp)
            )
        }
    }
}

@Composable
private fun PageToReview(
    pageId: Int,
    current: Int,
    total: Int,
    daysAhead: Long,
    onSkip: () -> Unit,
    onExtraLabel: () -> Unit,
    numberSize: TextUnit = 120.sp
) {
    val layout = LocalPageLayout.current
    val reference = remember(pageId, layout) { layout.referenceForPage(pageId) }
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        Text(
            text = "Page",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.secondary
        )
        FitText(
            text = layout.numberOf(pageId).toString(),
            style = MaterialTheme.typography.displayLarge.copy(
                fontWeight = FontWeight.Black,
                fontSize = numberSize
            ),
            color = MaterialTheme.colorScheme.primary
        )
        Text("Juz ${reference.juz}", style = MaterialTheme.typography.titleMedium)
        Text(
            text = reference.ayahLabel.orEmpty(),
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )

        if (daysAhead > 0) {
            Surface(
                onClick = onExtraLabel,
                color = MaterialTheme.colorScheme.tertiaryContainer,
                contentColor = MaterialTheme.colorScheme.onTertiaryContainer,
                shape = CircleShape,
                modifier = Modifier.padding(top = 12.dp)
            ) {
                Text(
                    text = "Extra · due in $daysAhead ${if (daysAhead == 1L) "day" else "days"} ⓘ",
                    style = MaterialTheme.typography.labelMedium,
                    modifier = Modifier.padding(horizontal = 12.dp, vertical = 4.dp)
                )
            }
        }
        
        Spacer(modifier = Modifier.height(16.dp))
        
        LinearProgressIndicator(
            progress = { current.toFloat() / total },
            modifier = Modifier.width(200.dp)
        )
        Text(
            text = "$current / $total",
            style = MaterialTheme.typography.bodySmall,
            modifier = Modifier.padding(top = 8.dp)
        )

        TextButton(onClick = onSkip, enabled = current < total) {
            Icon(Icons.Rounded.SkipNext, contentDescription = null)
            Spacer(Modifier.width(6.dp))
            Text("Skip for now")
        }
    }
}

/** Offered on a page of a short surah: the next rating is for all its pages instead of this one. */
@Composable
private fun WholeSurahChoice(wholeSurah: WholeSurah, chosen: Boolean, onChoose: (Boolean) -> Unit) {
    Row(
        Modifier
            .padding(vertical = 12.dp)
            .clip(MaterialTheme.shapes.medium)
            .background(
                if (chosen) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surfaceContainer
            )
            .toggleable(value = chosen, role = Role.Checkbox, onValueChange = onChoose)
            .padding(end = 16.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The row handles taps and accessibility, so the checkbox itself is display-only.
        Checkbox(checked = chosen, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        Column(Modifier.weight(1f, fill = false)) {
            Text("Rate all of ${wholeSurah.surah.name}", style = MaterialTheme.typography.titleSmall)
            Text(wholeSurahPagesLabel(wholeSurah, LocalPageLayout.current), style = MaterialTheme.typography.bodySmall)
        }
    }
}

/** "Pages 577–578", and which pages of the surah keep a rating from earlier today. */
internal fun wholeSurahPagesLabel(wholeSurah: WholeSurah, layout: PageLayout): String {
    val pages = "Pages ${pageRanges(wholeSurah.pages.map(layout::numberOf))}"
    val reviewed = wholeSurah.reviewedToday
    if (reviewed.isEmpty()) return pages
    return "$pages. Already rated today: ${pageRanges(reviewed.map(layout::numberOf))}"
}

/** Sorted page numbers with runs shortened: 577–578, or 507–508, 510. */
private fun pageRanges(pages: List<Int>): String {
    val runs = mutableListOf<IntRange>()
    for (page in pages) {
        if (runs.lastOrNull()?.last == page - 1) runs[runs.lastIndex] = runs.last().first..page else runs += page..page
    }
    return runs.joinToString { if (it.first == it.last) "${it.first}" else "${it.first}–${it.last}" }
}

@Composable
private fun RatingButtons(onRate: (ReviewResult) -> Unit, onExplainRatings: () -> Unit, saveFailed: Boolean) {
    Column(horizontalAlignment = Alignment.CenterHorizontally) {
        if (saveFailed) {
            Text(
                "Couldn't save this rating. Tap it again to retry.",
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
                modifier = Modifier.padding(bottom = 8.dp)
            )
        }
        RatingQuestion("How was your recitation?", onExplainRatings)

        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RatingButton(
                label = "Failed",
                icon = Icons.Rounded.Error,
                color = Color(0xFFE57373),
                modifier = Modifier.weight(1f),
                onClick = { onRate(ReviewResult.FAILED) }
            )
            RatingButton(
                label = "Weak",
                icon = Icons.Rounded.Warning,
                color = Color(0xFFFFB74D),
                modifier = Modifier.weight(1f),
                onClick = { onRate(ReviewResult.WEAK) }
            )
        }
        
        Spacer(modifier = Modifier.height(12.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            RatingButton(
                label = "Good",
                icon = Icons.Rounded.Check,
                color = Color(0xFFFFF176),
                textColor = Color.Black,
                modifier = Modifier.weight(1f),
                onClick = { onRate(ReviewResult.GOOD) }
            )
            RatingButton(
                label = "Strong",
                icon = Icons.Rounded.CheckCircle,
                color = Color(0xFF81C784),
                modifier = Modifier.weight(1f),
                onClick = { onRate(ReviewResult.STRONG) }
            )
        }
    }
}

@Composable
fun RatingButton(
    label: String,
    icon: ImageVector,
    color: Color,
    modifier: Modifier = Modifier,
    textColor: Color = Color.White,
    onClick: () -> Unit
) {
    Button(
        onClick = onClick,
        modifier = modifier.height(80.dp),
        colors = ButtonDefaults.buttonColors(containerColor = color, contentColor = textColor),
        shape = MaterialTheme.shapes.large,
        // The default 24dp side padding leaves too little room when four buttons share a row.
        contentPadding = PaddingValues(horizontal = 4.dp, vertical = 8.dp)
    ) {
        Column(horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, contentDescription = null)
            Text(label, style = MaterialTheme.typography.labelLarge, maxLines = 1, softWrap = false)
        }
    }
}

@Composable
fun SessionFinishedContent(onFinished: () -> Unit) {
    Column(
        modifier = Modifier
            .widthIn(max = 720.dp)
            .fillMaxSize()
            .padding(24.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center
    ) {
        Icon(
            Icons.Rounded.Celebration,
            contentDescription = null,
            modifier = Modifier.size(100.dp),
            tint = MaterialTheme.colorScheme.primary
        )
        Spacer(modifier = Modifier.height(24.dp))
        Text(
            "Session Complete!",
            style = MaterialTheme.typography.headlineMedium,
            fontWeight = FontWeight.Bold
        )
        Text(
            "You've reviewed all your pages for today.",
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            modifier = Modifier.padding(horizontal = 32.dp)
        )
        Spacer(modifier = Modifier.height(32.dp))
        Button(onClick = onFinished) {
            Text("Back to Dashboard")
        }
    }
}

@Composable
private fun ExtraPagesExplanation(daysAhead: Long, dueDate: java.time.LocalDate?, onDismiss: () -> Unit) {
    val dateText = dueDate?.format(java.time.format.DateTimeFormatter.ofPattern("EEEE, MMMM d"))
    val whenDue = if (daysAhead == 1L) "tomorrow" else "in $daysAhead days" + (dateText?.let { ", on $it" } ?: "")
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        title = { Text("Extra pages") },
        text = {
            Text(
                "Nothing else is due today. Extra pages are reviewed ahead of time so you keep a daily " +
                    "routine. Skipping them never makes them overdue.\n\nThis page is next due $whenDue."
            )
        }
    )
}
