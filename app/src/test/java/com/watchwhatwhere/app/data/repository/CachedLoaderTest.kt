package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.cache.ResponseCache
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import okhttp3.MediaType.Companion.toMediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.IOException

@OptIn(ExperimentalCoroutinesApi::class)
class CachedLoaderTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private var now = 500L
    private var fetches = 0

    private fun ok(body: String): Response<ResponseBody> = Response.success(body.toResponseBody("application/json".toMediaType()))
    private fun status(code: Int): Response<ResponseBody> = Response.error(code, "".toResponseBody(null))

    /** A title-like item: the body's text, or gone for the site's {"error":true}. */
    private val parse: (String) -> Parsed<String> = { body ->
        if (SiteJson.isErrorBody(SiteJson.parse(body))) Parsed.Gone(NotAvailableReason.REMOVED) else Parsed.Ok(body)
    }

    private fun TestScope.setup(): Pair<ResponseCache, CachedLoader> {
        val dispatcher = UnconfinedTestDispatcher(testScheduler)
        val cache = ResponseCache(tmp.newFolder(), io = dispatcher, clock = { now })
        return cache to CachedLoader(cache, dispatcher)
    }

    @Test
    fun firstVisitLoadsThenSaves() = runTest {
        val (cache, loader) = setup()
        val emitted = loader.load("t", fetch = { fetches++; ok("""{"v":1}""") }, parse = parse).toList()
        assertEquals(listOf(Resource.Loading, Resource.Data("""{"v":1}""")), emitted)
        assertEquals("""{"v":1}""", cache.get("t")!!.text)
    }

    @Test
    fun aPageSeenBeforeShowsTheSavedCopyThenTheFreshOne() = runTest {
        val (cache, loader) = setup()
        cache.put("t", """{"v":1}""")
        now = 900L
        val emitted = loader.load("t", fetch = { ok("""{"v":2}""") }, parse = parse).toList()
        assertEquals(
            listOf(
                Resource.Data("""{"v":1}""", savedAt = 500L, refreshing = true),
                Resource.Data("""{"v":2}""")
            ),
            emitted
        )
        assertEquals("""{"v":2}""", cache.get("t")!!.text)
    }

    @Test
    fun offlineKeepsTheSavedCopyAndSaysSo() = runTest {
        val (cache, loader) = setup()
        cache.put("t", """{"v":1}""")
        val emitted = loader.load("t", fetch = { throw IOException("offline") }, parse = parse).toList()
        val last = emitted.last() as Resource.Data
        assertEquals("""{"v":1}""", last.value)
        assertEquals(500L, last.savedAt)
        assertTrue(last.offline)
        assertTrue(last.fromCache)
        assertEquals(false, last.refreshing)
    }

    @Test
    fun offlineWithNothingSavedFails() = runTest {
        val (_, loader) = setup()
        val emitted = loader.load("t", fetch = { throw IOException("offline") }, parse = parse).toList()
        assertEquals(Resource.Loading, emitted.first())
        val failed = emitted.last() as Resource.Failed
        assertTrue(failed.offline)
    }

    @Test
    fun aServerErrorKeepsTheSavedCopy() = runTest {
        val (cache, loader) = setup()
        cache.put("t", """{"v":1}""")
        val last = loader.load("t", fetch = { status(503) }, parse = parse).toList().last() as Resource.Data
        assertEquals("""{"v":1}""", last.value)
        assertTrue(last.refreshError is HttpException)
        assertEquals(false, last.offline)
    }

    @Test
    fun aHiddenItemIsNotAvailableAndItsSavedCopyIsDeleted() = runTest {
        // gettitlejson.php answers HTTP 200 {"error":true,"a":1} for a hidden or removed title.
        val (cache, loader) = setup()
        cache.put("t", """{"v":1}""")
        val emitted = loader.load("t", fetch = { ok("""{"error":true,"a":1}""") }, parse = parse).toList()
        assertEquals(Resource.NotAvailable(NotAvailableReason.REMOVED), emitted.last())
        assertNull(cache.get("t"))
    }

    @Test
    fun notFoundIsNotAvailable() = runTest {
        val (cache, loader) = setup()
        cache.put("t", """{"v":1}""")
        val emitted = loader.load("t", fetch = { status(404) }, parse = parse).toList()
        assertEquals(Resource.NotAvailable(NotAvailableReason.REMOVED), emitted.last())
        assertNull(cache.get("t"))
    }

    @Test
    fun listsTreatNotFoundAsEmpty() = runTest {
        val (_, loader) = setup()
        val emitted = loader.load("l", fetch = { status(404) }, parse = parse, notFound = Parsed.Ok("empty")).toList()
        assertEquals(Resource.Data("empty"), emitted.last())
    }

    @Test
    fun aSavedCopyThatMustNotBeShownIsNeverShown() = runTest {
        // e.g. a title saved before it was known to be adult
        val (cache, loader) = setup()
        cache.put("t", """{"v":1}""")
        val emitted = loader.load(
            "t",
            fetch = { fetches++; ok("""{"v":1}""") },
            parse = parse,
            present = { Parsed.Gone(NotAvailableReason.ADULT) }
        ).toList()
        assertEquals(listOf(Resource.NotAvailable(NotAvailableReason.ADULT)), emitted)
        assertEquals(0, fetches)
        assertNull(cache.get("t"))
    }

    @Test
    fun anUnreadableReplyIsAnErrorAndNotSaved() = runTest {
        val (cache, loader) = setup()
        val emitted = loader.load("t", fetch = { ok("<html>oops</html>") }, parse = parse).toList()
        assertTrue((emitted.last() as Resource.Failed).error is UnexpectedResponseException)
        assertNull(cache.get("t"))
    }
}
