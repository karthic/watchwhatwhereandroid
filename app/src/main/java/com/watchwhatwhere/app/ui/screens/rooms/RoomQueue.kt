package com.watchwhatwhere.app.ui.screens.rooms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.data.rooms.QueueItem
import com.watchwhatwhere.app.data.rooms.RoomPermissions

/**
 * The Queue tab (spec F14.9): “Add” for those who may queue, the count with “Clear queue”, and
 * the videos: the playing one (▶), played ones (✓), the rest numbered. A tap plays a video and ✕
 * removes it, where the user may.
 */
@Composable
internal fun QueuePanel(
    queue: List<QueueItem>,
    playingIndex: Int,
    permissions: RoomPermissions,
    live: Boolean,
    input: String,
    inputError: String?,
    busy: Boolean,
    playlistLoading: Boolean,
    onInput: (String) -> Unit,
    onAdd: () -> Unit,
    onPlay: (Int) -> Unit,
    onRemove: (Int) -> Unit,
    onClear: () -> Unit,
    modifier: Modifier = Modifier
) {
    var confirmClear by rememberSaveable { mutableStateOf(false) }
    Column(modifier) {
        if (permissions.canQueue) {
            Row(
                verticalAlignment = Alignment.Top,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(start = 12.dp, end = 12.dp, top = 8.dp)
            ) {
                OutlinedTextField(
                    value = input,
                    onValueChange = onInput,
                    placeholder = { Text("YouTube video or playlist URL…") },
                    singleLine = true,
                    enabled = !busy,
                    isError = inputError != null,
                    supportingText = inputError?.let { error ->
                        { Text(error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
                    },
                    keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { onAdd() }),
                    modifier = Modifier.weight(1f)
                )
                Spacer(Modifier.width(8.dp))
                Button(
                    onClick = onAdd,
                    enabled = live && !busy && input.isNotBlank(),
                    modifier = Modifier
                        .padding(top = 4.dp)
                        .heightIn(min = 48.dp)
                ) {
                    if (playlistLoading) {
                        CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(6.dp))
                        Text("Loading…")
                    } else {
                        Text("Add")
                    }
                }
            }
        }
        Row(
            verticalAlignment = Alignment.CenterVertically,
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .padding(start = 16.dp, end = 4.dp)
        ) {
            Text(
                text = if (queue.size == 1) "1 video" else "${queue.size} videos",
                style = MaterialTheme.typography.titleSmall,
                modifier = Modifier
                    .weight(1f)
                    .semantics { heading() }
            )
            if (permissions.canQueue && queue.isNotEmpty()) {
                TextButton(onClick = { confirmClear = true }, enabled = live) { Text("Clear queue") }
            }
        }
        if (queue.isEmpty()) {
            Box(
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
                    .padding(24.dp),
                contentAlignment = Alignment.TopCenter
            ) {
                Text(
                    text = "No videos queued",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
            }
        } else {
            LazyColumn(
                contentPadding = PaddingValues(bottom = 8.dp),
                verticalArrangement = Arrangement.spacedBy(2.dp),
                modifier = Modifier
                    .fillMaxWidth()
                    .weight(1f)
            ) {
                itemsIndexed(queue, key = { index, item -> "$index:${item.videoId}" }) { index, item ->
                    QueueRow(
                        index = index,
                        item = item,
                        playingIndex = playingIndex,
                        onPlay = if (live && permissions.canPlayAt(index, playingIndex)) ({ onPlay(index) }) else null,
                        onRemove = if (live && permissions.canRemove(index, playingIndex)) ({ onRemove(index) }) else null
                    )
                }
            }
        }
    }

    if (confirmClear) {
        AlertDialog(
            onDismissRequest = { confirmClear = false },
            text = { Text("Clear all videos from the queue?") },
            confirmButton = {
                TextButton(onClick = {
                    confirmClear = false
                    onClear()
                }) { Text("Clear") }
            },
            dismissButton = {
                TextButton(onClick = { confirmClear = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun QueueRow(
    index: Int,
    item: QueueItem,
    playingIndex: Int,
    onPlay: (() -> Unit)?,
    onRemove: (() -> Unit)?
) {
    val playing = index == playingIndex
    val played = playingIndex >= 0 && index < playingIndex
    val marker = when {
        playing -> "▶"
        played -> "✓"
        else -> (index + 1).toString()
    }
    val spokenMarker = when {
        playing -> "Now playing"
        played -> "Played"
        else -> (index + 1).toString()
    }
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onPlay != null) Modifier.clickable(onClickLabel = "Play", onClick = onPlay) else Modifier)
            .semantics(mergeDescendants = true) {}
            .padding(start = 12.dp, end = 4.dp, top = 4.dp, bottom = 4.dp)
    ) {
        Text(
            text = marker,
            style = MaterialTheme.typography.labelLarge,
            color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
            modifier = Modifier
                .widthIn(min = 28.dp)
                .semantics { contentDescription = spokenMarker }
        )
        Spacer(Modifier.width(8.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = if (playing) FontWeight.SemiBold else FontWeight.Normal,
                color = if (playing) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurface,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            if (item.addedBy.isNotBlank()) {
                Text(
                    text = "Added by ${item.addedBy}",
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis
                )
            }
        }
        if (onRemove != null) {
            IconButton(onClick = onRemove) {
                Icon(Icons.Filled.Close, contentDescription = "Remove “${item.title}” from the queue")
            }
        } else {
            Spacer(Modifier.width(8.dp).clearAndSetSemantics {})
        }
    }
}
