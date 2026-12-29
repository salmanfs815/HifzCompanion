package com.hifzcompanion.core.ui

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.domain.quran.SurahInfo
import com.hifzcompanion.core.domain.quran.SurahPageRule
import com.hifzcompanion.core.domain.quran.TypedPages

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun MemorizationSelector(
    selectedPages: List<Int>,
    onSelectionChange: (List<Int>) -> Unit,
    modifier: Modifier = Modifier,
    surahRule: SurahPageRule = SurahPageRule.ALL_TOUCHED_PAGES,
    // Select all and Clear all on the Surahs and Juz tabs. Off where the selection is a review
    // to log rather than what has been memorized.
    showSelectAll: Boolean = true,
    // Page numbers become the selection as they are typed, with no button to tap. Only for logging
    // a review: where the selection is what has been memorized, a half-typed number would replace it.
    applyTypedPages: Boolean = false
) {
    val layout = LocalPageLayout.current
    var tab by rememberSaveable { mutableIntStateOf(0) }
    // Surahs ticked that don't yet cover most of any page (e.g. Al-Ikhlas alone on page 604).
    var pendingSurahs by rememberSaveable { mutableStateOf(listOf<Int>()) }
    // Surahs left unticked although their pages are selected because a neighbour on a
    // shared page is memorized (e.g. An-Nas ticked, Al-Falaq not). Only valid for the
    // selection the Surahs tab last produced; edits from other tabs reset it.
    var excludedSurahs by rememberSaveable { mutableStateOf(listOf<Int>()) }
    var excludedFor by rememberSaveable { mutableStateOf(listOf<Int>()) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(
            if (selectedPages.size == 1) "1 page selected" else "${selectedPages.size} pages selected",
            style = MaterialTheme.typography.bodyMedium
        )
        PrimaryTabRow(selectedTabIndex = tab) {
            listOf("Pages", "Surahs", "Juz").forEachIndexed { index, title ->
                Tab(selected = tab == index, onClick = { tab = index }, text = { FitText(title) })
            }
        }
        if (showSelectAll && tab != 0) {
            SelectAllRow(
                allSelected = selectedPages.size == layout.pageCount,
                noneSelected = selectedPages.isEmpty(),
                onSelectAll = {
                    pendingSurahs = emptyList()
                    excludedSurahs = emptyList()
                    excludedFor = emptyList()
                    onSelectionChange(layout.pages.toList())
                },
                onClearAll = {
                    pendingSurahs = emptyList()
                    excludedSurahs = emptyList()
                    excludedFor = emptyList()
                    onSelectionChange(emptyList())
                }
            )
        }
        when (tab) {
            0 -> PageSelection(selectedPages, onSelectionChange, applyTypedPages, Modifier.weight(1f))
            1 -> SurahSelection(
                selected = selectedPages,
                onChange = onSelectionChange,
                rule = surahRule,
                pending = pendingSurahs.toSet(),
                onPendingChange = { pendingSurahs = it.sorted() },
                excluded = if (excludedFor == selectedPages) excludedSurahs.toSet() else emptySet(),
                onExcludedChange = { surahs, pages ->
                    excludedSurahs = surahs.sorted()
                    excludedFor = pages
                },
                modifier = Modifier.weight(1f)
            )
            else -> JuzSelection(selectedPages, onSelectionChange, Modifier.weight(1f))
        }
    }
}

/** Selects or clears every page in one tap. The whole selection, from any tab, is affected. */
@Composable
private fun SelectAllRow(allSelected: Boolean, noneSelected: Boolean, onSelectAll: () -> Unit, onClearAll: () -> Unit) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        OutlinedButton(onClick = onSelectAll, enabled = !allSelected, modifier = Modifier.weight(1f)) {
            FitText("Select all")
        }
        OutlinedButton(onClick = onClearAll, enabled = !noneSelected, modifier = Modifier.weight(1f)) {
            FitText("Clear all")
        }
    }
}

