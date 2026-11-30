package com.watchwhatwhere.app.ui.theme

import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.runtime.Composable
import androidx.compose.ui.unit.dp

/**
 * Window insets and sizes shared by the screens.
 *
 * AppNavigation's Scaffold only reserves the bottom bar; each screen keeps its own content out
 * of the status bar (through its top app bar) and, in landscape, out of a side navigation bar
 * and the camera cutout.
 */
object ScreenInsets {
    /** For a screen Scaffold's contentWindowInsets: the side insets (landscape nav bar, cutout). */
    val content: WindowInsets
        @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Horizontal)

    /** For a top app bar: the status bar plus the side insets. */
    val topBar: WindowInsets
        @Composable get() = WindowInsets.safeDrawing.only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal)
}

object Dimens {
    /** Lists of text (reviews, lists, forms) stop growing wider than this on tablets. */
    val MaxContentWidth = 840.dp

    /** Smallest poster column in grids: 3 columns on a 360 dp phone, more on wider screens. */
    val PosterGridMinCell = 100.dp

    /** Poster width in horizontal rows. */
    val PosterRowWidth = 120.dp

    /** Side padding of grids and lists. */
    val ScreenPadding = 12.dp
}
