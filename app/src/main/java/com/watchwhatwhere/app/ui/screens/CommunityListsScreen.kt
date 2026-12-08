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
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.CommunityList
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.ListLinks
import com.watchwhatwhere.app.data.repository.ListTexts
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.PagingState
import com.watchwhatwhere.app.data.repository.PublicListsRepository
import com.watchwhatwhere.app.data.repository.refreshFailures
import com.watchwhatwhere.app.ui.components.Avatar
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.LoadMoreEffect
import com.watchwhatwhere.app.ui.components.LoadMoreFooter
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import javax.inject.Inject

/**
 * Community Lists (spec F11.2): the public lists of every member with at least one title, most
 * recently changed first, 30 a page. Not saved on the phone (decision D29). A failed pull to
 * refresh keeps the lists shown and says so in a Snackbar ([message]); a failed next page is
 * the footer's, with Retry.
 */
@HiltViewModel
class CommunityListsViewModel @Inject constructor(
    private val repository: PublicListsRepository,
    authRepository: AuthRepository
) : ViewModel() {

    private val pager = Paginator<CommunityList, String>(viewModelScope, keyOf = { it.hash }, loader = { page ->
        repository.communityListsPage(page)
    })

    val state: StateFlow<PagingState<CommunityList>> = pager.state

    private val _message = MutableStateFlow<ListsMessage?>(null)
    /** A Snackbar message: a failed pull to refresh (the lists shown stay). */
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    /** Signed in: the empty state's hint points to the Lists tab. */
    val signedIn: StateFlow<Boolean> = authRepository.authState
        .map { it is AuthState.Authenticated }
        .stateIn(viewModelScope, SharingStarted.Eagerly, authRepository.authState.value is AuthState.Authenticated)

    init {
        // Said where the user pulled, once (spec §1.4); the lists shown still page on.
        viewModelScope.launch {
            pager.state.refreshFailures().collect { e ->
                _message.value = ListsMessage(ListTexts.communityRefreshFailed(e))
            }
        }
        pager.start()
    }

    /** The next page, when the user nears the end of the list. */
    fun loadMore() = pager.loadMore()

    /** The page that failed, again. */
    fun retry() = pager.retry()

    /** Pull to refresh: from the first page again (the lists stay until it arrives). */
    fun refresh() = pager.refresh()

    /** [message] was shown: it goes, unless a newer one replaced it already. */
    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun CommunityListsScreen(
    onListClick: (String) -> Unit,
    onOwnerClick: (String) -> Unit,
    onBackClick: () -> Unit,
    viewModel: CommunityListsViewModel = hiltViewModel()
) {
    val state by viewModel.state.collectAsStateWithLifecycle()
    val signedIn by viewModel.signedIn.collectAsStateWithLifecycle()
    val listState = rememberLazyListState()
    val snackbarHostState = remember { SnackbarHostState() }

    MessageSnackbars(viewModel.message, snackbarHostState, viewModel::messageShown)

    // The next page when the last 5 lists come into view (the intro line is the first item).
    LoadMoreEffect(
        state = listState,
        itemCount = state.items.size + 1,
        canLoadMore = state.canLoadMore,
        threshold = 5,
        onLoadMore = viewModel::loadMore
    )

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            TopAppBar(
                title = {
                    Text(
                        text = "Community Lists",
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
            val firstError = state.firstPageError
            when {
                firstError != null -> ErrorScreen(message = getErrorMessage(firstError), onRetry = viewModel::retry)
                state.items.isEmpty() && !state.isEmpty -> CircularProgressIndicator(modifier = Modifier.align(Alignment.Center))
                else -> PullToRefreshBox(
                    isRefreshing = state.isRefreshing,
                    onRefresh = viewModel::refresh,
                    modifier = Modifier.fillMaxSize()
                ) {
                    if (state.isEmpty) {
                        EmptyState(
                            icon = Icons.Outlined.Public,
                            title = "No public lists yet",
                            message = if (signedIn) "Be the first to share one: make a list public in the Lists tab."
                                else "Be the first to share one: sign in and make a list public."
                        )
                    } else {
                        LazyColumn(
                            state = listState,
                            contentPadding = PaddingValues(Dimens.ScreenPadding),
                            verticalArrangement = Arrangement.spacedBy(8.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            modifier = Modifier.fillMaxSize()
                        ) {
                            item(key = "intro", contentType = "intro") {
                                Text(
                                    text = "Discover curated lists shared by the WatchWhatWhere community",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    modifier = Modifier
                                        .widthIn(max = Dimens.MaxContentWidth)
                                        .fillMaxWidth()
                                        .padding(horizontal = 4.dp, vertical = 4.dp)
                                )
                            }
                            items(state.items, key = { it.hash }, contentType = { "list" }) { list ->
                                CommunityListCard(
                                    list = list,
                                    onOpen = { onListClick(list.hash) },
                                    onOwner = list.owner.hash.takeIf { ListLinks.isHash(it) }?.let { hash -> { onOwnerClick(hash) } },
                                    modifier = Modifier
                                        .widthIn(max = Dimens.MaxContentWidth)
                                        .fillMaxWidth()
                                )
                            }
                            // Only a failed next page: a failed refresh is the Snackbar's.
                            if (state.isLoadingMore || state.loadMoreError != null) {
                                item(key = "footer", contentType = "footer") {
                                    LoadMoreFooter(
                                        isLoading = state.isLoadingMore,
                                        error = state.loadMoreError,
                                        onRetry = viewModel::retry
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

/**
 * One community list: its name, “<n> titles · <age>”, and the owner (photo and name) that opens
 * their profile ([onOwner], null when the site gave no profile). TalkBack reads it as one item,
 * “<name>, <n> titles, updated <age>, by <owner>”, that opens the list, with the action
 * “View <owner>'s profile”.
 */
@Composable
private fun CommunityListCard(
    list: CommunityList,
    onOpen: () -> Unit,
    onOwner: (() -> Unit)?,
    modifier: Modifier = Modifier
) {
    val locale = LocalConfiguration.current.locales[0]
    val now = remember(list.hash) { System.currentTimeMillis() }
    val name = ListTexts.communityListName(list.nama)
    val owner = ListTexts.ownerName(list.owner.name)
    val count = ListTexts.titleCount(list.itemCount)
    val age = remember(list.updatedAt, now, locale) { ListTexts.age(list.updatedAt, now, locale) }
    val spokenAge = remember(list.updatedAt, now, locale) { ListTexts.spokenAge(list.updatedAt, now, locale) }
    val description = buildString {
        append(name).append(", ").append(count)
        if (spokenAge != null) append(", updated ").append(spokenAge)
        append(", by ").append(owner)
    }

    Card(
        modifier = modifier.clearAndSetSemantics {
            contentDescription = description
            role = Role.Button
            onClick(label = "Open list") {
                onOpen()
                true
            }
            if (onOwner != null) {
                customActions = listOf(
                    CustomAccessibilityAction("View $owner's profile") {
                        onOwner()
                        true
                    }
                )
            }
        },
        colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.surfaceContainer),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(onClick = onOpen)
                .padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Icon(
                imageVector = Icons.AutoMirrored.Filled.PlaylistPlay,
                contentDescription = null,
                modifier = Modifier.size(28.dp),
                tint = MaterialTheme.colorScheme.primary
            )
            Spacer(Modifier.width(12.dp))
            Column(modifier = Modifier.weight(1f)) {
                Text(
                    text = name,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (age != null) "$count · $age" else count,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .then(if (onOwner != null) Modifier.clickable(onClick = onOwner) else Modifier)
                .heightIn(min = 48.dp)
                .padding(horizontal = 16.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Avatar(pictureUrl = list.owner.pictureUrl, name = owner, size = 24.dp)
            Spacer(Modifier.width(8.dp))
            Text(
                text = owner,
                style = MaterialTheme.typography.bodyMedium,
                color = if (onOwner != null) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.weight(1f, fill = false)
            )
        }
    }
}
