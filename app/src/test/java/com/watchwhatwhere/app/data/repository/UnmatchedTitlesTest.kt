package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.cache.ResponseCache
import com.watchwhatwhere.app.data.model.ProviderInfo
import com.watchwhatwhere.app.data.model.UnmatchedTitle
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.last
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/** Spec F13: reading, paging and filtering the unmatched titles. */
@OptIn(ExperimentalCoroutinesApi::class)
class UnmatchedTitlesTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private val tubi = """{"title": "iCrime: Caught on Camera", "releasedate": "2025-07-01", "source": "tubi",
        "pageurl": "https://tubitv.com/movies/300021272/iCrime", "actors": ["Elizabeth Vargas", " ", "Hank Cohen"],
        "description": "Crimes filmed with smartphones.", "imageurl": "https://canvas-lb.tubitv.com/opts/x.jpg",
        "viewcost": "free"}"""

    private fun entries(n: Int, title: (Int) -> String = { "Title $it" }): String =
        (0 until n).joinToString(",", "[", "]") {
            """{"title": "${title(it)}", "releasedate": "", "source": "roku", "pageurl": "https://roku.com/$it",
                "actors": null, "description": null, "imageurl": null, "viewcost": "sub"}"""
        }

    // ── Reading ───────────────────────────────────────────────────────────

    @Test
    fun anEntryIsRead() {
        val page = UnmatchedTitles.page("[$tubi]")
        assertEquals(1, page.rawCount)
        assertEquals(
            UnmatchedTitle(
                title = "iCrime: Caught on Camera",
                year = "2025",
                source = "tubi",
                watchUrl = "https://tubitv.com/movies/300021272/iCrime",
                actors = listOf("Elizabeth Vargas", "Hank Cohen"),
                description = "Crimes filmed with smartphones.",
                imageUrl = "https://canvas-lb.tubitv.com/opts/x.jpg",
                viewcost = "free",
                pageUrl = "https://tubitv.com/movies/300021272/iCrime"
            ),
            page.items.single()
        )
    }

    @Test
    fun missingAndWrongFieldsAreLeftOut() {
        val page = UnmatchedTitles.page(
            """[{"title": " ", "releasedate": "None-12-03", "source": 5, "pageurl": "http://example.com/x",
                 "actors": "Ann", "description": null, "imageurl": "", "viewcost": null}, "not an entry"]"""
        )
        assertEquals(2, page.rawCount)
        val item = page.items.single()
        assertEquals("", item.title)
        assertEquals("Untitled", item.displayTitle)
        assertNull(item.year)
        assertEquals("", item.source)
        // An http page gets no Watch button.
        assertNull(item.watchUrl)
        assertEquals(emptyList<String>(), item.actors)
        assertNull(item.description)
        assertNull(item.imageUrl)
        assertEquals("", item.viewcost)
    }

    @Test
    fun emptyBlocksAndOtherReplies() {
        assertEquals(0, UnmatchedTitles.page("[]").rawCount)
        assertEquals(0, UnmatchedTitles.page("{}").rawCount)
        assertTrue(runCatching { UnmatchedTitles.page("""{"error": "x"}""") }.isFailure)
        assertTrue(runCatching { UnmatchedTitles.page("<html>") }.isFailure)
        assertTrue(runCatching { UnmatchedTitles.page("") }.isFailure)
    }

    @Test
    fun theYearIsTheFirstFourDigitGroup() {
        assertEquals("2025", UnmatchedTitles.year("2025-07-01"))
        assertEquals("1972", UnmatchedTitles.year("1972"))
        assertEquals("1999", UnmatchedTitles.year("12-31-1999"))
        assertNull(UnmatchedTitles.year("None-12-03"))
        assertNull(UnmatchedTitles.year("20251"))
        assertNull(UnmatchedTitles.year(""))
        assertNull(UnmatchedTitles.year(null))
    }

    @Test
    fun postersAreLoadedOverHttps() {
        assertEquals("https://images2.vudu.com/poster2/1.jpg", UnmatchedTitles.posterUrl("http://images2.vudu.com/poster2/1.jpg"))
        assertEquals("https://images2.vudu.com/poster2/1.jpg", UnmatchedTitles.posterUrl("HTTP://images2.vudu.com/poster2/1.jpg"))
        assertEquals("https://a.example/p.jpg", UnmatchedTitles.posterUrl(" https://a.example/p.jpg "))
        assertNull(UnmatchedTitles.posterUrl("ftp://a.example/p.jpg"))
        assertNull(UnmatchedTitles.posterUrl("/img/p.jpg"))
        assertNull(UnmatchedTitles.posterUrl(""))
        assertNull(UnmatchedTitles.posterUrl(null))
    }

    @Test
    fun onlyHttpsPagesGetAWatchButton() {
        assertEquals("https://archive.org/details/x", UnmatchedTitles.httpsUrl("https://archive.org/details/x"))
        assertNull(UnmatchedTitles.httpsUrl("http://archive.org/details/x"))
        assertNull(UnmatchedTitles.httpsUrl("javascript:alert(1)"))
        assertNull(UnmatchedTitles.httpsUrl("https://"))
        assertNull(UnmatchedTitles.httpsUrl(null))
    }

    // ── Content rule ──────────────────────────────────────────────────────

    @Test
    fun entriesWithALeftOutWordAreDropped() {
        assertFalse(UnmatchedTitles.isAllowed("Super Bowl XXX Champions - The 1995 Dallas Cowboys", null))
        assertFalse(UnmatchedTitles.isAllowed("XXX-Mas", null))
        assertFalse(UnmatchedTitles.isAllowed("Food Porn: Season 2", null))
        assertFalse(UnmatchedTitles.isAllowed("Erotic Ghost Story III", null))
        assertFalse(UnmatchedTitles.isAllowed("A film", "A classic of EROTICA."))
        assertFalse(UnmatchedTitles.isAllowed("Hentai", ""))
        assertFalse(UnmatchedTitles.isAllowed("Softcore", null))
        assertFalse(UnmatchedTitles.isAllowed("Porno", null))
        assertFalse(UnmatchedTitles.isAllowed("Pornographic", null))
        // The list is deliberately short: whole words only.
        assertTrue(UnmatchedTitles.isAllowed("Nude on the Moon", null))
        assertTrue(UnmatchedTitles.isAllowed("Pornstar Diaries", null))
        assertTrue(UnmatchedTitles.isAllowed("XXXL", "Erotically charged"))
        assertTrue(UnmatchedTitles.isAllowed("Hot_xxx_", null))
        assertTrue(UnmatchedTitles.isAllowed("Taxi Driver", null))
    }

    // ── Providers and texts ───────────────────────────────────────────────

    @Test
    fun theProviderComesFromTheConfig() {
        val providers = mapOf(
            "tubi" to ProviderInfo(source = "tubi", label = "Tubi TV", viewcost = "free",
                logo = "https://watchwhatwhere.com/cachedimages/d2/9d/d29d.jpg")
        )
        val item = UnmatchedTitles.page("[$tubi]").items.single()
        val known = UnmatchedTitles.withProvider(item, providers)
        assertEquals("Tubi TV", known.provider)
        assertEquals("https://watchwhatwhere.com/cachedimagessmall/d2/9d/d29d.jpg", known.providerLogoUrl)
        val unknown = UnmatchedTitles.withProvider(item.copy(source = "newsvc"), providers)
        assertEquals("newsvc", unknown.provider)
        assertNull(unknown.providerLogoUrl)
    }

    @Test
    fun theCardAndSheetTexts() {
        val item = UnmatchedTitles.page("[$tubi]").items.single().copy(provider = "Tubi TV")
        assertEquals("iCrime: Caught on Camera, 2025, free on Tubi TV", UnmatchedTitles.cardDescription(item))
        assertEquals(
            "Untitled, subscription on Roku",
            UnmatchedTitles.cardDescription(item.copy(title = "", year = null, viewcost = "sub", provider = "Roku"))
        )
        assertEquals("Cast: Elizabeth Vargas, Hank Cohen", UnmatchedTitles.castLine(item))
        assertNull(UnmatchedTitles.castLine(item.copy(actors = emptyList())))
    }

    @Test
    fun theSheetSaysTheCostInWords() {
        // The sheet's cost badge is silent for TalkBack: its row says the year and the cost.
        val item = UnmatchedTitles.page("[$tubi]").items.single()
        assertEquals("2025, Free", UnmatchedTitles.yearAndCost(item))
        assertEquals("Free with ads", UnmatchedTitles.yearAndCost(item.copy(year = null, viewcost = "ads")))
        assertEquals("2025, Subscription", UnmatchedTitles.yearAndCost(item.copy(viewcost = "sub")))
        assertEquals("2025, Watch", UnmatchedTitles.yearAndCost(item.copy(viewcost = "")))
    }

    // ── Paging ────────────────────────────────────────────────────────────

    @Test
    fun offsetsGrowByTheBlockSize() {
        assertEquals(0, UnmatchedTitles.offsetOf(0))
        assertEquals(100, UnmatchedTitles.offsetOf(1))
        assertEquals(7200, UnmatchedTitles.offsetOf(72))
        assertEquals(100, UnmatchedTitles.nextOffset(0, 100))
        assertEquals(144, UnmatchedTitles.nextOffset(100, 44))
        // Every block before the last is full, so stepping from 0 lands on offsetOf.
        var offset = 0
        repeat(3) { offset = UnmatchedTitles.nextOffset(offset, UnmatchedTitles.PAGE_SIZE) }
        assertEquals(UnmatchedTitles.offsetOf(3), offset)
        assertFalse(UnmatchedTitles.isLast(100))
        assertTrue(UnmatchedTitles.isLast(44))
        assertTrue(UnmatchedTitles.isLast(0))
    }

    /** Offsets asked for, and the site's answer to each. */
    private val asked = mutableListOf<Int>()
    private var reply: (Int) -> Response<okhttp3.ResponseBody> = { Response.success("[]".toResponseBody(JSON)) }

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            if (method.name != "getUnmatched") throw UnsupportedOperationException(method.name)
            val offset = args!![0] as Int
            asked += offset
            reply(offset)
        }
    ) as WatchWhatWhereApi

    private fun TestScope.repository(): UnmatchedRepository {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val cache = ResponseCache(tmp.newFolder(), io = dispatcher)
        return UnmatchedRepository(
            api = api,
            loader = CachedLoader(cache, dispatcher),
            providers = { listOf(ProviderInfo(source = "roku", label = "Roku")) }
        )
    }

    private fun ok(body: String): Response<okhttp3.ResponseBody> = Response.success(body.toResponseBody(JSON))

    @Test
    fun aFullBlockIsFollowedByTheNextOffset() = runTest {
        reply = { ok(entries(100)) }
        val page = repository().page(1).last() as Resource.Data
        assertEquals(listOf(100), asked)
        assertEquals(100, page.value.items.size)
        assertFalse(page.value.isLast)
        assertEquals("Roku", page.value.items.first().provider)
    }

    @Test
    fun aShortBlockIsTheLast() = runTest {
        reply = { ok(entries(44)) }
        val page = repository().page(720).last() as Resource.Data
        assertEquals(listOf(72000), asked)
        assertEquals(44, page.value.items.size)
        assertTrue(page.value.isLast)
    }

    @Test
    fun notFoundAndEmptyBlocksEndTheList() = runTest {
        reply = { Response.error(404, "".toResponseBody(null)) }
        val missing = repository().page(721).last() as Resource.Data
        assertEquals(emptyList<UnmatchedTitle>(), missing.value.items)
        assertTrue(missing.value.isLast)

        reply = { ok("[]") }
        val empty = repository().page(0).last() as Resource.Data
        assertTrue(empty.value.isLast)
    }

    @Test
    fun leftOutEntriesDontEndTheList() = runTest {
        // A full block in which every entry is left out still has a next block.
        reply = { ok(entries(100) { "XXX $it" }) }
        val page = repository().page(0).last() as Resource.Data
        assertEquals(emptyList<UnmatchedTitle>(), page.value.items)
        assertFalse(page.value.isLast)
    }

    private companion object {
        val JSON = "application/json".toMediaType()
    }
}
