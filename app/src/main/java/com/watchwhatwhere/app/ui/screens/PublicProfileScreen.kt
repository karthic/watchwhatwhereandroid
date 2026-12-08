package com.watchwhatwhere.app.ui.screens

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.outlined.BookmarkBorder
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Person
import androidx.compose.material.icons.outlined.Visibility
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.PublicProfile
import com.watchwhatwhere.app.data.model.PublicUserListType
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.ListLinks
import com.watchwhatwhere.app.data.repository.ListTexts
import com.watchwhatwhere.app.data.repository.PublicListsRepository
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.Avatar
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.shareLink
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/** A member's public profile by their hash (spec F11.4). */
@HiltViewModel
class PublicProfileViewModel @Inject constructor(
    savedStateHandle: SavedStateHandle,
    private val repository: PublicListsRepository,
    authRepository: AuthRepository
) : ViewModel() {

    /** The member's hash, from the navigation route. */
    val hash: String = savedStateHandle.get<String>(ARG_HASH).orEmpty()

    private val _message = MutableStateFlow<ListsMessage?>(null)
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    private val loader = PublicPageLoader<PublicProfile>(viewModelScope, { repository.publicProfile(hash) }) { e ->
        _message.value = ListsMessage("Couldn't refresh this profile. ${e.userMessage()}")
    }
    val state: StateFlow<PublicPageState<PublicProfile>> = loader.state

    /** It is the signed-in user's own profile (the site's myinfo.hash): Edit profile is offered. */
    val isOwn: StateFlow<Boolean> = authRepository.authState
        .map { isOwnHash(it) }
        .stateIn(viewModelScope, SharingStarted.Eagerly, isOwnHash(authRepository.authState.value))

    init {
        loader.load()
        // The user's own profile changed in Edit profile (the session check after Save brings
        // the new name, photo and list privacy): shown again fresh, in place.
        viewModelScope.launch {
            authRepository.authState
                .map { auth ->
                    (auth as? AuthState.Authenticated)?.user?.takeIf { hash.isNotEmpty() && it.hash == hash }
                        ?.let { OwnProfileFields(it.name, it.picture, it.watchPrivate, it.seenPrivate) }
                }
                .filterNotNull()
                .distinctUntilChanged()
                .drop(1)
                .collect {
                    val shown = state.value
                    if (shown is PublicPageState.Loaded || shown is PublicPageState.Refused) loader.load(refresh = true)
                }
        }
    }

    fun load(refresh: Boolean = false) = loader.load(refresh)

    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }

    private fun isOwnHash(state: AuthState): Boolean =
        hash.isNotEmpty() && (state as? AuthState.Authenticated)?.user?.hash == hash

    /** What Edit profile can change that the public profile shows. */
    private data class OwnProfileFields(
        val name: String,
        val picture: String?,
        val watchPrivate: Boolean,
        val seenPrivate: Boolean
    )

    private companion object {
        const val ARG_HASH = "hash"
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun PublicProfileScreen(
    onUserListClick: (String, PublicUserListType) -> Unit,
    onListClick: (String) -> Unit,
    onEditProfile: () -> Unit,
    onBackClick: () -> Unit,
    viewModel: PublicProfileViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val isOwn by viewModel.isOwn.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current
    val listState = rememberLazyListState()

    LaunchedEffect(viewModel, snackbarHostState) {
        viewModel.message.filterNotNull().collectLatest { message ->
            snackbarHostState.showSnackbar(message.text)
            viewModel.messageShown(message)
        }
    }

    val profile = (state as? PublicPageState.Loaded)?.value
    val name = profile?.let { ListTexts.ownerName(it.name) }
    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = name ?: "Profile",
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
                    val hash = profile?.hash?.takeIf { ListLinks.isHash(it) }
                    if (hash != null && name != null) {
                        IconButton(onClick = { context.shareLink(ListLinks.profile(hash), ListLinks.subject(name)) }) {
                            Icon(Icons.Filled.Share, contentDescription = "Share link")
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
                    EmptyState(icon = Icons.Outlined.Person, title = current.message)
                }
                is PublicPageState.Loaded -> PullToRefreshBox(
                    isRefreshing = current.refreshing,
                    onRefresh = { viewModel.load(refresh = true) },
                    modifier = Modifier.fillMaxSize()
                ) {
                    ProfileContent(
                        profile = current.value,
                        isOwn = isOwn,
                        listState = listState,
                        onUserListClick = onUserListClick,
                        onListClick = onListClick,
                        onEditProfile = onEditProfile
                    )
                }
            }
        }
    }
}

/**
 * The profile: photo (or initial) and name, Edit profile on the user's own profile, then the
 * Lists section (watch and seen list, when public) and the Shared Lists section (public lists
 * with titles), or “No public content”.
 */
