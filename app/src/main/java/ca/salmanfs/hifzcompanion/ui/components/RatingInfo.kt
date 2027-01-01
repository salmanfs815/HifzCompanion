package ca.salmanfs.hifzcompanion.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.rounded.Check
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import ca.salmanfs.hifzcompanion.ui.activity.color
import ca.salmanfs.hifzcompanion.ui.activity.contentColor
import ca.salmanfs.hifzcompanion.ui.activity.displayName
import com.hifzcompanion.scheduler.models.ReviewResult

/** How the recitation went, for choosing this rating. Shown in the app guide and by [RatingsExplanation]. */
internal val ReviewResult.meaning: String
    get() = when (this) {
        ReviewResult.STRONG -> "Fluent and confident."
        ReviewResult.GOOD -> "Correct with minor hesitation."
        ReviewResult.WEAK -> "Needed prompting or hesitated repeatedly."
        ReviewResult.FAILED -> "Could not complete it reliably."
    }

/** What the rating does to the page's schedule. RatingInfoTest checks each claim against the scheduler. */
internal val ReviewResult.effect: String
    get() = when (this) {
        ReviewResult.STRONG -> "Pages in regular review can wait until late in your review cycle. " +
            "New pages settle faster. Two in a row take a page out of Needs practice."
        ReviewResult.GOOD -> "Pages in regular review usually come back a little sooner than after Strong. " +
            "New pages settle at the normal pace."
        ReviewResult.WEAK -> "Moves to Needs practice and comes back tomorrow."
        ReviewResult.FAILED -> "Moves to Needs practice and comes back tomorrow, then more often than after Weak."
    }

internal val ReviewResult.icon: ImageVector
    get() = when (this) {
        ReviewResult.STRONG -> Icons.Rounded.CheckCircle
        ReviewResult.GOOD -> Icons.Rounded.Check
        ReviewResult.WEAK -> Icons.Rounded.Warning
        ReviewResult.FAILED -> Icons.Rounded.Error
    }

/** The question above the rating buttons, with an info button for [RatingsExplanation]. */
@Composable
internal fun RatingQuestion(text: String, onExplain: () -> Unit, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        Text(
            text,
            style = MaterialTheme.typography.titleMedium,
            modifier = Modifier.weight(1f, fill = false)
        )
        IconButton(onClick = onExplain) {
            Icon(Icons.Outlined.Info, contentDescription = "What the ratings mean", tint = MaterialTheme.colorScheme.primary)
        }
    }
}

/** A reminder of what each rating means. Opening it never rates anything. */
@Composable
internal fun RatingsExplanation(onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        confirmButton = { TextButton(onClick = onDismiss) { Text("Got it") } },
        title = { Text("What the ratings mean") },
        text = {
            // Scrolls with large text or in landscape, so "Got it" always stays on screen.
            Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp)) {
                ReviewResult.entries.forEach { RatingRow(it) }
            }
        }
    )
}

@Composable
private fun RatingRow(rating: ReviewResult) {
    // One stop for a screen reader: the name, the meaning and the effect together.
    Row(Modifier.semantics(mergeDescendants = true) {}, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        // The same icon and color as the rating's button.
        Box(
            Modifier.size(32.dp).background(rating.color(), CircleShape),
            contentAlignment = Alignment.Center
        ) {
            Icon(
                rating.icon,
                contentDescription = null,
                tint = rating.contentColor(),
                modifier = Modifier.size(20.dp)
            )
        }
        Column(Modifier.weight(1f)) {
            Text(rating.displayName(), style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(rating.meaning, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurface)
            Text(rating.effect, style = MaterialTheme.typography.bodySmall)
        }
    }
}
