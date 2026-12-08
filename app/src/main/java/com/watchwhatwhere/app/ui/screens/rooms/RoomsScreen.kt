package com.watchwhatwhere.app.ui.screens.rooms

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Link
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SheetValue
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.rememberBottomSheetState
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
import androidx.compose.ui.platform.testTag
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.LifecycleEventEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.accountKey
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.data.rooms.HostMode
import com.watchwhatwhere.app.data.rooms.RoomDirectory
import com.watchwhatwhere.app.data.rooms.RoomForm
import com.watchwhatwhere.app.data.rooms.RoomForms
import com.watchwhatwhere.app.data.rooms.RoomLinks
import com.watchwhatwhere.app.data.rooms.RoomSummary
import com.watchwhatwhere.app.data.rooms.RoomsRepository
import com.watchwhatwhere.app.ui.TestTags
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.screens.ListsMessage
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.Job
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.receiveAsFlow
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject

/** The Rooms list (spec F14.4): [directory] once loaded; [counts] = people online per room hash. */
data class RoomsUiState(
    val loading: Boolean = true,
    val error: Throwable? = null,
    val directory: RoomDirectory? = null,
    val refreshing: Boolean = false,
    val counts: Map<String, Int> = emptyMap()
)

/** The open “Create a room” sheet (spec F14.5). The password is kept in memory only. */
data class CreateRoomState(
    val form: RoomForm = RoomForm(),
    val password: String = "",
    val nameError: String? = null,
    val passwordError: String? = null,
    /** The site's refusal (or a network message), under the button. */
    val error: String? = null,
    val creating: Boolean = false
)

/**
 * Watch Rooms (spec F14.4, F14.5): the rooms of the signed-in user and the public ones, with live
 * counts, and “Create a room”. Rooms are never stored on the phone. The list reloads when the
 * account changes and, in the background, when the user comes back from a room.
 */
