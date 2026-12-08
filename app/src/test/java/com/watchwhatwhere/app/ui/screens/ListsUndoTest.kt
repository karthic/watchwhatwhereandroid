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
import okhttp3.MediaType
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import okio.BufferedSource
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * Spec F10.2: Undo of a removal. The title is back at once; additem and then the order from
 * before go to the site. Undo failure → “Couldn't put it back. <message>” and the list reloads;
 * a reload that fails too (the phone went offline) must not replace that message, and a title
 * the site never got back must not stay in the grid.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListsUndoTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** The dowhat of every getdata.php POST, in order. */
    private val sent = mutableListOf<String>()

    /** The actions (by dowhat) whose replies never arrive: the phone is offline for them. */
    private val offline = mutableSetOf<String>()

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            if (method.name != "postAction") throw UnsupportedOperationException(method.name)
            @Suppress("UNCHECKED_CAST")
            val dowhat = (args!![0] as Map<String, String>)["dowhat"].orEmpty()
            sent += dowhat
            when {
                dowhat in offline -> NoConnectionBody()
                dowhat == "getitems" -> ITEMS.toResponseBody()
                else -> """{"success":true}""".toResponseBody()
            }
        }
    ) as WatchWhatWhereApi

    /** A reply whose body can't be read, as when the connection drops. */
    private class NoConnectionBody : ResponseBody() {
        override fun contentType(): MediaType? = null
        override fun contentLength(): Long = -1
        override fun source(): BufferedSource = throw IOException("connection lost")
    }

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
        return viewModel
    }

    private fun ids(viewModel: ListsViewModel) = viewModel.selectedListItems.value.items.map { it.id }

    /** Removes “Two” and returns its “Removed …” message, marked shown as the Snackbar does. */
    private fun TestScope.removeTwo(viewModel: ListsViewModel): ListsMessage {
        viewModel.removeFromList(UserListItem(id = TWO, nama = "Two"))
        runCurrent()
        assertFalse(TWO in ids(viewModel))
        val removed = viewModel.message.value
        assertNotNull(removed)
        assertEquals("Removed “Two” from “Mine”.", removed!!.text)
        assertEquals("Undo", removed.actionLabel)
        viewModel.messageShown(removed)
        sent.clear()
        return removed
    }

    @Test
    fun undoPutsTheTitleBackInItsPlace() = runTest {
        val viewModel = openList()
        val removed = removeTwo(viewModel)
        assertEquals(listOf(ONE, THREE), ids(viewModel))

        removed.onAction!!.invoke()
        runCurrent()
        assertEquals(listOf(ONE, TWO, THREE), ids(viewModel))
        assertEquals(listOf("additem", "reorderlist"), sent)
        assertNull(viewModel.message.value)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun undoOfflineTakesTheTitleOutAgainAndSaysItCouldntPutItBack() = runTest {
        val viewModel = openList()
        val removed = removeTwo(viewModel)

        // The phone goes offline while the Snackbar is up, and the user taps Undo.
        offline += listOf("additem", "getitems")
        removed.onAction!!.invoke()
        runCurrent()

        // additem never reached the site: no reorder, and the title is not shown again.
        assertEquals(listOf("additem", "getitems"), sent)
        assertEquals(listOf(ONE, THREE), ids(viewModel))
        // The failed reload keeps the list as shown and doesn't replace the message.
        assertEquals("Couldn't put it back. No connection. Check your network and try again.", viewModel.message.value?.text)
        assertFalse(viewModel.selectedListItems.value.isRefreshing)
        assertNull(viewModel.selectedListItems.value.error)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun undoOfTheOnlyTitleOfflineLeavesTheListEmptyNotAnError() = runTest {
        val viewModel = openList()
        // Two of the three titles are gone already.
        viewModel.removeFromList(UserListItem(id = ONE, nama = "One"))
        viewModel.removeFromList(UserListItem(id = THREE, nama = "Three"))
        runCurrent()
        val removed = removeTwo(viewModel)
        assertEquals(emptyList<Long>(), ids(viewModel))

        offline += listOf("additem", "getitems")
        removed.onAction!!.invoke()
        runCurrent()
        assertEquals(emptyList<Long>(), ids(viewModel))
        assertTrue(viewModel.selectedListItems.value.isEmpty)
        assertEquals("Couldn't put it back. No connection. Check your network and try again.", viewModel.message.value?.text)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun undoWhoseReorderFailsKeepsTheTitleAndSaysItCouldntPutItBack() = runTest {
        val viewModel = openList()
        val removed = removeTwo(viewModel)

        // additem gets through, then the connection drops.
        offline += listOf("reorderlist", "getitems")
        removed.onAction!!.invoke()
        runCurrent()

        assertEquals(listOf("additem", "reorderlist", "getitems"), sent)
        // The site has the title again: it stays.
        assertEquals(listOf(ONE, TWO, THREE), ids(viewModel))
        assertEquals("Couldn't put it back. No connection. Check your network and try again.", viewModel.message.value?.text)
        assertFalse(viewModel.selectedListItems.value.isRefreshing)
        viewModel.viewModelScope.cancel()
    }

    private companion object {
        const val ONE = 101L
        const val TWO = 202L
        const val THREE = 303L
        val LIST = UserList(id = "5", nama = "Mine")
        const val ITEMS = """{"items":[{"id":101,"nama":"One"},{"id":202,"nama":"Two"},{"id":303,"nama":"Three"}]}"""
    }
}
