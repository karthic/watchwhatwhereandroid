package com.watchwhatwhere.app.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.TestContext
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.UserList
import com.watchwhatwhere.app.data.model.UserListItem
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.data.repository.AdultListSource
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.SessionProbe
import com.watchwhatwhere.app.data.testJson
import com.watchwhatwhere.app.di.PersistentCookieJar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

/**
 * Spec F10.2: a removed title never comes back from a reload of the list that the site answered
 * before the removal (pull to refresh, or a change made on another screen), and an Undo isn't
 * undone by one either. A reload on its way is dropped and asked again once the site has the
 * change; one asked for while the change is on its way waits for it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListsReloadRaceTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** The list on the site: its title ids in order. */
    private val onSite = mutableListOf(ONE, TWO, THREE)

    /** The dowhat of every getdata.php POST, in order. */
    private val sent = mutableListOf<String>()

    /** Replies (by dowhat) that wait until the test completes them; taken by the next such request. */
    private val held = mutableMapOf<String, CompletableDeferred<Unit>>()

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            if (method.name != "postAction") throw UnsupportedOperationException(method.name)
            @Suppress("UNCHECKED_CAST")
            val fields = args!![0] as Map<String, String>
            val dowhat = fields["dowhat"].orEmpty()
            // The share-list lookup at start (it may come from another thread): not counted.
            if (dowhat == "getprofile") return@InvocationHandler SUCCESS.toResponseBody()
            sent += dowhat
            // getitems answers with the list as the site has it when asked; a change is made on
            // the site when its reply is sent.
            val listed = itemsJson()
            val reply: () -> String = {
                when (dowhat) {
                    "getitems" -> listed
                    "delitem" -> onSite.remove(fields.getValue("titleid").toLong()).let { SUCCESS }
                    "additem" -> onSite.add(fields.getValue("titleid").toLong()).let { SUCCESS }
                    "reorderlist" -> {
                        val order = Regex("\\d+").findAll(fields.getValue("order")).map { it.value.toLong() }.toList()
                        onSite.sortBy { order.indexOf(it) }
                        SUCCESS
                    }
                    else -> SUCCESS
                }
            }
            val wait = held.remove(dowhat)
            if (wait == null) {
                reply().toResponseBody()
            } else {
                @Suppress("UNCHECKED_CAST")
                val continuation = args.last() as Continuation<Any?>
                val waiting: suspend () -> Any? = {
                    wait.await()
                    reply().toResponseBody()
                }
                waiting.startCoroutineUninterceptedOrReturn(continuation)
            }
        }
    ) as WatchWhatWhereApi

    private fun itemsJson(): String =
        onSite.joinToString(prefix = """{"items":[""", postfix = "]}") { """{"id":$it,"nama":"${NAMES.getValue(it)}"}""" }

    private val online = object : NetworkStatus {
        override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)
    }

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** The Lists tab with [LIST] open and its three titles loaded. */
    private fun TestScope.openList(): ListsViewModel {
        val context = TestContext(tmp.newFolder())
        val auth = AuthRepository(api, testJson, PersistentCookieJar(context, testJson), emptySet(), backgroundScope, context)
        val adultFilter = AdultFilter(
            File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() },
            io = UnconfinedTestDispatcher(testScheduler), seed = longArrayOf()
        )
        val profile = ProfileRepository(api, testJson, adultFilter, dagger.Lazy<SessionProbe> { auth }, context)
        val viewModel = ListsViewModel(SavedStateHandle(), profile, auth, online)
        viewModel.openList(LIST)
        runCurrent()
        assertEquals(listOf(ONE, TWO, THREE), ids(viewModel))
        sent.clear()
        return viewModel
    }

    private fun ids(viewModel: ListsViewModel) = viewModel.selectedListItems.value.items.map { it.id }

    private fun hold(dowhat: String) = CompletableDeferred<Unit>().also { held[dowhat] = it }

    @Test
    fun aRefreshOnItsWayCantBringARemovedTitleBack() = runTest {
        val viewModel = openList()
        // Pull to refresh: the site answers with One, Two, Three, but the reply is slow.
        val staleRefresh = hold("getitems")
        viewModel.loadListItems(LIST.id, refresh = true)
        assertTrue(viewModel.selectedListItems.value.isRefreshing)

        // Meanwhile Two is removed; the refresh is asked again once the site has the removal.
        viewModel.removeFromList(UserListItem(id = TWO, nama = "Two"))
        runCurrent()
        assertEquals(listOf("getitems", "delitem", "getitems"), sent)
        assertEquals(listOf(ONE, THREE), ids(viewModel))
        assertFalse(viewModel.selectedListItems.value.isRefreshing)
        assertEquals("Removed “Two” from “Mine”.", viewModel.message.value?.text)

        // The old reply finally arrives: it is about a request that was dropped.
        staleRefresh.complete(Unit)
        runCurrent()
        assertEquals(listOf(ONE, THREE), ids(viewModel))
        assertFalse(viewModel.selectedListItems.value.isRefreshing)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aRefreshAskedForWhileARemovalIsOnItsWayWaitsForIt() = runTest {
        val viewModel = openList()
        val removal = hold("delitem")
        viewModel.removeFromList(UserListItem(id = TWO, nama = "Two"))
        runCurrent()

        // Pull to refresh while the site hasn't answered the removal: nothing is asked yet.
        viewModel.loadListItems(LIST.id, refresh = true)
        runCurrent()
        assertEquals(listOf("delitem"), sent)
        assertTrue(viewModel.selectedListItems.value.isRefreshing)
        assertEquals(listOf(ONE, THREE), ids(viewModel))

        removal.complete(Unit)
        runCurrent()
        assertEquals(listOf("delitem", "getitems"), sent)
        assertEquals(listOf(ONE, THREE), ids(viewModel))
        assertFalse(viewModel.selectedListItems.value.isRefreshing)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aRefreshOnItsWayCantUndoAnUndo() = runTest {
        val viewModel = openList()
        viewModel.removeFromList(UserListItem(id = TWO, nama = "Two"))
        runCurrent()
        val removed = viewModel.message.value
        assertNotNull(removed)
        viewModel.messageShown(removed!!)
        sent.clear()

        // A refresh asked before Undo: the site answers with One, Three.
        val staleRefresh = hold("getitems")
        viewModel.loadListItems(LIST.id, refresh = true)
        removed.onAction!!.invoke()
        runCurrent()
        assertEquals(listOf("getitems", "additem", "reorderlist", "getitems"), sent)
        assertEquals(listOf(ONE, TWO, THREE), ids(viewModel))

        staleRefresh.complete(Unit)
        runCurrent()
        assertEquals(listOf(ONE, TWO, THREE), ids(viewModel))
        assertFalse(viewModel.selectedListItems.value.isRefreshing)
        viewModel.viewModelScope.cancel()
    }

    private companion object {
        const val ONE = 101L
        const val TWO = 202L
        const val THREE = 303L
        val NAMES = mapOf(ONE to "One", TWO to "Two", THREE to "Three")
        val LIST = UserList(id = "5", nama = "Mine")
        const val SUCCESS = """{"success":true}"""
    }
}
