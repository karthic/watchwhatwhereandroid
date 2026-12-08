package com.watchwhatwhere.app.ui.screens.rooms

import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.text.format.DateFormat
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.gestures.detectTapGestures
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.Send
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SmallFloatingActionButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.data.rooms.ChatRow
import com.watchwhatwhere.app.data.rooms.RoomTexts
import com.watchwhatwhere.app.ui.components.Avatar
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import java.util.Date

/** Whom and what a report is about (spec F14.14); [message] null for a report of a person. */
internal data class ReportTarget(val userId: String, val name: String, val message: String?, val timeMillis: Long)

/** What the chat can do for a row (each also a TalkBack custom action). */
internal class ChatRowActions(
    val canWhisper: Boolean,
    val onWhisper: (userId: String, name: String) -> Unit,
    val onHide: (userId: String, name: String) -> Unit,
    val onReport: (ReportTarget) -> Unit
)

/**
 * The Chat tab (spec F14.8): the terms notice, the messages (sticks to the newest while the user
 * is at the bottom; “New messages” otherwise) and the input, or why there is none.
 */
@Composable
internal fun ChatPanel(
    rows: List<ChatRow>,
    myUserId: String,
    isGuest: Boolean,
    muted: Boolean,
    live: Boolean,
    slowDown: Boolean,
    whisperTarget: WhisperTarget?,
    actions: ChatRowActions,
    onSend: (String) -> Boolean,
    onCancelWhisper: () -> Unit,
    onSignIn: () -> Unit,
    onOpenTerms: () -> Unit,
    modifier: Modifier = Modifier
) {
    val listState = rememberLazyListState()
    val scope = rememberCoroutineScope()
    var stick by remember { mutableStateOf(true) }
    var newMessages by remember { mutableStateOf(false) }

    // At the end of every scroll (the user's or the app's): stick to the bottom when there.
    LaunchedEffect(listState) {
        snapshotFlow { listState.isScrollInProgress }
            .drop(1)
            .filter { !it }
            .collect {
                stick = !listState.canScrollForward
                if (stick) newMessages = false
            }
    }
    val lastSeq = rows.lastOrNull()?.seq
    LaunchedEffect(lastSeq) {
        if (lastSeq == null) return@LaunchedEffect
        if (stick) listState.scrollToItem(rows.size) else newMessages = true
    }

    Column(modifier) {
        Box(
            modifier = Modifier
                .weight(1f)
                .fillMaxWidth()
        ) {
            LazyColumn(
                state = listState,
                contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
                modifier = Modifier.fillMaxSize()
            ) {
                item(key = "notice", contentType = "notice") { TermsNotice(onOpenTerms) }
                items(rows, key = { it.seq }, contentType = { it::class.simpleName }) { row ->
                    when (row) {
                        is ChatRow.Message -> MessageRow(row, isMe = row.userId == myUserId, actions = actions)
                        is ChatRow.Whisper -> WhisperRow(row, actions = actions)
                        is ChatRow.System -> SystemRow(row.text)
                    }
                }
            }
            if (newMessages) {
                SmallFloatingActionButton(
                    onClick = {
                        newMessages = false
                        stick = true
                        scope.launch { listState.animateScrollToItem(rows.size) }
                    },
                    modifier = Modifier
                        .align(Alignment.BottomCenter)
                        .padding(bottom = 8.dp)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.padding(horizontal = 12.dp)
                    ) {
                        Icon(Icons.Filled.KeyboardArrowDown, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(4.dp))
                        Text("New messages", style = MaterialTheme.typography.labelLarge)
                    }
                }
            }
        }
        when {
            isGuest -> Button(
                onClick = onSignIn,
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 12.dp, vertical = 8.dp)
                    .heightIn(min = 48.dp)
            ) {
                Text("Sign in to chat")
            }
            else -> ChatInput(
                muted = muted,
                live = live,
                slowDown = slowDown,
                whisperTarget = whisperTarget,
                onSend = onSend,
                onCancelWhisper = onCancelWhisper
            )
        }
    }
}

