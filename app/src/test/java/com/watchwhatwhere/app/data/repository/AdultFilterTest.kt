package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.ArtistCredit
import com.watchwhatwhere.app.data.model.ArtistDetail
import com.watchwhatwhere.app.data.model.Collection
import com.watchwhatwhere.app.data.model.TitleDetail
import com.watchwhatwhere.app.data.model.TitleItem
import com.watchwhatwhere.app.data.testJson
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class AdultFilterTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 10_000_000_000L
    private val calls = mutableListOf<Pair<String, Int>>()

    /** The site's Adult lists: type -> blocks of ids (block i is at offset i * 100). */
    private var lists: Map<String, List<List<Long>>> = mapOf(
        "movie" to listOf(listOf(10L, 11L), listOf(12L)),
        "video" to listOf(listOf(20L))
    )
    private var failing = false

    private val source = AdultListSource { type, offset ->
        calls += type to offset
        if (failing) throw IOException("offline")
        lists[type]?.getOrNull(offset / 100).orEmpty()
    }

    private fun TestScope.filter(file: File = File(tmp.root, "adult.json"), seed: LongArray = longArrayOf(1L, 2L)) =
        AdultFilter(file, testJson, source, pageSize = { 100 }, clock = { now }, io = UnconfinedTestDispatcher(testScheduler), seed = seed)

    private fun item(id: Long) = TitleItem(id = id, nama = "T$id", typa = "movie")

    @Test
    fun seedIdsAreBlockedBeforeAnyRefresh() = runTest {
        val f = filter()
        assertTrue(f.isBlocked(1L))
        assertFalse(f.isBlocked(3L))
        assertEquals(listOf(3L), f.filterTitles(listOf(item(1), item(3), item(2))).map { it.id })
        assertTrue(calls.isEmpty())     // filtering never fetches anything
    }

    @Test
    fun refreshReadsEveryPageOfEveryTypeUntilAnEmptyOne() = runTest {
        val f = filter()
        assertTrue(f.refreshIfDue())
        for (id in listOf(10L, 11L, 12L, 20L, 1L, 2L)) assertTrue("$id blocked", f.isBlocked(id))
        // movie: blocks at 0 and 100, then the empty one at 200 ends it.
        assertTrue(("movie" to 200) in calls)
        assertFalse(("movie" to 300) in calls)
        // Every Adult list type is read, including ones with no titles.
        for (type in AdultFilter.ADULT_LIST_TYPES) assertTrue(type, (type to 0) in calls)
    }

    @Test
    fun refreshHappensAtMostOnceADay() = runTest {
        val f = filter()
        assertTrue(f.refreshIfDue())
        calls.clear()
        now += 60 * 60 * 1000L
        assertFalse(f.refreshIfDue())
        assertTrue(calls.isEmpty())
        now += 24 * 60 * 60 * 1000L
        assertTrue(f.refreshIfDue())
        assertTrue(calls.isNotEmpty())
    }

    @Test
    fun aFailedRefreshKeepsTheListAndWaitsAnHour() = runTest {
        val f = filter()
        assertTrue(f.refreshIfDue())
        now += 25 * 60 * 60 * 1000L
        failing = true
        assertFalse(f.refreshIfDue())
        assertTrue(f.isBlocked(12L))
        calls.clear()
        now += 10 * 60 * 1000L
        assertFalse(f.refreshIfDue())
        assertTrue("no retry within the hour", calls.isEmpty())
        failing = false
        now += 60 * 60 * 1000L
        assertTrue(f.refreshIfDue())
    }

    @Test
    fun anEmptyAnswerDoesNotUnblockAnything() = runTest {
        val f = filter()
        assertTrue(f.refreshIfDue())
        lists = emptyMap()
        now += 25 * 60 * 60 * 1000L
        assertTrue(f.refreshIfDue())
        assertTrue(f.isBlocked(10L))
    }

    @Test
    fun theListIsSavedAndReadBack() = runTest {
        val file = File(tmp.root, "saved.json")
        val f = filter(file)
        f.refreshIfDue()
        f.recordDetail(99L, adult = true)
        val again = filter(file)
        assertFalse(again.isBlocked(99L))      // not read yet: only the seed
        again.ensureLoaded()
        assertTrue(again.isBlocked(99L))
        assertTrue(again.isBlocked(10L))
        calls.clear()
        assertFalse("refreshed less than a day ago", again.refreshIfDue())
        assertTrue(calls.isEmpty())
    }

    @Test
    fun titlePagesTeachTheFilter() = runTest {
        val f = filter()
        f.recordDetail(50L, adult = true)
        assertTrue(f.isBlocked(50L))
        f.recordDetail(50L, adult = false)      // the site changed its genres
        assertFalse(f.isBlocked(50L))
        f.refreshIfDue()
        f.recordDetail(10L, adult = false)      // still in the site's Adult list: stays blocked
        assertTrue(f.isBlocked(10L))
    }

    @Test
    fun adultGenreAndCleaning() = runTest {
        val f = filter()
        val adult = TitleDetail(id = 5, nama = "X", typa = "movie", genres = listOf("Drama", " adult "))
        assertTrue(f.isAdult(adult))
        assertFalse(f.isAdult(adult.copy(genres = listOf("Drama"))))
        assertFalse(f.isAdult(adult.copy(genres = null)))

        val page = TitleDetail(
            id = 6, nama = "Y", typa = "movie",
            rec = listOf(item(1), item(7)),
            sim = listOf(item(8), item(2)),
            colls = listOf(Collection(id = 1, nama = "C", others = listOf(item(1), item(9))))
        )
        val cleaned = f.clean(page)
        assertEquals(listOf(7L), cleaned.rec!!.map { it.id })
        assertEquals(listOf(8L), cleaned.sim!!.map { it.id })
        assertEquals(listOf(9L), cleaned.colls!!.single().others!!.map { it.id })

        val artist = ArtistDetail(
            id = 3, nama = "A",
            princ = listOf(
                ArtistCredit(titleid = 1, data = item(1)),
                ArtistCredit(titleid = 7, data = item(7)),
                ArtistCredit(titleid = 2)
            )
        )
        assertEquals(listOf(7L), f.clean(artist).princ!!.map { it.titleid })
    }
}
