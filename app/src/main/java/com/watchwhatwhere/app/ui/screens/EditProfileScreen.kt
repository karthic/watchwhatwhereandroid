package com.watchwhatwhere.app.ui.screens

import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.PickVisualMediaRequest
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.Image
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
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
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.outlined.AddAPhoto
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.UserInfo
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.ListLinks
import com.watchwhatwhere.app.data.repository.PickedPhoto
import com.watchwhatwhere.app.data.repository.ProfileForm
import com.watchwhatwhere.app.data.repository.ProfilePhoto
import com.watchwhatwhere.app.data.repository.ProfilePhotoReader
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.ProfileSettings
import com.watchwhatwhere.app.data.repository.ProfileSettingsJson
import com.watchwhatwhere.app.data.repository.accountKey
import com.watchwhatwhere.app.data.repository.isNetworkError
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.Avatar
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Edit profile (spec F12.2): [settings] as loaded from the site, [saved] the form as the site
 * has it, [form] as the user is editing it, and a newly picked [photo] (sent with the next Save).
 */
data class EditProfileUiState(
    val loading: Boolean = true,
    val loadError: Throwable? = null,
    val settings: ProfileSettings? = null,
    val saved: ProfileForm? = null,
    val form: ProfileForm? = null,
    val photo: PickedPhoto? = null,
    /** A picked photo is being made ready (resized, encoded). */
    val readingPhoto: Boolean = false,
    /** Why the picked photo can't be used, shown under it. */
    val photoError: String? = null,
    val saving: Boolean = false
) {
    /** Loaded: the form shows. */
    val ready: Boolean get() = settings != null && saved != null && form != null

    /** Something would change on the site: a new photo, or a field that differs from [saved]. */
    val changed: Boolean
        get() {
            val editing = form ?: return false
            val onSite = saved ?: return false
            return settings != null && (photo != null || editing.differsFrom(onSite))
        }

    /** Save is offered: something changed, the name isn't blank, nothing is running, online. */
    fun canSave(online: Boolean): Boolean =
        changed && form?.nameIsBlank == false && !saving && !readingPhoto && online

    /** What Back (the arrow, the system and predictive Back) does now. */
    val back: EditProfileBack
        get() = when {
            saving -> EditProfileBack.WAIT
            changed -> EditProfileBack.CONFIRM
            else -> EditProfileBack.LEAVE
        }
}

/** What Back does on Edit profile (spec F12.2). */
enum class EditProfileBack {
    /**
     * A Save is running: nothing until the site answers. Leaving would cancel the request half
     * sent, while the site may still store some of it, and its answer (“Saved.”, the session
     * check that updates the Account screen) would never come.
     */
    WAIT,

    /** Something would be lost: “Discard changes?” first. */
    CONFIRM,
    LEAVE
}

/**
 * Edit profile: the account's name, photo, watch/seen list privacy and email opt-in, saved with
 * one updateprofile (spec F12). The form survives rotation and the system closing the app (a
 * picked photo only rotation, decision D8). It belongs to the account that was signed in when it
 * opened: when that account signs out or another one signs in, everything is dropped and the
 * screen closes ([closed]).
 */
