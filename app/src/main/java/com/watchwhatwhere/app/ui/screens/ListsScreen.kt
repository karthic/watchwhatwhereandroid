package com.watchwhatwhere.app.ui.screens

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListItemInfo
import androidx.compose.foundation.lazy.LazyListState
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.OpenInNew
import androidx.compose.material.icons.automirrored.filled.PlaylistPlay
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.DragHandle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Share
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.SwapVert
import androidx.compose.material.icons.filled.ThumbDown
import androidx.compose.material.icons.filled.ThumbUp
import androidx.compose.material.icons.filled.VerticalAlignBottom
import androidx.compose.material.icons.filled.VerticalAlignTop
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.DeleteSweep
import androidx.compose.material.icons.outlined.FolderOpen
import androidx.compose.material.icons.outlined.Lock
import androidx.compose.material.icons.outlined.Public
import androidx.compose.material.icons.outlined.RateReview
import androidx.compose.material.icons.outlined.RemoveCircleOutline
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.PrimaryScrollableTabRow
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameNanos
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalSoftwareKeyboardController
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.toggleableState
import androidx.compose.ui.state.ToggleableState
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.hilt.lifecycle.viewmodel.compose.hiltViewModel
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.ProfileTitleItem
import com.watchwhatwhere.app.data.model.PublicUserListType
import com.watchwhatwhere.app.data.model.ReviewItem
import com.watchwhatwhere.app.data.model.UserInfo
import com.watchwhatwhere.app.data.model.UserList
import com.watchwhatwhere.app.data.model.UserListItem
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.ListCopy
import com.watchwhatwhere.app.data.repository.ListLinks
import com.watchwhatwhere.app.data.repository.ListOrder
import com.watchwhatwhere.app.data.repository.ListPrivacy
import com.watchwhatwhere.app.data.repository.ListShare
import com.watchwhatwhere.app.data.repository.Paginator
import com.watchwhatwhere.app.data.repository.PagingState
import com.watchwhatwhere.app.data.repository.ProfileChange
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.accountKey
import com.watchwhatwhere.app.data.repository.userMessage
import com.watchwhatwhere.app.ui.components.EmptyState
import com.watchwhatwhere.app.ui.components.ErrorScreen
import com.watchwhatwhere.app.ui.components.LoadMoreEffect
import com.watchwhatwhere.app.ui.components.LoadMoreFooter
import com.watchwhatwhere.app.ui.components.PosterCard
import com.watchwhatwhere.app.ui.components.PosterGridColumns
import com.watchwhatwhere.app.ui.components.PosterImage
import com.watchwhatwhere.app.ui.components.getErrorMessage
import com.watchwhatwhere.app.ui.shareLink
import com.watchwhatwhere.app.ui.theme.Dimens
import com.watchwhatwhere.app.ui.theme.PosterScrim
import com.watchwhatwhere.app.ui.theme.ScreenInsets
import com.watchwhatwhere.app.ui.theme.StarGold
import com.watchwhatwhere.app.ui.theme.ThumbDownRed
import com.watchwhatwhere.app.ui.theme.ThumbUpGreen
import dagger.hilt.android.lifecycle.HiltViewModel
import kotlinx.coroutines.FlowPreview
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.debounce
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import java.text.SimpleDateFormat
import java.util.Date
import javax.inject.Inject

// ─────────────────────────────────────────────
// ViewModel
// ─────────────────────────────────────────────

/** What one of the lists shows. */
data class PageState<T>(
    val items: List<T> = emptyList(),
    /** The first load: nothing to show yet (full-screen spinner). */
    val isLoading: Boolean = false,
    /** The next page is loading (spinner at the end). */
    val isLoadingMore: Boolean = false,
    /** Pull to refresh (the items stay meanwhile). */
    val isRefreshing: Boolean = false,
    /** Loaded at least once, so an empty [items] means the list is empty. */
    val loaded: Boolean = false,
    /** Time to ask for the next page when the user nears the end. */
    val canLoadMore: Boolean = false,
    /** Nothing could be loaded: full-screen error with Retry (never "empty"). */
    val error: Throwable? = null,
    /** A later page (or a refresh or reload) failed: the list stays, with Retry at its end. */
    val loadMoreError: Throwable? = null
) {
    val isEmpty: Boolean get() = loaded && items.isEmpty() && error == null
}

/**
 * A Snackbar message, optionally with an action (Undo). Every message is a new one (no equality
 * by text), so the same text twice shows twice. It stays until its Snackbar has had its chance
 * (shown, replaced, or cut short because the screen left), so a rotation doesn't lose it and
 * coming back to the screen doesn't show it again ([showMessages]).
 */
class ListsMessage(val text: String, val actionLabel: String? = null, val onAction: (() -> Unit)? = null)

/**
 * The open “Copy titles into “<list>”” dialog (spec F10.6): the list it copies into and whether
 * the copy is running (the dialog shows progress and can't be closed meanwhile).
 */
data class CopyInDialog(val listId: String, val listName: String, val running: Boolean = false)

/** The dialogs about one of the lists (spec F10.3-F10.5), opened from its menu or its page. */
enum class ListDialogKind {
    /** “Who can see “<list>”?” */
    PRIVACY,

    /** ““<list>” is private”: Share link on a private list. */
    PRIVATE_SHARE,
    RENAME,

    /** “Empty “<list>”?” */
    EMPTY,
    DELETE
}

/** An open list dialog: which one, and the id of the list it is about (kept when the system closes the app). */
data class ListDialog(val kind: ListDialogKind, val listId: String)

/** An open list dialog with its list (only while that list is loaded). */
data class ListDialogTarget(val kind: ListDialogKind, val list: UserList)

/**
 * Reorder mode of the open list (spec F10.7): [ids], the titles in the order being edited (kept
 * when the system closes the app), and whether the new order is being saved.
 */
data class ReorderState(val listId: String, val ids: List<Long>, val saving: Boolean = false)