@Composable
private fun TermsNotice(onOpenTerms: () -> Unit) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHigh, RoundedCornerShape(8.dp))
            .padding(start = 12.dp, end = 4.dp, top = 8.dp, bottom = 2.dp)
    ) {
        Text(
            text = RoomTexts.TERMS_NOTICE,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant
        )
        TextButton(onClick = onOpenTerms) { Text("Read the Terms of Service") }
    }
}

/** “10:42 PM” or “22:42”, as the phone shows times. */
@Composable
private fun rememberTimeText(seconds: Double): String {
    val context = LocalContext.current
    return remember(seconds, context) { timeText(context, seconds) }
}

private fun timeText(context: Context, seconds: Double): String =
    DateFormat.getTimeFormat(context).format(Date((seconds * 1000).toLong()))

/** A chat message: photo, name, time and text (plain, line breaks kept). Long press: the menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun MessageRow(row: ChatRow.Message, isMe: Boolean, actions: ChatRowActions) {
    val context = LocalContext.current
    val time = rememberTimeText(row.time)
    var menu by remember { mutableStateOf(false) }
    val items = rowMenu(
        context = context,
        name = row.name,
        userId = row.userId,
        text = row.text,
        timeSeconds = row.time,
        isOther = !isMe,
        actions = actions
    )
    Box {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .pointerInput(Unit) { detectTapGestures(onLongPress = { menu = true }) }
                .clearAndSetSemantics {
                    contentDescription = "${row.name}, $time: ${row.text}"
                    customActions = items.map { (label, action) -> CustomAccessibilityAction(label) { action(); true } }
                }
                .padding(vertical = 2.dp),
            verticalAlignment = Alignment.Top
        ) {
            Avatar(pictureUrl = row.picture, name = row.name, size = 32.dp)
            Spacer(Modifier.width(8.dp))
            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = row.name,
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.Bold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.weight(1f, fill = false)
                    )
                    Spacer(Modifier.width(8.dp))
                    Text(time, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                Text(row.text, style = MaterialTheme.typography.bodyMedium)
            }
        }
        RowMenu(expanded = menu, items = items, onDismiss = { menu = false })
    }
}

/** A whisper, tinted: tap whispers back to the other person; long press: the menu. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun WhisperRow(row: ChatRow.Whisper, actions: ChatRowActions) {
    val context = LocalContext.current
    val time = rememberTimeText(row.time)
    var menu by remember { mutableStateOf(false) }
    val items = rowMenu(
        context = context,
        name = row.fromName,
        userId = row.fromUserId,
        text = row.text,
        timeSeconds = row.time,
        isOther = !row.mine,
        actions = actions
    )
    val shown = if (row.mine) "Whisper to ${row.toName}: ${row.text}" else "Whisper from ${row.fromName}: ${row.text}"
    val spoken = if (row.mine) "Whisper to ${row.toName}, $time: ${row.text}" else "Whisper from ${row.fromName}, $time: ${row.text}"
    val reply = if (actions.canWhisper) ({ actions.onWhisper(row.otherUserId, row.otherName) }) else null
    Box {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                .then(
                    if (reply != null) {
                        Modifier.combinedClickable(
                            onClickLabel = "Whisper to ${row.otherName}",
                            onLongClick = { menu = true },
                            onClick = reply
                        )
                    } else {
                        Modifier.pointerInput(Unit) { detectTapGestures(onLongPress = { menu = true }) }
                    }
                )
                .semantics(mergeDescendants = true) {
                    contentDescription = spoken
                    customActions = items.map { (label, action) -> CustomAccessibilityAction(label) { action(); true } }
                }
                .padding(horizontal = 10.dp, vertical = 6.dp)
        ) {
            Text(
                text = shown,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.clearAndSetSemantics {}
            )
            Text(
                text = time,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSecondaryContainer,
                modifier = Modifier.clearAndSetSemantics {}
            )
        }
        RowMenu(expanded = menu, items = items, onDismiss = { menu = false })
    }
}

@Composable
private fun SystemRow(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = TextAlign.Center,
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 2.dp)
    )
}

/**
 * The long-press menu of a chat or whisper row (spec F14.8): “Whisper to <name>”, “Copy text”,
 * “Hide messages from <name>”, “Report message…” as they apply ([isOther]: someone else wrote it).
 */
