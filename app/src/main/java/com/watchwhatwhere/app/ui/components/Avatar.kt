package com.watchwhatwhere.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import coil.compose.AsyncImage
import com.watchwhatwhere.app.data.repository.ListTexts

/**
 * A member's round photo, or the first letter of [name] on an accent circle when there is no
 * photo or it can't be loaded (the website's avatar fallback). Decorative: the name next to it
 * says who it is.
 */
@Composable
fun Avatar(
    pictureUrl: String?,
    name: String,
    size: Dp,
    modifier: Modifier = Modifier
) {
    var failed by remember(pictureUrl) { mutableStateOf(false) }
    Box(
        modifier = modifier
            .size(size)
            .clip(CircleShape)
            .background(MaterialTheme.colorScheme.primary)
            .clearAndSetSemantics {},
        contentAlignment = Alignment.Center
    ) {
        // The letter shows until the photo has loaded (and stays when it can't be).
        Text(
            text = ListTexts.initial(name),
            color = MaterialTheme.colorScheme.onPrimary,
            fontWeight = FontWeight.SemiBold,
            // Sized by the circle, not by the font size setting (the circle doesn't grow; the
            // name next to it does).
            fontSize = with(LocalDensity.current) { (size * 0.45f).toSp() },
            maxLines = 1
        )
        if (pictureUrl != null && !failed) {
            AsyncImage(
                model = pictureUrl,
                contentDescription = null,
                contentScale = ContentScale.Crop,
                onError = { failed = true },
                modifier = Modifier.matchParentSize()
            )
        }
    }
}