@Composable
private fun PageSelection(selected: List<Int>, onChange: (List<Int>) -> Unit, applyTyped: Boolean, modifier: Modifier) {
    var first by rememberSaveable { mutableStateOf("") }
    var last by rememberSaveable { mutableStateOf("") }
    var showIndividual by rememberSaveable { mutableStateOf(false) }
    val focusManager = LocalFocusManager.current
    val layout = LocalPageLayout.current
    val typed = TypedPages.of(first, last, layout)
    fun type(newFirst: String, newLast: String) {
        // Nothing changed, for example because the key typed wasn't a digit.
        if (newFirst == first && newLast == last) return
        first = newFirst
        last = newLast
        if (applyTyped) onChange(TypedPages.of(newFirst, newLast, layout).pages)
    }
    if (applyTyped) {
        // Android can close the app in the background and bring back the typed numbers without the selection.
        LaunchedEffect(Unit) {
            if ((first.isNotEmpty() || last.isNotEmpty()) && typed.pages != selected) onChange(typed.pages)
        }
    }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PageNumberField(first, { type(it, last) }, "First page", Modifier.weight(1f))
            PageNumberField(last, { type(first, it) }, "Last page", Modifier.weight(1f))
        }
        if (applyTyped) {
            Text(
                when (typed.problem) {
                    TypedPages.Problem.NOT_A_PAGE -> "Pages go from ${layout.pageNumbers.first} to ${layout.pageNumbers.last}."
                    TypedPages.Problem.LAST_BEFORE_FIRST -> "The last page comes before the first page."
                    null -> "For one page, just type its number. You can also use the Surahs and Juz tabs."
                },
                style = MaterialTheme.typography.bodySmall
            )
        } else {
            Button(
                onClick = {
                    val start = first.toIntOrNull()
                    val end = last.toIntOrNull()
                    if (start != null && end != null) {
                        val typedNumbers = minOf(start, end)..maxOf(start, end)
                        onChange(layout.pages.filter { layout.numberOf(it) in typedNumbers })
                    }
                    // Close the keyboard so the selected count above is visible again on small phones.
                    focusManager.clearFocus()
                },
                modifier = Modifier.fillMaxWidth()
            ) { Text("Use page range") }
        }
        TextButton(onClick = { showIndividual = !showIndividual }) {
            Text(if (showIndividual) "Hide individual pages" else "Edit individual pages")
        }
        if (showIndividual) {
            LazyVerticalGrid(GridCells.Adaptive(64.dp), Modifier.weight(1f)) {
                gridItems(layout.pages.toList()) { page ->
                    FilterChip(
                        selected = page in selected,
                        onClick = {
                            // The numbers above no longer describe the selection.
                            if (applyTyped) {
                                first = ""
                                last = ""
                            }
                            onChange(if (page in selected) selected - page else (selected + page).sorted())
                        },
                        label = { Text(layout.numberOf(page).toString()) }
                    )
                }
            }
        } else if (!applyTyped) {
            Text("Enter a page range, or use the Surahs and Juz tabs.", style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun SurahSelection(
    selected: List<Int>,
    onChange: (List<Int>) -> Unit,
    rule: SurahPageRule,
    pending: Set<Int>,
    onPendingChange: (Set<Int>) -> Unit,
    excluded: Set<Int>,
    onExcludedChange: (Set<Int>, List<Int>) -> Unit,
    modifier: Modifier
) {
    val layout = LocalPageLayout.current
    val ownPages = remember(rule, layout) {
        layout.surahs.associate { it.number to layout.pagesForSurahs(listOf(it.number), rule) }
    }
    val selectedSet = selected.toSet()
    // A surah that owns pages is ticked when all of them are selected. One that owns none
    // (it shares its page with neighbours) is ticked when its page is selected.
    fun coveredBy(pages: Set<Int>, surah: SurahInfo): Boolean =
        ownPages.getValue(surah.number).ifEmpty { surah.pageRange.toList() }.all { it in pages }
    fun coveredSurahs(pages: Set<Int>): Set<Int> =
        layout.surahs.filter { coveredBy(pages, it) }.map { it.number }.toSet()
    val checked = (coveredSurahs(selectedSet) - excluded) + pending

    fun toggle(surah: SurahInfo, enabled: Boolean) {
        val next = if (enabled) checked + surah.number else checked - surah.number
        val before = layout.pagesForSurahs(checked, rule).toSet()
        val after = layout.pagesForSurahs(next, rule).toSet()
        // Only touch pages whose status this toggle changed, so pages picked elsewhere stay.
        val pages = (selectedSet - (before - after)) + after
        val sortedPages = pages.sorted()
        val covered = coveredSurahs(pages)
        onChange(sortedPages)
        onPendingChange(next - covered)
        // A neighbour on a shared page stays selected, so remember which surahs the user
        // left unticked instead of showing every surah on that page as ticked.
        onExcludedChange(covered - next, sortedPages)
    }

    LazyColumn(modifier) {
        items(layout.surahs, key = { it.number }) { surah ->
            val own = ownPages.getValue(surah.number)
            CheckboxRow(checked = surah.number in checked, onCheckedChange = { toggle(surah, it) }) {
                Column(Modifier.weight(1f)) {
                    Text("${surah.number}. ${surah.name}")
                    Text(surahPagesLabel(surah, own, layout), style = MaterialTheme.typography.bodySmall)
                    if (surah.number in pending) {
                        Text(
                            "Not counted yet: tick the surahs sharing its page to log it",
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error
                        )
                    }
                }
            }
            HorizontalDivider()
        }
    }
}

private fun surahPagesLabel(surah: SurahInfo, ownPages: List<Int>, layout: PageLayout): String {
    if (ownPages.isEmpty()) {
        val page = surah.pageRange.first
        val neighbours = layout.referenceForPage(page).surahs.filter { it.number != surah.number }
        return "Shares page ${layout.numberOf(page)} with ${neighbours.joinToString { it.name }}"
    }
    return if (ownPages.size == 1) {
        "Page ${layout.numberOf(ownPages.first())}"
    } else {
        "Pages ${layout.numberOf(ownPages.first())}–${layout.numberOf(ownPages.last())}"
    }
}

@Composable
private fun JuzSelection(selected: List<Int>, onChange: (List<Int>) -> Unit, modifier: Modifier) {
    val layout = LocalPageLayout.current
    LazyColumn(modifier) {
        items((1..30).toList()) { juz ->
            val pages = layout.pagesForJuz(juz)
            val checked = pages.all { it in selected }
            CheckboxRow(
                checked = checked,
                onCheckedChange = { enabled ->
                    onChange(if (enabled) (selected + pages).distinct().sorted() else selected - pages.toSet())
                }
            ) {
                Column(Modifier.weight(1f)) {
                    Text("Juz $juz")
                    Text("Pages ${layout.numberOf(pages.first())}–${layout.numberOf(pages.last())}", style = MaterialTheme.typography.bodySmall)
                }
            }
            HorizontalDivider()
        }
    }
}

/** A list row that toggles its checkbox when tapped anywhere, as Material list items do. */
@Composable
private fun CheckboxRow(checked: Boolean, onCheckedChange: (Boolean) -> Unit, content: @Composable RowScope.() -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, role = Role.Checkbox, onValueChange = onCheckedChange)
            .padding(end = 16.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        // The row handles taps and accessibility, so the checkbox itself is display-only.
        Checkbox(checked = checked, onCheckedChange = null, modifier = Modifier.padding(12.dp))
        content()
    }
}

@Composable
private fun PageNumberField(value: String, onValueChange: (String) -> Unit, label: String, modifier: Modifier) {
    OutlinedTextField(
        value = value,
        onValueChange = { onValueChange(it.filter(Char::isDigit)) },
        label = { Text(label) },
        singleLine = true,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
        modifier = modifier
    )
}