@OptIn(FlowPreview::class)
@HiltViewModel
class ListsViewModel @Inject constructor(
    private val savedStateHandle: SavedStateHandle,
    private val profileRepository: ProfileRepository,
    authRepository: AuthRepository,
    connectivity: NetworkStatus
) : ViewModel() {

    /**
     * A working (validated) connection. Every control that changes the user's data is disabled
     * without one (spec §1.4), the same as the title page's actions.
     */
    val isOnline: StateFlow<Boolean> = connectivity.isOnline

    /** The signed-in user: their hash and watch/seen list privacy, for sharing those lists (F11.6). */
    val currentUser: StateFlow<UserInfo?> = authRepository.authState
        .map { (it as? AuthState.Authenticated)?.user }
        .stateIn(viewModelScope, SharingStarted.Eagerly, (authRepository.authState.value as? AuthState.Authenticated)?.user)

    // Watchlist, Seen, Rated and Reviews are paged with the shared Paginator (no duplicates,
    // a failed page can be retried, the end comes from the site's hasMore).
    private val watchPager = Paginator<ProfileTitleItem, Long>(viewModelScope, keyOf = { it.id }, loader = { page ->
        profileRepository.watchlistPage(page)
    })
    private val seenPager = Paginator<ProfileTitleItem, Long>(viewModelScope, keyOf = { it.id }, loader = { page ->
        profileRepository.seenListPage(page)
    })
    private val ratedPager = Paginator<ProfileTitleItem, Long>(viewModelScope, keyOf = { it.id }, loader = { page ->
        profileRepository.ratedPage(page)
    })
    private val reviewsPager = Paginator<ReviewItem, Long?>(viewModelScope, keyOf = { it.title?.id }, loader = { page ->
        profileRepository.reviewsPage(page)
    })

    val watchlist: StateFlow<PageState<ProfileTitleItem>> = watchPager.state.asPageState()
    val seenList: StateFlow<PageState<ProfileTitleItem>> = seenPager.state.asPageState()
    val rated: StateFlow<PageState<ProfileTitleItem>> = ratedPager.state.asPageState()
    val reviews: StateFlow<PageState<ReviewItem>> = reviewsPager.state.asPageState()

    private val _userLists = MutableStateFlow(PageState<UserList>())
    val userLists: StateFlow<PageState<UserList>> = _userLists.asStateFlow()

    private val _selectedList = MutableStateFlow<UserList?>(null)
    /** The custom list opened in the Lists tab (Back closes it). */
    val selectedList: StateFlow<UserList?> = _selectedList.asStateFlow()

    private val _selectedListItems = MutableStateFlow(PageState<UserListItem>())
    val selectedListItems: StateFlow<PageState<UserListItem>> = _selectedListItems.asStateFlow()

    private val tab = mutableIntStateOf(savedStateHandle.get<Int>(KEY_TAB) ?: 0)
    /** The sub-tab shown (Watchlist, Seen, ...); kept when the system closes the app. */
    var selectedTab: Int
        get() = tab.intValue
        set(value) {
            tab.intValue = value
            savedStateHandle[KEY_TAB] = value
        }

    /** The account's default share list (kept by the site, per account). */
    val defaultShareListId: StateFlow<String?> = profileRepository.defaultShareListId

    private val _message = MutableStateFlow<ListsMessage?>(null)
    /** A message for the user (e.g. the site refused a change: "Maximum of 10 share lists allowed"). */
    val message: StateFlow<ListsMessage?> = _message.asStateFlow()

    private val _copyIn = MutableStateFlow(
        savedStateHandle.get<String>(KEY_COPY_LIST)?.let { id ->
            CopyInDialog(listId = id, listName = savedStateHandle.get<String>(KEY_COPY_NAME).orEmpty())
        }
    )
    /** The open Copy titles in dialog, or null; kept when the system closes the app. */
    val copyIn: StateFlow<CopyInDialog?> = _copyIn.asStateFlow()
    private var copyJob: Job? = null

    private val _dialog = MutableStateFlow(restoreDialog())

    /** The open list dialog with its list, or null (none, or its list isn't loaded yet). */
    val dialog: StateFlow<ListDialogTarget?> = combine(_dialog, _userLists, _selectedList) { open, lists, shown ->
        open ?: return@combine null
        val list = shown?.takeIf { it.id == open.listId } ?: lists.items.firstOrNull { it.id == open.listId }
        list?.let { ListDialogTarget(open.kind, it) }
    }.stateIn(viewModelScope, SharingStarted.Eagerly, null)

    private val _reorder = MutableStateFlow(restoreReorder())

    /** Reorder mode (of the list in [ReorderState.listId]), or null. */
    val reorder: StateFlow<ReorderState?> = _reorder.asStateFlow()

    /** Every title id of the open list in the site's order, the ones not shown included. */
    private var listOrder: List<Long> = emptyList()

    private var userListsJob: Job? = null
    private var listItemsJob: Job? = null
    /** [listItemsJob] keeps a failure quiet ([loadListItems]). */
    private var listItemsQuiet = false

    /**
     * Per list id: changes to its titles sent to the site and not answered yet (a removal, its
     * Undo, a new order). Until they are, a reload of that list waits ([heldReload]): the site's
     * reply could be from before them and bring a removed title back.
     */
    private val titleChangesOut = mutableMapOf<String, Int>()

    /** The open list's reload that waits for [titleChangesOut] (run by [changeTitles]). */
    private var heldReload: HeldReload? = null

    private data class HeldReload(val listId: String, val quiet: Boolean)

    private val _account = MutableStateFlow(0)
    /**
     * Goes up when another account signs in (or the user signs out): everything shown was
     * dropped, and the screen loads its sub-tab again.
     */
    val account: StateFlow<Int> = _account.asStateFlow()

    /** The last [ProfileRepository.changes] this screen has taken into account. */
    private var changesSeen = profileRepository.changes.value

    /** Loaded lists changed on the site while another sub-tab was shown: reloaded when shown. */
    private val stale = mutableSetOf<ListTab>()

    init {
        viewModelScope.launch { profileRepository.refreshDefaultShareList() }

        // The lists belong to the signed-in account (the same key navigation follows): follow it.
        // The screen is only shown signed in, so the first known account is the one the lists
        // were (or will be) loaded for.
        viewModelScope.launch {
            authRepository.authState
                .filter { it !is AuthState.Unknown }
                .map { (it as? AuthState.Authenticated)?.user?.let(::accountKey) }
                .distinctUntilChanged()
                .drop(1)
                .collect { key -> onAccountChanged(signedIn = key != null) }
        }

        // Changes made elsewhere (a title page's watchlist, seen, rating, share or review
        // buttons...): reload what is loaded and can be affected. A burst of taps is one reload.
        viewModelScope.launch {
            profileRepository.changes.debounce(CHANGE_QUIET_MS).collect { now ->
                val kinds = now.kindsSince(changesSeen)
                changesSeen = now
                if (kinds.isNotEmpty()) reloadChanged(kinds)
            }
        }
    }

    /** Signed out, or another account signed in: drop everything of the previous one. */
    private fun onAccountChanged(signedIn: Boolean) {
        listOf(watchPager, seenPager, ratedPager, reviewsPager).forEach { it.reset() }
        userListsJob?.cancel()
        _userLists.value = PageState()
        copyJob?.cancel()
        setCopyIn(null)
        setDialog(null)
        closeList()
        stale.clear()
        changesSeen = profileRepository.changes.value
        if (signedIn) viewModelScope.launch { profileRepository.refreshDefaultShareList() }
        _account.value++
    }

    /**
     * The site's lists changed ([kinds] of change): of the lists those can affect, reload the
     * sub-tab shown and the open list now (their items stay on screen meanwhile, and a paged
     * list keeps the pages loaded, so the user keeps their place) and the other loaded sub-tabs
     * when they are shown. Lists not loaded yet load fresh anyway.
     */
    private fun reloadChanged(kinds: Set<ProfileChange>) {
        val shown = ListTab.entries.getOrNull(selectedTab)
        val pagers = buildList<Pair<ListTab, Paginator<*, *>>> {
            if (ProfileChange.TAGS in kinds) {
                add(ListTab.WATCHLIST to watchPager)
                add(ListTab.SEEN to seenPager)
                add(ListTab.RATED to ratedPager)
            }
            if (ProfileChange.REVIEWS in kinds) add(ListTab.REVIEWS to reviewsPager)
        }
        for ((listTab, pager) in pagers) {
            if (!pager.state.value.loaded && !pager.isBusy) continue
            if (listTab == shown) pager.reloadLoaded() else stale += listTab
        }
        if (ProfileChange.LISTS in kinds) {
            if (_userLists.value.loaded) {
                if (shown == ListTab.LISTS) loadUserLists(refresh = true) else stale += ListTab.LISTS
            }
            _selectedList.value?.let { loadListItems(it.id, refresh = true) }
        }
    }

    /**
     * A change of [kind] this screen made and reloads itself: unless another one of that kind
     * was made meanwhile, the change signal has nothing more of it to reload. Call right after
     * the site accepted it.
     */
    private fun ownChangeApplied(kind: ProfileChange) {
        if (profileRepository.changes.value[kind] == changesSeen[kind] + 1) changesSeen += kind
    }

    /** [message] was shown (or acted on): it goes, unless a newer one replaced it already. */
    fun messageShown(message: ListsMessage) {
        _message.compareAndSet(message, null)
    }

    private fun say(text: String) {
        _message.value = ListsMessage(text)
    }

    /** Make [list] the default share list ([makeDefault] = false: no default). */
    fun setDefaultShareList(list: UserList, makeDefault: Boolean) {
        viewModelScope.launch {
            profileRepository.setDefaultShareList(if (makeDefault) list.id else null)
                .onSuccess {
                    say(
                        if (makeDefault) "Shared titles now go to “${list.nama}”."
                        else "“${list.nama}” is no longer your share list."
                    )
                }
                .onFailure { say("Couldn't change your share list. ${it.userMessage()}") }
        }
    }

    /**
     * Load the first page of a sub-tab's list unless it is already loaded (or failed: Retry);
     * reload it when it changed on the site since it was loaded.
     */
    fun ensureLoaded(tabIndex: Int) {
        val listTab = ListTab.entries.getOrNull(tabIndex) ?: return
        val changed = stale.remove(listTab)
        when (listTab) {
            ListTab.WATCHLIST -> if (changed) watchPager.reloadLoaded() else watchPager.start()
            ListTab.SEEN -> if (changed) seenPager.reloadLoaded() else seenPager.start()
            ListTab.RATED -> if (changed) ratedPager.reloadLoaded() else ratedPager.start()
            ListTab.REVIEWS -> if (changed) reviewsPager.reloadLoaded() else reviewsPager.start()
            ListTab.LISTS -> when {
                changed -> loadUserLists(refresh = true)
                !_userLists.value.loaded && _userLists.value.error == null -> loadUserLists()
            }
        }
    }

    fun loadWatchlist(refresh: Boolean = false) = page(watchPager, refresh)

    fun loadSeenList(refresh: Boolean = false) = page(seenPager, refresh)

    fun loadRated(refresh: Boolean = false) = page(ratedPager, refresh)

    fun loadReviews(refresh: Boolean = false) = page(reviewsPager, refresh)

    fun retryWatchlist() = watchPager.retry()

    fun retrySeenList() = seenPager.retry()

    fun retryRated() = ratedPager.retry()

    fun retryReviews() = reviewsPager.retry()

    /** Next page, or (pull to refresh) from the first page again. A failed page is retried only by Retry. */
    private fun page(pager: Paginator<*, *>, refresh: Boolean) {
        when {
            refresh -> pager.refresh()
            !pager.state.value.loaded -> pager.start()
            else -> pager.loadMore()
        }
    }

    fun loadUserLists(refresh: Boolean = false) {
        if (userListsJob?.isActive == true) return
        _userLists.value = _userLists.value.copy(
            isLoading = _userLists.value.items.isEmpty() && !refresh,
            isRefreshing = refresh,
            error = null
        )
        userListsJob = viewModelScope.launch {
            profileRepository.getUserLists().fold(
                onSuccess = { fetched ->
                    val lists = fetched.distinctBy { it.id }
                    _userLists.value = PageState(items = lists, loaded = true)
                    // A dialog about a list that is gone (deleted on the website meanwhile) closes.
                    _dialog.value?.let { open -> if (lists.none { it.id == open.listId }) setDialog(null) }
                    // Reopen the list that was open (after the system closed the app), or close
                    // one that no longer exists.
                    val openId = _selectedList.value?.id ?: savedStateHandle.get<String>(KEY_LIST)
                    if (openId != null) {
                        val open = lists.firstOrNull { it.id == openId }
                        if (open == null) {
                            closeList()
                        } else if (_selectedList.value == null) {
                            openList(open)
                        } else {
                            _selectedList.value = open
                        }
                    }
                },
                onFailure = { e ->
                    if (_userLists.value.items.isEmpty()) {
                        _userLists.value = PageState(error = e)
                    } else {
                        _userLists.value = _userLists.value.copy(isLoading = false, isRefreshing = false)
                        say("Couldn't refresh your lists. ${e.userMessage()}")
                    }
                }
            )
        }
    }

    fun openList(list: UserList) {
        _selectedList.value = list
        savedStateHandle[KEY_LIST] = list.id
        loadListItems(list.id)
    }

    fun closeList() {
        listItemsJob?.cancel()
        heldReload = null
        _selectedList.value = null
        savedStateHandle.remove<String>(KEY_LIST)
        _selectedListItems.value = PageState()
        listOrder = emptyList()
        setReorder(null)
    }

    /**
     * Load the open list's titles; [refresh] keeps the ones shown meanwhile. A refresh that fails
     * keeps them and says so, unless [quiet]: then a message about why it reloads is showing,
     * and a failed reload must not replace it (it also keeps a list that was left empty). While
     * a change to the list's titles is on its way to the site, the request waits for its answer
     * ([changeTitles]); the progress shows meanwhile.
     */
    fun loadListItems(listId: String, refresh: Boolean = false, quiet: Boolean = false) {
        listItemsJob?.cancel()
        val current = _selectedListItems.value
        _selectedListItems.value = if (refresh && current.loaded) current.copy(isRefreshing = true, error = null)
            else PageState(isLoading = true)
        if ((titleChangesOut[listId] ?: 0) > 0) {
            holdReload(listId, quiet)
            return
        }
        listItemsQuiet = quiet
        listItemsJob = viewModelScope.launch {
            profileRepository.getListItems(listId).fold(
                onSuccess = { list ->
                    _selectedListItems.value = PageState(items = list.items.distinctBy { it.id }, loaded = true)
                    listOrder = list.order
                },
                onFailure = { e ->
                    val shown = _selectedListItems.value
                    if (shown.items.isNotEmpty() || (quiet && shown.loaded)) {
                        _selectedListItems.value = shown.copy(isRefreshing = false)
                        if (!quiet) say("Couldn't refresh this list. ${e.userMessage()}")
                    } else {
                        // A failure is an error with Retry, never "This list is empty".
                        _selectedListItems.value = PageState(error = e)
                    }
                }
            )
        }
    }

    /**
     * Remove [item] from the open list at once, then on the site. Removed: "Removed “<title>” from
     * “<list>”." with Undo. Refused or failed: the title comes back where it was.
     */
    fun removeFromList(item: UserListItem) {
        val list = _selectedList.value ?: return
        val shown = _selectedListItems.value
        if (shown.items.none { it.id == item.id }) return
        val orderBefore = listOrder.ifEmpty { shown.items.map { it.id } }
        takeOut(list.id, item)
        changeTitles(list.id) {
            profileRepository.removeFromList(list.id, item.id.toString())
                .onSuccess {
                    ownChangeApplied(ProfileChange.LISTS)
                    _message.value = ListsMessage(
                        text = "Removed “${titleOf(item)}” from “${list.nama}”.",
                        actionLabel = "Undo",
                        onAction = { undoRemove(list, item, orderBefore) }
                    )
                }
                .onFailure { e ->
                    putBack(list.id, item, orderBefore)
                    say("Couldn't remove it. ${e.userMessage()}")
                }
        }
    }

    /**
     * Undo of a removal: the title is back in its place at once; the site gets additem and then
     * the order from before the removal. A failure says “Couldn't put it back. <message>” and
     * reloads the list quietly, so a reload that fails too (offline) doesn't replace that
     * message. Without additem the title isn't in the list, so it leaves the grid again; after
     * additem it stays (only its place may differ until the reload).
     */
    private fun undoRemove(list: UserList, item: UserListItem, orderBefore: List<Long>) {
        putBack(list.id, item, orderBefore)
        changeTitles(list.id) {
            val addError = profileRepository.addToList(list.id, item.id.toString()).exceptionOrNull()
            if (addError != null) takeOut(list.id, item)
            val error = addError ?: run {
                ownChangeApplied(ProfileChange.LISTS)
                val order = ListOrder.undoOrder(orderBefore)
                if (order.isEmpty()) null
                else profileRepository.reorderList(list.id, order)
                    .onSuccess { ownChangeApplied(ProfileChange.LISTS) }
                    .exceptionOrNull()
            }
            if (error != null) {
                say("Couldn't put it back. ${error.userMessage()}")
                if (_selectedList.value?.id == list.id) loadListItems(list.id, refresh = true, quiet = true)
            }
        }
    }

    /**
     * Send a change to [listId]'s titles ([send]) that the phone shows already. A reload of that
     * list on its way would answer with the titles from before the change, so it is dropped and
     * asked again once the site has answered every change; one asked for meanwhile waits as well
     * ([loadListItems]). So a removed title can't come back from a reply built before its removal
     * (nor an Undo or a new order be undone by one).
     */
    private fun changeTitles(listId: String, send: suspend () -> Unit) {
        if (listItemsJob?.isActive == true && _selectedList.value?.id == listId) {
            listItemsJob?.cancel()
            holdReload(listId, listItemsQuiet)
        }
        titleChangesOut[listId] = (titleChangesOut[listId] ?: 0) + 1
        viewModelScope.launch {
            try {
                send()
            } finally {
                val left = (titleChangesOut[listId] ?: 1) - 1
                if (left > 0) {
                    titleChangesOut[listId] = left
                } else {
                    titleChangesOut.remove(listId)
                    heldReload?.takeIf { it.listId == listId }?.let { held ->
                        heldReload = null
                        if (_selectedList.value?.id == listId) loadListItems(listId, refresh = true, quiet = held.quiet)
                    }
                }
            }
        }
    }

    /** Reload [listId] once its changes are answered; quiet if any reload waiting for them is. */
    private fun holdReload(listId: String, quiet: Boolean) {
        val waiting = heldReload?.takeIf { it.listId == listId }
        heldReload = HeldReload(listId, quiet = quiet || waiting?.quiet == true)
    }

    /** Take [item] out of the open list on the phone (if that is still [listId]). */
    private fun takeOut(listId: String, item: UserListItem) {
        if (_selectedList.value?.id != listId) return
        val shown = _selectedListItems.value
        _selectedListItems.value = shown.copy(items = shown.items.filterNot { it.id == item.id })
        listOrder = listOrder - item.id
    }

    /** Show [item] again in the open list (if it is still [listId]) where [orderBefore] had it. */
    private fun putBack(listId: String, item: UserListItem, orderBefore: List<Long>) {
        if (_selectedList.value?.id != listId) return
        val shown = _selectedListItems.value
        _selectedListItems.value = shown.copy(items = ListOrder.reinsert(shown.items, item, orderBefore) { it.id })
        val present = (listOrder + item.id).toHashSet()
        listOrder = orderBefore.filter { it in present } + listOrder.filter { it !in orderBefore }
    }

    private fun titleOf(item: UserListItem): String = item.nama?.trim()?.takeIf { it.isNotEmpty() } ?: "this title"

    /** Open Copy titles in for [list] (F10.6). */
    fun showCopyIn(list: UserList) {
        if (_copyIn.value?.running == true) return
        setCopyIn(CopyInDialog(listId = list.id, listName = list.nama))
    }

    /** Close Copy titles in; not while its copy runs (the dialog closes when it ends). */
    fun dismissCopyIn() {
        if (_copyIn.value?.running == true) return
        setCopyIn(null)
    }

    private fun setCopyIn(dialog: CopyInDialog?) {
        _copyIn.value = dialog
        if (dialog == null) {
            savedStateHandle.remove<String>(KEY_COPY_LIST)
            savedStateHandle.remove<String>(KEY_COPY_NAME)
        } else {
            savedStateHandle[KEY_COPY_LIST] = dialog.listId
            savedStateHandle[KEY_COPY_NAME] = dialog.listName
        }
    }

    /**
     * Copy titles into the dialog's list from [source] ([ListCopy.WATCHLIST], [ListCopy.SEEN] or
     * another list's hash). The dialog shows progress until the site answers, then closes; a
     * Snackbar says how many titles were copied, or the site's reason it couldn't. The open
     * list reloads when titles came in.
     */
    fun copyTitlesIn(source: String) {
        val dialog = _copyIn.value ?: return
        if (dialog.running) return
        _copyIn.value = dialog.copy(running = true)
        copyJob = viewModelScope.launch {
            val result = profileRepository.copyItems(dialog.listId, source)
            setCopyIn(null)
            result
                .onSuccess { count ->
                    ownChangeApplied(ProfileChange.LISTS)
                    say(ListCopy.resultText(count, dialog.listName))
                    if (count > 0 && _selectedList.value?.id == dialog.listId) {
                        loadListItems(dialog.listId, refresh = true)
                    }
                }
                .onFailure { say(it.userMessage()) }
        }
    }

    // ── Dialogs about a list (F10.3-F10.5) ───────────────────────────────

    /** Open [kind] for [list] (one dialog at a time). */
    fun openDialog(kind: ListDialogKind, list: UserList) {
        setDialog(ListDialog(kind, list.id))
    }

    fun dismissDialog() {
        setDialog(null)
    }

    private fun setDialog(dialog: ListDialog?) {
        _dialog.value = dialog
        if (dialog == null) savedStateHandle.remove<String>(KEY_DIALOG)
        else savedStateHandle[KEY_DIALOG] = dialog.kind.name + ":" + dialog.listId
    }

    private fun restoreDialog(): ListDialog? {
        val saved = savedStateHandle.get<String>(KEY_DIALOG) ?: return null
        val kind = ListDialogKind.entries.firstOrNull { it.name == saved.substringBefore(':') } ?: return null
        val listId = saved.substringAfter(':', "").takeIf { it.isNotEmpty() } ?: return null
        return ListDialog(kind, listId)
    }

    /** Show [text] in a Snackbar (e.g. why a list's link can't be shared yet). */
    fun showMessage(text: String) {
        say(text)
    }

    /**
     * Change who can see [list] ([ListPrivacy]): the dialog closes, the site is asked, and a
     * Snackbar says who can see it now, or why it couldn't be changed.
     */
    fun changePrivacy(list: UserList, privacy: String) {
        setDialog(null)
        if (privacy !in ListPrivacy.VALUES || ListPrivacy.of(list.privacy) == privacy) return
        viewModelScope.launch {
            profileRepository.updatePrivacy(list.id, privacy)
                .onSuccess {
                    ownChangeApplied(ProfileChange.LISTS)
                    updateList(list.id) { it.copy(privacy = privacy) }
                    say(ListPrivacy.savedText(privacy, list.nama))
                    if (_userLists.value.loaded) loadUserLists(refresh = true)
                }
                .onFailure { say("${ListPrivacy.CHANGE_FAILED} ${it.userMessage()}") }
        }
    }

    /** Remove every title from [list] (Empty list); the list itself stays. */
    fun clearList(list: UserList) {
        setDialog(null)
        viewModelScope.launch {
            profileRepository.clearList(list.id)
                .onSuccess {
                    ownChangeApplied(ProfileChange.LISTS)
                    if (_selectedList.value?.id == list.id) {
                        listItemsJob?.cancel()
                        _selectedListItems.value = PageState(loaded = true)
                        listOrder = emptyList()
                        setReorder(null)
                    }
                    say("“${list.nama}” is now empty.")
                }
                .onFailure { say("Couldn't empty the list. ${it.userMessage()}") }
        }
    }

    /** [change] applied to the list [listId] where it is shown (My Lists and the open list). */
    private fun updateList(listId: String, change: (UserList) -> UserList) {
        val lists = _userLists.value
        if (lists.items.any { it.id == listId }) {
            _userLists.value = lists.copy(items = lists.items.map { if (it.id == listId) change(it) else it })
        }
        _selectedList.value?.takeIf { it.id == listId }?.let { _selectedList.value = change(it) }
    }

    // ── Reorder (F10.7) ─────────────────────────────────────────────────

    /** The open list's titles in the order being edited (titles added or gone meanwhile included). */
    fun reorderRows(state: ReorderState, items: List<UserListItem>): List<UserListItem> {
        val byId = items.associateBy { it.id }
        return ListOrder.reconcile(state.ids, items.map { it.id }).mapNotNull { byId[it] }
    }

    /** Reorder the open list (two titles or more). */
    fun startReorder() {
        val list = _selectedList.value ?: return
        val ids = _selectedListItems.value.items.map { it.id }
        if (ids.size < 2) return
        setReorder(ReorderState(list.id, ids))
    }

    /** Move the title at [from] to [to] (indexes of the rows shown in Reorder). */
    fun moveInReorder(from: Int, to: Int) {
        val state = _reorder.value?.takeUnless { it.saving } ?: return
        val current = ListOrder.reconcile(state.ids, _selectedListItems.value.items.map { it.id })
        setReorder(state.copy(ids = ListOrder.moved(current, from, to)))
    }

    /** Move one title to the top, up, down or to the bottom (its menu and TalkBack's actions). */
    fun moveTitle(titleId: Long, move: ListOrder.Move) {
        val state = _reorder.value?.takeUnless { it.saving } ?: return
        val current = ListOrder.reconcile(state.ids, _selectedListItems.value.items.map { it.id })
        val index = current.indexOf(titleId)
        val target = ListOrder.targetOf(index, current.size, move) ?: return
        setReorder(state.copy(ids = ListOrder.moved(current, index, target)))
    }

    /**
     * The order in Reorder may differ from the list's [page]: it does, or the list's titles aren't
     * loaded (a Reorder brought back after the system closed the app, before its titles are back),
     * so ✕ and Back ask before the order being edited is dropped unseen.
     */
    fun reorderChanged(state: ReorderState, page: PageState<UserListItem>): Boolean {
        if (!page.loaded) return true
        val shown = page.items.map { it.id }
        return ListOrder.reconcile(state.ids, shown) != shown
    }

    /** Leave Reorder without saving (not while the new order is being saved). */
    fun cancelReorder() {
        if (_reorder.value?.saving == true) return
        setReorder(null)
    }

    /**
     * Done: send the new order once (the titles shown, then the hidden ones in their old
     * relative order). Saved: back to the grid in that order, “Order saved.”. Failed: Reorder
     * stays, with Retry. An unchanged order just leaves Reorder.
     */
    fun saveReorder() {
        val state = _reorder.value ?: return
        if (state.saving) return
        // The titles aren't loaded (still loading, or failed): nothing to compare the order with,
        // and an empty list must not count as "unchanged" and drop the order being edited.
        if (!_selectedListItems.value.loaded) return
        val list = _selectedList.value?.takeIf { it.id == state.listId } ?: return
        val shown = _selectedListItems.value.items.map { it.id }
        val ordered = ListOrder.reconcile(state.ids, shown)
        if (ordered == shown) {
            setReorder(null)
            return
        }
        val order = ListOrder.reorderToSend(ordered, listOrder.ifEmpty { shown })
        _reorder.value = state.copy(ids = ordered, saving = true)
        changeTitles(list.id) {
            profileRepository.reorderList(list.id, order)
                .onSuccess {
                    ownChangeApplied(ProfileChange.LISTS)
                    if (_selectedList.value?.id == list.id) {
                        val current = _selectedListItems.value
                        val byId = current.items.associateBy { it.id }
                        _selectedListItems.value = current.copy(
                            items = ListOrder.reconcile(ordered, current.items.map { it.id }).mapNotNull { byId[it] }
                        )
                        listOrder = order
                    }
                    if (_reorder.value?.listId == list.id) setReorder(null)
                    say("Order saved.")
                }
                .onFailure { e ->
                    _reorder.value?.takeIf { it.listId == list.id }?.let { _reorder.value = it.copy(saving = false) }
                    _message.value = ListsMessage(
                        text = "Couldn't save the new order. ${e.userMessage()}",
                        actionLabel = "Retry",
                        onAction = { saveReorder() }
                    )
                }
        }
    }

    private fun setReorder(state: ReorderState?) {
        _reorder.value = state
        if (state == null) {
            savedStateHandle.remove<String>(KEY_REORDER_LIST)
            savedStateHandle.remove<LongArray>(KEY_REORDER_IDS)
        } else {
            savedStateHandle[KEY_REORDER_LIST] = state.listId
            savedStateHandle[KEY_REORDER_IDS] = state.ids.toLongArray()
        }
    }

    private fun restoreReorder(): ReorderState? {
        val listId = savedStateHandle.get<String>(KEY_REORDER_LIST) ?: return null
        val ids = savedStateHandle.get<LongArray>(KEY_REORDER_IDS)?.toList() ?: return null
        return ReorderState(listId, ids)
    }

    // ── Create, rename, delete ──────────────────────────────────────────

    /** New lists are private unless the user chooses otherwise. */
    fun createList(name: String, privacy: String = "private") {
        viewModelScope.launch {
            profileRepository.createList(name.trim(), privacy)
                .onSuccess {
                    ownChangeApplied(ProfileChange.LISTS)
                    say("Created “${name.trim()}”.")
                    loadUserLists(refresh = true)
                }
                .onFailure { say("Couldn't create the list. ${it.userMessage()}") }
        }
    }

    fun deleteList(list: UserList) {
        viewModelScope.launch {
            profileRepository.deleteList(list.id)
                .onSuccess {
                    ownChangeApplied(ProfileChange.LISTS)
                    if (_selectedList.value?.id == list.id) closeList()
                    if (_dialog.value?.listId == list.id) setDialog(null)
                    say("Deleted “${list.nama}”.")
                    loadUserLists(refresh = true)
                }
                .onFailure { say("Couldn't delete the list. ${it.userMessage()}") }
        }
    }

    fun renameList(list: UserList, newName: String) {
        viewModelScope.launch {
            profileRepository.renameList(list.id, newName.trim())
                .onSuccess {
                    ownChangeApplied(ProfileChange.LISTS)
                    if (_selectedList.value?.id == list.id) _selectedList.value = list.copy(nama = newName.trim())
                    loadUserLists(refresh = true)
                }
                .onFailure { say("Couldn't rename the list. ${it.userMessage()}") }
        }
    }

    fun editReview(titleId: Long, content: String) {
        viewModelScope.launch {
            profileRepository.submitReview(titleId.toString(), content)
                .onSuccess {
                    ownChangeApplied(ProfileChange.REVIEWS)
                    say("Review saved.")
                    reviewsPager.reloadLoaded()     // the user keeps their place in the list
                }
                .onFailure { say("Couldn't save your review. ${it.userMessage()}") }
        }
    }

    fun deleteReview(titleId: Long) {
        viewModelScope.launch {
            profileRepository.deleteReview(titleId.toString())
                .onSuccess {
                    ownChangeApplied(ProfileChange.REVIEWS)
                    say("Review deleted.")
                    reviewsPager.reloadLoaded()
                }
                .onFailure { say("Couldn't delete your review. ${it.userMessage()}") }
        }
    }

    private fun <T> StateFlow<PagingState<T>>.asPageState(): StateFlow<PageState<T>> =
        map { it.toPageState() }.stateIn(viewModelScope, SharingStarted.Eagerly, value.toPageState())

    private fun <T> PagingState<T>.toPageState() = PageState(
        items = items,
        // Also while the next page loads after a first page with nothing to show (all filtered out).
        isLoading = items.isEmpty() && (isLoadingFirstPage || isLoadingMore),
        isLoadingMore = isLoadingMore && items.isNotEmpty(),
        isRefreshing = isRefreshing,
        loaded = loaded || endReached,
        // A failed refresh or reload shows at the list's end too, with Retry.
        canLoadMore = canLoadMoreUnlessFailed,
        error = firstPageError,
        loadMoreError = footerError
    )

    private companion object {
        const val KEY_TAB = "lists_tab"
        const val KEY_LIST = "lists_open"
        const val KEY_COPY_LIST = "lists_copy_in"
        const val KEY_COPY_NAME = "lists_copy_in_name"
        const val KEY_DIALOG = "lists_dialog"
        const val KEY_REORDER_LIST = "lists_reorder"
        const val KEY_REORDER_IDS = "lists_reorder_ids"
        const val CHANGE_QUIET_MS = 300L
    }
}

