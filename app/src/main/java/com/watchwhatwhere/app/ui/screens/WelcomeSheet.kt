package com.watchwhatwhere.app.ui.screens

import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.layout.ContentScale
import androidx.compose.ui.platform.LocalFocusManager
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.PickedPhoto
import com.watchwhatwhere.app.data.repository.ProfilePhoto
import com.watchwhatwhere.app.data.repository.ProfilePhotoReader
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.ProfileSettingsJson
import com.watchwhatwhere.app.data.repository.accountKey
import com.watchwhatwhere.app.ui.components.Avatar
import com.watchwhatwhere.app.ui.theme.Dimens
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * The welcome step of a new account (spec F12.5): [account] it is for (null: nothing to show),
 * the name and email choice as the user is setting them, and a picked [photo].
 */
data class WelcomeUiState(
    val account: String? = null,
    /** The account's photo now (from the sign-in provider), for the preview. */
    val pictureUrl: String? = null,
    val name: String = "",
    /** Checked at first, as on the website (decision D30). */
    val emailOptIn: Boolean = true,
    val photo: PickedPhoto? = null,
    /** A picked photo is being made ready (resized, encoded). */
    val readingPhoto: Boolean = false,
    val photoError: String? = null,
    val saving: Boolean = false
) {
    /** “Get started” can run: not saving, no photo being prepared, and online (spec §1.4). */
    fun canSave(online: Boolean): Boolean = account != null && !saving && !readingPhoto && online
}

/**
 * Shows a new account's welcome step once, over whatever screen is open (AppNavigation), when
 * [AuthRepository.pendingWelcome] names the signed-in account. Created with the activity, so the
 * fields survive rotation; nothing is kept when the system closes the app (decision D9). The
 * step is dropped when its account signs out or another one signs in.
 */
@HiltViewModel
class WelcomeViewModel @Inject constructor(
    private val authRepository: AuthRepository,
    private val profileRepository: ProfileRepository,
    private val photoReader: ProfilePhotoReader,
    connectivity: NetworkStatus
) : ViewModel() {

    val isOnline: StateFlow<Boolean> = connectivity.isOnline

    private val _state = MutableStateFlow(WelcomeUiState())
    val state: StateFlow<WelcomeUiState> = _state.asStateFlow()

    private val _messages = Channel<String>(Channel.BUFFERED)
    /** Snackbar texts (a failed save). */
    val messages: Flow<String> = _messages.receiveAsFlow()

    private var photoJob: Job? = null
    private var saveJob: Job? = null
    /**
     * The account a running “Get started” save is for. The save goes on when the sheet is closed
     * while it runs (Skip for now, a swipe down or Back); only that account's sign-out, or
     * another account's sign-in, drops it.
     */
    private var savingFor: String? = null

    init {
        viewModelScope.launch {
            combine(authRepository.authState, authRepository.pendingWelcome) { auth, pending -> auth to pending }
                .collect { (auth, pending) ->
                    val user = (auth as? AuthState.Authenticated)?.user
                    val account = user?.let(::accountKey)
                    val shown = _state.value.account
                    // A save under way is dropped when its account signs out or another one signs
                    // in (not while the state isn't known yet).
                    if (savingFor != null && auth !is AuthState.Unknown && account != savingFor) dropSave()
                    when {
                        // A welcome for the account that is signed in: show it (once).
                        user != null && pending != null && account == pending && shown != pending -> {
                            photoJob?.cancel()
                            _state.value = WelcomeUiState(
                                account = pending,
                                pictureUrl = user.picture,
                                name = ProfileSettingsJson.cleanName(user.name)
                            )
                        }
                        // Signed out, or another account (not while the state isn't known yet).
                        shown != null && auth !is AuthState.Unknown && account != shown -> close()
                    }
                }
        }
    }

    fun setName(name: String) {
        if (_state.value.saving) return
        _state.update { it.copy(name = ProfileSettingsJson.cleanName(name)) }
    }

    fun setEmailOptIn(optIn: Boolean) {
        if (_state.value.saving) return
        _state.update { it.copy(emailOptIn = optIn) }
    }

    /** A photo from the picker: made ready off the main thread, sent with “Get started”. */
    fun pickPhoto(uri: Uri) {
        val state = _state.value
        if (state.account == null || state.saving) return
        photoJob?.cancel()
        _state.update { it.copy(readingPhoto = true, photoError = null) }
        photoJob = viewModelScope.launch {
            val photo = photoReader.read(uri)
            _state.update {
                if (it.account != state.account) it
                else if (photo != null) it.copy(readingPhoto = false, photo = photo)
                else it.copy(readingPhoto = false, photoError = ProfilePhoto.UNUSABLE)
            }
        }
    }

    /**
     * “Get started”: one updateprofile with the name, the email choice and the photo, then the
     * step closes whatever the result. Saved: the session is checked again (the Account header
     * shows the new name and photo). Not saved: where to change it later (an app-wide Snackbar).
     * Both also follow when the sheet was closed while the request ran, as long as the account
     * that sent it is still signed in.
     */
    fun getStarted() {
        val state = _state.value
        val account = state.account ?: return
        if (!state.canSave(isOnline.value)) return
        _state.update { it.copy(saving = true) }
        savingFor = account
        saveJob = viewModelScope.launch {
            val result = profileRepository.saveWelcome(state.name, state.emailOptIn, state.photo?.base64)
            savingFor = null
            saveJob = null
            // Its account signed out, or another one signed in, as the reply came: nothing follows
            // (the sign-out closes the sheet).
            if (signedInAccount() != account) return@launch
            authRepository.welcomeDone(account)
            // Still open (not closed while it saved): it closes now.
            if (_state.value.account == account) {
                photoJob?.cancel()
                _state.value = WelcomeUiState()
            }
            if (result.isSuccess) {
                authRepository.recheckSession()
            } else {
                _messages.trySend(SAVE_FAILED)
            }
        }
    }

    /**
     * “Skip for now”, a swipe down or Back: closed without a request; it doesn't come back. Also
     * while “Get started” saves, as on the website: that request goes on (see [getStarted]).
     */
    fun skip() {
        val account = _state.value.account ?: return
        authRepository.welcomeDone(account)
        photoJob?.cancel()
        _state.value = WelcomeUiState()
    }

    /** Its account signed out or another one signed in: the step and its save are dropped. */
    private fun close() {
        photoJob?.cancel()
        dropSave()
        _state.value = WelcomeUiState()
    }

    private fun dropSave() {
        saveJob?.cancel()
        saveJob = null
        savingFor = null
    }

    private fun signedInAccount(): String? =
        (authRepository.authState.value as? AuthState.Authenticated)?.user?.let(::accountKey)

    companion object {
        /** The app-wide Snackbar after a “Get started” that wasn't saved (spec F12.5). */
        const val SAVE_FAILED = "Couldn't save your profile. You can change it any time in Account > Edit profile."
    }
}

