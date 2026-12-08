package com.watchwhatwhere.app.ui.screens.rooms

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.data.rooms.RoomPermissions
import com.watchwhatwhere.app.data.rooms.RoomPerson
import com.watchwhatwhere.app.ui.components.Avatar
import com.watchwhatwhere.app.ui.theme.Dimens

/** What can be done to [person] from the People tab (spec F14.11); empty: the row isn't clickable. */
internal data class PersonActions(
    val whisper: Boolean,
    val makeHost: Boolean,
    val moderate: Boolean,
    val hideOrReport: Boolean
) {
    val any: Boolean get() = whisper || makeHost || moderate || hideOrReport

    companion object {
        fun of(person: RoomPerson, permissions: RoomPermissions): PersonActions = PersonActions(
            whisper = !person.isMe && !person.isGuest && permissions.canChat,
            makeHost = permissions.canMakeHost(person.userId),
            moderate = permissions.canActOn(person.userId, person.isOwner, person.rank),
            hideOrReport = !person.isMe && !person.isGuest
        )
    }
}

/** The People tab: everyone online once, owner first (spec F14.11). */
@Composable
internal fun PeoplePanel(
    people: List<RoomPerson>,
    permissions: RoomPermissions,
    onPerson: (String) -> Unit,
    modifier: Modifier = Modifier
) {
    LazyColumn(
        contentPadding = PaddingValues(vertical = 4.dp),
        modifier = modifier
    ) {
        items(people, key = { it.userId }) { person ->
            val actions = PersonActions.of(person, permissions)
            PersonRow(person = person, onOpen = if (actions.any) ({ onPerson(person.userId) }) else null)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonRow(person: RoomPerson, onOpen: (() -> Unit)?) {
    // One item for TalkBack: “<name>, <tags>, active host”, opening the actions when there are any.
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .clearAndSetSemantics {
                contentDescription = person.description
                if (onOpen != null) {
                    role = Role.Button
                    onClick(label = "Actions") {
                        onOpen()
                        true
                    }
                }
            }
    ) {
        PersonRowContent(person, onOpen)
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PersonRowContent(person: RoomPerson, onOpen: (() -> Unit)?) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .then(if (onOpen != null) Modifier.clickable(onClick = onOpen) else Modifier)
            .padding(horizontal = 12.dp, vertical = 6.dp)
    ) {
        Avatar(pictureUrl = person.picture, name = person.name, size = 40.dp)
        Spacer(Modifier.width(12.dp))
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = person.displayName,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = if (person.isMe) FontWeight.SemiBold else FontWeight.Normal,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            val tags = person.tags
            if (tags.isNotEmpty() || person.isActiveHost || person.isHidden) {
                FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    if (person.isActiveHost) {
                        // The crown is decorative; the text says it.
                        Text(
                            text = "👑 Active host",
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.primary
                        )
                    }
                    tags.forEach { tag ->
                        Text(tag, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    if (person.isHidden) {
                        Text("Messages hidden", style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.error)
                    }
                }
            }
        }
    }
}

/**
 * The actions for someone in the People tab, as a bottom sheet titled with their name: only
 * those that apply. Ban and Kick ask first.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun PersonSheet(
    person: RoomPerson,
    permissions: RoomPermissions,
    live: Boolean,
    onWhisper: () -> Unit,
    onMakeHost: () -> Unit,
    onRole: (role: String, value: Boolean) -> Unit,
    onKick: () -> Unit,
    onHide: () -> Unit,
    onShow: () -> Unit,
    onReport: () -> Unit,
    onDismiss: () -> Unit
) {
    val actions = PersonActions.of(person, permissions)
    var confirm by rememberSaveable { mutableStateOf<String?>(null) }
    val sheetState = rememberBottomSheetState(initialValue = SheetValue.Hidden)
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(bottom = 16.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxWidth()
            ) {
                Text(
                    text = person.displayName,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .padding(horizontal = 24.dp, vertical = 8.dp)
                        .semantics { heading() }
                )
                if (actions.whisper) SheetAction("Whisper", enabled = live, onClick = onWhisper)
                if (actions.makeHost) SheetAction("Make active host", enabled = live, onClick = onMakeHost)
                if (actions.moderate) {
                    SheetSwitch("Approved host", person.flags.isHost, enabled = live) { onRole("ishost", it) }
                    SheetSwitch("Moderator", person.flags.isMod, enabled = live) { onRole("ismod", it) }
                    SheetSwitch("Muted", person.flags.isMuted, enabled = live) { onRole("ismuted", it) }
                    SheetSwitch("Banned", person.flags.isBanned, enabled = live) { value ->
                        if (value) {
                            confirm = CONFIRM_BAN
                        } else {
                            onRole("isbanned", false)
                        }
                    }
                    SheetAction("Kick", enabled = live, danger = true) { confirm = CONFIRM_KICK }
                }
                if (actions.hideOrReport) {
                    if (person.isHidden) SheetAction("Show messages from ${person.name}", onClick = onShow)
                    else SheetAction("Hide messages from ${person.name}", onClick = onHide)
                    SheetAction("Report ${person.name}…", onClick = onReport)
                }
            }
        }
    }

    when (confirm) {
        CONFIRM_BAN -> ConfirmDialog(
            text = "Ban ${person.name}? They're removed from the room and can't join again until unbanned.",
            confirmLabel = "Ban",
            onConfirm = {
                confirm = null
                onRole("isbanned", true)
            },
            onDismiss = { confirm = null }
        )
        CONFIRM_KICK -> ConfirmDialog(
            text = "Kick ${person.name} out of the room? They can join again.",
            confirmLabel = "Kick",
            onConfirm = {
                confirm = null
                onKick()
            },
            onDismiss = { confirm = null }
        )
    }
}

private const val CONFIRM_BAN = "ban"
private const val CONFIRM_KICK = "kick"

@Composable
internal fun ConfirmDialog(text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text) },
        confirmButton = { TextButton(onClick = onConfirm) { Text(confirmLabel) } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}

@Composable
private fun SheetAction(label: String, enabled: Boolean = true, danger: Boolean = false, onClick: () -> Unit) {
    Text(
        text = label,
        style = MaterialTheme.typography.bodyLarge,
        color = when {
            !enabled -> MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA)
            danger -> MaterialTheme.colorScheme.error
            else -> MaterialTheme.colorScheme.onSurface
        },
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .clickable(enabled = enabled, role = Role.Button, onClick = onClick)
            .padding(horizontal = 24.dp, vertical = 12.dp)
    )
}

/** A role switch: the whole row toggles it; TalkBack reads it as a switch with its state. */
@Composable
private fun SheetSwitch(label: String, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    Row(
        verticalAlignment = Alignment.CenterVertically,
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onChange)
            .padding(horizontal = 24.dp, vertical = 4.dp)
    ) {
        Text(
            text = label,
            style = MaterialTheme.typography.bodyLarge,
            color = if (enabled) Color.Unspecified else MaterialTheme.colorScheme.onSurface.copy(alpha = DISABLED_ALPHA),
            modifier = Modifier.weight(1f)
        )
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}

private const val DISABLED_ALPHA = 0.38f