@HiltViewModel
class RoomsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: RoomsRepository,
    authRepository: AuthRepository,
    network: NetworkStatus
) : ViewModel() {

    private val _state = MutableStateFlow(RoomsUiState())
    val state: StateFlow<RoomsUiState> = _state.asStateFlow()

    /** Signed in: “Create room” opens the form (else sign-in), and the empty state offers it. */
    val signedIn: StateFlow<Boolean> = authRepository.authState
        .map { it is AuthState.Authenticated }
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.authState.value is AuthState.Authenticated)

    /** Creating a room changes the site's data: offered only online (spec §1.4). */
    val isOnline: StateFlow<Boolean> = network.isOnline

    private val _create = MutableStateFlow(restoreCreate())
    /** The “Create a room” sheet, or null when it is closed. */
    val create: StateFlow<CreateRoomState?> = _create.asStateFlow()

    private val _message = MutableStateFlow<ListsMessage?>(null)
    /** A Snackbar (a refresh that failed while rooms show, “Room deleted.”). */
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    private val _openRoom = Channel<String>(Channel.BUFFERED)
    /** Rooms to open (a card, “Join with link”, a new room), for the screen showing when they're ready. */
    val openRoom: Flow<String> = _openRoom.receiveAsFlow()

    private var loadJob: Job? = null
    private var countsJob: Job? = null
    private var createJob: Job? = null
    /** A room was opened from here: the list is reloaded when the user comes back. */
    private var reloadOnReturn = false
    /** The first ON_START comes right after the first load: no second count request. */
    private var started = false

    init {
        load(keepShown = false, showRefreshing = false)
        // Another account (or none): other rooms and roles. The open form belonged to the old one.
        viewModelScope.launch {
            authRepository.authState
                .filter { it !is AuthState.Unknown }
                .map { (it as? AuthState.Authenticated)?.user?.let(::accountKey) }
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    closeCreate()
                    load(keepShown = false, showRefreshing = false)
                }
        }
    }

    /** Try Again, and pull to refresh (the rooms stay while it loads). */
    fun refresh() = load(keepShown = true, showRefreshing = true)

    /** ON_START: the counts again, and the list when the user comes back from a room. */
    fun onStart() {
        if (!started) {
            started = true
            return
        }
        if (reloadOnReturn) {
            reloadOnReturn = false
            load(keepShown = true, showRefreshing = false)
        } else if (_state.value.directory != null) {
            refreshCounts()
        }
    }

    /** Open the room [hash] (a card, “Join with link”). */
    fun open(hash: String) {
        reloadOnReturn = true
        _openRoom.trySend(hash)
    }

    /** A room screen closed with [text] (“Room deleted.”): say so and reload. */
    fun showResult(text: String) {
        _message.value = ListsMessage(text)
        load(keepShown = true, showRefreshing = false)
    }

    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }

    // ── Create a room ───────────────────────────────────────────────────────

    fun openCreate() {
        if (_create.value != null) return
        _create.value = CreateRoomState()
        saveCreate()
    }

    fun closeCreate() {
        _create.value = null
        CREATE_KEYS.forEach { savedStateHandle.remove<Any>(it) }
    }

    fun editCreate(form: RoomForm) {
        _create.update { it?.copy(form = form, nameError = null, error = null) }
        saveCreate()
    }

    fun setCreatePassword(password: String) {
        _create.update { it?.copy(password = password, passwordError = null, error = null) }
    }

    /** “Create room”: checked here first, then created; the new room opens. */
    fun submitCreate() {
        val create = _create.value ?: return
        if (create.creating) return
        val nameError = RoomForms.nameError(create.form.name)
        val passwordError = RoomForms.passwordError(create.form, create.password, wasPrivate = false)
        if (nameError != null || passwordError != null) {
            _create.value = create.copy(nameError = nameError, passwordError = passwordError)
            return
        }
        _create.value = create.copy(creating = true, error = null)
        createJob = viewModelScope.launch {
            repository.createRoom(create.form, create.password).fold(
                onSuccess = { hash ->
                    closeCreate()
                    open(hash)
                },
                onFailure = { e -> _create.update { it?.copy(creating = false, error = e.userMessage()) } }
            )
        }
    }

    // ── internals ───────────────────────────────────────────────────────────

    private fun load(keepShown: Boolean, showRefreshing: Boolean) {
        loadJob?.cancel()
        _state.update {
            if (keepShown && it.directory != null) it.copy(refreshing = showRefreshing, error = null)
            else RoomsUiState(loading = true)
        }
        loadJob = viewModelScope.launch {
            repository.listRooms().fold(
                onSuccess = { directory ->
                    _state.update { it.copy(loading = false, refreshing = false, error = null, directory = directory) }
                    refreshCounts()
                },
                onFailure = { e ->
                    val shown = _state.value.directory != null
                    _state.update {
                        if (shown) it.copy(refreshing = false) else it.copy(loading = false, refreshing = false, error = e)
                    }
                    if (shown && showRefreshing) _message.value = ListsMessage("Couldn't load rooms. ${e.userMessage()}")
                }
            )
        }
    }

    /** Live counts; when they can't be had, none show. */
    private fun refreshCounts() {
        countsJob?.cancel()
        countsJob = viewModelScope.launch {
            val counts = repository.roomCounts().getOrDefault(emptyMap())
            _state.update { it.copy(counts = counts) }
        }
    }

    private fun restoreCreate(): CreateRoomState? {
        if (savedStateHandle.get<Boolean>(KEY_CREATE_OPEN) != true) return null
        return CreateRoomState(
            form = RoomForm(
                name = savedStateHandle.get<String>(KEY_CREATE_NAME).orEmpty(),
                description = savedStateHandle.get<String>(KEY_CREATE_DESCRIPTION).orEmpty(),
                isPrivate = savedStateHandle.get<Boolean>(KEY_CREATE_PRIVATE) == true,
                hostMode = HostMode.of(savedStateHandle.get<String>(KEY_CREATE_MODE))
            )
        )
    }

    /** The form (not the password) survives the system closing the app. */
    private fun saveCreate() {
        val form = _create.value?.form ?: return
        savedStateHandle[KEY_CREATE_OPEN] = true
        savedStateHandle[KEY_CREATE_NAME] = form.name
        savedStateHandle[KEY_CREATE_DESCRIPTION] = form.description
        savedStateHandle[KEY_CREATE_PRIVATE] = form.isPrivate
        savedStateHandle[KEY_CREATE_MODE] = form.hostMode.key
    }

    private companion object {
        const val KEY_CREATE_OPEN = "create_open"
        const val KEY_CREATE_NAME = "create_name"
        const val KEY_CREATE_DESCRIPTION = "create_description"
        const val KEY_CREATE_PRIVATE = "create_private"
        const val KEY_CREATE_MODE = "create_mode"
        val CREATE_KEYS = listOf(KEY_CREATE_OPEN, KEY_CREATE_NAME, KEY_CREATE_DESCRIPTION, KEY_CREATE_PRIVATE, KEY_CREATE_MODE)
    }
}

