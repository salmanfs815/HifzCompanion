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
            append("The Qur'an text and fonts of the sample pages and of Hold to peek are by ")
            withLink(LinkAnnotation.Url("https://github.com/DigitalKhatt", style)) { append("DigitalKhatt") }
            append(". The Madinah pages have the line breaks of the 1405H print, and the 15-line IndoPak ones those of Qudratullah's. Both match the ")
            withLink(LinkAnnotation.Url("https://qul.tarteel.ai", style)) { append("Quranic Universal Library (QUL)") }
            append(" by Tarteel. The 13-line IndoPak pages have the line breaks of ")
            withLink(LinkAnnotation.Url("https://github.com/owaismai/open-13-line-mushaf", style)) { append("Open 13-line Mushaf") }
            append(" by Mikroserv (")
            withLink(LinkAnnotation.Url("https://creativecommons.org/licenses/by/4.0/", style)) { append("CC BY 4.0") }
            append("). The Madinah text was checked against ")
            withLink(LinkAnnotation.Url("https://tanzil.net", style)) { append("Tanzil") }
            append(", and the IndoPak text against Open 13-line Mushaf.")
        },
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant
    )
}