// ─────────────────────────────────────────────
// Screen
// ─────────────────────────────────────────────

private enum class ListTab(val label: String) {
    WATCHLIST("Watchlist"),
    SEEN("Seen"),
    RATED("Rated"),
    REVIEWS("Reviews"),
    LISTS("Lists")
}

/**
 * My Lists: the Watchlist, Seen, Rated, Reviews and Lists sub-tabs, one custom list's titles,
 * and Reorder of that list. Its top bar opens Community Lists ([onCommunityListsClick]) and, on
 * the Watchlist and Seen sub-tabs, shares the user's own list (spec F11.6); a custom list's bar
 * and menus share its link, change who can see it, rename, copy titles in, reorder, empty and
 * delete it (spec F10). [onOpenPublicList] opens a list's public page by its hash;
 * [onEditProfile] is where the user makes their watch or seen list public.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun ListsScreen(
    onTitleClick: (Long) -> Unit,
    onCommunityListsClick: () -> Unit,
    onOpenPublicList: (String) -> Unit,
    onEditProfile: () -> Unit,
    viewModel: ListsViewModel = hiltViewModel()
) {
    val tabs = ListTab.entries
    val selectedTab = viewModel.selectedTab.coerceIn(0, tabs.lastIndex)
    val selectedList by viewModel.selectedList.collectAsStateWithLifecycle()
    val itemsState by viewModel.selectedListItems.collectAsStateWithLifecycle()
    val defaultShareId by viewModel.defaultShareListId.collectAsStateWithLifecycle()
    val isOnline by viewModel.isOnline.collectAsStateWithLifecycle()
    val copyIn by viewModel.copyIn.collectAsStateWithLifecycle()
    val dialog by viewModel.dialog.collectAsStateWithLifecycle()
    val reorder by viewModel.reorder.collectAsStateWithLifecycle()
    val user by viewModel.currentUser.collectAsStateWithLifecycle()
    val snackbarHostState = remember { SnackbarHostState() }
    val context = LocalContext.current

    // Each list keeps its scroll position while switching sub-tabs.
    val watchGrid = rememberLazyGridState()
    val seenGrid = rememberLazyGridState()
    val ratedGrid = rememberLazyGridState()
    val listGrid = rememberLazyGridState()
    val reviewsList = rememberLazyListState()
    val reorderList = rememberLazyListState()

    // Again for another account (everything was dropped) while the screen stays on.
    val account by viewModel.account.collectAsStateWithLifecycle()
    LaunchedEffect(selectedTab, account) { viewModel.ensureLoaded(selectedTab) }

    // Messages from the site (e.g. "Maximum of 10 share lists allowed"), confirmations and Undo.
    MessageSnackbars(viewModel.message, snackbarHostState, viewModel::messageShown)

    val openList = selectedList
    // Reorder of the open list (it survives rotation and the system closing the app).
    val reordering = reorder?.takeIf { it.listId == openList?.id }
    val reorderChanged = reordering != null && viewModel.reorderChanged(reordering, itemsState)
    var confirmDiscard by rememberSaveable { mutableStateOf(false) }
    // "Your watch list is private" / "Your seen list is private" (the list's key), or null.
    var ownListPrivate by rememberSaveable { mutableStateOf<String?>(null) }

    // Back leaves Reorder first (asking when the order changed), then closes the opened list
    // (system and predictive Back).
    BackHandler(enabled = openList != null) {
        when {
            reordering == null -> viewModel.closeList()
            reordering.saving -> Unit
            reorderChanged -> confirmDiscard = true
            else -> viewModel.cancelReorder()
        }
    }

    // Share link: the share sheet for a link or public list; a private one explains first.
    val shareList: (UserList) -> Unit = { list ->
        when (val share = ListShare.decide(list.privacy, list.hash)) {
            is ListShare.Send -> context.shareLink(share.url, ListLinks.subject(list.nama))
            ListShare.Private -> viewModel.openDialog(ListDialogKind.PRIVATE_SHARE, list)
            ListShare.NoLink -> viewModel.showMessage(ListShare.NO_LINK)
        }
    }

    // The user's own watch list or seen list (F11.6): shared when public, else explained.
    val shareOwnList: (PublicUserListType) -> Unit = { type ->
        val me = user
        val hash = me?.hash
        if (me != null && hash != null) {
            val isPrivate = if (type == PublicUserListType.WATCHLIST) me.watchPrivate else me.seenPrivate
            if (isPrivate) ownListPrivate = type.key
            else context.shareLink(ListLinks.userList(hash, type), ListLinks.userListSubject(me.name, type))
        }
    }

    copyIn?.let { open ->
        // A fresh choice and link for another list.
        key(open.listId) {
            CopyTitlesInDialog(
                listName = open.listName,
                running = open.running,
                isOnline = isOnline,
                onCopy = viewModel::copyTitlesIn,
                onDismiss = viewModel::dismissCopyIn
            )
        }
    }

    dialog?.let { target ->
        // Fresh fields for another list or dialog.
        key(target.kind, target.list.id) {
            ListDialogs(
                target = target,
                canChange = isOnline,
                onPrivacy = { privacy -> viewModel.changePrivacy(target.list, privacy) },
                onWhoCanSee = { viewModel.openDialog(ListDialogKind.PRIVACY, target.list) },
                onRename = { name ->
                    viewModel.dismissDialog()
                    viewModel.renameList(target.list, name)
                },
                onEmpty = { viewModel.clearList(target.list) },
                onDelete = {
                    viewModel.dismissDialog()
                    viewModel.deleteList(target.list)
                },
                onDismiss = viewModel::dismissDialog
            )
        }
    }

    ownListPrivate?.let { PublicUserListType.fromKey(it) }?.let { type ->
        OwnListPrivateDialog(
            type = type,
            onEditProfile = {
                ownListPrivate = null
                onEditProfile()
            },
            onDismiss = { ownListPrivate = null }
        )
    }

    if (confirmDiscard) {
        AlertDialog(
            onDismissRequest = { confirmDiscard = false },
            title = { Text("Discard the new order?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        confirmDiscard = false
                        viewModel.cancelReorder()
                    }
                ) { Text("Discard") }
            },
            dismissButton = {
                TextButton(onClick = { confirmDiscard = false }) { Text("Keep editing") }
            }
        )
    }

    Scaffold(
        contentWindowInsets = ScreenInsets.content,
        snackbarHost = { SnackbarHost(snackbarHostState) },
        topBar = {
            when {
                openList != null && reordering != null -> ReorderTopBar(
                    saving = reordering.saving,
                    // Not before the titles are loaded (nothing to compare the order with).
                    canSave = itemsState.loaded && (!reorderChanged || isOnline),
                    onCancel = { if (reorderChanged) confirmDiscard = true else viewModel.cancelReorder() },
                    onDone = viewModel::saveReorder
                )
                openList != null -> ListDetailTopBar(
                    list = openList,
                    titleCount = itemsState.items.size,
                    loaded = itemsState.loaded,
                    isShareList = openList.id == defaultShareId,
                    canChange = isOnline,
                    onBack = viewModel::closeList,
                    onShare = { shareList(openList) },
                    onDialog = { kind -> viewModel.openDialog(kind, openList) },
                    onCopyIn = { viewModel.showCopyIn(openList) },
                    onReorder = viewModel::startReorder,
                    onOpenPublicPage = { hash -> onOpenPublicList(hash) },
                    onUseAsShareList = { use -> viewModel.setDefaultShareList(openList, makeDefault = use) }
                )
                else -> TopAppBar(
                    title = {
                        Text(
                            text = "My Lists",
                            maxLines = 1,
                            overflow = TextOverflow.Ellipsis,
                            modifier = Modifier.semantics { heading() }
                        )
                    },
                    actions = {
                        val ownType = when (tabs[selectedTab]) {
                            ListTab.WATCHLIST -> PublicUserListType.WATCHLIST
                            ListTab.SEEN -> PublicUserListType.SEENLIST
                            else -> null
                        }
                        if (ownType != null && user?.hash != null) {
                            IconButton(onClick = { shareOwnList(ownType) }) {
                                Icon(
                                    Icons.Filled.Share,
                                    contentDescription = if (ownType == PublicUserListType.WATCHLIST) "Share your watch list"
                                        else "Share your seen list"
                                )
                            }
                        }
                        IconButton(onClick = onCommunityListsClick) {
                            Icon(Icons.Outlined.Public, contentDescription = "Community Lists")
                        }
                    },
                    windowInsets = ScreenInsets.topBar,
                    colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
                )
            }
        }
    ) { paddingValues ->
        Column(
            modifier = Modifier
                .fillMaxSize()
                .padding(paddingValues)
        ) {
            val itemsError = itemsState.error
            when {
                // The titles couldn't be loaded (e.g. a Reorder brought back after the system
                // closed the app): Try Again, and the order being edited stays meanwhile.
                openList != null && reordering != null && itemsError != null && itemsState.items.isEmpty() ->
                    ErrorScreen(
                        message = getErrorMessage(itemsError),
                        onRetry = { viewModel.loadListItems(openList.id) }
                    )
                openList != null && reordering != null -> ReorderTitles(
                    rows = viewModel.reorderRows(reordering, itemsState.items),
                    loading = itemsState.isLoading,
                    saving = reordering.saving,
                    listState = reorderList,
                    onMove = viewModel::moveInReorder,
                    onMoveTitle = viewModel::moveTitle
                )
                openList != null -> ListDetail(
                    list = openList,
                    itemsState = itemsState,
                    gridState = listGrid,
                    isShareList = openList.id == defaultShareId,
                    isOnline = isOnline,
                    onTitleClick = onTitleClick,
                    onRemove = { viewModel.removeFromList(it) },
                    onCopyIn = { viewModel.showCopyIn(openList) },
                    onMakeShareList = { viewModel.setDefaultShareList(openList, makeDefault = true) },
                    onRetry = { viewModel.loadListItems(openList.id) },
                    onRefresh = { viewModel.loadListItems(openList.id, refresh = true) }
                )
                else -> ListTabs(
                    viewModel = viewModel,
                    tabs = tabs,
                    selectedTab = selectedTab,
                    isOnline = isOnline,
                    watchGrid = watchGrid,
                    seenGrid = seenGrid,
                    ratedGrid = ratedGrid,
                    reviewsList = reviewsList,
                    onTitleClick = onTitleClick,
                    onShareList = shareList
                )
            }
        }
    }
}

/** The sub-tabs (Watchlist, Seen, Rated, Reviews, Lists) and the one selected. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListTabs(
    viewModel: ListsViewModel,
    tabs: List<ListTab>,
    selectedTab: Int,
    isOnline: Boolean,
    watchGrid: LazyGridState,
    seenGrid: LazyGridState,
    ratedGrid: LazyGridState,
    reviewsList: LazyListState,
    onTitleClick: (Long) -> Unit,
    onShareList: (UserList) -> Unit
) {
    Column(modifier = Modifier.fillMaxSize()) {
        PrimaryScrollableTabRow(
            selectedTabIndex = selectedTab,
            edgePadding = 8.dp,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.primary
        ) {
            tabs.forEachIndexed { index, tab ->
                Tab(
                    selected = selectedTab == index,
                    onClick = { viewModel.selectedTab = index },
                    text = {
                        Text(
                            text = tab.label,
                            fontWeight = if (selectedTab == index) FontWeight.Bold else FontWeight.Normal
                        )
                    },
                    selectedContentColor = MaterialTheme.colorScheme.primary,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }

        when (tabs[selectedTab]) {
            ListTab.WATCHLIST -> {
                val state by viewModel.watchlist.collectAsStateWithLifecycle()
                ProfileTitleGrid(
                    state = state,
                    gridState = watchGrid,
                    emptyTitle = "Your watchlist is empty",
                    emptyMessage = "Add titles to your watchlist from their page.",
                    onTitleClick = onTitleClick,
                    onLoadMore = { viewModel.loadWatchlist() },
                    onRefresh = { viewModel.loadWatchlist(refresh = true) },
                    onRetry = { viewModel.retryWatchlist() }
                )
            }
            ListTab.SEEN -> {
                val state by viewModel.seenList.collectAsStateWithLifecycle()
                ProfileTitleGrid(
                    state = state,
                    gridState = seenGrid,
                    emptyTitle = "Nothing marked as seen yet",
                    emptyMessage = "Mark titles you've watched on their page.",
                    onTitleClick = onTitleClick,
                    onLoadMore = { viewModel.loadSeenList() },
                    onRefresh = { viewModel.loadSeenList(refresh = true) },
                    onRetry = { viewModel.retrySeenList() }
                )
            }
            ListTab.RATED -> {
                val state by viewModel.rated.collectAsStateWithLifecycle()
                ProfileTitleGrid(
                    state = state,
                    gridState = ratedGrid,
                    emptyTitle = "No ratings yet",
                    emptyMessage = "Like, dislike or rate titles on their page.",
                    onTitleClick = onTitleClick,
                    onLoadMore = { viewModel.loadRated() },
                    onRefresh = { viewModel.loadRated(refresh = true) },
                    onRetry = { viewModel.retryRated() },
                    showRatingBadge = true
                )
            }
            ListTab.REVIEWS -> {
                val state by viewModel.reviews.collectAsStateWithLifecycle()
                ReviewsList(
                    state = state,
                    listState = reviewsList,
                    onTitleClick = onTitleClick,
                    onLoadMore = { viewModel.loadReviews() },
                    onRefresh = { viewModel.loadReviews(refresh = true) },
                    onRetry = { viewModel.retryReviews() },
                    canChange = isOnline,
                    onEditReview = { titleId, content -> viewModel.editReview(titleId, content) },
                    onDeleteReview = { titleId -> viewModel.deleteReview(titleId) }
                )
            }
            ListTab.LISTS -> {
                val state by viewModel.userLists.collectAsStateWithLifecycle()
                val defaultShareId by viewModel.defaultShareListId.collectAsStateWithLifecycle()
                CustomListsTab(
                    state = state,
                    defaultShareId = defaultShareId,
                    canChange = isOnline,
                    onOpen = { viewModel.openList(it) },
                    onCreate = { name, privacy -> viewModel.createList(name, privacy) },
                    onShare = onShareList,
                    onDialog = { list, kind -> viewModel.openDialog(kind, list) },
                    onCopyIn = { viewModel.showCopyIn(it) },
                    onSetDefault = { list, makeDefault -> viewModel.setDefaultShareList(list, makeDefault) },
                    onRefresh = { viewModel.loadUserLists(refresh = true) },
                    onRetry = { viewModel.loadUserLists() }
                )
            }
        }
    }
}

// ─────────────────────────────────────────────
// Profile title grid (watchlist, seen, rated)
// ─────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ProfileTitleGrid(
    state: PageState<ProfileTitleItem>,
    gridState: LazyGridState,
    emptyTitle: String,
    emptyMessage: String,
    onTitleClick: (Long) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    showRatingBadge: Boolean = false
) {
    LoadMoreEffect(
        state = gridState,
        itemCount = state.items.size,
        canLoadMore = state.canLoadMore,
        onLoadMore = onLoadMore
    )

    when {
        state.isLoading || (!state.loaded && state.error == null && state.items.isEmpty()) -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.error != null -> {
            ErrorScreen(message = getErrorMessage(state.error), onRetry = onRetry)
        }
        else -> {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (state.isEmpty) {
                    EmptyState(
                        icon = Icons.AutoMirrored.Filled.PlaylistPlay,
                        title = emptyTitle,
                        message = emptyMessage
                    )
                } else {
                    LazyVerticalGrid(
                        columns = PosterGridColumns,
                        state = gridState,
                        contentPadding = PaddingValues(Dimens.ScreenPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(state.items, key = { it.id }, contentType = { "title" }) { item ->
                            ProfileTitleCard(
                                item = item,
                                onClick = { onTitleClick(item.id) },
                                showRatingBadge = showRatingBadge
                            )
                        }
                        if (state.isLoadingMore || state.loadMoreError != null) {
                            item(key = "footer", span = { GridItemSpan(maxLineSpan) }, contentType = "footer") {
                                LoadMoreFooter(
                                    isLoading = state.isLoadingMore,
                                    error = state.loadMoreError,
                                    onRetry = onRetry
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ProfileTitleCard(
    item: ProfileTitleItem,
    onClick: () -> Unit,
    showRatingBadge: Boolean = false
) {
    val voteDir = item.tagData // "up" or "down"
    val stars = item.starRating?.takeIf { it > 0 }
    val hasVote = voteDir == "up" || voteDir == "down"
    val showBadge = showRatingBadge && (hasVote || stars != null)
    val rating = if (showBadge) {
        listOfNotNull(
            when (voteDir) {
                "up" -> "liked"
                "down" -> "disliked"
                else -> null
            },
            stars?.let { "rated $it out of 5" }
        ).joinToString(", ")
    } else {
        null
    }

    PosterCard(
        posterUrl = item.posterUrl,
        label = item.displayTitle,
        onClick = onClick,
        stateDescription = rating,
        badge = if (showBadge) {
            {
                RatingBadge(
                    voteDir = voteDir,
                    stars = stars,
                    modifier = Modifier
                        .align(Alignment.TopEnd)
                        .padding(4.dp)
                )
            }
        } else {
            null
        }
    )
}

/** Thumb up/down and the star rating, drawn over a poster (TalkBack hears it from the card). */
@Composable
private fun RatingBadge(voteDir: String?, stars: Int?, modifier: Modifier = Modifier) {
    Row(
        modifier = modifier
            .background(PosterScrim, RoundedCornerShape(4.dp))
            .padding(horizontal = 6.dp, vertical = 2.dp)
            .clearAndSetSemantics {},
        verticalAlignment = Alignment.CenterVertically
    ) {
        if (voteDir == "up" || voteDir == "down") {
            Icon(
                imageVector = if (voteDir == "up") Icons.Filled.ThumbUp else Icons.Filled.ThumbDown,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                tint = if (voteDir == "up") ThumbUpGreen else ThumbDownRed
            )
        }
        if (stars != null) {
            if (voteDir == "up" || voteDir == "down") Spacer(Modifier.width(4.dp))
            Icon(
                imageVector = Icons.Filled.Star,
                contentDescription = null,
                modifier = Modifier.size(12.dp),
                // A disliked title's stars say how bad it is (the website shows them differently too).
                tint = if (voteDir == "down") ThumbDownRed else StarGold
            )
            Spacer(Modifier.width(2.dp))
            Text(
                text = "$stars",
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurface
            )
        }
    }
}