private fun rowMenu(
    context: Context,
    name: String,
    userId: String,
    text: String,
    timeSeconds: Double,
    isOther: Boolean,
    actions: ChatRowActions
): List<Pair<String, () -> Unit>> = buildList {
    if (isOther && actions.canWhisper) add("Whisper to $name" to { actions.onWhisper(userId, name) })
    add("Copy text" to { copyText(context, text) })
    if (isOther) {
        add("Hide messages from $name" to { actions.onHide(userId, name) })
        add("Report message…" to { actions.onReport(ReportTarget(userId, name, text, (timeSeconds * 1000).toLong())) })
    }
}

private fun copyText(context: Context, text: String) {
    context.getSystemService(ClipboardManager::class.java)?.setPrimaryClip(ClipData.newPlainText("Chat message", text))
}

@Composable
private fun RowMenu(expanded: Boolean, items: List<Pair<String, () -> Unit>>, onDismiss: () -> Unit) {
    DropdownMenu(expanded = expanded, onDismissRequest = onDismiss) {
        items.forEach { (label, action) ->
            DropdownMenuItem(
                text = { Text(label) },
                onClick = {
                    onDismiss()
                    action()
                }
            )
        }
    }
}

/**
 * The input (spec F14.8): whisper mode, the 500-character limit (count from 450), Send (on the
 * keyboard too) and the slow-down line; for a muted user a disabled field with the reason.
 */
@Composable
private fun ChatInput(
    muted: Boolean,
    live: Boolean,
    slowDown: Boolean,
    whisperTarget: WhisperTarget?,
    onSend: (String) -> Boolean,
    onCancelWhisper: () -> Unit
) {
    var text by rememberSaveable { mutableStateOf("") }
    val canSend = !muted && live && !slowDown && text.isNotBlank()
    val send: () -> Unit = {
        if (canSend && onSend(text)) text = ""
    }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainer)
            .padding(start = 12.dp, end = 4.dp, top = 6.dp, bottom = 6.dp)
    ) {
        if (whisperTarget != null && !muted) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                modifier = Modifier
                    .background(MaterialTheme.colorScheme.secondaryContainer, RoundedCornerShape(8.dp))
                    .padding(start = 10.dp)
            ) {
                Text(
                    text = "Whisper to ${whisperTarget.name}",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSecondaryContainer,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                IconButton(onClick = onCancelWhisper) {
                    Icon(Icons.Filled.Close, contentDescription = "Cancel whisper")
                }
            }
            Spacer(Modifier.size(4.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            OutlinedTextField(
                value = text,
                onValueChange = { text = it.take(RoomViewModel.MAX_CHAT_LENGTH) },
                placeholder = { Text("Type a message…") },
                enabled = !muted,
                maxLines = 4,
                supportingText = when {
                    muted -> { { Text(RoomTexts.MUTED) } }
                    text.length >= COUNTER_FROM -> { { Text("${text.length} / ${RoomViewModel.MAX_CHAT_LENGTH}") } }
                    else -> null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send),
                keyboardActions = KeyboardActions(onSend = { send() }),
                modifier = Modifier.weight(1f)
            )
            IconButton(onClick = { send() }, enabled = canSend) {
                Icon(Icons.AutoMirrored.Filled.Send, contentDescription = "Send")
            }
        }
        if (slowDown && !muted) {
            Text(
                text = RoomTexts.SLOW_DOWN,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                modifier = Modifier
                    .padding(top = 2.dp)
                    .semantics { liveRegion = LiveRegionMode.Polite }
            )
        }
    }
}

private const val COUNTER_FROM = 450
