package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.outlined.LiveTv
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.Text
import androidx.compose.material3.SheetValue
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.data.model.EpisodeWatchModel
import com.watchwhatwhere.app.data.model.EpisodeWatchRow
import com.watchwhatwhere.app.data.model.EpisodeWatchTexts
import com.watchwhatwhere.app.data.model.EpisodeWatchTile
import com.watchwhatwhere.app.ui.components.CostBadge
import com.watchwhatwhere.app.ui.components.PosterImage
import com.watchwhatwhere.app.ui.components.openWatchUrl
import com.watchwhatwhere.app.ui.theme.LogoTile

/** How a service the user hid in their preferences looks (as in the Providers tab). */
private const val HIDDEN_ALPHA = 0.35f

/**
 * “Watch episodes” on a series page (spec F6.4): the services that have links to single
 * episodes, in the user's order ([tiles]; hidden services dimmed). With one episode: a line
 * naming it and one chip per service, each opening the episode there. With more: a row of
 * service tiles, each opening a sheet that lists its episodes. Every link goes through the
 * site's /watch/ redirect to the service's app or website.
 */
@Composable
internal fun EpisodeWatchSection(
    model: EpisodeWatchModel,
    tiles: List<EpisodeWatchTile>,
    prefs: Map<String, String>,
    modifier: Modifier = Modifier
) {
    val context = LocalContext.current
    // The tile whose sheet is open (survives rotation).
    var openTile by rememberSaveable { mutableStateOf<String?>(null) }

    Column(modifier.padding(vertical = 8.dp)) {
        Text(
            text = "Watch episodes",
            style = MaterialTheme.typography.titleLarge,
            modifier = Modifier
                .padding(horizontal = 16.dp, vertical = 8.dp)
                .semantics { heading() }
        )
        val first = tiles.firstOrNull()?.rows?.firstOrNull()
        if (model.single && first != null) {
            SingleEpisodeLinks(
                row = first,
                tiles = tiles,
                prefs = prefs,
                onOpen = { url -> openWatchUrl(context, url) }
            )
        } else {
            LazyRow(
                contentPadding = PaddingValues(horizontal = 16.dp),
                horizontalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                items(tiles, key = { it.key }) { tile ->
                    EpisodeServiceTile(
                        tile = tile,
                        hidden = prefs[tile.source] == "hide",
                        onClick = { openTile = tile.key }
                    )
                }
            }
        }
    }

    val sheetTile = openTile?.let { key -> tiles.firstOrNull { it.key == key } }
    if (sheetTile != null) {
        EpisodeLinksSheet(
            tile = sheetTile,
            onOpen = { row -> openWatchUrl(context, row.watchUrl) },
            onDismiss = { openTile = null }
        )
    }
}

/** One episode has links: “S2E5 “Name”” and a chip per service. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SingleEpisodeLinks(
    row: EpisodeWatchRow,
    tiles: List<EpisodeWatchTile>,
    prefs: Map<String, String>,
    onOpen: (String) -> Unit
) {
    Column(Modifier.padding(horizontal = 16.dp)) {
        Text(
            text = EpisodeWatchTexts.singleLine(row),
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurface
        )
        Spacer(Modifier.size(8.dp))
        FlowRow(
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp)
        ) {
            tiles.forEach { tile ->
                val link = tile.rows.firstOrNull() ?: return@forEach
                EpisodeServiceChip(
                    tile = tile,
                    row = link,
                    hidden = prefs[tile.source] == "hide",
                    onClick = { onOpen(link.watchUrl) }
                )
            }
        }
    }
}

/** A service of the one-episode line: logo, name and cost badge; a tap opens the episode there. */
@Composable
private fun EpisodeServiceChip(
    tile: EpisodeWatchTile,
    row: EpisodeWatchRow,
    hidden: Boolean,
    onClick: () -> Unit
) {
    val description = EpisodeWatchTexts.chipDescription(row, tile, hidden)
    Row(
        modifier = Modifier
            .alpha(if (hidden) HIDDEN_ALPHA else 1f)
            .heightIn(min = 48.dp)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick)
            .semantics { contentDescription = description }
            .padding(horizontal = 8.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        PosterImage(
            url = tile.logoUrl,
            contentScale = ContentScale.Fit,
            placeholderIcon = Icons.Outlined.LiveTv,
            tileColor = LogoTile,
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(6.dp))
        )
        Spacer(Modifier.width(8.dp))
        Text(
            text = tile.provider,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurface,
            // In the chip's description.
            modifier = Modifier.clearAndSetSemantics {}
        )
        Spacer(Modifier.width(8.dp))
        CostBadge(tile.viewcost)
    }
}

