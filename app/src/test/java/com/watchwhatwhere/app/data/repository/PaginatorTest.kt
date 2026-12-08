package com.watchwhatwhere.app.data.repository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNotSame
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class PaginatorTest {

    private val requested = mutableListOf<Int>()

    /** A list whose page i is pages[i]; past the end an empty page (the site's {}). */
    private fun pagesOf(vararg pages: List<Int>, failOnce: Set<Int> = emptySet()): (Int) -> Flow<Resource<PageOf<Int>>> {
        val failures = failOnce.toMutableSet()
        return { index ->
            flow {
                requested += index
                emit(Resource.Loading)
                if (failures.remove(index)) {
                    emit(Resource.Failed(IOException("offline")))
                } else {
                    val items = pages.getOrNull(index).orEmpty()
                    emit(Resource.Data(PageOf(items, isLast = items.isEmpty())))
                }
            }
        }
    }

    private fun TestScope.paginator(loader: (Int) -> Flow<Resource<PageOf<Int>>>) =
        Paginator<Int, Int>(this, keyOf = { it }, loader = loader)

    @Test
    fun itemsAreUniqueAcrossPages() = runTest {
        val p = paginator(pagesOf(listOf(1, 2, 3), listOf(3, 4)))
        p.start(); advanceUntilIdle()
        p.loadMore(); advanceUntilIdle()
        assertEquals(listOf(1, 2, 3, 4), p.state.value.items)
    }

    @Test
    fun aShortPageIsNotTheEndOnlyAnEmptyOneIs() = runTest {
        // The site drops hidden titles from its blocks of 100: a block of 2 can be followed by more.
        val p = paginator(pagesOf(listOf(1, 2), listOf(3)))
        p.start(); advanceUntilIdle()
        assertFalse(p.state.value.endReached)
        assertTrue(p.state.value.canLoadMore)
        p.loadMore(); advanceUntilIdle()
        assertEquals(listOf(1, 2, 3), p.state.value.items)
        assertFalse(p.state.value.endReached)
        p.loadMore(); advanceUntilIdle()
        assertTrue(p.state.value.endReached)
        assertFalse(p.state.value.canLoadMore)
        p.loadMore(); advanceUntilIdle()
        assertEquals(listOf(0, 1, 2), requested)
    }

    @Test
    fun anEmptyListIsEmptyNotAnError() = runTest {
        val p = paginator(pagesOf())
        p.start(); advanceUntilIdle()
        assertTrue(p.state.value.isEmpty)
        assertNull(p.state.value.error)
        assertTrue(p.state.value.loaded)
    }

    @Test
    fun aFailedPageIsNotSkippedAndRetryLoadsItAgain() = runTest {
        val p = paginator(pagesOf(listOf(1, 2), listOf(3, 4), failOnce = setOf(1)))
        p.start(); advanceUntilIdle()
        p.loadMore(); advanceUntilIdle()
        assertNotNull(p.state.value.loadMoreError)
        assertNull(p.state.value.firstPageError)
        // The footer's (“Couldn't load more”), not a failed refresh.
        assertNull(p.state.value.refreshError)
        assertFalse(p.state.value.refreshFailed)
        assertSame(p.state.value.loadMoreError, p.state.value.footerError)
        assertEquals(listOf(1, 2), p.state.value.items)
        assertFalse(p.state.value.canLoadMore)
        p.loadMore(); advanceUntilIdle()           // no automatic retries while scrolling
        assertEquals(listOf(0, 1), requested)
        p.retry(); advanceUntilIdle()
        assertEquals(listOf(0, 1, 1), requested)
        assertEquals(listOf(1, 2, 3, 4), p.state.value.items)
        assertNull(p.state.value.error)
    }

    @Test
    fun aFailedFirstPageShowsAnErrorAndRetryLoadsIt() = runTest {
        val p = paginator(pagesOf(listOf(1), failOnce = setOf(0)))
        p.start(); advanceUntilIdle()
        assertNotNull(p.state.value.firstPageError)
        assertFalse(p.state.value.isLoadingFirstPage)
        p.retry(); advanceUntilIdle()
        assertEquals(listOf(1), p.state.value.items)
        assertNull(p.state.value.error)
    }

    @Test
    fun restartCancelsTheOldListsRequest() = runTest {
        val slowOld: (Int) -> Flow<Resource<PageOf<Int>>> = { index ->
            flow {
                delay(1_000)
                emit(Resource.Data(PageOf(listOf(100 + index), isLast = false)))
            }
        }
        val p = paginator(pagesOf(listOf(1, 2)))
        p.start(); advanceUntilIdle()
        p.restart(slowOld)                         // e.g. another genre, slow to answer
        testScheduler.advanceTimeBy(500)           // its request is in flight
        assertTrue(p.state.value.isLoadingFirstPage)
        p.restart(pagesOf(listOf(7, 8)))           // the user picks another one
        advanceUntilIdle()
        assertEquals(listOf(7, 8), p.state.value.items)
        assertTrue(p.state.value.items.none { it >= 100 })
    }

    @Test
    fun aPageWithNothingNewIsFollowedByTheNextOne() = runTest {
        // Page 1 adds nothing (all duplicates, or all filtered out): the user can't scroll to
        // ask for page 2, so it is loaded at once.
        val p = paginator(pagesOf(listOf(1, 2), listOf(1, 2), listOf(3)))
        p.start(); advanceUntilIdle()
        p.loadMore(); advanceUntilIdle()
        assertEquals(listOf(1, 2, 3), p.state.value.items)
        assertEquals(listOf(0, 1, 2), requested)
    }

    @Test
    fun aSavedCopyIsReplacedByTheFreshPage() = runTest {
        val p = paginator { _ ->
            flow {
                emit(Resource.Data(PageOf(listOf(1), isLast = false), savedAt = 5L, refreshing = true))
                emit(Resource.Data(PageOf(listOf(1, 2), isLast = false)))
            }
        }
        p.start(); advanceUntilIdle()
        assertEquals(listOf(1, 2), p.state.value.items)
        assertNull(p.state.value.savedAt)
    }

    @Test
    fun offlinePagesShowTheirSavedCopy() = runTest {
        val p = paginator { _ ->
            flow {
                emit(Resource.Data(PageOf(listOf(1), isLast = false), savedAt = 5L, refreshing = true))
                emit(Resource.Data(PageOf(listOf(1), isLast = false), savedAt = 5L, refreshError = IOException()))
            }
        }
        p.start(); advanceUntilIdle()
        assertEquals(listOf(1), p.state.value.items)
        assertEquals(5L, p.state.value.savedAt)
        assertNull(p.state.value.error)
    }

    @Test
    fun resetForgetsTheListAndStartLoadsItAgain() = runTest {
        // Another account signs in: its list must not start from the previous one's pages.
        var owner = 1
        val p = paginator { index ->
            flow {
                requested += index
                val items = if (index == 0) listOf(owner * 10, owner * 10 + 1) else emptyList()
                emit(Resource.Data(PageOf(items, isLast = items.isEmpty())))
            }
        }
        p.start(); advanceUntilIdle()
        p.loadMore(); advanceUntilIdle()
        assertEquals(listOf(10, 11), p.state.value.items)
        assertTrue(p.state.value.endReached)
        owner = 2
        p.reset()
        assertEquals(PagingState<Int>(), p.state.value)
        p.start(); advanceUntilIdle()
        assertEquals(listOf(20, 21), p.state.value.items)
        assertEquals(listOf(0, 1, 0), requested)
    }

    @Test
    fun resetCancelsTheRequestInFlight() = runTest {
        val slow: (Int) -> Flow<Resource<PageOf<Int>>> = { index ->
            flow {
                requested += index
                delay(1_000)
                emit(Resource.Data(PageOf(listOf(100 + index), isLast = false)))
            }
        }
        val p = paginator(slow)
        p.start()
        testScheduler.advanceTimeBy(500)           // the first page is on its way
        assertTrue(p.isBusy)
        assertTrue(p.state.value.isLoadingFirstPage)
        p.reset()
        assertFalse(p.isBusy)
        advanceUntilIdle()
        assertEquals(PagingState<Int>(), p.state.value)   // the old page never lands
    }

    @Test
    fun resetClearsAFailureSoStartLoadsAgain() = runTest {
        val p = paginator(pagesOf(listOf(1), failOnce = setOf(0)))
        p.start(); advanceUntilIdle()
        assertNotNull(p.state.value.firstPageError)
        p.reset()
        assertNull(p.state.value.error)
        p.start(); advanceUntilIdle()
        assertEquals(listOf(1), p.state.value.items)
        assertEquals(listOf(0, 0), requested)
    }

    @Test
    fun aFailedRefreshKeepsTheList() = runTest {
        var fail = false
        val p = paginator { index ->
            flow {
                requested += index
                if (fail) emit(Resource.Failed(IOException("offline")))
                else emit(Resource.Data(PageOf(if (index == 0) listOf(1, 2) else emptyList(), isLast = index > 0)))
            }
        }
        p.start(); advanceUntilIdle()
        fail = true
        requested.clear()
        p.refresh(); advanceUntilIdle()
        val state = p.state.value
        assertEquals(listOf(1, 2), state.items)
        assertFalse(state.isRefreshing)
        // Reported apart from a failed next page: where the user pulled (a Snackbar), not as
        // the footer's “Couldn't load more” at the end of the list.
        assertTrue(state.refreshFailed)
        assertNotNull(state.refreshError)
        assertNull(state.loadMoreError)
        assertNull(state.firstPageError)
        // A screen that shows every failure in its footer still does, and waits for its Retry.
        assertSame(state.refreshError, state.footerError)
        assertFalse(state.canLoadMoreUnlessFailed)
        fail = false
        p.retry(); advanceUntilIdle()
        assertEquals(listOf(0, 0), requested)               // Retry refreshes page 0 again
        assertEquals(listOf(1, 2), p.state.value.items)
        assertNull(p.state.value.error)
        assertFalse(p.state.value.refreshFailed)
        assertNull(p.state.value.refreshError)
    }

    @Test
    fun theListStillPagesOnAfterAFailedRefresh() = runTest {
        var failFirstPage = false
        val p = paginator { index ->
            flow {
                requested += index
                if (failFirstPage && index == 0) emit(Resource.Failed(IOException("offline")))
                else emit(Resource.Data(PageOf(listOf(index * 10 + 1, index * 10 + 2), isLast = false)))
            }
        }
        p.start(); advanceUntilIdle()
        failFirstPage = true
        p.refresh(); advanceUntilIdle()
        assertNotNull(p.state.value.refreshError)
        assertTrue(p.state.value.canLoadMore)
        p.loadMore(); advanceUntilIdle()
        assertEquals(listOf(0, 0, 1), requested)
        assertEquals(listOf(1, 2, 11, 12), p.state.value.items)
        assertNull(p.state.value.error)
        assertFalse(p.state.value.refreshFailed)
    }

    @Test
    fun aFailedNextPageAfterAFailedRefreshIsTheFooters() = runTest {
        var fail = false
        val p = paginator { index ->
            flow {
                if (fail) emit(Resource.Failed(IOException("offline")))
                else emit(Resource.Data(PageOf(listOf(index * 10 + 1), isLast = false)))
            }
        }
        p.start(); advanceUntilIdle()
        fail = true
        p.refresh(); advanceUntilIdle()
        assertNotNull(p.state.value.refreshError)
        p.loadMore(); advanceUntilIdle()
        assertNotNull(p.state.value.loadMoreError)
        assertNull(p.state.value.refreshError)
        assertFalse(p.state.value.canLoadMore)
        assertEquals(listOf(1), p.state.value.items)
    }

    @Test
    fun aFailedRefreshWithNothingShownIsTheFirstPagesError() = runTest {
        // Page 0 had nothing to show (all filtered out) and was the end: a failed refresh is
        // then the full-screen error, as nothing is shown to keep.
        var fail = false
        val p = paginator { _ ->
            flow {
                if (fail) emit(Resource.Failed(IOException("offline")))
                else emit(Resource.Data(PageOf(emptyList<Int>(), isLast = true)))
            }
        }
        p.start(); advanceUntilIdle()
        assertTrue(p.state.value.isEmpty)
        fail = true
        p.refresh(); advanceUntilIdle()
        assertNotNull(p.state.value.firstPageError)
        assertFalse(p.state.value.refreshFailed)
        assertNull(p.state.value.refreshError)
        assertNull(p.state.value.loadMoreError)
    }

    @Test
    fun eachFailedRefreshIsReportedOnce() = runTest {
        var fail = false
        val p = paginator { index ->
            flow {
                if (fail) emit(Resource.Failed(IOException("offline")))
                else emit(Resource.Data(PageOf(listOf(index * 10 + 1), isLast = false)))
            }
        }
        val reported = mutableListOf<Throwable>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) {
            p.state.refreshFailures().collect { reported += it }
        }
        p.start(); advanceUntilIdle()
        fail = true
        p.loadMore(); advanceUntilIdle()                    // a failed next page: the footer's
        assertTrue(reported.isEmpty())
        p.refresh(); advanceUntilIdle()
        assertEquals(1, reported.size)
        assertSame(p.state.value.refreshError, reported[0])
        p.refresh(); advanceUntilIdle()                     // failed again: said again
        assertEquals(2, reported.size)
        assertNotSame(reported[0], reported[1])
        fail = false
        p.refresh(); advanceUntilIdle()                     // refreshed: nothing to say
        assertEquals(2, reported.size)
        assertNull(p.state.value.error)
    }

    // ── reloadLoaded: the list changed on the site ─────────────────────────

    /** The list on the site, changeable mid-test: page i is site[i], past its end an empty page. */
    private var site: List<List<Int>> = emptyList()
    private var pageDelayMs = 0L
    private var failing: Set<Int> = emptySet()

    private val siteLoader: (Int) -> Flow<Resource<PageOf<Int>>> = { index ->
        flow {
            requested += index
            emit(Resource.Loading)
            if (pageDelayMs > 0) delay(pageDelayMs)
            if (index in failing) {
                emit(Resource.Failed(IOException("offline")))
            } else {
                val items = site.getOrNull(index).orEmpty()
                emit(Resource.Data(PageOf(items, isLast = items.isEmpty())))
            }
        }
    }

    /** [count] pages of two titles each: 1, 2 / 11, 12 / 21, 22 ... */
    private fun twoPerPage(count: Int) = List(count) { listOf(it * 10 + 1, it * 10 + 2) }

    /** Start and scroll until [count] pages are loaded. */
    private fun TestScope.loadPages(p: Paginator<Int, Int>, count: Int) {
        p.start(); advanceUntilIdle()
        repeat(count - 1) { p.loadMore(); advanceUntilIdle() }
    }

    @Test
    fun reloadLoadedKeepsThePagesShown() = runTest {
        site = twoPerPage(5)
        val p = paginator(siteLoader)
        loadPages(p, 3)
        assertEquals(listOf(1, 2, 11, 12, 21, 22), p.state.value.items)
        // Title 11 was marked seen on its page: it left the watchlist and the rest moved up.
        site = listOf(listOf(1, 2), listOf(12, 21), listOf(22, 31), listOf(32, 41), listOf(42))
        requested.clear()
        p.reloadLoaded(); advanceUntilIdle()
        assertEquals(listOf(0, 1, 2), requested)
        assertEquals(listOf(1, 2, 12, 21, 22, 31), p.state.value.items)
        assertFalse(p.state.value.isRefreshing)
        assertFalse(p.state.value.endReached)
        assertTrue(p.state.value.canLoadMore)
        p.loadMore(); advanceUntilIdle()                 // scrolling on continues after them
        assertEquals(listOf(0, 1, 2, 3), requested)
        assertEquals(listOf(1, 2, 12, 21, 22, 31, 32, 41), p.state.value.items)
    }

    @Test
    fun reloadLoadedSwapsTheItemsInAtOnce() = runTest {
        site = twoPerPage(3)
        val p = paginator(siteLoader)
        loadPages(p, 3)
        val before = p.state.value.items
        val shown = mutableListOf<List<Int>>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { p.state.collect { shown += it.items } }
        site = listOf(listOf(2, 11), listOf(12, 21), listOf(22))
        pageDelayMs = 1_000
        p.reloadLoaded()
        testScheduler.advanceTimeBy(2_500)               // pages 0 and 1 are back, page 2 isn't
        assertEquals(before, p.state.value.items)        // the old list stays meanwhile
        assertTrue(p.state.value.isRefreshing)
        assertTrue(p.isBusy)
        advanceUntilIdle()
        val after = listOf(2, 11, 12, 21, 22)
        assertEquals(after, p.state.value.items)
        assertFalse(p.state.value.isRefreshing)
        // Never a list cut back to the first page(s) in between.
        assertEquals(listOf(before, after), shown.distinct())
    }

    @Test
    fun aRestartDuringReloadLoadedWins() = runTest {
        site = twoPerPage(3)
        val p = paginator(siteLoader)
        loadPages(p, 3)
        pageDelayMs = 1_000
        p.reloadLoaded()
        testScheduler.advanceTimeBy(1_500)               // halfway through
        p.restart(pagesOf(listOf(7, 8)))                 // e.g. another genre
        advanceUntilIdle()
        assertEquals(listOf(7, 8), p.state.value.items)
        assertFalse(p.state.value.isRefreshing)
    }

    @Test
    fun aResetDuringReloadLoadedWins() = runTest {
        site = twoPerPage(3)
        val p = paginator(siteLoader)
        loadPages(p, 3)
        pageDelayMs = 1_000
        p.reloadLoaded()
        testScheduler.advanceTimeBy(1_500)
        p.reset()                                        // another account signed in
        advanceUntilIdle()
        assertEquals(PagingState<Int>(), p.state.value)
    }

    @Test
    fun aFailedReloadKeepsTheListAndRetryReloadsIt() = runTest {
        site = twoPerPage(3)
        val p = paginator(siteLoader)
        loadPages(p, 3)
        val before = p.state.value.items
        site = listOf(listOf(1), listOf(11, 12), listOf(21, 22))
        failing = setOf(1)
        requested.clear()
        p.reloadLoaded(); advanceUntilIdle()
        assertEquals(listOf(0, 1), requested)            // stops at the failed page
        assertEquals(before, p.state.value.items)        // nothing half-swapped
        assertFalse(p.state.value.isRefreshing)
        assertNotNull(p.state.value.refreshError)        // a failed refresh, not a next page
        assertNull(p.state.value.loadMoreError)
        assertNull(p.state.value.firstPageError)
        // The Lists tab shows it in the footer and pages on only after its Retry.
        assertNotNull(p.state.value.footerError)
        assertFalse(p.state.value.canLoadMoreUnlessFailed)
        failing = emptySet()
        p.retry(); advanceUntilIdle()
        assertEquals(listOf(0, 1, 0, 1, 2), requested)   // the whole reload again
        assertEquals(listOf(1, 11, 12, 21, 22), p.state.value.items)
        assertNull(p.state.value.error)
    }

    @Test
    fun reloadLoadedReloadsAtMostSixPages() = runTest {
        site = twoPerPage(10)
        val p = paginator(siteLoader)
        loadPages(p, 8)
        assertEquals(16, p.state.value.items.size)
        requested.clear()
        p.reloadLoaded(); advanceUntilIdle()
        assertEquals(listOf(0, 1, 2, 3, 4, 5), requested)
        assertEquals(twoPerPage(6).flatten(), p.state.value.items)
        assertFalse(p.state.value.endReached)
        p.loadMore(); advanceUntilIdle()                 // Load more goes on from the cap
        assertEquals(listOf(0, 1, 2, 3, 4, 5, 6), requested)
        assertEquals(twoPerPage(7).flatten(), p.state.value.items)
    }

    @Test
    fun reloadLoadedStopsAtTheEndOfAShorterList() = runTest {
        site = twoPerPage(3)
        val p = paginator(siteLoader)
        loadPages(p, 3)
        site = twoPerPage(1)                             // titles were removed: one page left
        requested.clear()
        p.reloadLoaded(); advanceUntilIdle()
        assertEquals(listOf(0, 1), requested)            // page 1 is empty: the end
        assertEquals(listOf(1, 2), p.state.value.items)
        assertTrue(p.state.value.endReached)
        assertFalse(p.state.value.canLoadMore)
    }

    @Test
    fun reloadLoadedStopsAtHasMoreFalse() = runTest {
        var hasMore = true
        val p = paginator { index ->
            flow {
                requested += index
                emit(Resource.Data(PageOf(listOf(index * 10 + 1), isLast = !hasMore && index == 1)))
            }
        }
        loadPages(p, 4)
        hasMore = false                                  // the list now ends at page 1
        requested.clear()
        p.reloadLoaded(); advanceUntilIdle()
        assertEquals(listOf(0, 1), requested)
        assertEquals(listOf(1, 11), p.state.value.items)
        assertTrue(p.state.value.endReached)
    }

    @Test
    fun reloadLoadedFindsMoreWhenTheListGrew() = runTest {
        site = twoPerPage(2)
        val p = paginator(siteLoader)
        loadPages(p, 3)                                  // pages 0 and 1, then the empty end
        assertTrue(p.state.value.endReached)
        site = twoPerPage(4)
        p.reloadLoaded(); advanceUntilIdle()
        assertEquals(twoPerPage(3).flatten(), p.state.value.items)
        assertFalse(p.state.value.endReached)
        assertTrue(p.state.value.canLoadMore)
    }

    @Test
    fun reloadLoadedWithNothingLoadedLoadsTheFirstPage() = runTest {
        site = twoPerPage(2)
        val p = paginator(siteLoader)
        p.reloadLoaded(); advanceUntilIdle()
        assertEquals(listOf(0), requested)
        assertEquals(listOf(1, 2), p.state.value.items)
    }
}
