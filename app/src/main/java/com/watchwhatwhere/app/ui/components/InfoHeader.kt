package com.watchwhatwhere.app.ui.components

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.SpanStyle
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.data.model.InfoTexts
import com.watchwhatwhere.app.data.model.PageInfo
import com.watchwhatwhere.app.ui.openWebPage
import com.watchwhatwhere.app.ui.theme.LogoTile

/** A description longer than this many lines is collapsed, with “Show more”. */
private const val COLLAPSED_LINES = 4

/**
 * The info header of a streaming service's or a production company's page (spec F9.2): the
 * logo, the name (a heading), the country (companies) and a “Website” link, then the
 * description, collapsed to [COLLAPSED_LINES] lines with “Show more” / “Show less”. Every field
 * the site doesn't give is left out. [name] and [logoUrl] are what to show (the info's own, or
 * the page's when the info has none); [placeholderIcon] shows while the logo loads.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun InfoHeader(
    info: PageInfo,
    name: String,
    logoUrl: String?,
    modifier: Modifier = Modifier,
    placeholderIcon: ImageVector = Icons.Outlined.LiveTv
) {
    val context = LocalContext.current
    val country = info.country
    val homepage = info.homepage
    Column(modifier.padding(horizontal = 16.dp, vertical = 8.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            if (logoUrl != null) {
                // Decorative: the name is next to it.
                PosterImage(
                    url = logoUrl,
                    contentScale = ContentScale.Fit,
                    placeholderIcon = placeholderIcon,
                    tileColor = LogoTile,
                    modifier = Modifier
                        .size(64.dp)
                        .clip(RoundedCornerShape(10.dp))
                )
                Spacer(Modifier.width(16.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleLarge,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier.semantics { heading() }
                )
                if (country != null || homepage != null) {
                    FlowRow(
                        verticalArrangement = Arrangement.Center,
                        horizontalArrangement = Arrangement.spacedBy(12.dp)
                    ) {
                        if (country != null) {
                            val spoken = remember(country) { InfoTexts.countryDescription(country) }
                            Text(
                                text = InfoTexts.countryText(country),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier
                                    .align(Alignment.CenterVertically)
                                    .clearAndSetSemantics { contentDescription = spoken }
                            )
                        }
                        if (homepage != null) {
                            WebsiteLink(
                                label = "Open $name's website",
                                onClick = { context.openWebPage(homepage) },
                                modifier = Modifier.align(Alignment.CenterVertically)
                            )
                        }
                    }
                }
            }
        }
        info.description?.let { description ->
            Spacer(Modifier.height(8.dp))
            InfoDescription(description)
        }
    }
}

/** “Website” with the open-in-new icon: one button, read with [label] as its action. */
@Composable
private fun WebsiteLink(label: String, onClick: () -> Unit, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(24.dp))
            .clickable(onClickLabel = label, role = Role.Button, onClick = onClick)
            .padding(horizontal = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = Icons.AutoMirrored.Filled.OpenInNew,
            contentDescription = null,
            tint = MaterialTheme.colorScheme.primary,
            modifier = Modifier.size(18.dp)
        )
        Spacer(Modifier.width(6.dp))
        Text(
            text = "Website",
            style = MaterialTheme.typography.labelLarge,
            color = MaterialTheme.colorScheme.primary
        )
    }
}

/**
 * The description: [COLLAPSED_LINES] lines with an ellipsis, and “Show more” only when it is
 * longer. Whether it is open survives rotation. TalkBack reads all of it either way.
 */
@Composable
private fun InfoDescription(description: String) {
    val text = remember(description) { styledInfoText(description) }
    var expanded by rememberSaveable(description) { mutableStateOf(false) }
    var longer by remember(description) { mutableStateOf(false) }
    Text(
        text = text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = if (expanded) Int.MAX_VALUE else COLLAPSED_LINES,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { layout -> if (!expanded) longer = layout.hasVisualOverflow }
    )
    if (longer || expanded) {
        TextButton(
            onClick = { expanded = !expanded },
            modifier = Modifier.heightIn(min = 48.dp)
        ) {
            Text(if (expanded) "Show less" else "Show more")
        }
    }
}

/** The description with its *titles* in italics ([InfoTexts.segments]). */
private fun styledInfoText(description: String): AnnotatedString = buildAnnotatedString {
    for (segment in InfoTexts.segments(description)) {
        if (segment.italic) {
            withStyle(SpanStyle(fontStyle = FontStyle.Italic)) { append(segment.text) }
        } else {
            append(segment.text)
        }
    }
}

/**
 * Lets a lazy grid item reach the grid's side edges through its content padding of
 * [horizontalPadding] (a header above a padded poster grid).
 */
fun Modifier.fullBleed(horizontalPadding: Dp): Modifier = layout { measurable, constraints ->
    if (!constraints.hasBoundedWidth) {
        val placeable = measurable.measure(constraints)
        return@layout layout(placeable.width, placeable.height) { placeable.place(0, 0) }
    }
    val pad = horizontalPadding.roundToPx()
    val width = constraints.maxWidth + pad * 2
    val placeable = measurable.measure(constraints.copy(minWidth = width, maxWidth = width))
    layout(constraints.maxWidth, placeable.height) { placeable.place(-pad, 0) }
}
