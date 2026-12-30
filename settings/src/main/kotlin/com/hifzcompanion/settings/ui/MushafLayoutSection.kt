package com.hifzcompanion.settings.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink
import androidx.compose.ui.unit.dp
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.models.UserSettings
import com.hifzcompanion.core.domain.models.pageLayout
import com.hifzcompanion.core.domain.quran.PageLayouts
import com.hifzcompanion.core.domain.usecase.LayoutSwitchPreview
import com.hifzcompanion.core.ui.ChoiceSetting
import com.hifzcompanion.core.ui.PageNumbering

/** The mushaf whose pages the app follows. Choosing another asks first when there is progress to convert. */
@Composable
fun MushafLayoutSection(
    settings: UserSettings,
    onLayout: (MushafType) -> Unit,
    onFirstPageNumber: (Int) -> Unit,
    onOpenSamples: () -> Unit
) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text("The mushaf you recite from. Pages and page numbers in the app follow it.", style = MaterialTheme.typography.bodySmall)
        ChoiceSetting(
            label = "Mushaf layout",
            selected = settings.mushafType.supportedType,
            options = MushafType.supported,
            optionLabel = { it.label },
            onSelect = { if (it != settings.mushafType.supportedType) onLayout(it) }
        )
        TextButton(onClick = onOpenSamples) { Text("Compare sample pages") }
        PageNumbering(settings.mushafType, settings.pageLayout, onFirstPageNumber)
        PageDataCredit()
    }
}

/** The credit the licence of the page data asks for (docs/CREDITS.md). */
@Composable
private fun PageDataCredit() {
    val style = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            append("IndoPak pages are adapted from the ")
            withLink(LinkAnnotation.Url("https://qul.tarteel.ai", style)) { append("Quranic Universal Library (QUL)") }
            append(" by Tarteel, and their juz from ")
            withLink(LinkAnnotation.Url("https://github.com/owaismai/open-13-line-mushaf", style)) { append("Open 13-line Mushaf") }
            append(" by Mikroserv, which also has the lines of the 13-line sample page. Both are licensed under ")
            withLink(LinkAnnotation.Url("https://creativecommons.org/licenses/by/4.0/", style)) { append("CC BY 4.0") }
            append(".")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}

/** Says what switching does to the pages already memorized, before it happens. */
@Composable
fun LayoutSwitchDialog(preview: LayoutSwitchPreview, from: MushafType, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Switch to ${preview.layout.label}?") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                switchNotes(preview, from).forEach { Text(it) }
            }
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Switch") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

private fun switchNotes(preview: LayoutSwitchPreview, from: MushafType): List<String> {
    val layout = PageLayouts.of(preview.layout, preview.firstPageNumber.takeIf { it > 0 } ?: preview.layout.usualFirstPageNumber)
    val converted = preview.converted
    fun count(pages: Int) = if (pages == 1) "1 page" else "$pages pages"
    fun named(pages: List<Int>): String {
        val numbers = pages.take(MAX_NAMED).map { layout.numberOf(it).toString() }
        val more = pages.size - numbers.size
        val all = if (more > 0) numbers + "$more more" else numbers
        return if (all.size == 1) "Page ${all.single()}" else "Pages ${all.dropLast(1).joinToString(", ")} and ${all.last()}"
    }
    return buildList {
        add(
            "You have ${count(preview.memorizedPages)} memorized. In this layout that is ${count(converted.pages.size)}, " +
                "each with the schedule and past ratings of the ayahs on it."
        )
        if (converted.partlyNew.isNotEmpty()) {
            val one = converted.partlyNew.size == 1
            add(
                "${named(converted.partlyNew)} ${if (one) "counts" else "count"} as memorized, but ${if (one) "has" else "have"} " +
                    "some ayahs you haven't marked. You can change that in Current memorization."
            )
        }
        if (converted.leftOut.isNotEmpty()) {
            val one = converted.leftOut.size == 1
            add(
                "${named(converted.leftOut)} ${if (one) "isn't" else "aren't"} counted: you've memorized some of ${if (one) "it" else "them"}, " +
                    "but most of it is new."
            )
        }
        add("Your ${from.label} pages are kept. If you switch back, they return, with the reviews you do until then.")
    }
}

private const val MAX_NAMED = 5
