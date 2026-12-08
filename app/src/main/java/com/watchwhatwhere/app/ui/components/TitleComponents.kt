package com.watchwhatwhere.app.ui.components

import android.content.Context
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import coil.compose.AsyncImage
import coil.request.ImageRequest
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.model.WatchUrl
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.openExternal
import com.watchwhatwhere.app.ui.theme.CostBadgeColors
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.FreeBadgeGreen
import com.watchwhatwhere.app.ui.theme.LogoTile
import com.watchwhatwhere.app.ui.theme.OnFreeBadgeGreen
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter

// ─────────────────────────────────────────────
// Images
// ─────────────────────────────────────────────

/**
 * A remote image with a placeholder: a neutral tile with [placeholderIcon] while it loads, and
 * when it is missing or fails (instead of an empty box).
 */
@Composable
fun PosterImage(
    url: String?,
    modifier: Modifier = Modifier,
    contentDescription: String? = null,
    contentScale: ContentScale = ContentScale.Crop,
    placeholderIcon: ImageVector = Icons.Outlined.Movie,
    /** The tile behind the image (white for service logos, which are made for a light background). */
    tileColor: Color = MaterialTheme.colorScheme.surfaceContainerHigh
) {
    val context = LocalContext.current
    val request = remember(url) {
        ImageRequest.Builder(context).data(url).crossfade(true).build()
    }
    var loaded by remember(url) { mutableStateOf(false) }
    Box(
        modifier = modifier.background(tileColor),
        contentAlignment = Alignment.Center
    ) {
        if (!loaded) {
            Icon(
                imageVector = placeholderIcon,
                contentDescription = null,
                modifier = Modifier.size(32.dp),
                tint = if (tileColor.luminance() > 0.5f) Color.Gray
                    else MaterialTheme.colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
            )
        }
        if (url != null) {
            AsyncImage(
                model = request,
                contentDescription = contentDescription,
                contentScale = contentScale,
                onSuccess = { loaded = true },
                onError = { loaded = false },
                modifier = Modifier.matchParentSize()
            )
        }
    }
}

// ─────────────────────────────────────────────
// Poster cards
// ─────────────────────────────────────────────

/** Grid columns for poster grids: 3 on a phone, more on wider screens. */
val PosterGridColumns: GridCells = GridCells.Adaptive(Dimens.PosterGridMinCell)

/**
 * A poster with its title under it, tagged [TestTags.TITLE_CARD]. In a row it is
 * [Dimens.PosterRowWidth] wide; in a grid it fills its cell (the grid's fixed width wins).
 * TalkBack reads it once, as a button with the title (and [stateDescription], e.g. "free").
 * [onLongClick] (e.g. a menu) is labelled [onLongClickLabel]; [customActions] offer the same
 * things to TalkBack, which can't long press reliably.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun PosterCard(
    posterUrl: String?,
    label: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    stateDescription: String? = null,
    onLongClick: (() -> Unit)? = null,
    onLongClickLabel: String? = null,
    customActions: List<CustomAccessibilityAction> = emptyList(),
    badge: (@Composable BoxScope.() -> Unit)? = null
) {
    val click = if (onLongClick != null) {
        Modifier.combinedClickable(
            role = Role.Button,
            onClickLabel = "Open",
            onLongClickLabel = onLongClickLabel,
            onLongClick = onLongClick,
            onClick = onClick
        )
    } else {
        Modifier.clickable(role = Role.Button, onClickLabel = "Open", onClick = onClick)
    }
    Column(
        modifier = modifier
            .testTag(TestTags.TITLE_CARD)
            .width(Dimens.PosterRowWidth)
            .clip(RoundedCornerShape(8.dp))
            .background(MaterialTheme.colorScheme.surfaceContainerHighest)
            .then(click)
            .semantics {
                if (stateDescription != null) this.stateDescription = stateDescription
                if (customActions.isNotEmpty()) this.customActions = customActions
            }
    ) {
        Box {
            PosterImage(
                url = posterUrl,
                modifier = Modifier
                    .fillMaxWidth()
                    .aspectRatio(2f / 3f)
            )
            badge?.invoke(this)
        }
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurface,
            minLines = 2,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 6.dp, vertical = 6.dp)
        )
    }
}

@Composable
fun TitleCard(
    title: TitleItem,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    PosterCard(
        posterUrl = title.posterUrl,
        label = title.displayTitle,
        onClick = onClick,
        modifier = modifier,
        stateDescription = if (title.isFree) "free to watch" else null,
        badge = if (title.isFree) {
            { FreeBadge(Modifier.align(Alignment.TopStart)) }
        } else {
            null
        }
    )
}

/** The “FREE” poster badge (TalkBack hears “free” from the card it is on, not from here). */
@Composable
fun FreeBadge(modifier: Modifier = Modifier) {
    Box(
        modifier = modifier
            .background(FreeBadgeGreen, RoundedCornerShape(bottomEnd = 8.dp))
            .padding(horizontal = 8.dp, vertical = 3.dp)
    ) {
        Text(
            text = "FREE",
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Bold,
            color = OnFreeBadgeGreen,
            // TalkBack hears "free to watch" from the card instead.
            modifier = Modifier.clearAndSetSemantics {}
        )
    }
}

