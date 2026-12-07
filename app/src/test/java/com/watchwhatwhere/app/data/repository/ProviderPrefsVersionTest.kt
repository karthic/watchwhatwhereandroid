package com.watchwhatwhere.app.data.repository

import android.content.ContextWrapper
import com.watchwhatwhere.app.data.api.MobileConfigApi
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.cache.ResponseCache
import com.watchwhatwhere.app.data.testJson
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * TitleRepository.providerPrefsVersion: an open title page fetches the streaming preferences
 * again when it moves. It moves when a change is sent (the Streaming services screen may close
 * before the answer, and the site may still apply it) and again when the site accepted it.
 */
class ProviderPrefsVersionTest {

    @get:Rule
    val tmp = TemporaryFolder()

    private lateinit var repo: TitleRepository

    /** The site's reply to a POST. */
    private var reply = """{"success":true}"""

    /** providerPrefsVersion at the moment each request went out. */
    private val versionWhenSent = mutableListOf<Int>()

    /** Only postAction is used by these calls; a suspend call answered at once needs no coroutine. */
    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, _ ->
            if (method.name != "postAction") throw UnsupportedOperationException(method.name)
            versionWhenSent += repo.providerPrefsVersion.value
            reply.toResponseBody()
        }
    ) as WatchWhatWhereApi

    private val configApi = Proxy.newProxyInstance(
        MobileConfigApi::class.java.classLoader,
        arrayOf(MobileConfigApi::class.java),
        InvocationHandler { _, method, _ -> throw UnsupportedOperationException(method.name) }
    ) as MobileConfigApi

    private fun TestScope.repository() = TitleRepository(
        api = api,
        cache = ResponseCache(tmp.newFolder()),
        json = testJson,
        adultFilter = AdultFilter(File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() }),
        configRepository = MobileConfigRepository(configApi, testJson, ContextWrapper(null)),
        sessionProbe = object : SessionProbe {
            override suspend fun confirmNoSession(): Exception = NotSignedInException()
        },
        appScope = backgroundScope
    )

    @Test
    fun aChangeMovesTheVersionWhenSentAndAgainWhenAccepted() = runTest {
        repo = repository()
        assertEquals(0, repo.providerPrefsVersion.value)
        assertTrue(repo.setProviderPref("netflix", "prio").isSuccess)
        assertEquals(listOf(1), versionWhenSent)          // moved before the request went out
        assertEquals(2, repo.providerPrefsVersion.value)
        assertTrue(repo.deleteProviderPref("netflix").isSuccess)
        assertEquals(listOf(1, 3), versionWhenSent)
        assertEquals(4, repo.providerPrefsVersion.value)
    }

    @Test
    fun aRefusedChangeMovesItOnlyWhenSent() = runTest {
        repo = repository()
        reply = """{"success":false,"error":"Invalid source"}"""
        assertTrue(repo.setProviderPref("some-long-id", "hide").isFailure)
        assertEquals(1, repo.providerPrefsVersion.value)
    }

    @Test
    fun readingDoesntMoveIt() = runTest {
        repo = repository()
        reply = """{"prefs":{"netflix":"prio"}}"""
        assertEquals(mapOf("netflix" to "prio"), repo.getProviderPrefs().getOrNull())
        assertEquals(0, repo.providerPrefsVersion.value)
    }
}