@HiltViewModel
class EditProfileViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val profileRepository: ProfileRepository,
    private val authRepository: AuthRepository,
    private val photoReader: ProfilePhotoReader,
    connectivity: NetworkStatus
) : ViewModel() {

    /** Save changes the site's data: offered only online (spec §1.4). */
    val isOnline: StateFlow<Boolean> = connectivity.isOnline

    /** The account this screen edits (kept with the form when the system closes the app). */
    private val account: String? = savedStateHandle.get<String>(KEY_ACCOUNT)
        ?: signedInUser()?.let(::accountKey)?.also { savedStateHandle[KEY_ACCOUNT] = it }

    private val _state = MutableStateFlow(EditProfileUiState(form = restoreDraft()))
    val state: StateFlow<EditProfileUiState> = _state.asStateFlow()

    private val _closed = MutableStateFlow(account == null)
    /** The account it was opened for is no longer signed in: the screen closes. */
    val closed: StateFlow<Boolean> = _closed.asStateFlow()

    private val _message = MutableStateFlow<ListsMessage?>(null)
    /** A Snackbar message (“Saved.”, the site's reasons for a refusal, a network error). */
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    /** The account's public hash, for “See your public profile” (null: the site sent none). */
    val profileHash: StateFlow<String?> = authRepository.authState
        .map { ownUser(it)?.hash?.takeIf { hash -> ListLinks.isHash(hash) } }
        .stateIn(viewModelScope, SharingStarted.Eagerly, ownUser(authRepository.authState.value)?.hash?.takeIf { ListLinks.isHash(it) })

    private var loadJob: Job? = null
    private var saveJob: Job? = null
    private var photoJob: Job? = null

    init {
        viewModelScope.launch {
            authRepository.authState
                .filter { it !is AuthState.Unknown }
                .collect { if (ownUser(it) == null) close() }
        }
        // Back online: load again when the connection was what failed.
        viewModelScope.launch {
            isOnline.drop(1).filter { it }.collect {
                if (_state.value.loadError?.isNetworkError() == true) load()
            }
        }
        load()
    }

    /** Load the profile (also the error screen's Try Again). A draft from before is kept. */
    fun load() {
        if (_closed.value || loadJob?.isActive == true) return
        _state.update { it.copy(loading = true, loadError = null) }
        loadJob = viewModelScope.launch {
            val result = profileRepository.getProfileSettings()
            if (_closed.value) return@launch
            result.fold(
                onSuccess = { settings -> showLoaded(withProvider(settings), keepDraft = true) },
                onFailure = { e -> _state.update { it.copy(loading = false, loadError = e) } }
            )
        }
    }

    fun setName(name: String) = edit { it.copy(name = ProfileSettingsJson.cleanName(name)) }

    fun setWatchPublic(public: Boolean) = edit { it.copy(watchPublic = public) }

    fun setSeenPublic(public: Boolean) = edit { it.copy(seenPublic = public) }

    fun setEmailOptIn(optIn: Boolean) = edit { it.copy(emailOptIn = optIn) }

    /**
     * A photo from the picker: made ready off the main thread, sent with the next Save. Taken
     * also while the profile is still loading: when the system closed the app while the picker
     * was open, its answer arrives as the screen comes back, before the profile has loaded
     * again, and the loaded form keeps the photo (or why it can't be used, [showLoaded]).
     */
    fun pickPhoto(uri: Uri) = takePhoto { photoReader.read(uri) }

    /** [pickPhoto] with the photo [read] makes ready (null: it can't be used). */
    internal fun takePhoto(read: suspend () -> PickedPhoto?) {
        if (_closed.value || _state.value.saving) return
        photoJob?.cancel()
        _state.update { it.copy(readingPhoto = true, photoError = null) }
        photoJob = viewModelScope.launch {
            val photo = read()
            if (_closed.value) return@launch
            _state.update {
                if (photo != null) it.copy(readingPhoto = false, photo = photo)
                else it.copy(readingPhoto = false, photoError = ProfilePhoto.UNUSABLE)
            }
        }
    }

    /**
     * Save: one updateprofile with every field and the picked photo. Saved: “Saved.”, the form
     * takes the site's values and the session is checked again (the Account screen shows the new
     * name and photo). Refused or failed: the site's reasons (or the network message), and the
     * edits and the photo stay so the user can fix them and save again.
     */
    fun save() {
        val state = _state.value
        val form = state.form ?: return
        if (_closed.value || !state.canSave(isOnline.value)) return
        if (ownUser(authRepository.authState.value) == null) {
            close()
            return
        }
        _state.update { it.copy(saving = true) }
        saveJob = viewModelScope.launch {
            val result = profileRepository.updateProfile(form, state.photo?.base64)
            if (_closed.value) return@launch
            result.fold(
                onSuccess = { settings ->
                    savedStateHandle.remove<Boolean>(KEY_DRAFT)
                    showLoaded(withProvider(settings), keepDraft = false)
                    _message.value = ListsMessage("Saved.")
                    authRepository.recheckSession()
                },
                onFailure = { e ->
                    _state.update { it.copy(saving = false) }
                    _message.value = ListsMessage(e.userMessage())
                }
            )
        }
    }

    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }

    /**
     * The form as [settings] fill it. With [keepDraft], a restored draft wins, and a photo picked
     * meanwhile (or why it can't be used) stays.
     */
    private fun showLoaded(settings: ProfileSettings, keepDraft: Boolean) {
        val saved = settings.form(fallbackName = signedInUser()?.name.orEmpty())
        _state.update {
            it.copy(
                loading = false,
                loadError = null,
                settings = settings,
                saved = saved,
                form = if (keepDraft) it.form ?: saved else saved,
                photo = if (keepDraft) it.photo else null,
                photoError = if (keepDraft) it.photoError else null,
                saving = false
            )
        }
    }

    private fun edit(change: (ProfileForm) -> ProfileForm) {
        val state = _state.value
        val form = state.form ?: return
        if (_closed.value || !state.ready || state.saving) return
        val next = change(form)
        _state.update { it.copy(form = next) }
        saveDraft(next)
    }

    /** The sign-in provider from the session when the profile doesn't name one. */
    private fun withProvider(settings: ProfileSettings): ProfileSettings =
        if (settings.provider != null) settings
        else settings.copy(provider = signedInUser()?.provider?.trim()?.takeIf { it.isNotEmpty() })

    /** Signed out, or another account: drop everything of this one and close. */
    private fun close() {
        if (_closed.value) return
        loadJob?.cancel()
        saveJob?.cancel()
        photoJob?.cancel()
        listOf(KEY_DRAFT, KEY_NAME, KEY_WATCH, KEY_SEEN, KEY_EMAILS).forEach { savedStateHandle.remove<Any>(it) }
        _state.value = EditProfileUiState(loading = false)
        _closed.value = true
    }

    private fun signedInUser(): UserInfo? = (authRepository.authState.value as? AuthState.Authenticated)?.user

    /** The signed-in user when it is the account this screen edits, else null. */
    private fun ownUser(state: AuthState): UserInfo? =
        (state as? AuthState.Authenticated)?.user?.takeIf { account != null && accountKey(it) == account }

    private fun saveDraft(form: ProfileForm) {
        savedStateHandle[KEY_DRAFT] = true
        savedStateHandle[KEY_NAME] = form.name
        savedStateHandle[KEY_WATCH] = form.watchPublic
        savedStateHandle[KEY_SEEN] = form.seenPublic
        savedStateHandle[KEY_EMAILS] = form.emailOptIn
    }

    /** The edits from before the system closed the app, or null. */
    private fun restoreDraft(): ProfileForm? {
        if (savedStateHandle.get<Boolean>(KEY_DRAFT) != true) return null
        return ProfileForm(
            name = savedStateHandle.get<String>(KEY_NAME) ?: return null,
            watchPublic = savedStateHandle.get<Boolean>(KEY_WATCH) ?: return null,
            seenPublic = savedStateHandle.get<Boolean>(KEY_SEEN) ?: return null,
            emailOptIn = savedStateHandle.get<Boolean>(KEY_EMAILS) ?: return null
        )
    }

    private companion object {
        const val KEY_ACCOUNT = "edit_profile_account"
        const val KEY_DRAFT = "edit_profile_draft"
        const val KEY_NAME = "edit_profile_name"
        const val KEY_WATCH = "edit_profile_watch"
        const val KEY_SEEN = "edit_profile_seen"
        const val KEY_EMAILS = "edit_profile_emails"
    }
}

