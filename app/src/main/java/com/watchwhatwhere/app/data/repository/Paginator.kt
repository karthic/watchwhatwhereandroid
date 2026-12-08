package com.watchwhatwhere.app.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

/** One page of a list: the [items] to show and whether a page can follow ([isLast]). */
data class PageOf<out T>(val items: List<T>, val isLast: Boolean)

/** What a paged list shows. */
data class PagingState<out T>(
    /** Every loaded page in order, each item once (the first copy wins). */
    val items: List<T> = emptyList(),
    /** The first page is loading and nothing is shown yet: a full-screen spinner. */
    val isLoadingFirstPage: Boolean = false,
    /** The next page is loading: a spinner at the end of the list. */
    val isLoadingMore: Boolean = false,
    /** The list is loading again (pull to refresh, or [Paginator.reloadLoaded]); the current items stay until it arrives. */
    val isRefreshing: Boolean = false,
    /** At least one page has been loaded (so an empty [items] means "nothing in this list"). */
    val loaded: Boolean = false,
    /** Every page has been loaded. */
    val endReached: Boolean = false,
    /** The last load failed; [Paginator.retry] loads the same page again. */
    val error: Throwable? = null,
    /**
     * [error] came from loading the list shown again (pull to refresh, [Paginator.reloadLoaded]),
     * not from its next page: the list stayed as it was.
     */
    val refreshFailed: Boolean = false,
    /** Some pages shown are copies saved on this phone (offline): when the oldest was saved. */
    val savedAt: Long? = null
) {
    /**
     * Time to ask for the next page (when the user nears the end of the list). A failed refresh
     * doesn't stop it: the list shown pages on.
     */
    val canLoadMore: Boolean
        get() = loaded && !endReached && (error == null || refreshError != null) &&
            !isLoadingFirstPage && !isLoadingMore && !isRefreshing

    /** Nothing could be shown: a full-screen error with Retry. */
    val firstPageError: Throwable?
        get() = error.takeIf { items.isEmpty() }

    /**
     * Loading the list shown again failed: it stays as it was, and the screen says so where the
     * user pulled (a Snackbar, spec §1.4).
     */
    val refreshError: Throwable?
        get() = error.takeIf { items.isNotEmpty() && refreshFailed }

    /** The next page failed: keep the list, offer Retry at its end. */
    val loadMoreError: Throwable?
        get() = error.takeIf { items.isNotEmpty() && !refreshFailed }

    /**
     * Either failure with the list kept ([loadMoreError] or [refreshError]), for a screen that
     * shows both at the list's end with Retry (it has no Snackbar for a failed refresh).
     */
    val footerError: Throwable?
        get() = error.takeIf { items.isNotEmpty() }

    /** [canLoadMore] for a screen that shows [footerError]: any failure waits for its Retry. */
    val canLoadMoreUnlessFailed: Boolean
        get() = canLoadMore && error == null

    /** The whole list is empty (not an error): "No titles here". */
    val isEmpty: Boolean
        get() = endReached && items.isEmpty() && error == null
}

/**
 * Each failed refresh of a list that stays shown ([PagingState.refreshError]), once: for a
 * screen that says so in a Snackbar.
 */
fun <T> Flow<PagingState<T>>.refreshFailures(): Flow<Throwable> =
    map { it.refreshError }.distinctUntilChanged().filterNotNull()

