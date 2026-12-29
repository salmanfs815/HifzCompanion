package com.hifzcompanion.settings.ui

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.text.LinkAnnotation
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.TextLinkStyles
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withLink

/** Where the text of the pages comes from (docs/CREDITS.md). */
@Composable
internal fun PageTextCredit() {
    val style = TextLinkStyles(SpanStyle(color = MaterialTheme.colorScheme.primary, textDecoration = TextDecoration.Underline))
    Text(
        buildAnnotatedString {
            append("The Qur'an text and font shown by Hold to peek are by ")
            withLink(LinkAnnotation.Url("https://github.com/DigitalKhatt", style)) { append("DigitalKhatt") }
            append(", with the line breaks of the 1405H Madinah print from the ")
            withLink(LinkAnnotation.Url("https://qul.tarteel.ai", style)) { append("Quranic Universal Library (QUL)") }
            append(" by Tarteel. The text was checked against ")
            withLink(LinkAnnotation.Url("https://tanzil.net", style)) { append("Tanzil") }
            append(".")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
