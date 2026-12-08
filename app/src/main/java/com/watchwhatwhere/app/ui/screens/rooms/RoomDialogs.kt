package com.watchwhatwhere.app.ui.screens.rooms

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Block
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MicOff
import androidx.compose.material.icons.outlined.Movie
import androidx.compose.material.icons.outlined.Shield
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.watchwhatwhere.app.data.rooms.ListedMember
import com.watchwhatwhere.app.data.rooms.RoomForm
import com.watchwhatwhere.app.data.rooms.RoomPermissions
import com.watchwhatwhere.app.data.rooms.RoomRules
import com.watchwhatwhere.app.ui.theme.Dimens

/** The owner's “Room settings” sheet (spec F14.12): the create fields filled in, Save and Delete room. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun RoomSettingsSheet(
    sheet: SettingsSheet,
    roomName: String,
    online: Boolean,
    onForm: (RoomForm) -> Unit,
    onPassword: (String) -> Unit,
    onSave: () -> Unit,
    onDelete: () -> Unit,
    onConfirmDelete: () -> Unit,
    onCancelDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    ModalBottomSheet(onDismissRequest = onDismiss, sheetState = sheetState) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .verticalScroll(rememberScrollState())
                .padding(start = 24.dp, end = 24.dp, bottom = 24.dp),
            horizontalAlignment = Alignment.CenterHorizontally
        ) {
            Column(
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxWidth()
            ) {
                Text(
                    text = "Room settings",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .semantics { heading() }
                )
                RoomFormFields(
                    form = sheet.form,
                    password = sheet.password,
                    passwordPlaceholder = if (sheet.wasPrivate) "Leave blank to keep the current password" else "Room password",
                    nameError = sheet.nameError,
                    passwordError = sheet.passwordError,
                    enabled = !sheet.busy,
                    onForm = onForm,
                    onPassword = onPassword
                )
                sheet.error?.let { error ->
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }
                Spacer(Modifier.height(16.dp))
                Button(
                    onClick = onSave,
                    enabled = online && !sheet.busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (sheet.saving) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Save")
                }
                Spacer(Modifier.height(24.dp))
                TextButton(
                    onClick = onDelete,
                    enabled = online && !sheet.busy,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (sheet.deleting) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Delete room", color = MaterialTheme.colorScheme.error)
                }
            }
        }
    }
    if (sheet.confirmDelete) {
        ConfirmDialog(
            text = "Delete “$roomName”? This can't be undone.",
            confirmLabel = "Delete",
            onConfirm = onConfirmDelete,
            onDismiss = onCancelDelete
        )
    }
}

/**
 * The moderators' Members panel (spec F14.11), full screen: filter chips, one page of 20
 * members with their tags, and the role toggles on the rows the user may change.
 */
