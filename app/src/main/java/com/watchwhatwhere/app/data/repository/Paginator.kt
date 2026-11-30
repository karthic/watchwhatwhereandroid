package com.watchwhatwhere.app.data.repository

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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
    /** Pull-to-refresh is reloading the list; the current items stay until it arrives. */
    val isRefreshing: Boolean = false,
    /** At least one page has been loaded (so an empty [items] means "nothing in this list"). */
    val loaded: Boolean = false,
    /** Every page has been loaded. */
    val endReached: Boolean = false,
    /** The last load failed; [Paginator.retry] loads the same page again. */
    val error: Throwable? = null,
    /** Some pages shown are copies saved on this phone (offline): when the oldest was saved. */
    val savedAt: Long? = null
) {
    /** Time to ask for the next page (when the user nears the end of the list). */
    val canLoadMore: Boolean
        get() = loaded && !endReached && error == null && !isLoadingFirstPage && !isLoadingMore && !isRefreshing

    /** Nothing could be shown: a full-screen error with Retry. */
    val firstPageError: Throwable?
        get() = error.takeIf { items.isEmpty() }

    /** A later page (or a refresh) failed: keep the list, offer Retry at its end. */
    val loadMoreError: Throwable?
        get() = error.takeIf { items.isNotEmpty() }

    /** The whole list is empty (not an error): "No titles here". */
    val isEmpty: Boolean
        get() = endReached && items.isEmpty() && error == null
}

/**
 * The one paging helper for every list (Browse, provider titles, production company, the
 * profile lists). Pages are numbered from 0; [loader] turns a page number into a [Resource]
 * flow (saved copy first when there is one, see [CachedLoader]).
 *
 *  - Items are de-duplicated by [keyOf] across pages (lists can shift while paging, and the
 *    lazy grids crash on a repeated key).
 *  - The end comes only from the pages themselves ([PageOf.isLast]: an empty page, the site's
 *    {} or 404, or hasMore=false), never from a page being shorter than usual: the site drops
 *    hidden titles from its blocks of 100.
 *  - A failed page isn't counted: [retry] asks for the same page again.
 *  - [restart] (another type, genre or provider) and [reset] (another account) cancel the
 *    request in flight, so a page of the old list can never be added to the new one.
 *  - A page that adds nothing new (all its titles filtered out or already shown) is followed
 *    by the next one at once, since the user can't scroll further to ask for it.
 *
 * Call everything from [scope]'s thread (the main thread for a ViewModel).
 */
class Paginator<T, K>(
    private val scope: CoroutineScope,
    private val keyOf: (T) -> K,
    private var loader: ((pageIndex: Int) -> Flow<Resource<PageOf<T>>>)? = null,
    private val maxEmptyPagesInARow: Int = 5
) {
    private val _state = MutableStateFlow(PagingState<T>())
    val state: StateFlow<PagingState<T>> = _state.asStateFlow()

    private val pages = mutableListOf<List<T>>()
    private val pageSavedAt = mutableListOf<Long?>()
    private var job: Job? = null
    private var generation = 0
    private var failed: Failure? = null

    private data class Failure(val index: Int, val refresh: Boolean)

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
            _state.update { it.copy(error = null) }
            load(0, refresh = false)
            return
        }
        cancelInFlight()
        failed = null
        load(0, refresh = true)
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
                error = null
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
        val seen = HashSet<K>()
        val flat = ArrayList<T>(pages.sumOf { it.size })
        for (page in pages) for (item in page) if (seen.add(keyOf(item))) flat.add(item)
        _state.update {
            it.copy(
                items = flat,
                savedAt = pageSavedAt.filterNotNull().minOrNull(),
                isLoadingFirstPage = false
            )
        }
    }

    private fun fail(index: Int, refresh: Boolean, error: Throwable) {
        failed = Failure(index, refresh)
        _state.update {
            it.copy(error = error, isLoadingFirstPage = false, isLoadingMore = false, isRefreshing = false)
        }
    }
}