/**
 * The welcome step (spec F12.5) as a bottom sheet: a photo, the display name and the email
 * choice, “Get started” and “Skip for now”. “Skip for now”, a swipe down and Back close it at
 * any time, also while it saves (the save then goes on without it).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WelcomeSheet(
    state: WelcomeUiState,
    online: Boolean,
    onName: (String) -> Unit,
    onEmailOptIn: (Boolean) -> Unit,
    onPickPhoto: (Uri) -> Unit,
    onGetStarted: () -> Unit,
    onSkip: () -> Unit
) {
    val focusManager = LocalFocusManager.current
    // A swipe down, a tap outside or Back skip it (onDismissRequest), also while it saves.
    val sheetState = rememberBottomSheetState(
        initialValue = SheetValue.Hidden,
        enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded)
    )
    // The system photo picker: images only, no storage permission.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) onPickPhoto(uri)
    }

    ModalBottomSheet(
        onDismissRequest = onSkip,
        sheetState = sheetState
    ) {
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
                    .fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                // Decorative.
                Text(
                    text = "🎬",
                    style = MaterialTheme.typography.displaySmall,
                    modifier = Modifier.clearAndSetSemantics {}
                )
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Welcome to WatchWhatWhere!",
                    style = MaterialTheme.typography.headlineSmall,
                    textAlign = TextAlign.Center,
                    modifier = Modifier.semantics { heading() }
                )
                Spacer(Modifier.height(4.dp))
                Text(
                    text = "Let's set up your profile — you can change this anytime",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )

                Spacer(Modifier.height(20.dp))
                Box(contentAlignment = Alignment.Center) {
                    val picked = state.photo
                    if (picked != null) {
                        val bitmap = remember(picked) { picked.preview.asImageBitmap() }
                        Image(
                            bitmap = bitmap,
                            contentDescription = null,
                            contentScale = ContentScale.Crop,
                            modifier = Modifier
                                .size(96.dp)
                                .clip(CircleShape)
                        )
                    } else {
                        Avatar(pictureUrl = state.pictureUrl, name = state.name, size = 96.dp)
                    }
                    if (state.readingPhoto) CircularProgressIndicator()
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(
                    onClick = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    enabled = !state.saving && !state.readingPhoto
                ) {
                    Icon(Icons.Outlined.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Add photo")
                }
                state.photoError?.let { error ->
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = error,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.error,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite }
                    )
                }

                Spacer(Modifier.height(16.dp))
                OutlinedTextField(
                    value = state.name,
                    onValueChange = onName,
                    label = { Text("Display name") },
                    placeholder = { Text("What should we call you?") },
                    singleLine = true,
                    enabled = !state.saving,
                    keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                    keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                    modifier = Modifier.fillMaxWidth()
                )

                Spacer(Modifier.height(12.dp))
                // One item for TalkBack (a checkbox), read without the emoji; the whole row toggles it.
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(RoundedCornerShape(8.dp))
                        .background(MaterialTheme.colorScheme.surfaceContainerHigh)
                        .toggleable(
                            value = state.emailOptIn,
                            enabled = !state.saving,
                            role = Role.Checkbox,
                            onValueChange = onEmailOptIn
                        )
                        .semantics {
                            contentDescription = "Keep me in the loop! Send me the latest picks, new features, and exclusive offers"
                        }
                        .heightIn(min = 56.dp)
                        .padding(horizontal = 4.dp, vertical = 4.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Checkbox(checked = state.emailOptIn, onCheckedChange = null, enabled = !state.saving)
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "🍿 Keep me in the loop! Send me the latest picks, new features, and exclusive offers",
                        style = MaterialTheme.typography.bodyMedium,
                        modifier = Modifier
                            .weight(1f)
                            .padding(vertical = 8.dp, horizontal = 4.dp)
                            .clearAndSetSemantics {}
                    )
                }

                Spacer(Modifier.height(20.dp))
                Button(
                    onClick = onGetStarted,
                    enabled = state.canSave(online),
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text(if (state.saving) "Saving…" else "Get started")
                }
                Spacer(Modifier.height(4.dp))
                // Always works, also while Get started saves (spec F12.5).
                TextButton(
                    onClick = onSkip,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Skip for now")
                }
            }
        }
    }
}
