package com.watchwhatwhere.app.ui.screens.rooms

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.filled.VisibilityOff
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.input.VisualTransformation
import androidx.compose.ui.unit.dp
import com.watchwhatwhere.app.data.rooms.HostMode
import com.watchwhatwhere.app.data.rooms.RoomForm
import com.watchwhatwhere.app.data.rooms.RoomForms

/**
 * The fields of “Create a room” and “Room settings” (spec F14.5, F14.12): name, description,
 * who can join, the password of a private room and the host mode. Limits are enforced as the
 * user types; [nameError] and [passwordError] show under their fields.
 */
@Composable
internal fun RoomFormFields(
    form: RoomForm,
    password: String,
    passwordPlaceholder: String,
    nameError: String?,
    passwordError: String?,
    enabled: Boolean,
    onForm: (RoomForm) -> Unit,
    onPassword: (String) -> Unit
) {
    Column(modifier = Modifier.fillMaxWidth()) {
        OutlinedTextField(
            value = form.name,
            onValueChange = { onForm(form.copy(name = it.take(RoomForms.NAME_MAX))) },
            label = { Text("Room name") },
            placeholder = { Text("Movie Night…") },
            singleLine = true,
            enabled = enabled,
            isError = nameError != null,
            supportingText = nameError?.let { error ->
                { Text(error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
            },
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Next),
            modifier = Modifier.fillMaxWidth()
        )
        Spacer(Modifier.height(8.dp))
        OutlinedTextField(
            value = form.description,
            onValueChange = { onForm(form.copy(description = it.take(RoomForms.DESCRIPTION_MAX))) },
            label = { Text("Description") },
            placeholder = { Text("What are we watching?") },
            minLines = 3,
            maxLines = 3,
            enabled = enabled,
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
            modifier = Modifier.fillMaxWidth()
        )

        Spacer(Modifier.height(16.dp))
        FormHeading("Who can join")
        Column(Modifier.selectableGroup()) {
            ChoiceRow(
                text = "Public — Anyone can join",
                selected = !form.isPrivate,
                enabled = enabled,
                onSelect = { onForm(form.copy(isPrivate = false)) }
            )
            ChoiceRow(
                text = "Private — Password required",
                selected = form.isPrivate,
                enabled = enabled,
                onSelect = { onForm(form.copy(isPrivate = true)) }
            )
        }
        if (form.isPrivate) {
            Spacer(Modifier.height(8.dp))
            PasswordField(
                value = password,
                label = "Password",
                placeholder = passwordPlaceholder,
                error = passwordError,
                enabled = enabled,
                imeAction = ImeAction.Done,
                onValueChange = { onPassword(it.take(RoomForms.PASSWORD_MAX)) }
            )
        }

        Spacer(Modifier.height(16.dp))
        FormHeading("Host mode")
        Column(Modifier.selectableGroup()) {
            HostMode.entries.forEach { mode ->
                ChoiceRow(
                    text = mode.label,
                    selected = form.hostMode == mode,
                    enabled = enabled,
                    onSelect = { onForm(form.copy(hostMode = mode)) }
                )
            }
        }
    }
}

/**
 * A password field with a show/hide toggle; what it holds is never saved.
 *
 * The room forms keep their fields as String state, and a String field can only be masked with
 * VisualTransformation, which Compose deprecates in favour of the TextFieldState-based
 * OutlinedSecureTextField: the deprecation is suppressed here alone.
 */
@Suppress("DEPRECATION")
@Composable
internal fun PasswordField(
    value: String,
    label: String,
    placeholder: String?,
    error: String?,
    enabled: Boolean,
    imeAction: ImeAction,
    onValueChange: (String) -> Unit,
    modifier: Modifier = Modifier,
    onDone: (() -> Unit)? = null
) {
    var visible by remember { mutableStateOf(false) }
    OutlinedTextField(
        value = value,
        onValueChange = onValueChange,
        label = { Text(label) },
        placeholder = placeholder?.let { { Text(it) } },
        singleLine = true,
        enabled = enabled,
        isError = error != null,
        supportingText = error?.let { text ->
            { Text(text, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }) }
        },
        visualTransformation = if (visible) VisualTransformation.None else PasswordVisualTransformation(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, imeAction = imeAction),
        keyboardActions = KeyboardActions(onDone = { onDone?.invoke() }),
        trailingIcon = {
            IconButton(onClick = { visible = !visible }) {
                Icon(
                    imageVector = if (visible) Icons.Filled.VisibilityOff else Icons.Filled.Visibility,
                    contentDescription = if (visible) "Hide password" else "Show password"
                )
            }
        },
        modifier = modifier.fillMaxWidth()
    )
}

@Composable
private fun FormHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleSmall,
        color = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier
            .padding(vertical = 4.dp)
            .semantics { heading() }
    )
}

/** One radio choice: the whole row selects it (48 dp or taller). */
@Composable
private fun ChoiceRow(text: String, selected: Boolean, enabled: Boolean, onSelect: () -> Unit) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .selectable(selected = selected, enabled = enabled, role = Role.RadioButton, onClick = onSelect)
            .padding(vertical = 4.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        RadioButton(selected = selected, onClick = null, enabled = enabled)
        Spacer(Modifier.width(8.dp))
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            modifier = Modifier.weight(1f)
        )
    }
}
