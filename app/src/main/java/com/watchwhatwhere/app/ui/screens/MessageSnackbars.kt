package com.watchwhatwhere.app.ui.screens

import androidx.activity.compose.LocalActivity
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filterNotNull

/**
 * A screen's [ListsMessage]s in its Snackbar, one after the other ([showMessages]): with an
 * action (Undo, Retry) for a long time, else for a short one. [onShown] uses a message up.
 */
@Composable
internal fun MessageSnackbars(
    messages: Flow<ListsMessage?>,
    snackbarHostState: SnackbarHostState,
    onShown: (ListsMessage) -> Unit
) {
    val activity = LocalActivity.current
    val currentOnShown by rememberUpdatedState(onShown)
    LaunchedEffect(messages, snackbarHostState) {
        showMessages(
            messages = messages,
            show = { message ->
                val label = message.actionLabel
                snackbarHostState.showSnackbar(
                    message = message.text,
                    actionLabel = label,
                    duration = if (label == null) SnackbarDuration.Short else SnackbarDuration.Long
                ) == SnackbarResult.ActionPerformed
            },
            shown = { currentOnShown(it) },
            // The activity is recreated (rotation, or another configuration change): the screen
            // comes straight back and shows the message again.
            keepForRecreation = { activity?.isChangingConfigurations == true }
        )
    }
}

/**
 * Show each message of [messages] in turn: [show] returns true when its action was tapped, and
 * the action then runs. A message is used up ([shown]) once its Snackbar has had its chance:
 * shown to the end, replaced by a newer message, or cut short because the screen left (another
 * screen or tab opened over it), so coming back never shows it again with a stale Undo. Only a
 * screen recreated for a rotation ([keepForRecreation]) keeps it, to show it again.
 */
internal suspend fun showMessages(
    messages: Flow<ListsMessage?>,
    show: suspend (ListsMessage) -> Boolean,
    shown: (ListsMessage) -> Unit,
    keepForRecreation: () -> Boolean
) {
    messages.filterNotNull().collectLatest { message ->
        val acted = try {
            show(message)
        } catch (e: CancellationException) {
            if (!keepForRecreation()) shown(message)
            throw e
        }
        shown(message)
        if (acted) message.onAction?.invoke()
    }
}