/**
 * Edit profile (route edit_profile, spec F12.2). [onBackClick] leaves (Back asks first when
 * something changed), [onClose] closes the screen when its account signed out or changed, and
 * [onPublicProfileClick] opens the user's public profile by its hash.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun EditProfileScreen(
    onBackClick: () -> Unit,
    onClose: () -> Unit,
    onPublicProfileClick: (String) -> Unit,
    viewModel: EditProfileViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val closed by viewModel.closed.collectAsStateWithLifecycle()
    val profileHash by viewModel.profileHash.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(closed) {
        if (closed) onClose()
    }

    MessageSnackbars(viewModel.message, snackbarHostState, viewModel::messageShown)

    // The system photo picker: images only, no storage permission.
    val photoPicker = rememberLauncherForActivityResult(ActivityResultContracts.PickVisualMedia()) { uri ->
        if (uri != null) viewModel.pickPhoto(uri)
    }

    val back = state.back
    // Back (the arrow, the system and predictive Back) asks first when something would be lost,
    // and waits while a Save runs.
    val leave: () -> Unit = {
        when (back) {
            EditProfileBack.WAIT -> Unit
            EditProfileBack.CONFIRM -> confirmDiscard = true
            EditProfileBack.LEAVE -> onBackClick()
        }
    }
    BackHandler(enabled = back != EditProfileBack.LEAVE && !closed, onBack = leave)

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = { Text("Edit profile", modifier = Modifier.semantics { heading() }) },
                navigationIcon = {
                    IconButton(onClick = leave, enabled = back != EditProfileBack.WAIT) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (state.ready) {
                        if (state.saving) {
                            Box(
                                modifier = Modifier
                                    .size(48.dp)
                                    .semantics { contentDescription = "Saving" },
                                contentAlignment = Alignment.Center
                            ) {
                                CircularProgressIndicator(modifier = Modifier.size(24.dp), strokeWidth = 2.dp)
                            }
                        } else {
                            TextButton(onClick = viewModel::save, enabled = state.canSave(isOnline)) {
                                Text("Save")
                            }
                        }
                    }
                },
                windowInsets = ScreenInsets.topBar,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            val settings = state.settings
            val form = state.form
            when {
                state.ready && settings != null && form != null -> EditProfileForm(
                    state = state,
                    settings = settings,
                    form = form,
                    profileHash = profileHash,
                    onChangePhoto = {
                        photoPicker.launch(PickVisualMediaRequest(ActivityResultContracts.PickVisualMedia.ImageOnly))
                    },
                    onName = viewModel::setName,
                    onWatchPublic = viewModel::setWatchPublic,
                    onSeenPublic = viewModel::setSeenPublic,
                    onEmailOptIn = viewModel::setEmailOptIn,
                    onPublicProfileClick = onPublicProfileClick
                )
                state.loadError != null -> ErrorScreen(message = getErrorMessage(state.loadError), onRetry = viewModel::load)
                else -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
            }
        }
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard changes?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        onBackClick()
                    }
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") }
            }
        )
    }
}

/**
 * The form: photo, Display name, Email, List privacy, Email preferences and the link to the
 * public profile. Nothing can be changed while a Save runs.
 */
