package com.watchwhatwhere.app.ui.components

import android.text.format.DateUtils
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.CloudOff
import androidx.compose.material.icons.outlined.History
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.R
import com.watchwhatwhere.app.data.repository.isNetworkError
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.TestTags

/**
 * Full-screen "couldn't load" state with an optional Try Again button (tagged
 * [TestTags.ERROR_RETRY]). Scrolls when the screen is short (landscape).
 */
@Composable
fun ErrorScreen(
    message: String = "Unable to load content",
    onRetry: (() -> Unit)? = null,
    modifier: Modifier = Modifier
) {
    CenteredScrollColumn(modifier) {
        // The logo alone (the launcher icon's layer is an opaque black square).
        Image(
            painter = painterResource(id = R.drawable.ic_launcher_monochrome),
            contentDescription = null,
            colorFilter = ColorFilter.tint(MaterialTheme.colorScheme.onBackground),
            modifier = Modifier.size(96.dp)
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = "WatchWhatWhere",
            style = MaterialTheme.typography.headlineMedium,
            color = MaterialTheme.colorScheme.onBackground
        )

        Spacer(modifier = Modifier.height(16.dp))

        Text(
            text = message,
            style = MaterialTheme.typography.bodyLarge,
            textAlign = TextAlign.Center,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .semantics { liveRegion = LiveRegionMode.Polite }
        )

        if (onRetry != null) {
            Spacer(modifier = Modifier.height(24.dp))
            Button(
                onClick = onRetry,
                modifier = Modifier.testTag(TestTags.ERROR_RETRY)
            ) {
                Text("Try Again")
            }
        }
    }
}

/**
 * A column centred in the space it is given that scrolls when its content is taller (a short
 * landscape screen), so pull-to-refresh also works over it.
 */
@Composable
private fun CenteredScrollColumn(
    modifier: Modifier = Modifier,
    content: @Composable ColumnScope.() -> Unit
) {
    BoxWithConstraints(modifier = modifier.fillMaxSize()) {
        val minHeight = if (constraints.hasBoundedHeight) maxHeight else 0.dp
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .heightIn(min = minHeight)
                .padding(32.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.Center,
            content = content
        )
    }
}

/** A short message for the user about [error] (the site's own text when it refused something). */
fun getErrorMessage(error: Throwable?): String = error?.userMessage() ?: "Something went wrong. Please try again."

/**
 * A list with nothing in it (not an error): an icon, a title, an optional line of explanation
 * and up to two actions ([actionLabel] first, then [secondaryActionLabel]; side by side, or one
 * under the other when they don't fit, e.g. at a large font size). [actionsEnabled] false greys
 * the actions out (offline, for actions that change data). Scrolls when the screen is short.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
fun EmptyState(
    icon: ImageVector,
    title: String,
    modifier: Modifier = Modifier,
    message: String? = null,
    actionLabel: String? = null,
    onAction: (() -> Unit)? = null,
    secondaryActionLabel: String? = null,
    onSecondaryAction: (() -> Unit)? = null,
    actionsEnabled: Boolean = true
) {
    val actions = listOfNotNull(
        if (actionLabel != null && onAction != null) actionLabel to onAction else null,
        if (secondaryActionLabel != null && onSecondaryAction != null) secondaryActionLabel to onSecondaryAction else null
    )
    CenteredScrollColumn(modifier) {
        Icon(
            imageVector = icon,
            contentDescription = null,
            modifier = Modifier.size(64.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.height(12.dp))
        Text(
            text = title,
            style = MaterialTheme.typography.titleMedium,
            color = MaterialTheme.colorScheme.onBackground,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(max = 480.dp)
                .semantics { heading() }
        )
        if (message != null) {
            Spacer(Modifier.height(6.dp))
            Text(
                text = message,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
                modifier = Modifier.widthIn(max = 480.dp)
            )
        }
        if (actions.isNotEmpty()) {
            Spacer(Modifier.height(16.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
                verticalArrangement = Arrangement.spacedBy(8.dp)
            ) {
                actions.forEach { (label, action) ->
                    OutlinedButton(onClick = action, enabled = actionsEnabled) { Text(label) }
                }
            }
        }
    }
}

/**
 * The end of a paged list: a spinner while the next page loads, or "Couldn't load more" with
 * Retry when it failed (the list stays; nothing is retried by itself).
 */
@Composable
fun LoadMoreFooter(
    isLoading: Boolean,
    error: Throwable?,
    onRetry: () -> Unit,
    modifier: Modifier = Modifier
) {
    Box(
        modifier = modifier
            .fillMaxWidth()
            .padding(vertical = 12.dp),
        contentAlignment = Alignment.Center
    ) {
        when {
            error != null -> Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = Modifier.semantics(mergeDescendants = true) { liveRegion = LiveRegionMode.Polite }
            ) {
                Text(
                    text = if (error.isNetworkError()) "Couldn't load more. Check your connection."
                    else "Couldn't load more. ${error.userMessage()}",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
                TextButton(onClick = onRetry, modifier = Modifier.testTag(TestTags.ERROR_RETRY)) {
                    Text("Retry")
                }
            }
            isLoading -> CircularProgressIndicator(modifier = Modifier.size(32.dp))
        }
    }
}

/**
 * Says that what is shown is a copy saved on this phone (it couldn't be refreshed), and when it
 * was saved, with an optional Retry. [offline]: true = no connection, false = the site had a
 * problem, null = not known.
 */
@Composable
fun SavedCopyBanner(
    savedAt: Long,
    modifier: Modifier = Modifier,
    offline: Boolean? = null,
    onRetry: (() -> Unit)? = null
) {
    val age = remember(savedAt) { savedAgo(savedAt) }
    Row(
        modifier = modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh)
            .padding(start = 16.dp, end = 4.dp)
            .semantics(mergeDescendants = true) {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        Icon(
            imageVector = if (offline == true) Icons.Outlined.CloudOff else Icons.Outlined.History,
            contentDescription = null,
            modifier = Modifier.size(18.dp),
            tint = MaterialTheme.colorScheme.onSurfaceVariant
        )
        Spacer(Modifier.width(10.dp))
        Text(
            text = when (offline) {
                true -> "Offline. Showing a copy saved $age."
                false -> "Couldn't refresh. Showing a copy saved $age."
                null -> "Showing a copy saved $age."
            },
            style = MaterialTheme.typography.labelMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .weight(1f)
                .padding(vertical = 12.dp)
        )
        if (onRetry != null) {
            TextButton(onClick = onRetry) { Text("Retry") }
        }
    }
}

/** "5 minutes ago", "yesterday"... for a saved copy. */
fun savedAgo(savedAt: Long, now: Long = System.currentTimeMillis()): String {
    if (now - savedAt < DateUtils.MINUTE_IN_MILLIS) return "just now"
    val text = DateUtils.getRelativeTimeSpanString(savedAt, now, DateUtils.MINUTE_IN_MILLIS).toString()
    // Mid-sentence: "saved yesterday", not "saved Yesterday" (dates like "Nov 3" stay as they are).
    return if (text.equals("yesterday", ignoreCase = true) || text.equals("today", ignoreCase = true)) {
        text.lowercase()
    } else {
        text
    }
}
