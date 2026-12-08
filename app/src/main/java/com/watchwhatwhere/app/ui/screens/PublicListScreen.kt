package com.watchwhatwhere.app.ui.screens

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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Bookmark
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.RateReview
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.Visibility
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.minimumInteractiveComponentSize
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.PublicListItem
import com.watchwhatwhere.app.data.model.PublicListPage
import com.watchwhatwhere.app.data.model.PublicUserList
import com.watchwhatwhere.app.data.model.PublicUserListType
import com.watchwhatwhere.app.data.model.UserList
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.ListCopy
import com.watchwhatwhere.app.data.repository.ListLinks
import com.watchwhatwhere.app.data.repository.ListTexts
import com.watchwhatwhere.app.data.repository.OwnerBadges
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.PublicListsJson
import com.watchwhatwhere.app.data.repository.PublicListsRepository
import com.watchwhatwhere.app.data.repository.ServerMessageException
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.FreeBadge
import com.watchwhatwhere.app.ui.components.PosterCard
import com.watchwhatwhere.app.ui.components.PosterGridColumns
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.shareLink
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.PosterScrim
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import com.watchwhatwhere.app.ui.theme.StarGold
import com.watchwhatwhere.app.ui.theme.ThumbDownRed
import com.watchwhatwhere.app.ui.theme.ThumbUpGreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

// ─────────────────────────────────────────────
// State shared by the public pages
// ─────────────────────────────────────────────

/** What a public page (list, watch/seen list, profile) shows. */
sealed interface PublicPageState<out T> {
    /** Nothing to show yet. */
    data object Loading : PublicPageState<Nothing>

    /** [value] is shown; [refreshing] while pull to refresh asks again. */
    data class Loaded<out T>(val value: T, val refreshing: Boolean = false) : PublicPageState<T>

    /** The site said no, with its reason ([message], e.g. “This list is private”). */
    data class Refused(val message: String, val refreshing: Boolean = false) : PublicPageState<Nothing>

    /** Nothing could be loaded: [error] (offline, the site's trouble...), with Try Again. */
    data class Failed(val error: Throwable) : PublicPageState<Nothing>
}

/**
 * Loads one public page into [state]: Loading, then Loaded / Refused (the site's
 * [ServerMessageException]) / Failed. A pull to refresh keeps what is shown; when it fails, the
 * page stays and [onRefreshFailed] says why (a Snackbar). Nothing is saved on the phone.
 */
internal class PublicPageLoader<T>(
    private val scope: CoroutineScope,
    private val fetch: suspend () -> Result<T>,
    private val onRefreshFailed: (Throwable) -> Unit
) {
    private val _state = MutableStateFlow<PublicPageState<T>>(PublicPageState.Loading)
    val state: StateFlow<PublicPageState<T>> = _state.asStateFlow()
    private var job: Job? = null

    /** Load the page; [refresh] keeps the page shown meanwhile (pull to refresh). */
    fun load(refresh: Boolean = false) {
        job?.cancel()
        val shown = _state.value
        _state.value = when {
            refresh && shown is PublicPageState.Loaded -> shown.copy(refreshing = true)
            refresh && shown is PublicPageState.Refused -> shown.copy(refreshing = true)
            else -> PublicPageState.Loading
        }
        job = scope.launch {
            fetch().fold(
                onSuccess = { _state.value = PublicPageState.Loaded(it) },
                onFailure = { e ->
                    val before = _state.value
                    _state.value = when {
                        e is ServerMessageException -> PublicPageState.Refused(e.userMessage())
                        before is PublicPageState.Loaded -> {
                            onRefreshFailed(e)
                            before.copy(refreshing = false)
                        }
                        before is PublicPageState.Refused -> {
                            onRefreshFailed(e)
                            before.copy(refreshing = false)
                        }
                        else -> PublicPageState.Failed(e)
                    }
                }
            )
        }
    }
}

// ─────────────────────────────────────────────
// A list page (list/{hash})
// ─────────────────────────────────────────────

/**
 * “Copy to one of my lists…” on a list page (spec F10.6, D33): the user's lists once loaded
 * ([lists]; null while loading), the error that kept them from loading, and the list being
 * copied into.
 */
data class CopyToListPicker(
    val lists: List<UserList>? = null,
    val error: Throwable? = null,
    val copyingInto: String? = null
)

/**
 * A list page by its hash (spec F11.3): the list's titles with what its owner did with them.
 * Signed in, “Copy to one of my lists…” copies them into one of the user's lists.
 */
