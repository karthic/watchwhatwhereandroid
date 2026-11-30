package com.watchwhatwhere.app.data.repository

import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.advanceUntilIdle
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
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
                if (fail) emit(Resource.Failed(IOException("offline")))
                else emit(Resource.Data(PageOf(if (index == 0) listOf(1, 2) else emptyList(), isLast = index > 0)))
            }
        }
        p.start(); advanceUntilIdle()
        fail = true
        p.refresh(); advanceUntilIdle()
        assertEquals(listOf(1, 2), p.state.value.items)
        assertFalse(p.state.value.isRefreshing)
        assertNotNull(p.state.value.loadMoreError)
        fail = false
        p.retry(); advanceUntilIdle()
        assertEquals(listOf(1, 2), p.state.value.items)
        assertNull(p.state.value.error)
    }
}
