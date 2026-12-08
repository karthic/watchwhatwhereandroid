package com.watchwhatwhere.app.ui.components

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp

/** The smallest height of a loading, error or empty state under a header (the grid scrolls then). */
private val MinStateHeight = 280.dp

/**
 * How tall a whole-screen state (loading, error, empty) is when it sits in a poster grid under a
 * header [headerHeight] tall (an info header, genre chips): the rest of the [viewport], so the
 * screen looks as it would without the header, but at least [MinStateHeight].
 */
fun stateItemHeight(viewport: Dp, headerHeight: Dp): Dp =
    (viewport - headerHeight).coerceAtLeast(MinStateHeight)

/**
 * A loading, error or empty state as one full-width grid item [height] tall ([ErrorScreen] and
 * [EmptyState] need a bounded height inside a lazy grid).
 */
fun LazyGridScope.stateItem(height: Dp, content: @Composable () -> Unit) {
    item(key = "state", span = { GridItemSpan(maxLineSpan) }, contentType = "state") {
        Box(
            modifier = Modifier
                .fillMaxWidth()
                .height(height)
        ) {
            content()
        }
    }
}
