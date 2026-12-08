package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.PublicUserListType
import com.watchwhatwhere.app.data.testJson
import kotlinx.coroutines.flow.toList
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

/** Spec F11: what the public list calls send, the adult filter, paging and the empty reply. */
class PublicListsRepositoryTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** Every call: the API method and its form fields. */
    private val sent = mutableListOf<Pair<String, Map<String, String>>>()

    /** The site's reply to a call. */
    private var reply: (String, Map<String, String>) -> String = { _, _ -> "{}" }

    /** Answers postAction, getPublicLists and getPublicProfile at once (no coroutine needed). */
    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            val fields: Map<String, String> = when (method.name) {
                "postAction" -> {
                    @Suppress("UNCHECKED_CAST")
                    args!![0] as Map<String, String>
                }
                "getPublicLists" -> mapOf("page" to args!![0].toString())
                "getPublicProfile" -> mapOf("hash" to args!![0].toString())
                else -> throw UnsupportedOperationException(method.name)
            }
            sent += method.name to fields
            reply(method.name, fields).toResponseBody()
        }
    ) as WatchWhatWhereApi

    /** Title ids the adult filter blocks. */
    private var blocked = longArrayOf()

    private fun repository() = PublicListsRepository(
        api = api,
        adultFilter = AdultFilter(
            File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() }, seed = blocked
        )
    )

    @Test
    fun aListPageSendsViewlistAndHidesAdultTitles() = runTest {
        blocked = longArrayOf(7)
        reply = { _, _ ->
            """{"success":true,"list":{"nama":"Picks","owner":"Ann","ownerHash":"5ade1931cf","privacy":"public"},
                "items":[{"id":12,"nama":"Heat"},{"id":7,"nama":"Blocked"},{"id":30,"nama":"Ronin"}]}"""
        }
        val page = repository().viewList("b53702132c86e32c31138c8af6aa42e5").getOrThrow()
        assertEquals(listOf(12L, 30L), page.items.map { it.id })
        assertEquals(
            "postAction" to mapOf("func" to "viewlist", "do" to "get", "hash" to "b53702132c86e32c31138c8af6aa42e5"),
            sent.single()
        )
    }

    @Test
    fun aPublicUserListSendsViewuserlistWithItsType() = runTest {
        blocked = longArrayOf(30)
        reply = { _, _ -> """{"name":"Ann","items":[{"id":12},{"id":30}],"updated":null}""" }
        val repo = repository()
        assertEquals(listOf(12L), repo.viewUserList("5ade1931cf", PublicUserListType.WATCHLIST).getOrThrow().items.map { it.id })
        assertTrue(repo.viewUserList("5ade1931cf", PublicUserListType.SEENLIST).isSuccess)
        assertEquals(
            listOf(
                "postAction" to mapOf("func" to "viewuserlist", "do" to "get", "hash" to "5ade1931cf", "listtype" to "watchlist"),
                "postAction" to mapOf("func" to "viewuserlist", "do" to "get", "hash" to "5ade1931cf", "listtype" to "seenlist")
            ),
            sent
        )
    }

    @Test
    fun anEmptyReplyIsUnavailableNotASignOut() = runTest {
        reply = { _, _ -> "" }
        val repo = repository()
        assertTrue(repo.viewList("abc").exceptionOrNull() is ContentUnavailableException)
        assertTrue(repo.viewUserList("abc", PublicUserListType.WATCHLIST).exceptionOrNull() is ContentUnavailableException)
    }

    @Test
    fun aRefusalCarriesTheSitesText() = runTest {
        reply = { _, _ -> """{"success":false,"error":"This list is private"}""" }
        val error = repository().viewList("abc").exceptionOrNull()
        assertTrue(error is ServerMessageException)
        assertEquals("This list is private", error?.userMessage())
    }

    @Test
    fun aProfileIsAskedForByHash() = runTest {
        reply = { _, _ -> """{"success":true,"name":"Ann","hash":"5ade1931cf","watchlistPublic":true,"lists":[]}""" }
        val profile = repository().publicProfile("5ade1931cf").getOrThrow()
        assertEquals("Ann", profile.name)
        assertEquals("getPublicProfile" to mapOf("hash" to "5ade1931cf"), sent.single())
    }

    @Test
    fun communityListsArePagedFromOneUntilTheLastPage() = runTest {
        reply = { _, fields ->
            val page = fields.getValue("page")
            """{"success":true,"lists":[{"nama":"L$page","hash":"abc$page","item_count":1,"owner":{"name":"Sam","hash":"53dedb8f6c"}}],"page":$page,"pages":2.0}"""
        }
        val repo = repository()
        val first = repo.communityListsPage(0).toList()
        assertEquals(Resource.Loading, first.first())
        val firstPage = (first.last() as Resource.Data).value
        assertEquals(listOf("abc1"), firstPage.items.map { it.hash })
        assertEquals(false, firstPage.isLast)
        val second = (repo.communityListsPage(1).toList().last() as Resource.Data).value
        assertEquals(listOf("abc2"), second.items.map { it.hash })
        assertEquals(true, second.isLast)
        assertEquals(listOf("1", "2"), sent.map { it.second.getValue("page") })
    }

    @Test
    fun anEmptyCommunityPageIsTheEnd() = runTest {
        reply = { _, _ -> """{"success":true,"lists":[],"page":3,"pages":9}""" }
        val page = (repository().communityListsPage(2).toList().last() as Resource.Data).value
        assertTrue(page.isLast)
        assertTrue(page.items.isEmpty())
    }

    @Test
    fun aFailedCommunityPageIsAFailure() = runTest {
        reply = { _, _ -> """{"success":false,"error":"Server error"}""" }
        val result = repository().communityListsPage(0).toList().last()
        assertTrue(result is Resource.Failed)
        assertEquals("Couldn't load the lists. Please try again later.", (result as Resource.Failed).error.userMessage())
    }
}