@HiltViewModel
class PublicListViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val repository: PublicListsRepository,
    private val profileRepository: ProfileRepository,
    private val authRepository: AuthRepository,
    connectivity: NetworkStatus
) : ViewModel() {

    /** The list's hash, from the navigation route. */
    val hash: String = savedStateHandle.get<String>(ARG_HASH).orEmpty()

    private val _message = MutableStateFlow<ListsMessage?>(null)
    /** A Snackbar message (a failed refresh, the result of a copy). */
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    private val loader = PublicPageLoader<PublicListPage>(viewModelScope, { repository.viewList(hash) }) { e ->
        _message.value = ListsMessage("Couldn't refresh this list. ${e.userMessage()}")
    }
    val state: StateFlow<PublicPageState<PublicListPage>> = loader.state

    val signedIn: StateFlow<Boolean> = authRepository.authState
        .map { it is AuthState.Authenticated }
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.authState.value is AuthState.Authenticated)

    /** Copying changes the user's lists: only with a working connection (spec §1.4). */
    val isOnline: StateFlow<Boolean> = connectivity.isOnline

    private val _picker = MutableStateFlow<CopyToListPicker?>(null)
    /** The open “Copy into which list?” dialog, or null (kept when the system closes the app). */
    val picker: StateFlow<CopyToListPicker?> = _picker.asStateFlow()
    private var pickerJob: Job? = null
    private var copyJob: Job? = null

    init {
        loader.load()
        // The picker comes back after the system closed the app, once the session is known;
        // signed out meanwhile, it closes (no lists to copy into).
        val reopen = savedStateHandle.get<Boolean>(KEY_PICKER) == true
        viewModelScope.launch {
            var first = true
            authRepository.authState.filter { it !is AuthState.Unknown }.collect { auth ->
                if (auth !is AuthState.Authenticated) closePicker()
                else if (first && reopen && _picker.value == null) openCopyPicker()
                first = false
            }
        }
    }

    fun load(refresh: Boolean = false) = loader.load(refresh)

    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }

    /** “Copy to one of my lists…”: the picker opens and loads the user's lists. */
    fun openCopyPicker() {
        if (authRepository.authState.value !is AuthState.Authenticated) return
        savedStateHandle[KEY_PICKER] = true
        _picker.value = CopyToListPicker()
        loadPickerLists()
    }

    /** Load the user's lists for the picker again (Try Again). */
    fun loadPickerLists() {
        pickerJob?.cancel()
        _picker.value = _picker.value?.copy(lists = null, error = null) ?: return
        pickerJob = viewModelScope.launch {
            profileRepository.getUserLists().fold(
                onSuccess = { lists -> _picker.value = _picker.value?.copy(lists = lists.distinctBy { it.id }, error = null) },
                onFailure = { e -> _picker.value = _picker.value?.copy(lists = null, error = e) }
            )
        }
    }

    /** Close the picker (not while a copy runs: it closes when the copy ends). */
    fun dismissCopyPicker() {
        if (_picker.value?.copyingInto != null) return
        closePicker()
    }

    /** Close the picker, stopping what it is doing (signed out meanwhile: the copy too). */
    private fun closePicker() {
        pickerJob?.cancel()
        copyJob?.cancel()
        _picker.value = null
        savedStateHandle.remove<Boolean>(KEY_PICKER)
    }

    /**
     * Copy this page's titles into [target] (copyitems with this list's hash as the source). The
     * picker closes; the Snackbar says how many titles came in, or the site's reason.
     */
    fun copyInto(target: UserList) {
        val open = _picker.value ?: return
        if (open.copyingInto != null || !ListLinks.isHash(hash)) return
        _picker.value = open.copy(copyingInto = target.id)
        copyJob = viewModelScope.launch {
            val result = profileRepository.copyItems(target.id, hash)
            _picker.value = null
            savedStateHandle.remove<Boolean>(KEY_PICKER)
            _message.value = ListsMessage(
                result.fold(
                    onSuccess = { ListCopy.resultText(it, target.nama) },
                    onFailure = { it.userMessage() }
                )
            )
        }
    }

    private companion object {
        const val ARG_HASH = "hash"
        const val KEY_PICKER = "public_list_copy_picker"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicListScreen(
    onTitleClick: (Long) -> Unit,
    onOwnerClick: (String) -> Unit,
    onBackClick: () -> Unit,
    viewModel: PublicListViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val picker by viewModel.picker.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val gridState = rememberLazyGridState()
    var menuOpen by rememberSaveable { mutableStateOf(false) }

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.message.filterNotNull().collectLatest { message ->
            snackbarHostState.showSnackbar(message.text)
            viewModel.messageShown(message)
        }
    }

    picker?.let { open ->
        CopyToListDialog(
            picker = open,
            canCopy = isOnline,
            onPick = viewModel::copyInto,
            onRetry = viewModel::loadPickerLists,
            onDismiss = viewModel::dismissCopyPicker
        )
    }

    val page = (state as? PublicPageState.Loaded)?.value
    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = page?.name?.trim()?.takeIf { it.isNotEmpty() } ?: "List",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
                    }
                },
                actions = {
                    if (page != null && ListLinks.isHash(viewModel.hash)) {
                        IconButton(
                            onClick = {
                                val name = page.name.trim().ifEmpty { "List" }
                                context.shareLink(ListLinks.list(viewModel.hash), ListLinks.subject(name))
                            }
                        ) {
                            Icon(Icons.Filled.Share, contentDescription = "Share link")
                        }
                        if (signedIn) {
                            Box {
                                IconButton(onClick = { menuOpen = true }) {
                                    Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                                }
                                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                                    DropdownMenuItem(
                                        text = { Text("Copy to one of my lists…") },
                                        leadingIcon = { Icon(Icons.Outlined.ContentCopy, contentDescription = null) },
                                        enabled = isOnline,
                                        onClick = {
                                            menuOpen = false
                                            viewModel.openCopyPicker()
                                        }
                                    )
                                }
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
            when (val current = state) {
                PublicPageState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                is PublicPageState.Failed -> ErrorScreen(message = getErrorMessage(current.error), onRetry = { viewModel.load() })
                is PublicPageState.Refused -> PullToRefreshBox(
                    isRefreshing = current.refreshing,
                    onRefresh = { viewModel.load(refresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    EmptyState(
                        icon = Icons.Outlined.Lock,
                        title = "List not available",
                        message = current.message.ifBlank { PublicListsJson.LIST_REFUSED }
                    )
                }
                is PublicPageState.Loaded -> PullToRefreshBox(
                    isRefreshing = current.refreshing,
                    onRefresh = { viewModel.load(refresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    val list = current.value
                    val owner = ListTexts.ownerName(list.owner)
                    PublicTitleGrid(
                        items = list.items,
                        owner = owner,
                        gridState = gridState,
                        emptyText = "This list is empty.",
                        onTitleClick = onTitleClick,
                        header = {
                            Column(Modifier.padding(horizontal = 4.dp)) {
                                Text(
                                    text = list.name.trim().ifEmpty { "List" },
                                    style = MaterialTheme.typography.headlineSmall,
                                    color = MaterialTheme.colorScheme.onBackground,
                                    modifier = Modifier.semantics { heading() }
                                )
                                ByLine(
                                    owner = owner,
                                    onOwnerClick = list.ownerHash.takeIf { ListLinks.isHash(it) }?.let { hash -> { onOwnerClick(hash) } },
                                    count = list.items.size
                                )
                            }
                        }
                    )
                }
            }
        }
    }
}

/**
 * “Copy into which list?”: the user's lists (a tap copies into that one), progress while they
 * load or while the copy runs, the error with Try Again, or “Create a list first in the Lists
 * tab.” when there are none. Offline the lists are greyed out.
 */
@Composable
private fun CopyToListDialog(
    picker: CopyToListPicker,
    canCopy: Boolean,
    onPick: (UserList) -> Unit,
    onRetry: () -> Unit,
    onDismiss: () -> Unit
) {
    val lists = picker.lists
    val running = picker.copyingInto != null
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copy into which list?") },
        text = {
            when {
                picker.error != null -> Text(getErrorMessage(picker.error))
                lists == null -> Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    CircularProgressIndicator(modifier = Modifier.padding(16.dp))
                }
                lists.isEmpty() -> Text("Create a list first in the Lists tab.")
                else -> Column(Modifier.verticalScroll(rememberScrollState())) {
                    lists.forEach { list ->
                        val copying = picker.copyingInto == list.id
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .clickable(
                                    enabled = canCopy && !running,
                                    role = Role.Button,
                                    onClickLabel = "Copy into this list",
                                    onClick = { onPick(list) }
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            Box(Modifier.size(40.dp), contentAlignment = Alignment.Center) {
                                if (copying) {
                                    CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                                } else {
                                    Icon(
                                        imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                                        contentDescription = null,
                                        tint = if (canCopy && !running) MaterialTheme.colorScheme.primary
                                            else MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(
                                text = list.nama,
                                style = MaterialTheme.typography.bodyLarge,
                                maxLines = 2,
                                overflow = TextOverflow.Ellipsis
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            when {
                picker.error != null -> TextButton(onClick = onRetry) { Text("Try Again") }
                lists != null && lists.isEmpty() -> TextButton(onClick = onDismiss) { Text("OK") }
                else -> TextButton(onClick = onDismiss, enabled = !running) { Text("Cancel") }
            }
        },
        dismissButton = if (picker.error != null) {
            { TextButton(onClick = onDismiss) { Text("Cancel") } }
        } else {
            null
        }
    )
}

// ─────────────────────────────────────────────
// A member's public watch list or seen list (user/{hash}/{listType})
// ─────────────────────────────────────────────

/** A member's public watch list or seen list (spec F11.5). */
@HiltViewModel
class PublicUserListViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PublicListsRepository
) : ViewModel() {

    /** The member's hash, from the navigation route. */
    val hash: String = savedStateHandle.get<String>(ARG_HASH).orEmpty()

    /** Which list (null for a route the site wouldn't know: refused as “Invalid request”). */
    val type: PublicUserListType? = PublicUserListType.fromKey(savedStateHandle.get<String>(ARG_TYPE))

    private val _message = MutableStateFlow<ListsMessage?>(null)
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    private val loader = PublicPageLoader<PublicUserList>(
        viewModelScope,
        {
            val listType = type
            if (listType == null) Result.failure(ServerMessageException("Invalid request"))
            else repository.viewUserList(hash, listType)
        }
    ) { e -> _message.value = ListsMessage("Couldn't refresh this list. ${e.userMessage()}") }
    val state: StateFlow<PublicPageState<PublicUserList>> = loader.state

    init {
        loader.load()
    }

    fun load(refresh: Boolean = false) = loader.load(refresh)

    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }

    private companion object {
        const val ARG_HASH = "hash"
        const val ARG_TYPE = "listType"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicUserListScreen(
    onTitleClick: (Long) -> Unit,
    onOwnerClick: (String) -> Unit,
    onBackClick: () -> Unit,
    viewModel: PublicUserListViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val gridState = rememberLazyGridState()
    val locale = LocalConfiguration.current.locales[0]

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.message.filterNotNull().collectLatest { message ->
            snackbarHostState.showSnackbar(message.text)
            viewModel.messageShown(message)
        }
    }

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = viewModel.type?.title ?: "List",
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.semantics { heading() }
                    )
                },
                navigationIcon = {
                    IconButton(onClick = onBackClick) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back")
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
            when (val current = state) {
                PublicPageState.Loading -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                is PublicPageState.Failed -> ErrorScreen(message = getErrorMessage(current.error), onRetry = { viewModel.load() })
                is PublicPageState.Refused -> PullToRefreshBox(
                    isRefreshing = current.refreshing,
                    onRefresh = { viewModel.load(refresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    EmptyState(icon = Icons.Outlined.Lock, title = current.message)
                }
                is PublicPageState.Loaded -> PullToRefreshBox(
                    isRefreshing = current.refreshing,
                    onRefresh = { viewModel.load(refresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    val list = current.value
                    val updated = remember(list.updated, locale) {
                        list.updated?.let { ListTexts.date(it, locale) }
                    }
                    PublicTitleGrid(
                        items = list.items,
                        owner = list.name,
                        gridState = gridState,
                        emptyText = "This list is empty",
                        onTitleClick = onTitleClick,
                        header = {
                            Column(Modifier.padding(horizontal = 4.dp)) {
                                ByLine(
                                    owner = list.name,
                                    onOwnerClick = viewModel.hash.takeIf { ListLinks.isHash(it) }?.let { hash -> { onOwnerClick(hash) } },
                                    count = list.items.size
                                )
                                if (updated != null) {
                                    Text(
                                        text = "Last updated $updated",
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant
                                    )
                                }
                            }
                        }
                    )
                }
            }
        }
    }
}

// ─────────────────────────────────────────────
// Shared parts
// ─────────────────────────────────────────────

/**
 * “by <owner> · <n> titles”: the owner opens their profile when [onOwnerClick] is set (a 48 dp
 * target). Wraps at large font sizes.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ByLine(owner: String, onOwnerClick: (() -> Unit)?, count: Int) {
    val style = MaterialTheme.typography.bodyMedium
    val color = MaterialTheme.colorScheme.onSurfaceVariant
    FlowRow(verticalArrangement = Arrangement.Center) {
        Text(text = "by ", style = style, color = color, modifier = Modifier.align(Alignment.CenterVertically))
        if (onOwnerClick != null) {
            Text(
                text = owner,
                style = style,
                fontWeight = FontWeight.SemiBold,
                color = MaterialTheme.colorScheme.primary,
                modifier = Modifier
                    .align(Alignment.CenterVertically)
                    .minimumInteractiveComponentSize()
                    .clickable(role = Role.Button, onClickLabel = "View $owner's profile", onClick = onOwnerClick)
            )
        } else {
            Text(text = owner, style = style, color = color, modifier = Modifier.align(Alignment.CenterVertically))
        }
        Text(
            text = " · ${ListTexts.titleCount(count)}",
            style = style,
            color = color,
            modifier = Modifier.align(Alignment.CenterVertically)
        )
    }
}

/**
 * The poster grid of a public list: [header] across the top, then one card per title (or
 * [emptyText]). Each card has the FREE badge and the owner's badges; TalkBack hears them after
 * the title (“<title> (<year>), free, <owner> liked this”).
 */
@Composable
private fun PublicTitleGrid(
    items: List<PublicListItem>,
    owner: String,
    gridState: LazyGridState,
    emptyText: String,
    onTitleClick: (Long) -> Unit,
    header: @Composable () -> Unit
) {
    LazyVerticalGrid(
        columns = PosterGridColumns,
        state = gridState,
        contentPadding = PaddingValues(Dimens.ScreenPadding),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "header", span = { GridItemSpan(maxLineSpan) }, contentType = "header") { header() }
        if (items.isEmpty()) {
            emptyItem(emptyText)
        } else {
            items(items, key = { it.id }, contentType = { "title" }) { item ->
                PublicTitleCard(item = item, owner = owner, onClick = { onTitleClick(item.id) })
            }
        }
    }
}

private fun LazyGridScope.emptyItem(text: String) {
    item(key = "empty", span = { GridItemSpan(maxLineSpan) }, contentType = "empty") {
        Text(
            text = text,
            style = MaterialTheme.typography.bodyLarge,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(horizontal = 4.dp, vertical = 24.dp)
        )
    }
}

@Composable
private fun PublicTitleCard(item: PublicListItem, owner: String, onClick: () -> Unit) {
    val listTint = MaterialTheme.colorScheme.primary
    val seenTint = MaterialTheme.colorScheme.onSurface
    val badges = remember(item, listTint, seenTint) { ownerBadgesOf(item, listTint, seenTint) }
    PosterCard(
        posterUrl = item.posterUrl,
        label = item.displayTitle,
        onClick = onClick,
        stateDescription = OwnerBadges.stateDescription(item, owner),
        badge = if (item.isFree || badges.isNotEmpty()) {
            {
                if (item.isFree) FreeBadge(Modifier.align(Alignment.TopStart))
                if (badges.isNotEmpty()) {
                    OwnerBadgeRow(
                        badges = badges,
                        modifier = Modifier
                            .align(Alignment.BottomStart)
                            .padding(4.dp)
                    )
                }
            }
        } else {
            null
        },
        modifier = Modifier.fillMaxWidth()
    )
}

/** One owner badge: its icon and the colour it is drawn in. */
private data class OwnerBadge(val icon: ImageVector, val tint: Color)

/**
 * The owner's badges in the website's order: vote, watchlist, seen, review. [listTint] and
 * [seenTint] are theme colours (the vote and review colours are the app's fixed accents).
 */
private fun ownerBadgesOf(item: PublicListItem, listTint: Color, seenTint: Color): List<OwnerBadge> = buildList {
    when (item.ownerVote) {
        "up" -> add(OwnerBadge(Icons.Filled.ThumbUp, ThumbUpGreen))
        "down" -> add(OwnerBadge(Icons.Filled.ThumbDown, ThumbDownRed))
    }
    if (item.ownerList) add(OwnerBadge(Icons.Filled.Bookmark, listTint))
    if (item.ownerSeen) add(OwnerBadge(Icons.Filled.Visibility, seenTint))
    if (item.ownerReview) add(OwnerBadge(Icons.Filled.RateReview, StarGold))
}

/** Small round badges over the poster (TalkBack hears them from the card). */
@Composable
private fun OwnerBadgeRow(badges: List<OwnerBadge>, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier.clearAndSetSemantics {},
        horizontalArrangement = Arrangement.spacedBy(3.dp)
    ) {
        badges.forEach { badge ->
            Box(
                modifier = Modifier
                    .size(22.dp)
                    .background(PosterScrim, CircleShape),
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = badge.icon,
                    contentDescription = null,
                    tint = badge.tint,
                    modifier = Modifier.size(13.dp)
                )
            }
        }
    }
}