@Composable
private fun EditProfileForm(
    state: EditProfileUiState,
    settings: ProfileSettings,
    form: ProfileForm,
    profileHash: String?,
    onChangePhoto: () -> Unit,
    onName: (String) -> Unit,
    onWatchPublic: (Boolean) -> Unit,
    onSeenPublic: (Boolean) -> Unit,
    onEmailOptIn: (Boolean) -> Unit,
    onPublicProfileClick: (String) -> Unit
) {
    val focusManager = LocalFocusManager.current
    val editable = !state.saving
    val signedInWith = settings.provider?.let { "Signed in with ${it.replaceFirstChar { c -> c.uppercase() }}" }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState()),
        horizontalAlignment = Alignment.CenterHorizontally
    ) {
        Column(
            modifier = Modifier
                .widthIn(max = Dimens.MaxContentWidth)
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 16.dp)
        ) {
            // 1. Photo
            Column(horizontalAlignment = Alignment.CenterHorizontally, modifier = Modifier.fillMaxWidth()) {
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
                        Avatar(pictureUrl = settings.pictureUrl, name = form.name, size = 96.dp)
                    }
                    if (state.readingPhoto) CircularProgressIndicator()
                }
                Spacer(Modifier.height(12.dp))
                OutlinedButton(onClick = onChangePhoto, enabled = editable && !state.readingPhoto) {
                    Icon(Icons.Outlined.AddAPhoto, contentDescription = null, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text("Change photo")
                }
                Spacer(Modifier.height(8.dp))
                Text(
                    text = "Your photo is shown with your reviews and lists.",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    textAlign = TextAlign.Center
                )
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
            }

            Spacer(Modifier.height(24.dp))

            // 2. Display name (at most 100 characters; the counter shows from 80)
            val length = ProfileSettingsJson.nameLength(form.name)
            OutlinedTextField(
                value = form.name,
                onValueChange = onName,
                label = { Text("Display name") },
                placeholder = { Text("Enter your display name") },
                singleLine = true,
                enabled = editable,
                isError = form.nameIsBlank,
                supportingText = when {
                    form.nameIsBlank -> {
                        { Text("Name cannot be empty.") }
                    }
                    length >= ProfileSettingsJson.NAME_COUNTER_FROM -> {
                        {
                            Text(
                                text = "$length/${ProfileSettingsJson.NAME_MAX}",
                                textAlign = TextAlign.End,
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .semantics {
                                        contentDescription = "$length of ${ProfileSettingsJson.NAME_MAX} characters"
                                    }
                            )
                        }
                    }
                    else -> null
                },
                keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Words, imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { focusManager.clearFocus() }),
                modifier = Modifier.fillMaxWidth()
            )

            // 3. Email (read only); a placeholder address is left out, the provider line stays
            val email = settings.email
            if (email != null) {
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = email,
                    onValueChange = {},
                    readOnly = true,
                    singleLine = true,
                    label = { Text("Email") },
                    supportingText = signedInWith?.let { { Text(it) } },
                    modifier = Modifier.fillMaxWidth()
                )
            } else if (signedInWith != null) {
                Spacer(Modifier.height(8.dp))
                Text(
                    text = signedInWith,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp)
                )
            }

            // 4. List privacy
            SectionHeading("List privacy")
            Text(
                text = "Control who can see your lists. Public lists are visible to anyone with the link.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
            Spacer(Modifier.height(4.dp))
            SettingSwitch(
                label = "Watch List",
                checked = form.watchPublic,
                stateText = if (form.watchPublic) "Public" else "Private",
                enabled = editable,
                onCheckedChange = onWatchPublic
            )
            SettingSwitch(
                label = "Seen List",
                checked = form.seenPublic,
                stateText = if (form.seenPublic) "Public" else "Private",
                enabled = editable,
                onCheckedChange = onSeenPublic
            )

            // 5. Email preferences (TalkBack reads the label without the emoji)
            SectionHeading("Email preferences")
            SettingSwitch(
                label = "🍿 Keep me in the loop! Latest picks, new features, and exclusive offers",
                spokenLabel = "Keep me in the loop! Latest picks, new features, and exclusive offers",
                checked = form.emailOptIn,
                stateText = if (form.emailOptIn) "Subscribed" else "Not subscribed",
                enabled = editable,
                onCheckedChange = onEmailOptIn
            )

            // 6. The public profile
            if (profileHash != null) {
                HorizontalDivider(Modifier.padding(top = 16.dp, bottom = 4.dp))
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 56.dp)
                        .clickable(role = Role.Button, onClick = { onPublicProfileClick(profileHash) })
                        .padding(vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically
                ) {
                    Icon(Icons.Outlined.Person, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
                    Spacer(Modifier.width(16.dp))
                    Text(
                        text = "See your public profile",
                        style = MaterialTheme.typography.bodyLarge,
                        modifier = Modifier.weight(1f)
                    )
                    Icon(
                        imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Spacer(Modifier.height(16.dp))
        }
    }
}

@Composable
private fun SectionHeading(text: String) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = Modifier
            .padding(top = 24.dp, bottom = 4.dp)
            .semantics { heading() }
    )
}

/**
 * A switch row: [label] with its state under it (“Public”, “Not subscribed”...). One TalkBack
 * item, a switch read as “<label>, <state>” ([spokenLabel] replaces a label that has an emoji);
 * the whole row toggles it.
 */
@Composable
private fun SettingSwitch(
    label: String,
    checked: Boolean,
    stateText: String,
    enabled: Boolean,
    onCheckedChange: (Boolean) -> Unit,
    spokenLabel: String = label
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = 56.dp)
            .toggleable(value = checked, enabled = enabled, role = Role.Switch, onValueChange = onCheckedChange)
            .semantics {
                contentDescription = spokenLabel
                stateDescription = stateText.lowercase()
            }
            .padding(vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .clearAndSetSemantics {}
        ) {
            Text(text = label, style = MaterialTheme.typography.bodyLarge)
            Text(
                text = stateText,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
        Spacer(Modifier.width(16.dp))
        Switch(checked = checked, onCheckedChange = null, enabled = enabled)
    }
}