/**
 * The one paging helper for every list (Browse, provider titles, production company, the
 * profile lists, Community Lists, Unmatched Titles). Pages are numbered from 0; [loader] turns a page number into a [Resource]
 * flow (saved copy first when there is one, see [CachedLoader]).
 *
 *  - Items are de-duplicated by [keyOf] across pages (lists can shift while paging, and the
 *    lazy grids crash on a repeated key).
 *  - The end comes only from the pages themselves ([PageOf.isLast]: an empty page, the site's
 *    {} or 404, or hasMore=false), never from a page being shorter than usual: the site drops
 *    hidden titles from its blocks of 100.
 *  - A failed page isn't counted: [retry] asks for the same page again. A failed refresh
 *    ([PagingState.refreshError]) keeps the list shown, which still pages on; a failed next
 *    page ([PagingState.loadMoreError]) stops paging until [retry].
 *  - [restart] (another type, genre or provider) and [reset] (another account) cancel the
 *    request in flight, so a page of the old list can never be added to the new one.
 *  - [reloadLoaded] (the list changed on the site) loads the pages shown again and swaps them
 *    in at once, so the user keeps their place; [refresh] (pull to refresh) starts again from
 *    the first page.
 *  - A page that adds nothing new (all its titles filtered out or already shown) is followed
 *    by the next one at once, since the user can't scroll further to ask for it.
 *
 * Call everything from [scope]'s thread (the main thread for a ViewModel).
 */