/** A titled row of poster cards with an optional "See all". */
@Composable
fun TitleCarousel(
    title: String,
    items: List<TitleItem>,
    onTitleClick: (Long) -> Unit,
    onSeeAllClick: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    // A title listed twice in one row would crash the keyed row.
    val distinctItems = remember(items) { items.distinctBy { it.id } }
    Column(modifier = modifier) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.titleLarge,
                color = MaterialTheme.colorScheme.onBackground,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 12.dp)
                    .semantics { heading() }
            )
            if (onSeeAllClick != null) {
                TextButton(
                    onClick = onSeeAllClick,
                    modifier = Modifier.semantics { contentDescription = "See all $title" }
                ) {
                    Text("See all")
                }
            }
        }

        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(12.dp)
        ) {
            items(distinctItems, key = { it.id }, contentType = { "title" }) { item ->
                TitleCard(
                    title = item,
                    onClick = { onTitleClick(item.id) }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────
// Genre chips
// ─────────────────────────────────────────────

/**
 * "All" plus one chip per genre (each tagged [TestTags.GENRE_CHIP_PREFIX] + name; "All" is
 * GENRE_CHIP_PREFIX + "All"). The Adult genre is never offered.
 */
@Composable
fun GenreChipRow(
    genres: List<String>,
    selected: String?,
    onSelect: (String?) -> Unit,
    modifier: Modifier = Modifier
) {
    val shown = remember(genres) {
        genres.filterNot { it.trim().equals(AdultFilter.ADULT_GENRE, ignoreCase = true) }
    }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .horizontalScroll(rememberScrollState())
            .padding(horizontal = 12.dp),
        horizontalArrangement = Arrangement.spacedBy(8.dp)
    ) {
        FilterChip(
            selected = selected == null,
            onClick = { onSelect(null) },
            label = { Text("All") },
            modifier = Modifier.testTag(TestTags.GENRE_CHIP_PREFIX + "All")
        )
        shown.forEach { genre ->
            FilterChip(
                selected = selected == genre,
                onClick = { onSelect(genre) },
                label = { Text(genre) },
                modifier = Modifier.testTag(TestTags.GENRE_CHIP_PREFIX + genre)
            )
        }
    }
}

// ─────────────────────────────────────────────
// Infinite scroll
// ─────────────────────────────────────────────

/**
 * Asks for the next page when the user scrolls within [threshold] items of the end and
 * [canLoadMore] (false while a page loads or after a failure, so a failed page is never
 * retried in a loop: the footer's Retry does that).
 */
@Composable
fun LoadMoreEffect(
    state: LazyGridState,
    itemCount: Int,
    canLoadMore: Boolean,
    threshold: Int = 12,
    onLoadMore: () -> Unit
) {
    val count by rememberUpdatedState(itemCount)
    val can by rememberUpdatedState(canLoadMore)
    val load by rememberUpdatedState(onLoadMore)
    LaunchedEffect(state) {
        snapshotFlow {
            val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            can && count > 0 && last >= count - threshold
        }.distinctUntilChanged().filter { it }.collect { load() }
    }
}

/** [LoadMoreEffect] for a LazyColumn. */
@Composable
fun LoadMoreEffect(
    state: LazyListState,
    itemCount: Int,
    canLoadMore: Boolean,
    threshold: Int = 5,
    onLoadMore: () -> Unit
) {
    val count by rememberUpdatedState(itemCount)
    val can by rememberUpdatedState(canLoadMore)
    val load by rememberUpdatedState(onLoadMore)
    LaunchedEffect(state) {
        snapshotFlow {
            val last = state.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            can && count > 0 && last >= count - threshold
        }.distinctUntilChanged().filter { it }.collect { load() }
    }
}

// ─────────────────────────────────────────────
// Where to watch
// ─────────────────────────────────────────────

/**
 * One where-to-watch option: the service's logo with its cost badge. A tap opens the site's
 * click link ([WatchUrl.clickUrl]: the site counts the click and forwards to the service, as on
 * the website).
 */
@Composable
fun StreamingLogo(
    watchUrl: WatchUrl,
    modifier: Modifier = Modifier,
    isHidden: Boolean = false
) {
    val context = LocalContext.current
    val badge = CostBadgeColors.forCost(watchUrl.viewcost)
    val badgeText = when (watchUrl.viewcost) {
        "free" -> "FREE"
        "sub" -> "SUB"
        "rent" -> "RENT"
        "buy" -> "BUY"
        "plus" -> "PLUS"
        else -> watchUrl.viewcost?.uppercase() ?: ""
    }
    val costWords = when (watchUrl.viewcost) {
        "free" -> "free"
        "sub" -> "subscription"
        "rent" -> "rent"
        "buy" -> "buy"
        "plus" -> "add-on"
        else -> watchUrl.viewcost.orEmpty()
    }
    val description = buildString {
        append("Watch on ").append(watchUrl.displayName)
        if (costWords.isNotBlank()) append(", ").append(costWords)
        if (isHidden) append(", hidden in your preferences")
    }
    val link = watchUrl.clickUrl

    Box(
        modifier = modifier
            .testTag(TestTags.WATCH_OPTION)
            .width(72.dp)
            .alpha(if (isHidden) 0.4f else 1f)
            .clip(RoundedCornerShape(10.dp))
            .clickable(enabled = link != null, role = Role.Button, onClickLabel = "Open") {
                openWatchUrl(context, link)
            }
            .semantics { contentDescription = description },
        contentAlignment = Alignment.TopCenter
    ) {
        PosterImage(
            url = watchUrl.logoUrl,
            contentScale = ContentScale.Crop,
            tileColor = LogoTile,
            modifier = Modifier
                .padding(top = 10.dp)
                .size(64.dp)
                .clip(RoundedCornerShape(10.dp))
        )

        if (badgeText.isNotEmpty()) {
            Box(
                modifier = Modifier
                    .align(Alignment.TopCenter)
                    .background(badge.container, RoundedCornerShape(4.dp))
                    .padding(horizontal = 6.dp, vertical = 2.dp)
            ) {
                Text(
                    text = badgeText,
                    style = MaterialTheme.typography.labelSmall,
                    color = badge.content,
                    fontWeight = FontWeight.Bold,
                    // Already in the option's description.
                    modifier = Modifier.clearAndSetSemantics {}
                )
            }
        }
    }
}

/** Open a where-to-watch link in the app that handles it (never crashes when none can). */
fun openWatchUrl(context: Context, url: String?) {
    if (!url.isNullOrBlank()) context.openExternal(url)
}
