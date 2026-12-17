package ca.salmanfs.hifzcompanion.ui.components

import androidx.compose.foundation.Image
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.res.painterResource
import ca.salmanfs.hifzcompanion.R

/** The app logo, cut to a circle like the launcher icon. */
@Composable
fun HifzLogo(modifier: Modifier = Modifier) {
    Image(
        painter = painterResource(R.drawable.hifz_logo),
        contentDescription = "Hifz Companion Logo",
        modifier = modifier.clip(CircleShape),
        contentScale = ContentScale.Fit
    )
}