@OptIn(ExperimentalMaterial3Api::class, ExperimentalLayoutApi::class)
@Composable
internal fun MembersDialog(
    panel: MembersPanel,
    permissions: RoomPermissions,
    live: Boolean,
    onFilter: (String) -> Unit,
    onPage: (Int) -> Unit,
    onRetry: () -> Unit,
    onToggle: (userId: String, role: String, value: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    var confirmBan by rememberSaveable { mutableStateOf<String?>(null) }
    Dialog(onDismissRequest = onDismiss, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        Surface(modifier = Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
            Column(modifier = Modifier.fillMaxSize()) {
                TopAppBar(
                    title = { Text("Members", modifier = Modifier.semantics { heading() }) },
                    navigationIcon = {
                        IconButton(onClick = onDismiss) { Icon(Icons.Filled.Close, contentDescription = "Close") }
                    },
                    windowInsets = WindowInsets(0, 0, 0, 0)
                )
                FlowRow(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 12.dp)
                ) {
                    MembersPanel.FILTERS.forEach { (key, label) ->
                        FilterChip(
                            selected = panel.filter == key,
                            onClick = { onFilter(key) },
                            label = { Text(label) }
                        )
                    }
                }
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .weight(1f)
                ) {
                    when {
                        panel.failed -> Column(
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        ) {
                            Text(
                                text = "Couldn't load the members. Try again.",
                                textAlign = TextAlign.Center,
                                modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                            )
                            Spacer(Modifier.height(8.dp))
                            OutlinedButton(onClick = onRetry, enabled = live) { Text("Try again") }
                        }
                        panel.loading && panel.rows.isEmpty() -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                        panel.rows.isEmpty() -> Text(
                            text = "No members found",
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                            modifier = Modifier
                                .align(Alignment.Center)
                                .padding(24.dp)
                        )
                        else -> LazyColumn(
                            contentPadding = PaddingValues(vertical = 8.dp),
                            modifier = Modifier.fillMaxSize()
                        ) {
                            items(panel.rows, key = { it.userId }) { row ->
                                MemberRow(
                                    row = row,
                                    canToggle = permissions.canToggle(row),
                                    enabled = live,
                                    onToggle = { role, value ->
                                        if (role == "isbanned" && value) {
                                            confirmBan = row.userId
                                        } else {
                                            onToggle(row.userId, role, value)
                                        }
                                    }
                                )
                            }
                        }
                    }
                }
                Row(
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 8.dp, vertical = 8.dp)
                ) {
                    TextButton(onClick = { onPage(panel.page - 1) }, enabled = panel.page > 0 && !panel.loading) {
                        Text("Previous")
                    }
                    Text(
                        text = "Page ${panel.page + 1} of ${panel.pages}",
                        textAlign = TextAlign.Center,
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier.weight(1f)
                    )
                    TextButton(onClick = { onPage(panel.page + 1) }, enabled = panel.page + 1 < panel.pages && !panel.loading) {
                        Text("Next")
                    }
                }
            }
        }
    }
    confirmBan?.let { userId ->
        val name = panel.rows.firstOrNull { it.userId == userId }?.name ?: "this member"
        ConfirmDialog(
            text = "Ban $name? They're removed from the room and can't join again until unbanned.",
            confirmLabel = "Ban",
            onConfirm = {
                confirmBan = null
                onToggle(userId, "isbanned", true)
            },
            onDismiss = { confirmBan = null }
        )
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun MemberRow(
    row: ListedMember,
    canToggle: Boolean,
    enabled: Boolean,
    onToggle: (role: String, value: Boolean) -> Unit
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 16.dp, vertical = 6.dp)
    ) {
        Text(
            text = row.name,
            style = MaterialTheme.typography.bodyLarge,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis
        )
        val tags = RoomRules.listedTags(row)
        if (tags.isNotEmpty()) {
            Text(
                text = tags.joinToString(" · "),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        if (canToggle) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                RoleToggle("Approved host", Icons.Outlined.Movie, row.flags.isHost, enabled) { onToggle("ishost", it) }
                RoleToggle("Moderator", Icons.Outlined.Shield, row.flags.isMod, enabled) { onToggle("ismod", it) }
                RoleToggle("Muted", Icons.Filled.MicOff, row.flags.isMuted, enabled) { onToggle("ismuted", it) }
                RoleToggle("Banned", Icons.Filled.Block, row.flags.isBanned, enabled) { onToggle("isbanned", it) }
            }
        }
    }
}

/** An icon toggle labelled for TalkBack, its state read as on or off. */
@Composable
private fun RoleToggle(label: String, icon: ImageVector, checked: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    IconToggleButton(
        checked = checked,
        onCheckedChange = onChange,
        enabled = enabled,
        modifier = Modifier.semantics { stateDescription = if (checked) "On" else "Off" }
    ) {
        Icon(
            imageVector = icon,
            contentDescription = label,
            tint = if (checked) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant
        )
    }
}

/**
 * “Report <name>?” (spec F14.14): reports go through the contact page with the details copied
 * ([onConfirm] copies them and opens it).
 */
@Composable
internal fun ReportDialog(name: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Report $name?") },
        text = {
            Text(
                "Reports go to the WatchWhatWhere team through the contact page. The details are copied, so you can " +
                    "paste them into your message and tell us what's wrong. Room moderators can also mute or ban people."
            )
        },
        confirmButton = { TextButton(onClick = onConfirm) { Text("Copy details and open") } },
        dismissButton = { TextButton(onClick = onDismiss) { Text("Cancel") } }
    )
}