/**
 * The Rooms tab (spec F14.4): “Watch Rooms”, “Join with link”, the rooms in Favorites, My Rooms
 * and Browse Rooms, and “Create room” (sign-in first when signed out). [result] is what a room
 * screen said when it closed (“Room deleted.”).
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun RoomsScreen(
    onOpenRoom: (String) -> Unit,
    onSignIn: () -> Unit,
    result: String?,
    onResultShown: () -> Unit,
    viewModel: RoomsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val online by viewModel.isOnline.collectAsStateWithLifecycle()
    val create by viewModel.create.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    var joinOpen by rememberSaveable { mutableStateOf(false) }

    LifecycleEventEffect(Lifecycle.Event.ON_START) { viewModel.onStart() }

    LaunchedEffect(viewModel) {
        viewModel.openRoom.collect { onOpenRoom(it) }
    }
    LaunchedEffect(result) {
        val text = result ?: return@LaunchedEffect
        viewModel.showResult(text)
        onResultShown()
    }
    LaunchedEffect(message) {
        val shown = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(shown.text, withDismissAction = true)
        viewModel.messageShown(shown)
    }

    val onCreate = { if (signedIn) viewModel.openCreate() else onSignIn() }

    Scaffold(
        modifier = Modifier.testTag(TestTags.ROOMS_SCREEN),
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Watch Rooms",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                actions = {
                    IconButton(onClick = { joinOpen = true }) {
                        Icon(Icons.Filled.Link, contentDescription = "Join with link")
                    }
                },
                windowInsets = ScreenInsets.topBar,
                colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
            )
        },
        floatingActionButton = {
            ExtendedFloatingActionButton(
                onClick = onCreate,
                icon = { Icon(Icons.Filled.Add, contentDescription = null) },
                text = { Text("Create room") }
            )
        }
    ) { padding ->
        Box(
            modifier = Modifier
                .fillMaxSize()
                .padding(padding)
                .consumeWindowInsets(padding)
        ) {
            val directory = state.directory
            val error = state.error
            when {
                directory == null && error != null -> ErrorScreen(
                    message = "Couldn't load rooms. ${error.userMessage()}",
                    onRetry = viewModel::refresh
                )
                directory == null -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                else -> PullToRefreshBox(
                    isRefreshing = state.refreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (directory.isEmpty) {
                        EmptyState(
                            icon = Icons.Outlined.Groups,
                            title = "No rooms yet! Be the first to create one.",
                            actionLabel = if (signedIn) "Create room" else null,
                            onAction = if (signedIn) viewModel::openCreate else null,
                            actionsEnabled = online
                        )
                    } else {
                        RoomList(directory = directory, counts = state.counts, onOpen = viewModel::open)
                    }
                }
            }
        }
    }

    if (joinOpen) {
        JoinRoomDialog(
            onJoin = { hash ->
                joinOpen = false
                viewModel.open(hash)
            },
            onDismiss = { joinOpen = false }
        )
    }

    create?.let { form ->
        CreateRoomSheet(
            state = form,
            online = online,
            onForm = viewModel::editCreate,
            onPassword = viewModel::setCreatePassword,
            onCreate = viewModel::submitCreate,
            onDismiss = viewModel::closeCreate
        )
    }
}

@Composable
private fun RoomList(directory: RoomDirectory, counts: Map<String, Int>, onOpen: (String) -> Unit) {
    LazyColumn(
        contentPadding = PaddingValues(start = Dimens.ScreenPadding, end = Dimens.ScreenPadding, top = 4.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "intro", contentType = "intro") {
            Text(
                text = "Create or join a room to watch YouTube videos together — synced playback, shared queues, and live chat with friends.",
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxWidth()
                    .padding(horizontal = 4.dp, vertical = 4.dp)
            )
        }
        val sections = listOf(
            "favorites" to ("Favorites" to directory.favorites),
            "mine" to ("My Rooms" to directory.mine),
            "others" to ("Browse Rooms" to directory.others)
        )
        for ((key, section) in sections) {
            val (title, rooms) = section
            if (rooms.isEmpty()) continue
            item(key = "header_$key", contentType = "header") {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleLarge,
                    modifier = Modifier
                        .widthIn(max = Dimens.MaxContentWidth)
                        .fillMaxWidth()
                        .padding(start = 4.dp, end = 4.dp, top = 12.dp, bottom = 4.dp)
                        .semantics { heading() }
                )
            }
            items(rooms, key = { "${key}_${it.hash}" }, contentType = { "room" }) { room ->
                RoomCard(
                    room = room,
                    online = counts[room.hash] ?: 0,
                    onOpen = { onOpen(room.hash) },
                    modifier = Modifier
                        .widthIn(max = Dimens.MaxContentWidth)
                        .fillMaxWidth()
                )
            }
        }
    }
}

/**
 * A room card: name, role and privacy badges, description, owner and the live count. TalkBack
 * reads it as one item, “<name>, <role>, <Public|Private>, <n> online, by <owner>. <description>”,
 * that opens the room.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun RoomCard(room: RoomSummary, online: Int, onOpen: () -> Unit, modifier: Modifier = Modifier) {
    val privacy = if (room.isPrivate) "Private" else "Public"
    val description = room.description.ifBlank { "No description" }
    val spoken = buildString {
        append(room.name.ifBlank { "Room" })
        room.role?.let { append(", ").append(it.label) }
        append(", ").append(privacy)
        if (online > 0) append(", ").append(online).append(" online")
        append(", by ").append(room.ownerName).append(". ").append(description)
    }
    Card(
        modifier = modifier
            .testTag(TestTags.ROOM_CARD)
            .clearAndSetSemantics {
                contentDescription = spoken
                role = Role.Button
                onClick(label = "Open room") {
                    onOpen()
                    true
                }
            },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp)
    ) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .heightIn(min = 72.dp)
                .padding(horizontal = 16.dp, vertical = 12.dp)
        ) {
            Text(
                text = room.name,
                style = MaterialTheme.typography.titleMedium,
                fontWeight = FontWeight.SemiBold,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(6.dp))
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp)
            ) {
                room.role?.let { RoleBadge(it.label) }
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Icon(
                        imageVector = if (room.isPrivate) Icons.Outlined.Lock else Icons.Outlined.Public,
                        contentDescription = null,
                        modifier = Modifier.size(16.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(privacy, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
            Spacer(Modifier.height(6.dp))
            Text(
                text = description,
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis
            )
            Spacer(Modifier.height(8.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    imageVector = Icons.Outlined.Person,
                    contentDescription = null,
                    modifier = Modifier.size(16.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    text = room.ownerName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false)
                )
                if (online > 0) {
                    Spacer(Modifier.width(12.dp))
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.tertiary)
                    )
                    Spacer(Modifier.width(4.dp))
                    Text(
                        text = "$online online",
                        style = MaterialTheme.typography.labelMedium,
                        color = MaterialTheme.colorScheme.tertiary
                    )
                }
            }
        }
    }
}

@Composable
private fun RoleBadge(label: String) {
    Text(
        text = label,
        style = MaterialTheme.typography.labelMedium,
        color = MaterialTheme.colorScheme.onSecondaryContainer,
        modifier = Modifier
            .clip(RoundedCornerShape(6.dp))
            .background(MaterialTheme.colorScheme.secondaryContainer)
            .padding(horizontal = 8.dp, vertical = 2.dp)
    )
}

/** “Join a room”: a room link or a bare code (spec F14.5). */
@Composable
private fun JoinRoomDialog(onJoin: (String) -> Unit, onDismiss: () -> Unit) {
    var text by rememberSaveable { mutableStateOf("") }
    var error by rememberSaveable { mutableStateOf<String?>(null) }
    val join: () -> Unit = {
        val hash = RoomLinks.parseRoomLink(text)
        if (hash != null) {
            onJoin(hash)
        } else {
            error = RoomLinks.NOT_A_LINK
        }
    }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Join a room") },
        text = {
            OutlinedTextField(
                value = text,
                onValueChange = {
                    text = it
                    error = null
                },
                label = { Text("Room link or code") },
                singleLine = true,
                isError = error != null,
                supportingText = {
                    Text(
                        text = error ?: "Paste a link like watchwhatwhere.com/rooms/1a2b3c4d5e6f",
                        modifier = Modifier.semantics { if (error != null) liveRegion = LiveRegionMode.Polite }
                    )
                },
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Go),
                keyboardActions = KeyboardActions(onGo = { join() }),
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(onClick = join, enabled = text.isNotBlank()) { Text("Join") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** “Create a room” as a bottom sheet (spec F14.5). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CreateRoomSheet(
    state: CreateRoomState,
    online: Boolean,
    onForm: (RoomForm) -> Unit,
    onPassword: (String) -> Unit,
    onCreate: () -> Unit,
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
                    text = "Create a room",
                    style = MaterialTheme.typography.headlineSmall,
                    modifier = Modifier
                        .padding(bottom = 12.dp)
                        .semantics { heading() }
                )
                RoomFormFields(
                    form = state.form,
                    password = state.password,
                    passwordPlaceholder = "Enter room password",
                    nameError = state.nameError,
                    passwordError = state.passwordError,
                    enabled = !state.creating,
                    onForm = onForm,
                    onPassword = onPassword
                )
                state.error?.let { error ->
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
                    onClick = onCreate,
                    enabled = online && !state.creating,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    if (state.creating) {
                        CircularProgressIndicator(modifier = Modifier.size(18.dp), strokeWidth = 2.dp)
                        Spacer(Modifier.width(8.dp))
                    }
                    Text("Create room")
                }
                TextButton(
                    onClick = onDismiss,
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 48.dp)
                ) {
                    Text("Cancel")
                }
            }
        }
    }
}