/**
 * A service with several episodes, in the style of the Where to Watch logos: the logo with its
 * cost badge on top and “<n> episodes” under it. A tap opens the list of its episodes.
 */
@Composable
private fun EpisodeServiceTile(tile: EpisodeWatchTile, hidden: Boolean, onClick: () -> Unit) {
    val description = EpisodeWatchTexts.tileDescription(tile, hidden)
    Column(
        modifier = Modifier
            .width(72.dp)
            .alpha(if (hidden) HIDDEN_ALPHA else 1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(role = Role.Button, onClickLabel = "Show episodes", onClick = onClick)
            .semantics { contentDescription = description },
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Box(contentAlignment = Alignment.TopCenter) {
            PosterImage(
                url = tile.logoUrl,
                contentScale = ContentScale.Crop,
                placeholderIcon = Icons.Outlined.LiveTv,
                tileColor = LogoTile,
                modifier = Modifier
                    .padding(top = 10.dp)
                    .size(64.dp)
                    .clip(RoundedCornerShape(10.dp))
            )
            CostBadge(tile.viewcost, Modifier.align(Alignment.TopCenter))
        }
        Text(
            text = EpisodeWatchTexts.count(tile.rows.size),
            style = MaterialTheme.typography.labelSmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            // In the tile's description.
            modifier = Modifier
                .padding(top = 4.dp, bottom = 4.dp)
                .clearAndSetSemantics {}
        )
    }
}

/**
 * A service's episodes (spec F6.4): its name, the cost and count, and one row per episode that
 * opens it on the service (the sheet stays open for the next one).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun EpisodeLinksSheet(
    tile: EpisodeWatchTile,
    onOpen: (EpisodeWatchRow) -> Unit,
    onDismiss: () -> Unit
) {
    ModalBottomSheet(
        onDismissRequest = onDismiss,
        sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    ) {
        Column(Modifier.padding(horizontal = 24.dp)) {
            Text(
                text = tile.provider,
                style = MaterialTheme.typography.titleLarge,
                modifier = Modifier.semantics { heading() }
            )
            Text(
                text = EpisodeWatchTexts.sheetSubtitle(tile),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 2.dp, bottom = 8.dp)
            )
        }
        LazyColumn(
            modifier = Modifier.fillMaxWidth(),
            contentPadding = PaddingValues(bottom = 16.dp)
        ) {
            items(tile.rows, key = { it.episodeId }) { row ->
                val description = EpisodeWatchTexts.rowDescription(row, tile)
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                        .clickable(role = Role.Button, onClickLabel = "Open", onClick = { onOpen(row) })
                        .semantics { contentDescription = description }
                        .padding(horizontal = 24.dp, vertical = 10.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Text(
                        text = EpisodeWatchTexts.rowText(row),
                        style = MaterialTheme.typography.bodyLarge,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        // In the row's description.
                        modifier = Modifier
                            .weight(1f)
                            .clearAndSetSemantics {}
                    )
                    Spacer(Modifier.width(12.dp))
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.OpenInNew,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(20.dp)
                    )
                }
            }
        }
    }
}
