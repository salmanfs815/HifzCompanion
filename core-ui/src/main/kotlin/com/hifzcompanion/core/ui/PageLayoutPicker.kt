package com.hifzcompanion.core.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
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

/** The layouts as a list to choose from, at setup. */
@Composable
fun PageLayoutPicker(selected: MushafType, onSelect: (MushafType) -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.selectableGroup(), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        MushafType.supported.forEach { layout ->
            val isSelected = layout == selected.supportedType
            Row(
                Modifier
                    .fillMaxWidth()
                    .selectable(selected = isSelected, role = Role.RadioButton) { onSelect(layout) }
                    .padding(vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically
            ) {
                // The row handles taps and accessibility, so the button itself is display-only.
                RadioButton(selected = isSelected, onClick = null, modifier = Modifier.padding(horizontal = 12.dp))
                Column(Modifier.weight(1f)) {
                    Text(layout.label, style = MaterialTheme.typography.bodyLarge)
                    Text(
                        layout.description,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
        }
    }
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
            "To check it's your print: juz 30 starts on page ${layout.numberOf(layout.pagesForJuz(30).first())}.",
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}