@Composable
private fun ProfileContent(
    profile: PublicProfile,
    isOwn: Boolean,
    listState: LazyListState,
    onUserListClick: (String, PublicUserListType) -> Unit,
    onListClick: (String) -> Unit,
    onEditProfile: () -> Unit
) {
    val locale = LocalConfiguration.current.locales[0]
    val name = ListTexts.ownerName(profile.name)
    // The member's hash when their watch or seen list is public (the Lists section), else null.
    val listsHash = profile.hash.takeIf { ListLinks.isHash(it) && (profile.watchlistPublic || profile.seenlistPublic) }
    val rowModifier = Modifier
        .widthIn(max = Dimens.MaxContentWidth)
        .fillMaxWidth()

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(Dimens.ScreenPadding),
        verticalArrangement = Arrangement.spacedBy(8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
    ) {
        item(key = "header", contentType = "header") {
            Column(
                horizontalAlignment = Alignment.CenterHorizontally,
                modifier = rowModifier.padding(vertical = 16.dp)
            ) {
                Avatar(pictureUrl = profile.pictureUrl, name = name, size = 96.dp)
                Spacer(Modifier.height(12.dp))
                Text(
                    text = name,
                    style = MaterialTheme.typography.headlineSmall,
                    fontWeight = FontWeight.SemiBold,
                    textAlign = TextAlign.Center,
                    color = MaterialTheme.colorScheme.onBackground,
                    modifier = Modifier
                        .padding(horizontal = 16.dp)
                        .semantics { heading() }
                )
                if (isOwn) {
                    Spacer(Modifier.height(12.dp))
                    OutlinedButton(onClick = onEditProfile) {
                        Icon(Icons.Outlined.Edit, contentDescription = null, modifier = Modifier.size(18.dp))
                        Spacer(Modifier.width(8.dp))
                        Text("Edit profile")
                    }
                }
            }
        }

        if (listsHash != null) {
            item(key = "lists_heading", contentType = "heading") { SectionHeading("Lists", rowModifier) }
            if (profile.watchlistPublic) {
                item(key = "watchlist", contentType = "row") {
                    ProfileRow(
                        icon = Icons.Outlined.BookmarkBorder,
                        title = PublicUserListType.WATCHLIST.title,
                        subtitle = ListTexts.titleCount(profile.watchCount),
                        onClick = { onUserListClick(listsHash, PublicUserListType.WATCHLIST) },
                        modifier = rowModifier
                    )
                }
            }
            if (profile.seenlistPublic) {
                item(key = "seenlist", contentType = "row") {
                    ProfileRow(
                        icon = Icons.Outlined.Visibility,
                        title = PublicUserListType.SEENLIST.title,
                        subtitle = ListTexts.titleCount(profile.seenCount),
                        onClick = { onUserListClick(listsHash, PublicUserListType.SEENLIST) },
                        modifier = rowModifier
                    )
                }
            }
        }

        if (profile.lists.isNotEmpty()) {
            item(key = "shared_heading", contentType = "heading") { SectionHeading("Shared Lists", rowModifier) }
            items(profile.lists, key = { "list_" + it.hash }, contentType = { "row" }) { list ->
                val date = ListTexts.date(list.updatedAt, locale)
                val count = ListTexts.titleCount(list.itemCount)
                ProfileRow(
                    icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                    title = ListTexts.profileListName(list.nama),
                    subtitle = if (date != null) "$count · $date" else count,
                    onClick = { onListClick(list.hash) },
                    modifier = rowModifier
                )
            }
        }

        if (listsHash == null && profile.lists.isEmpty()) {
            item(key = "nothing", contentType = "empty") {
                Column(
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = rowModifier.padding(vertical = 24.dp)
                ) {
                    Icon(
                        imageVector = Icons.Outlined.Lock,
                        contentDescription = null,
                        modifier = Modifier.size(48.dp),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    Spacer(Modifier.height(8.dp))
                    Text(
                        text = "No public content",
                        style = MaterialTheme.typography.titleMedium,
                        color = MaterialTheme.colorScheme.onBackground,
                        modifier = Modifier.semantics { heading() }
                    )
                    Spacer(Modifier.height(4.dp))
                    Text(
                        text = "This user hasn't shared any public lists yet.",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        textAlign = TextAlign.Center
                    )
                }
            }
        }
    }
}

@Composable
private fun SectionHeading(text: String, modifier: Modifier = Modifier) {
    Text(
        text = text,
        style = MaterialTheme.typography.titleMedium,
        color = MaterialTheme.colorScheme.onBackground,
        modifier = modifier
            .padding(top = 12.dp, bottom = 4.dp, start = 4.dp)
            .semantics { heading() }
    )
}

/** A row that opens a list: icon, name, “<n> titles…”, chevron; one TalkBack item. */
@Composable
private fun ProfileRow(
    icon: ImageVector,
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    modifier: Modifier = Modifier
) {
    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Open list", onClick = onClick)
                .heightIn(min = 56.dp)
                .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(imageVector = icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary)
            Spacer(Modifier.width(16.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = subtitle,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
            Icon(
                imageVector = Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant
            )
        }
    }
}