// ─────────────────────────────────────────────
// Reviews list
// ─────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReviewsList(
    state: PageState<ReviewItem>,
    listState: LazyListState,
    onTitleClick: (Long) -> Unit,
    onLoadMore: () -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit,
    canChange: Boolean,
    onEditReview: (Long, String) -> Unit,
    onDeleteReview: (Long) -> Unit
) {
    LoadMoreEffect(
        state = listState,
        itemCount = state.items.size,
        canLoadMore = state.canLoadMore,
        onLoadMore = onLoadMore
    )

    when {
        state.isLoading || (!state.loaded && state.error == null && state.items.isEmpty()) -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.error != null -> {
            ErrorScreen(message = getErrorMessage(state.error), onRetry = onRetry)
        }
        else -> {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (state.isEmpty) {
                    EmptyState(
                        icon = Icons.Outlined.RateReview,
                        title = "No reviews yet",
                        message = "Write a review on any title's page."
                    )
                } else {
                    LazyColumn(
                        state = listState,
                        contentPadding = PaddingValues(Dimens.ScreenPadding),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(
                            state.items,
                            key = { it.title?.id ?: it.hashCode().toLong() },
                            contentType = { "review" }
                        ) { review ->
                            ReviewCard(
                                review = review,
                                canChange = canChange,
                                onTitleClick = onTitleClick,
                                onEditReview = onEditReview,
                                onDeleteReview = onDeleteReview,
                                modifier = Modifier
                                    .widthIn(max = Dimens.MaxContentWidth)
                                    .fillMaxWidth()
                            )
                        }
                        if (state.isLoadingMore || state.loadMoreError != null) {
                            item(key = "footer", contentType = "footer") {
                                LoadMoreFooter(
                                    isLoading = state.isLoadingMore,
                                    error = state.loadMoreError,
                                    onRetry = onRetry
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun ReviewCard(
    review: ReviewItem,
    canChange: Boolean,
    onTitleClick: (Long) -> Unit,
    onEditReview: (Long, String) -> Unit,
    onDeleteReview: (Long) -> Unit,
    modifier: Modifier = Modifier
) {
    val titleInfo = review.title ?: return
    var showEditDialog by rememberSaveable { mutableStateOf(false) }
    var showDeleteConfirm by rememberSaveable { mutableStateOf(false) }
    val locale = LocalConfiguration.current.locales[0]
    val dateText = remember(review.tima, locale) {
        review.tima?.let {
            try {
                SimpleDateFormat("MMM d, yyyy", locale).format(Date(it * 1000))
            } catch (_: Exception) {
                null
            }
        }
    }
    val name = titleInfo.nama ?: "Unknown"

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Open $name") { onTitleClick(titleInfo.id) }
                .padding(start = 12.dp, top = 12.dp, bottom = 12.dp, end = 4.dp)
        ) {
            PosterImage(
                url = titleInfo.posterUrl,
                modifier = Modifier
                    .width(60.dp)
                    .height(90.dp)
                    .clip(RoundedCornerShape(6.dp))
            )

            Spacer(Modifier.width(12.dp))

            Column(modifier = Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = name,
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier
                            .weight(1f)
                            .semantics { heading() }
                    )
                    // Offline the buttons are greyed out (the disabled colour IconButton gives).
                    IconButton(onClick = { showEditDialog = true }, enabled = canChange) {
                        Icon(
                            imageVector = Icons.Filled.Edit,
                            contentDescription = "Edit your review of $name",
                            modifier = Modifier.size(20.dp),
                            tint = if (canChange) MaterialTheme.colorScheme.primary else LocalContentColor.current
                        )
                    }
                    IconButton(onClick = { showDeleteConfirm = true }, enabled = canChange) {
                        Icon(
                            imageVector = Icons.Filled.Delete,
                            contentDescription = "Delete your review of $name",
                            modifier = Modifier.size(20.dp),
                            tint = if (canChange) MaterialTheme.colorScheme.error else LocalContentColor.current
                        )
                    }
                }

                if (dateText != null) {
                    Text(
                        text = dateText,
                        style = MaterialTheme.typography.labelSmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }

                Spacer(Modifier.height(6.dp))

                Text(
                    text = review.content.orEmpty(),
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 4,
                    overflow = TextOverflow.Ellipsis,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = Modifier.padding(end = 8.dp)
                )
            }
        }
    }

    if (showEditDialog) {
        EditReviewDialog(
            currentContent = review.content.orEmpty(),
            titleName = name,
            canSave = canChange,
            onDismiss = { showEditDialog = false },
            onSave = { newContent ->
                onEditReview(titleInfo.id, newContent)
                showEditDialog = false
            }
        )
    }

    if (showDeleteConfirm) {
        AlertDialog(
            onDismissRequest = { showDeleteConfirm = false },
            title = { Text("Delete review") },
            text = { Text("Delete your review of “$name”?") },
            confirmButton = {
                TextButton(
                    onClick = {
                        onDeleteReview(titleInfo.id)
                        showDeleteConfirm = false
                    },
                    enabled = canChange
                ) {
                    Text("Delete", color = if (canChange) MaterialTheme.colorScheme.error else LocalContentColor.current)
                }
            },
            dismissButton = {
                TextButton(onClick = { showDeleteConfirm = false }) { Text("Cancel") }
            }
        )
    }
}

@Composable
private fun EditReviewDialog(
    currentContent: String,
    titleName: String,
    canSave: Boolean,
    onDismiss: () -> Unit,
    onSave: (String) -> Unit
) {
    var text by rememberSaveable { mutableStateOf(currentContent) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Edit review") },
        text = {
            Column {
                Text(
                    text = titleName,
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(Modifier.height(8.dp))
                OutlinedTextField(
                    value = text,
                    onValueChange = { text = it },
                    label = { Text("Your review") },
                    modifier = Modifier
                        .fillMaxWidth()
                        .heightIn(min = 140.dp, max = 260.dp),
                    isError = text.length > 5000
                )
                Text(
                    text = "${text.length} / 5000",
                    style = MaterialTheme.typography.labelSmall,
                    color = if (text.length > 5000) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.align(Alignment.End)
                )
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(text) },
                enabled = canSave && text.isNotBlank() && text.length <= 5000
            ) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ─────────────────────────────────────────────
// Custom lists tab
// ─────────────────────────────────────────────

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun CustomListsTab(
    state: PageState<UserList>,
    defaultShareId: String?,
    canChange: Boolean,
    onOpen: (UserList) -> Unit,
    onCreate: (String, String) -> Unit,
    onShare: (UserList) -> Unit,
    onDialog: (UserList, ListDialogKind) -> Unit,
    onCopyIn: (UserList) -> Unit,
    onSetDefault: (UserList, Boolean) -> Unit,
    onRefresh: () -> Unit,
    onRetry: () -> Unit
) {
    var showCreateDialog by rememberSaveable { mutableStateOf(false) }

    if (showCreateDialog) {
        CreateListDialog(
            canCreate = canChange,
            onDismiss = { showCreateDialog = false },
            onCreate = { name, privacy ->
                onCreate(name, privacy)
                showCreateDialog = false
            }
        )
    }

    when {
        state.isLoading || (!state.loaded && state.error == null && state.items.isEmpty()) -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        state.error != null -> {
            ErrorScreen(message = getErrorMessage(state.error), onRetry = onRetry)
        }
        else -> {
            PullToRefreshBox(
                isRefreshing = state.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                LazyColumn(
                    contentPadding = PaddingValues(Dimens.ScreenPadding),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    modifier = Modifier.fillMaxSize()
                ) {
                    item(key = "create", contentType = "create") {
                        OutlinedButton(
                            onClick = { showCreateDialog = true },
                            enabled = canChange,
                            modifier = Modifier
                                .widthIn(max = Dimens.MaxContentWidth)
                                .fillMaxWidth(),
                            shape = RoundedCornerShape(12.dp)
                        ) {
                            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                            Spacer(Modifier.width(8.dp))
                            Text("Create new list")
                        }
                    }

                    if (state.items.isEmpty()) {
                        item(key = "empty", contentType = "empty") {
                            Column(
                                horizontalAlignment = Alignment.CenterHorizontally,
                                modifier = Modifier.padding(vertical = 48.dp)
                            ) {
                                Icon(
                                    imageVector = Icons.Outlined.FolderOpen,
                                    contentDescription = null,
                                    modifier = Modifier.size(64.dp),
                                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                                Spacer(Modifier.height(12.dp))
                                Text(
                                    "No lists yet",
                                    style = MaterialTheme.typography.titleMedium,
                                    color = MaterialTheme.colorScheme.onBackground
                                )
                                Spacer(Modifier.height(4.dp))
                                Text(
                                    "Make a list to collect and share titles.",
                                    style = MaterialTheme.typography.bodyMedium,
                                    color = MaterialTheme.colorScheme.onSurfaceVariant
                                )
                            }
                        }
                    }

                    items(state.items, key = { it.id }, contentType = { "list" }) { list ->
                        UserListRow(
                            list = list,
                            isDefaultShare = list.id == defaultShareId,
                            canChange = canChange,
                            onClick = { onOpen(list) },
                            onSetDefault = { makeDefault -> onSetDefault(list, makeDefault) },
                            onShare = { onShare(list) },
                            onDialog = { kind -> onDialog(list, kind) },
                            onCopyIn = { onCopyIn(list) },
                            modifier = Modifier
                                .widthIn(max = Dimens.MaxContentWidth)
                                .fillMaxWidth()
                        )
                    }
                }
            }
        }
    }
}

/**
 * One of the user's lists: a tap opens it; the star makes it the share list; ⋮ has Share
 * link…, Who can see it…, Rename…, Copy titles in…, Empty list… and Delete list… (spec F10.3).
 * Offline ([canChange] false) everything that changes the list is greyed out; Share link still
 * works (it changes nothing).
 */
@Composable
private fun UserListRow(
    list: UserList,
    isDefaultShare: Boolean,
    canChange: Boolean,
    onClick: () -> Unit,
    onSetDefault: (Boolean) -> Unit,
    onShare: () -> Unit,
    onDialog: (ListDialogKind) -> Unit,
    onCopyIn: () -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }

    Card(
        modifier = modifier,
        colors = CardDefaults.cardColors(
            containerColor = MaterialTheme.colorScheme.surfaceContainer
        ),
        shape = RoundedCornerShape(12.dp)
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .clickable(role = Role.Button, onClickLabel = "Open list", onClick = onClick)
                .padding(start = 16.dp, top = 8.dp, bottom = 8.dp, end = 4.dp),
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
                    text = list.nama,
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                Text(
                    text = if (isDefaultShare) "${ListPrivacy.rowLabel(list.privacy)} · Share list"
                        else ListPrivacy.rowLabel(list.privacy),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }

            // Offline the buttons are greyed out (the disabled colour the buttons give).
            IconToggleButton(
                checked = isDefaultShare,
                onCheckedChange = onSetDefault,
                enabled = canChange
            ) {
                Icon(
                    imageVector = if (isDefaultShare) Icons.Filled.Star else Icons.Outlined.StarOutline,
                    contentDescription = "Share list (the list Share adds titles to)",
                    tint = when {
                        !canChange -> LocalContentColor.current
                        isDefaultShare -> StarGold
                        else -> MaterialTheme.colorScheme.onSurfaceVariant
                    },
                    modifier = Modifier.size(22.dp)
                )
            }

            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(
                        imageVector = Icons.Filled.MoreVert,
                        contentDescription = "More options for “${list.nama}”",
                        tint = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    ListMenuItem("Share link…", Icons.Filled.Share) {
                        menuOpen = false
                        onShare()
                    }
                    ListMenuItem("Who can see it…", Icons.Outlined.Lock, enabled = canChange) {
                        menuOpen = false
                        onDialog(ListDialogKind.PRIVACY)
                    }
                    ListMenuItem("Rename…", Icons.Filled.Edit, enabled = canChange) {
                        menuOpen = false
                        onDialog(ListDialogKind.RENAME)
                    }
                    ListMenuItem("Copy titles in…", Icons.Outlined.ContentCopy, enabled = canChange) {
                        menuOpen = false
                        onCopyIn()
                    }
                    ListMenuItem("Empty list…", Icons.Outlined.DeleteSweep, enabled = canChange) {
                        menuOpen = false
                        onDialog(ListDialogKind.EMPTY)
                    }
                    ListMenuItem("Delete list…", Icons.Filled.Delete, enabled = canChange, destructive = true) {
                        menuOpen = false
                        onDialog(ListDialogKind.DELETE)
                    }
                }
            }
        }
    }
}

/** A menu item with a decorative leading icon (red for [destructive], greyed out when not [enabled]). */
@Composable
private fun ListMenuItem(
    text: String,
    icon: ImageVector,
    enabled: Boolean = true,
    destructive: Boolean = false,
    onClick: () -> Unit
) {
    val tint = if (destructive && enabled) MaterialTheme.colorScheme.error else LocalContentColor.current
    DropdownMenuItem(
        text = { Text(text, color = if (destructive && enabled) MaterialTheme.colorScheme.error else Color.Unspecified) },
        leadingIcon = { Icon(icon, contentDescription = null, tint = tint) },
        enabled = enabled,
        onClick = onClick
    )
}

/**
 * The dialogs about one list ([target]): who can see it, the private-list explanation of Share
 * link, rename, empty and delete. Offline ([canChange] false) their confirm buttons are greyed
 * out.
 */
@Composable
private fun ListDialogs(
    target: ListDialogTarget,
    canChange: Boolean,
    onPrivacy: (String) -> Unit,
    onWhoCanSee: () -> Unit,
    onRename: (String) -> Unit,
    onEmpty: () -> Unit,
    onDelete: () -> Unit,
    onDismiss: () -> Unit
) {
    val list = target.list
    when (target.kind) {
        ListDialogKind.PRIVACY -> PrivacyDialog(
            list = list,
            canSave = canChange,
            onSave = onPrivacy,
            onDismiss = onDismiss
        )
        ListDialogKind.PRIVATE_SHARE -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("“${list.nama}” is private") },
            text = { Text("Only you can see it. Change who can see it to share the link.") },
            confirmButton = {
                TextButton(onClick = onWhoCanSee, enabled = canChange) { Text("Who can see it…") }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        )
        ListDialogKind.RENAME -> RenameListDialog(
            currentName = list.nama,
            canRename = canChange,
            onDismiss = onDismiss,
            onRename = onRename
        )
        ListDialogKind.EMPTY -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Empty “${list.nama}”?") },
            text = { Text("All titles are removed from the list. The list itself stays.") },
            confirmButton = {
                TextButton(onClick = onEmpty, enabled = canChange) {
                    Text("Empty", color = if (canChange) MaterialTheme.colorScheme.error else LocalContentColor.current)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        )
        ListDialogKind.DELETE -> AlertDialog(
            onDismissRequest = onDismiss,
            title = { Text("Delete list") },
            text = { Text("Delete “${list.nama}”? The titles in it stay on the site.") },
            confirmButton = {
                TextButton(onClick = onDelete, enabled = canChange) {
                    Text("Delete", color = if (canChange) MaterialTheme.colorScheme.error else LocalContentColor.current)
                }
            },
            dismissButton = {
                TextButton(onClick = onDismiss) { Text("Cancel") }
            }
        )
    }
}

/**
 * “Who can see “<list>”?” (spec F10.4): Private (only you), Anyone with the link, Public, each
 * with what it means. Save is enabled once another option is chosen (and online); the choice
 * survives rotation and the system closing the app.
 */
@Composable
private fun PrivacyDialog(
    list: UserList,
    canSave: Boolean,
    onSave: (String) -> Unit,
    onDismiss: () -> Unit
) {
    val current = ListPrivacy.of(list.privacy)
    var privacy by rememberSaveable { mutableStateOf(current) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Who can see “${list.nama}”?") },
        text = {
            Column(
                Modifier
                    .verticalScroll(rememberScrollState())
                    .selectableGroup()
            ) {
                ListPrivacy.VALUES.forEach { value ->
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .heightIn(min = 56.dp)
                            .selectable(
                                selected = privacy == value,
                                onClick = { privacy = value },
                                role = Role.RadioButton
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        RadioButton(selected = privacy == value, onClick = null)
                        Spacer(Modifier.width(12.dp))
                        Column(Modifier.weight(1f)) {
                            Text(ListPrivacy.optionLabel(value), style = MaterialTheme.typography.bodyLarge)
                            Text(
                                ListPrivacy.optionText(value),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant
                            )
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(privacy) }, enabled = canSave && privacy != current) { Text("Save") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/**
 * “Your watch list is private” / “Your seen list is private” (spec F11.6): its link would only
 * say “This list is private”; Edit profile is where it is made public.
 */
@Composable
private fun OwnListPrivateDialog(
    type: PublicUserListType,
    onEditProfile: () -> Unit,
    onDismiss: () -> Unit
) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = {
            Text(if (type == PublicUserListType.WATCHLIST) "Your watch list is private" else "Your seen list is private")
        },
        text = {
            Text("People who open the link see “This list is private”. Make it public in Edit profile to share it.")
        },
        confirmButton = {
            TextButton(onClick = onEditProfile) { Text("Edit profile") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

@Composable
private fun RenameListDialog(
    currentName: String,
    canRename: Boolean,
    onDismiss: () -> Unit,
    onRename: (String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf(currentName) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Rename list") },
        text = {
            OutlinedTextField(
                value = name,
                onValueChange = { name = it },
                label = { Text("List name") },
                singleLine = true,
                modifier = Modifier.fillMaxWidth()
            )
        },
        confirmButton = {
            TextButton(
                onClick = { onRename(name) },
                enabled = canRename && name.isNotBlank() && name.trim() != currentName
            ) { Text("Rename") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

/** New list: a name and who can see it (private unless the user picks otherwise). */
@Composable
private fun CreateListDialog(
    canCreate: Boolean,
    onDismiss: () -> Unit,
    onCreate: (String, String) -> Unit
) {
    var name by rememberSaveable { mutableStateOf("") }
    var privacy by rememberSaveable { mutableStateOf(ListPrivacy.PRIVATE) }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Create new list") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                OutlinedTextField(
                    value = name,
                    onValueChange = { name = it },
                    label = { Text("List name") },
                    singleLine = true,
                    modifier = Modifier.fillMaxWidth()
                )
                Spacer(Modifier.height(12.dp))
                Text(
                    "Who can see it",
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Column(Modifier.selectableGroup()) {
                    ListPrivacy.VALUES.forEach { value ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = privacy == value,
                                    onClick = { privacy = value },
                                    role = Role.RadioButton
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = privacy == value, onClick = null)
                            Spacer(Modifier.width(8.dp))
                            Text(ListPrivacy.optionLabel(value), style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onCreate(name, privacy) },
                enabled = canCreate && name.isNotBlank()
            ) { Text("Create") }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text("Cancel") }
        }
    )
}

// ─────────────────────────────────────────────
// One custom list
// ─────────────────────────────────────────────

/**
 * The titles of one custom list. A long press on a title (or TalkBack's "Remove from list"
 * action) offers to remove it; the removal can be undone from the Snackbar. Empty, it offers
 * Copy titles in and (unless it is already) Make it my share list. Offline ([isOnline] false)
 * nothing here can change the list: the buttons are greyed out and the TalkBack action is gone.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListDetail(
    list: UserList,
    itemsState: PageState<UserListItem>,
    gridState: LazyGridState,
    isShareList: Boolean,
    isOnline: Boolean,
    onTitleClick: (Long) -> Unit,
    onRemove: (UserListItem) -> Unit,
    onCopyIn: () -> Unit,
    onMakeShareList: () -> Unit,
    onRetry: () -> Unit,
    onRefresh: () -> Unit
) {
    when {
        itemsState.isLoading -> {
            Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
                CircularProgressIndicator()
            }
        }
        itemsState.error != null -> {
            // A failed load is an error with Retry, not an empty list.
            ErrorScreen(message = getErrorMessage(itemsState.error), onRetry = onRetry)
        }
        else -> {
            PullToRefreshBox(
                isRefreshing = itemsState.isRefreshing,
                onRefresh = onRefresh,
                modifier = Modifier.fillMaxSize()
            ) {
                if (itemsState.items.isEmpty()) {
                    EmptyState(
                        icon = Icons.Outlined.FolderOpen,
                        title = "“${list.nama}” is empty",
                        message = "Star it as your share list, then tap Share list on a title's page. " +
                            "You can also copy in titles from your watchlist, seen list or another list.",
                        actionLabel = "Copy titles in",
                        onAction = onCopyIn,
                        secondaryActionLabel = if (isShareList) null else "Make it my share list",
                        onSecondaryAction = if (isShareList) null else onMakeShareList,
                        actionsEnabled = isOnline
                    )
                } else {
                    LazyVerticalGrid(
                        columns = PosterGridColumns,
                        state = gridState,
                        contentPadding = PaddingValues(Dimens.ScreenPadding),
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                        verticalArrangement = Arrangement.spacedBy(12.dp),
                        modifier = Modifier.fillMaxSize()
                    ) {
                        items(itemsState.items, key = { it.id }, contentType = { "title" }) { item ->
                            ListItemCard(
                                item = item,
                                listName = list.nama,
                                canRemove = isOnline,
                                onOpen = { onTitleClick(item.id) },
                                onRemove = { onRemove(item) }
                            )
                        }
                    }
                }
            }
        }
    }
}

/**
 * A title in a custom list: a tap opens it; a long press opens Open / Remove from “<list>”.
 * Without [canRemove] (offline) Remove is greyed out and TalkBack doesn't offer it.
 */
@Composable
private fun ListItemCard(
    item: UserListItem,
    listName: String,
    canRemove: Boolean,
    onOpen: () -> Unit,
    onRemove: () -> Unit
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    Box {
        PosterCard(
            posterUrl = item.posterUrl,
            label = item.displayTitle,
            onClick = onOpen,
            onLongClick = { menuOpen = true },
            onLongClickLabel = "Show options",
            customActions = if (canRemove) {
                listOf(
                    CustomAccessibilityAction("Remove from list") {
                        onRemove()
                        true
                    }
                )
            } else {
                emptyList()
            },
            modifier = Modifier.fillMaxWidth()
        )
        DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
            DropdownMenuItem(
                text = { Text("Open") },
                leadingIcon = { Icon(Icons.AutoMirrored.Filled.OpenInNew, contentDescription = null) },
                onClick = {
                    menuOpen = false
                    onOpen()
                }
            )
            DropdownMenuItem(
                text = { Text("Remove from “$listName”") },
                leadingIcon = { Icon(Icons.Outlined.RemoveCircleOutline, contentDescription = null) },
                enabled = canRemove,
                onClick = {
                    menuOpen = false
                    onRemove()
                }
            )
        }
    }
}

/**
 * The top bar of an open list: Back, its name, Share link and ⋮ More options (spec F10.3):
 * Who can see it…, Rename…, Copy titles in…, Reorder (two titles or more), Empty list… (one or
 * more), Open public page (link and public lists), Delete list… and the checkable Use as share
 * list. Offline ([canChange] false) the ones that change the list are greyed out.
 */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ListDetailTopBar(
    list: UserList,
    titleCount: Int,
    loaded: Boolean,
    isShareList: Boolean,
    canChange: Boolean,
    onBack: () -> Unit,
    onShare: () -> Unit,
    onDialog: (ListDialogKind) -> Unit,
    onCopyIn: () -> Unit,
    onReorder: () -> Unit,
    onOpenPublicPage: (String) -> Unit,
    onUseAsShareList: (Boolean) -> Unit
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val publicHash = list.hash?.takeIf { ListLinks.isHash(it) && ListPrivacy.canShare(list.privacy) }
    TopAppBar(
        title = {
            Text(
                text = list.nama,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
                modifier = Modifier.semantics { heading() }
            )
        },
        navigationIcon = {
            IconButton(onClick = onBack) {
                Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = "Back to your lists")
            }
        },
        actions = {
            IconButton(onClick = onShare) {
                Icon(Icons.Filled.Share, contentDescription = "Share link")
            }
            Box {
                IconButton(onClick = { menuOpen = true }) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "More options")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    ListMenuItem("Who can see it…", Icons.Outlined.Lock, enabled = canChange) {
                        menuOpen = false
                        onDialog(ListDialogKind.PRIVACY)
                    }
                    ListMenuItem("Rename…", Icons.Filled.Edit, enabled = canChange) {
                        menuOpen = false
                        onDialog(ListDialogKind.RENAME)
                    }
                    ListMenuItem("Copy titles in…", Icons.Outlined.ContentCopy, enabled = canChange) {
                        menuOpen = false
                        onCopyIn()
                    }
                    if (loaded && titleCount >= 2) {
                        ListMenuItem("Reorder", Icons.Filled.SwapVert, enabled = canChange) {
                            menuOpen = false
                            onReorder()
                        }
                    }
                    if (loaded && titleCount >= 1) {
                        ListMenuItem("Empty list…", Icons.Outlined.DeleteSweep, enabled = canChange) {
                            menuOpen = false
                            onDialog(ListDialogKind.EMPTY)
                        }
                    }
                    if (publicHash != null) {
                        ListMenuItem("Open public page", Icons.Outlined.Public) {
                            menuOpen = false
                            onOpenPublicPage(publicHash)
                        }
                    }
                    ListMenuItem("Delete list…", Icons.Filled.Delete, enabled = canChange, destructive = true) {
                        menuOpen = false
                        onDialog(ListDialogKind.DELETE)
                    }
                    HorizontalDivider()
                    DropdownMenuItem(
                        text = { Text("Use as share list") },
                        trailingIcon = { Checkbox(checked = isShareList, onCheckedChange = null, enabled = canChange) },
                        enabled = canChange,
                        onClick = {
                            menuOpen = false
                            onUseAsShareList(!isShareList)
                        },
                        modifier = Modifier.semantics {
                            role = Role.Checkbox
                            toggleableState = ToggleableState(isShareList)
                        }
                    )
                }
            }
        },
        windowInsets = ScreenInsets.topBar,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

/** Reorder's top bar: ✕ Cancel, “Reorder”, and Done (progress while the order is saved). */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun ReorderTopBar(
    saving: Boolean,
    canSave: Boolean,
    onCancel: () -> Unit,
    onDone: () -> Unit
) {
    TopAppBar(
        title = { Text(text = "Reorder", modifier = Modifier.semantics { heading() }) },
        navigationIcon = {
            IconButton(onClick = onCancel, enabled = !saving) {
                Icon(Icons.Filled.Close, contentDescription = "Cancel")
            }
        },
        actions = {
            if (saving) {
                Box(
                    modifier = Modifier
                        .size(48.dp)
                        .semantics { contentDescription = "Saving the new order" },
                    contentAlignment = Alignment.Center
                ) {
                    CircularProgressIndicator(modifier = Modifier.size(22.dp), strokeWidth = 2.dp)
                }
            } else {
                TextButton(onClick = onDone, enabled = canSave) { Text("Done") }
            }
        },
        windowInsets = ScreenInsets.topBar,
        colors = TopAppBarDefaults.topAppBarColors(containerColor = MaterialTheme.colorScheme.background)
    )
}

// ─────────────────────────────────────────────
// Reorder (F10.7)
// ─────────────────────────────────────────────

/**
 * Reorder: one row per title with a drag handle, its poster, name and year, and ⋮ with Move to
 * top, Move up, Move down and Move to bottom (also TalkBack actions on the row). Rows swap as the
 * dragged row passes their middle, and the list scrolls while the row is held near its top or
 * bottom edge. Nothing can be moved while the order is being saved.
 */
@Composable
private fun ReorderTitles(
    rows: List<UserListItem>,
    loading: Boolean,
    saving: Boolean,
    listState: LazyListState,
    onMove: (Int, Int) -> Unit,
    onMoveTitle: (Long, ListOrder.Move) -> Unit
) {
    if (loading) {
        Box(Modifier.fillMaxSize(), contentAlignment = Alignment.Center) {
            CircularProgressIndicator()
        }
        return
    }
    val currentOnMove by rememberUpdatedState(onMove)
    val dragState = remember(listState) { ReorderDragState(listState) { from, to -> currentOnMove(from, to) } }
    val density = LocalDensity.current
    val edge = with(density) { 56.dp.toPx() }
    val maxStep = with(density) { 12.dp.toPx() }

    // While a row is held near an edge, the list scrolls under it (one step a frame).
    LaunchedEffect(dragState, dragState.isDragging) {
        if (!dragState.isDragging) return@LaunchedEffect
        while (true) {
            withFrameNanos { }
            val step = dragState.autoScrollStep(edge, maxStep)
            if (step != 0f) {
                listState.scrollBy(step)
                dragState.swapIfNeeded()
            }
        }
    }
    // A save started mid-drag ends the drag.
    LaunchedEffect(saving) { if (saving) dragState.end() }

    LazyColumn(
        state = listState,
        contentPadding = PaddingValues(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        modifier = Modifier.fillMaxSize()
    ) {
        itemsIndexed(rows, key = { _, item -> item.id }, contentType = { _, _ -> "reorder" }) { index, item ->
            val dragging = dragState.draggingKey == item.id
            ReorderRow(
                item = item,
                index = index,
                count = rows.size,
                enabled = !saving,
                dragging = dragging,
                onDragStart = { dragState.start(item.id) },
                onDrag = dragState::drag,
                onDragEnd = dragState::end,
                onMove = { move -> onMoveTitle(item.id, move) },
                modifier = (
                    if (dragging) {
                        Modifier
                            .zIndex(1f)
                            .graphicsLayer { translationY = dragState.translation }
                    } else {
                        Modifier.animateItem()
                    }
                    )
                    .widthIn(max = Dimens.MaxContentWidth)
                    .fillMaxWidth()
            )
        }
    }
}

/**
 * One title in Reorder (min 64 dp; grows with the font size). Pressing and dragging its handle
 * moves it ([onDragStart], [onDrag] with the vertical distance, [onDragEnd]); not while saving
 * ([enabled] false).
 */
@Composable
private fun ReorderRow(
    item: UserListItem,
    index: Int,
    count: Int,
    enabled: Boolean,
    dragging: Boolean,
    onDragStart: () -> Unit,
    onDrag: (Float) -> Unit,
    onDragEnd: () -> Unit,
    onMove: (ListOrder.Move) -> Unit,
    modifier: Modifier = Modifier
) {
    var menuOpen by rememberSaveable { mutableStateOf(false) }
    val dragStarted by rememberUpdatedState(onDragStart)
    val dragged by rememberUpdatedState(onDrag)
    val dragEnded by rememberUpdatedState(onDragEnd)
    val title = item.nama?.trim()?.takeIf { it.isNotEmpty() } ?: "Unknown"
    val year = item.startYear?.trim()?.takeIf { it.isNotEmpty() && it != "0" }
    val moves = ListOrder.Move.entries.filter { ListOrder.targetOf(index, count, it) != null }
    Surface(
        modifier = modifier.padding(horizontal = Dimens.ScreenPadding, vertical = 4.dp),
        shape = RoundedCornerShape(12.dp),
        color = if (dragging) MaterialTheme.colorScheme.surfaceContainerHighest else MaterialTheme.colorScheme.surfaceContainer,
        shadowElevation = if (dragging) 8.dp else 0.dp
    ) {
        Row(
            modifier = Modifier
                .heightIn(min = 64.dp)
                .padding(end = 4.dp),
            verticalAlignment = Alignment.CenterVertically
        ) {
            Box(
                modifier = Modifier
                    .pointerInput(item.id, enabled) {
                        if (enabled) {
                            detectDragGestures(
                                onDragStart = { dragStarted() },
                                onDrag = { change, amount ->
                                    change.consume()
                                    dragged(amount.y)
                                },
                                onDragEnd = { dragEnded() },
                                onDragCancel = { dragEnded() }
                            )
                        }
                    }
                    .size(48.dp)
                    .semantics { contentDescription = "Drag to move “$title”" },
                contentAlignment = Alignment.Center
            ) {
                Icon(
                    imageVector = Icons.Filled.DragHandle,
                    contentDescription = null,
                    tint = if (enabled) MaterialTheme.colorScheme.onSurfaceVariant else LocalContentColor.current.copy(alpha = 0.38f)
                )
            }
            PosterImage(
                url = item.posterUrl,
                modifier = Modifier
                    .padding(vertical = 2.dp)
                    .width(40.dp)
                    .height(60.dp)
                    .clip(RoundedCornerShape(4.dp))
            )
            Spacer(Modifier.width(12.dp))
            Column(
                modifier = Modifier
                    .weight(1f)
                    .padding(vertical = 8.dp)
                    // TalkBack: the name and year, with the moves as actions.
                    .semantics(mergeDescendants = true) {
                        if (enabled) {
                            customActions = moves.map { move ->
                                CustomAccessibilityAction(move.label) {
                                    onMove(move)
                                    true
                                }
                            }
                        }
                    }
            ) {
                Text(
                    text = title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis
                )
                if (year != null) {
                    Text(
                        text = year,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                }
            }
            Box {
                IconButton(onClick = { menuOpen = true }, enabled = enabled) {
                    Icon(Icons.Filled.MoreVert, contentDescription = "Move options for “$title”")
                }
                DropdownMenu(expanded = menuOpen, onDismissRequest = { menuOpen = false }) {
                    ListOrder.Move.entries.forEach { move ->
                        ListMenuItem(move.label, moveIcon(move), enabled = move in moves) {
                            menuOpen = false
                            onMove(move)
                        }
                    }
                }
            }
        }
    }
}

private fun moveIcon(move: ListOrder.Move): ImageVector = when (move) {
    ListOrder.Move.TOP -> Icons.Filled.VerticalAlignTop
    ListOrder.Move.UP -> Icons.Filled.KeyboardArrowUp
    ListOrder.Move.DOWN -> Icons.Filled.KeyboardArrowDown
    ListOrder.Move.BOTTOM -> Icons.Filled.VerticalAlignBottom
}

/**
 * Dragging a row of a LazyColumn by its handle. The dragged row is drawn [translation] away from
 * its place in the list, so it follows the finger; when its middle passes over another row, the
 * two swap ([onMove] with their indexes). A swap waits until the previous one is laid out, so a
 * burst of touch events can't swap a row back. The row is kept inside the list while held.
 */
@Stable
private class ReorderDragState(
    private val listState: LazyListState,
    private val onMove: (from: Int, to: Int) -> Unit
) {
    var draggingKey by mutableStateOf<Long?>(null)
        private set

    val isDragging: Boolean get() = draggingKey != null

    /** The row's offset in the list when the drag started, and how far the finger has moved since. */
    private var startOffset = 0
    private var delta by mutableFloatStateOf(0f)
    private var expectedIndex = -1

    private fun dragged(): LazyListItemInfo? {
        val key = draggingKey ?: return null
        return listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key }
    }

    /** How far the dragged row is drawn from its place in the list. */
    val translation: Float
        get() = dragged()?.let { startOffset + delta - it.offset } ?: 0f

    fun start(key: Long) {
        val row = listState.layoutInfo.visibleItemsInfo.firstOrNull { it.key == key } ?: return
        draggingKey = key
        expectedIndex = row.index
        startOffset = row.offset
        delta = 0f
    }

    fun drag(dy: Float) {
        val row = dragged() ?: return
        val layout = listState.layoutInfo
        val top = (startOffset + delta + dy).coerceIn(
            layout.viewportStartOffset - row.size / 2f,
            layout.viewportEndOffset - row.size / 2f
        )
        delta = top - startOffset
        swapIfNeeded()
    }

    fun swapIfNeeded() {
        val row = dragged() ?: return
        if (row.index != expectedIndex) return
        val middle = startOffset + delta + row.size / 2f
        val target = listState.layoutInfo.visibleItemsInfo.firstOrNull {
            it.key != row.key && it.key is Long && middle >= it.offset && middle < it.offset + it.size
        } ?: return
        // Moving the first visible row would otherwise scroll the list along with it.
        if (row.index == listState.firstVisibleItemIndex || target.index == listState.firstVisibleItemIndex) {
            listState.requestScrollToItem(listState.firstVisibleItemIndex, listState.firstVisibleItemScrollOffset)
        }
        expectedIndex = target.index
        onMove(row.index, target.index)
    }

    /** Pixels to scroll the list this frame: up to [maxStep] when the row is within [edge] of an end. */
    fun autoScrollStep(edge: Float, maxStep: Float): Float {
        val row = dragged() ?: return 0f
        val layout = listState.layoutInfo
        val top = startOffset + delta
        val bottom = top + row.size
        val start = layout.viewportStartOffset + edge
        val end = layout.viewportEndOffset - edge
        return when {
            top < start -> -maxStep * ((start - top) / edge).coerceIn(0f, 1f)
            bottom > end -> maxStep * ((bottom - end) / edge).coerceIn(0f, 1f)
            else -> 0f
        }
    }

    fun end() {
        draggingKey = null
        delta = 0f
        expectedIndex = -1
    }
}

// ─────────────────────────────────────────────
// Copy titles in (F10.6)
// ─────────────────────────────────────────────

/** Where Copy titles in takes the titles from. */
private enum class CopyFrom(val label: String) {
    WATCHLIST("From your watchlist"),
    SEEN("From your seen list"),
    LINK("From another list's link")
}

/**
 * “Copy titles into “<list>””: from the user's watchlist, seen list or another list's link. The
 * choice and the link survive rotation and process death. A link that isn't one is refused here
 * ([ListCopy.parseLink]); only the list's hash goes to the site. While the copy runs, Copy shows
 * progress (read out as “Copying”) and nothing can be changed; offline, Copy is greyed out.
 */
@Composable
private fun CopyTitlesInDialog(
    listName: String,
    running: Boolean,
    isOnline: Boolean,
    onCopy: (String) -> Unit,
    onDismiss: () -> Unit
) {
    var from by rememberSaveable { mutableStateOf(CopyFrom.WATCHLIST) }
    var link by rememberSaveable { mutableStateOf("") }
    var linkError by rememberSaveable { mutableStateOf<String?>(null) }
    val keyboard = LocalSoftwareKeyboardController.current

    fun submit() {
        val source = when (from) {
            CopyFrom.WATCHLIST -> ListCopy.WATCHLIST
            CopyFrom.SEEN -> ListCopy.SEEN
            CopyFrom.LINK -> when (val parsed = ListCopy.parseLink(link)) {
                is ListCopy.Link.Hash -> parsed.hash
                ListCopy.Link.Missing -> {
                    linkError = ListCopy.MISSING_LINK
                    return
                }
                ListCopy.Link.Invalid -> {
                    linkError = ListCopy.INVALID_LINK
                    return
                }
            }
        }
        keyboard?.hide()
        onCopy(source)
    }

    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text("Copy titles into “$listName”") },
        text = {
            Column(Modifier.verticalScroll(rememberScrollState())) {
                Column(Modifier.selectableGroup()) {
                    CopyFrom.entries.forEach { option ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .heightIn(min = 48.dp)
                                .selectable(
                                    selected = from == option,
                                    enabled = !running,
                                    role = Role.RadioButton,
                                    onClick = {
                                        from = option
                                        linkError = null
                                    }
                                ),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(selected = from == option, onClick = null, enabled = !running)
                            Spacer(Modifier.width(8.dp))
                            Text(option.label, style = MaterialTheme.typography.bodyMedium)
                        }
                    }
                }
                if (from == CopyFrom.LINK) {
                    val error = linkError
                    Spacer(Modifier.height(4.dp))
                    OutlinedTextField(
                        value = link,
                        onValueChange = {
                            link = it
                            linkError = null
                        },
                        label = { Text("List link") },
                        placeholder = { Text("watchwhatwhere.com/list/…") },
                        singleLine = true,
                        enabled = !running,
                        isError = error != null,
                        supportingText = if (error != null) {
                            {
                                // Read out when it appears.
                                Text(error, modifier = Modifier.semantics { liveRegion = LiveRegionMode.Polite })
                            }
                        } else {
                            null
                        },
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, imeAction = ImeAction.Done),
                        keyboardActions = KeyboardActions(onDone = { keyboard?.hide() }),
                        modifier = Modifier.fillMaxWidth()
                    )
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { submit() }, enabled = isOnline && !running) {
                if (running) {
                    // The button has no text while it runs: TalkBack reads this instead (spec §1.5).
                    CircularProgressIndicator(
                        modifier = Modifier
                            .size(18.dp)
                            .semantics { contentDescription = "Copying" },
                        strokeWidth = 2.dp
                    )
                } else {
                    Text("Copy")
                }
            }
        },
        dismissButton = {
            TextButton(onClick = onDismiss, enabled = !running) { Text("Cancel") }
        }
    )
}
