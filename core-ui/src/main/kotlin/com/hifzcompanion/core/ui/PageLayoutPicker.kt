package com.hifzcompanion.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.text
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.hifzcompanion.core.domain.models.MushafType
import com.hifzcompanion.core.domain.quran.PageLayout
import com.hifzcompanion.core.domain.quran.PageLayouts

/** Which print each layout follows, so people can tell which one is theirs. */
private val MushafType.description: String
    get() {
        val pages = PageLayouts.of(this).pageCount
        return when (supportedType) {
            MushafType.INDOPAK_15 -> "$pages pages, as printed by Qudratullah. Every page ends with a complete ayah."
            MushafType.INDOPAK_13 -> "$pages pages, as printed by Taj Company."
            else -> "$pages pages, as printed by the King Fahd Complex. Every page ends with a complete ayah."
        }
    }

/**
 * The layouts side by side, each with a sample page, to choose from at setup. Tapping a page opens it large
 * ([onOpenSample], see [SamplePagesScreen]); tapping the name under it chooses it.
 */
@Composable
fun PageLayoutPicker(
    selected: MushafType,
    onSelect: (MushafType) -> Unit,
    onOpenSample: (MushafType) -> Unit,
    modifier: Modifier = Modifier
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Row(
            // On a tablet the pages don't grow with the screen.
            Modifier.widthIn(max = 520.dp).fillMaxWidth().selectableGroup(),
            horizontalArrangement = Arrangement.spacedBy(10.dp)
        ) {
            MushafType.supported.forEach { layout ->
                val isSelected = layout == selected.supportedType
                Column(Modifier.weight(1f)) {
                    SampleThumbnail(layout, isSelected, onClick = { onOpenSample(layout) })
                    Column(
                        Modifier
                            .fillMaxWidth()
                            .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(layout) }
                            .padding(vertical = 10.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(6.dp)
                    ) {
                        // The column handles taps and accessibility, so the button itself is display-only.
                        RadioButton(selected = isSelected, onClick = null)
                        LayoutName(layout)
                    }
                }
            }
        }
        Text(
            selected.description,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** "IndoPak" over "15 lines", for narrow places. Read out as the one label it is. */
@Composable
internal fun LayoutName(layout: MushafType, modifier: Modifier = Modifier) {
    FitText(
        layout.label.replace(", ", "\n"),
        modifier.clearAndSetSemantics { text = AnnotatedString(layout.label) },
        style = MaterialTheme.typography.labelLarge,
        textAlign = TextAlign.Center,
        maxLines = 2
    )
}

/**
 * How the pages of [layout] are numbered, with a page to compare against the user's own copy. Only
 * IndoPak copies are numbered in two ways: most count the title page, so Al-Fatihah is on page 2.
 */
@Composable
fun PageNumbering(type: MushafType, layout: PageLayout, onFirstPageNumber: (Int) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier) {
        if (type.usualFirstPageNumber != 1) {
            ChoiceSetting(
                label = "Al-Fatihah is on",
                selected = layout.firstPageNumber,
                options = listOf(type.usualFirstPageNumber, 1),
                optionLabel = { if (it == 1) "Page 1" else "Page $it, as in most printed copies" },
                onSelect = onFirstPageNumber
            )
        }
        Text(
            "To check it's your print: juz 30 starts on page ${layout.juz30Number}.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/** The number printed on the page where juz 30 starts, which is also the page the samples show. */
internal val PageLayout.juz30Number: Int get() = numberOf(pagesForJuz(30).first())