class Paginator<T, K>(
    private val scope: CoroutineScope,
    private val keyOf: (T) -> K,
    private var loader: ((pageIndex: Int) -> Flow<Resource<PageOf<T>>>)? = null,
    private val maxEmptyPagesInARow: Int = 5,
    /** At most this many pages are loaded again by [reloadLoaded] (one request each). */
    private val maxReloadPages: Int = 6
) {
    private val _state = MutableStateFlow(PagingState<T>())
    val state: StateFlow<PagingState<T>> = _state.asStateFlow()

    private val pages = mutableListOf<List<T>>()
    private val pageSavedAt = mutableListOf<Long?>()
    private var job: Job? = null
    private var generation = 0
    private var failed: Failure? = null

    /** What failed: page [index] ([refresh]: as a pull to refresh), or a [reloadLoaded]. */
    private data class Failure(val index: Int, val refresh: Boolean, val reload: Boolean = false)

    /** True while a page request is running. */
    val isBusy: Boolean get() = job?.isActive == true

    /** Load the first page, unless a list is already shown or loading. */
    fun start() {
        if (pages.isNotEmpty() || isBusy || _state.value.error != null) return
        load(0, refresh = false)
    }

    /** Show another list: drop everything (cancelling the request in flight) and load its first page. */
    fun restart(newLoader: (pageIndex: Int) -> Flow<Resource<PageOf<T>>>) {
        loader = newLoader
        cancelInFlight()
        pages.clear()
        pageSavedAt.clear()
        failed = null
        _state.value = PagingState(isLoadingFirstPage = true)
        load(0, refresh = false)
    }

    /** Pull to refresh: reload from the first page; the current items stay until it arrives. */
    fun refresh() {
        if (pages.isEmpty()) {
            cancelInFlight()
            failed = null
            _state.update { it.copy(error = null, refreshFailed = false) }
            load(0, refresh = false)
            return
        }
        cancelInFlight()
        failed = null
        load(0, refresh = true)
    }

    /**
     * The list changed on the site (e.g. a title marked seen on its page): load again the pages
     * shown, at most [maxReloadPages] of them, and swap the new items in at once, so the list
     * keeps its length and the user their place. The items shown stay until then
     * ([PagingState.isRefreshing]). Past the cap the list ends at the reloaded pages and Load
     * more continues from there. It stops at the list's end (an empty page or hasMore=false).
     * A failure keeps the items shown and offers Retry (which reloads again), as [refresh] does.
     * A [restart], [reset], [refresh] or [cancel] meanwhile wins: nothing is swapped in then.
     * With nothing loaded yet it is [refresh].
     */
    fun reloadLoaded() {
        val pageLoader = loader ?: return
        if (pages.isEmpty()) {
            refresh()
            return
        }
        val pageCount = minOf(pages.size, maxReloadPages.coerceAtLeast(1))
        cancelInFlight()
        val gen = generation
        failed = null
        _state.update {
            it.copy(isLoadingFirstPage = false, isLoadingMore = false, isRefreshing = true, error = null, refreshFailed = false)
        }
        job = scope.launch {
            val fresh = ArrayList<FreshPage<T>>(pageCount)
            for (index in 0 until pageCount) {
                val result = fetchFresh(pageLoader, index, gen)
                if (gen != generation) return@launch
                val page = result.getOrElse { e ->
                    fail(0, refresh = true, error = e, reload = true)
                    return@launch
                }
                fresh += page
                if (page.isLast) break
            }
            val endReached = fresh.last().isLast
            pages.clear()
            pageSavedAt.clear()
            fresh.forEach {
                pages.add(it.items)
                pageSavedAt.add(it.savedAt)
            }
            val items = flatItems()
            _state.update {
                it.copy(
                    items = items,
                    savedAt = pageSavedAt.filterNotNull().minOrNull(),
                    loaded = true,
                    endReached = endReached,
                    error = null,
                    refreshFailed = false,
                    isLoadingFirstPage = false,
                    isLoadingMore = false,
                    isRefreshing = false
                )
            }
            // Everything reloaded was filtered out: the user can't scroll to ask for more.
            if (items.isEmpty() && !endReached) load(pages.size, refresh = false)
        }
    }

    /** The user is near the end of the list: load the next page if there is one. */
    fun loadMore() {
        if (!_state.value.canLoadMore || isBusy) return
        load(pages.size, refresh = false)
    }

    /** Load the page that failed again (or the first page if nothing was loaded). */
    fun retry() {
        if (isBusy) return
        val f = failed
        when {
            f?.reload == true -> reloadLoaded()
            f != null -> load(f.index, f.refresh)
            pages.isEmpty() -> load(0, refresh = false)
        }
    }

    /**
     * Forget the list (e.g. another account signed in): cancel the request in flight and go back
     * to the state before the first [start], which then loads the list again from page 0.
     */
    fun reset() {
        cancelInFlight()
        pages.clear()
        pageSavedAt.clear()
        failed = null
        _state.value = PagingState()
    }

    /** Stop the request in flight (the list stays as it is). */
    fun cancel() {
        cancelInFlight()
        _state.update { it.copy(isLoadingFirstPage = false, isLoadingMore = false, isRefreshing = false) }
    }

    // ── internals ─────────────────────────────────────────────────────────

    private fun cancelInFlight() {
        generation++
        job?.cancel()
        job = null
    }

    private fun load(startIndex: Int, refresh: Boolean) {
        val pageLoader = loader ?: return
        val gen = ++generation
        failed = null
        _state.update {
            it.copy(
                isLoadingFirstPage = !refresh && pages.isEmpty(),
                isLoadingMore = !refresh && pages.isNotEmpty(),
                isRefreshing = refresh,
                error = null,
                refreshFailed = false
            )
        }
        job = scope.launch {
            var index = startIndex
            var isRefresh = refresh
            var emptyInARow = 0
            while (true) {
                val outcome = loadPage(pageLoader, index, isRefresh, gen) ?: return@launch  // failed: state set
                if (gen != generation) return@launch
                if (outcome.isLast) {
                    _state.update { it.copy(endReached = true) }
                    break
                }
                if (outcome.newItems > 0 || ++emptyInARow >= maxEmptyPagesInARow) break
                index = pages.size
                isRefresh = false
                _state.update { it.copy(isLoadingMore = true, isRefreshing = false) }
            }
            _state.update { it.copy(isLoadingFirstPage = false, isLoadingMore = false, isRefreshing = false) }
        }
    }

    private class Outcome(val newItems: Int, val isLast: Boolean)

    /** Load one page; null when it failed (the failure is recorded in the state). */
    private suspend fun loadPage(
        pageLoader: (Int) -> Flow<Resource<PageOf<T>>>,
        index: Int,
        refresh: Boolean,
        gen: Int
    ): Outcome? {
        // A refresh replaces the whole list, so everything it shows counts as new.
        val before = if (refresh) 0 else _state.value.items.size
        var last: Resource<PageOf<T>>? = null
        var applied = false
        pageLoader(index).collect { r ->
            if (gen != generation) return@collect
            last = r
            // During a refresh the saved copy shown first is skipped: the list on screen is newer.
            if (r is Resource.Data && !(refresh && (r.refreshing || r.refreshError != null))) {
                apply(index, r.value.items, r.savedAt, replaceAll = refresh)
                applied = true
            }
        }
        if (gen != generation) return null
        return when (val r = last) {
            is Resource.Data -> {
                if (!applied || (refresh && r.refreshError != null)) {
                    fail(index, refresh, r.refreshError ?: IllegalStateException("The page didn't load."))
                    null
                } else {
                    _state.update { it.copy(loaded = true, endReached = false) }
                    Outcome(newItems = _state.value.items.size - before, isLast = r.value.isLast)
                }
            }
            is Resource.NotAvailable -> {
                apply(index, emptyList(), null, replaceAll = refresh)
                _state.update { it.copy(loaded = true) }
                Outcome(newItems = 0, isLast = true)
            }
            is Resource.Failed -> {
                fail(index, refresh, r.error)
                null
            }
            Resource.Loading, null -> {
                fail(index, refresh, IllegalStateException("The page didn't load."))
                null
            }
        }
    }

    /** A page fetched by [reloadLoaded], not shown yet. */
    private class FreshPage<I>(val items: List<I>, val savedAt: Long?, val isLast: Boolean)

    /**
     * One page for [reloadLoaded], as the site sends it now: a saved copy shown first is skipped
     * (the list on screen is newer), and a saved copy because the site couldn't be reached is a
     * failure, as in a refresh.
     */
    private suspend fun fetchFresh(
        pageLoader: (Int) -> Flow<Resource<PageOf<T>>>,
        index: Int,
        gen: Int
    ): Result<FreshPage<T>> {
        var last: Resource<PageOf<T>>? = null
        pageLoader(index).collect { r -> if (gen == generation) last = r }
        return when (val r = last) {
            is Resource.Data ->
                if (r.refreshing || r.refreshError != null) {
                    Result.failure(r.refreshError ?: IllegalStateException("The page didn't load."))
                } else {
                    Result.success(FreshPage(r.value.items, r.savedAt, r.value.isLast))
                }
            is Resource.NotAvailable -> Result.success(FreshPage(emptyList(), null, isLast = true))
            is Resource.Failed -> Result.failure(r.error)
            Resource.Loading, null -> Result.failure(IllegalStateException("The page didn't load."))
        }
    }

    private fun apply(index: Int, items: List<T>, savedAt: Long?, replaceAll: Boolean) {
        if (replaceAll) {
            pages.clear()
            pageSavedAt.clear()
        }
        if (index < pages.size) {
            pages[index] = items
            pageSavedAt[index] = savedAt
        } else {
            pages.add(items)
            pageSavedAt.add(savedAt)
        }
        val flat = flatItems()
        _state.update {
            it.copy(
                items = flat,
                savedAt = pageSavedAt.filterNotNull().minOrNull(),
                isLoadingFirstPage = false
            )
        }
    }

    /** Every loaded page in order, each item once (the first copy wins). */
    private fun flatItems(): List<T> {
        val seen = HashSet<K>()
        val flat = ArrayList<T>(pages.sumOf { it.size })
        for (page in pages) for (item in page) if (seen.add(keyOf(item))) flat.add(item)
        return flat
    }

    private fun fail(index: Int, refresh: Boolean, error: Throwable, reload: Boolean = false) {
        failed = Failure(index, refresh, reload)
        _state.update {
            it.copy(
                error = error,
                // Only when a list is shown: with nothing to show it is the first page's error.
                refreshFailed = refresh && it.items.isNotEmpty(),
                isLoadingFirstPage = false,
                isLoadingMore = false,
                isRefreshing = false
            )
        }
    }
}
