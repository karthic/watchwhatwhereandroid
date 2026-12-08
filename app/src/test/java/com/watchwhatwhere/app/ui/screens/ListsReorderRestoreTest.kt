package com.watchwhatwhere.app.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.TestContext
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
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
 * Spec F10.7 with §1.7 and §1.4: a Reorder brought back after the system closed the app keeps
 * the order being edited while the list's titles load again. If they fail, the screen shows the
 * error with Try Again (not an empty Reorder), Done can't drop the order, and once the titles are
 * back the edited order shows again.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class ListsReorderRestoreTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** The dowhat of every getdata.php POST, in order. */
    private val sent = mutableListOf<String>()

    /** The actions (by dowhat) whose replies never arrive: the connection drops for them. */
    private val offline = mutableSetOf<String>()

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            if (method.name != "postAction") throw UnsupportedOperationException(method.name)
            @Suppress("UNCHECKED_CAST")
            val dowhat = (args!![0] as Map<String, String>)["dowhat"].orEmpty()
            // The share-list lookup at start (it may come from another thread): not counted.
            if (dowhat == "getprofile") return@InvocationHandler """{"success":true}""".toResponseBody()
            sent += dowhat
            when {
                dowhat in offline -> NoConnectionBody()
                dowhat == "getlists" -> LISTS.toResponseBody()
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

    /** The Lists tab as the system brings it back from [handle]; the screen loads its sub-tab. */
    private fun TestScope.restored(handle: SavedStateHandle): ListsViewModel {
        val context = TestContext(tmp.newFolder())
        val auth = AuthRepository(api, testJson, PersistentCookieJar(context, testJson), emptySet(), backgroundScope, context)
        val adultFilter = AdultFilter(
            File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() },
            io = UnconfinedTestDispatcher(testScheduler), seed = longArrayOf()
        )
        val profile = ProfileRepository(api, testJson, adultFilter, dagger.Lazy<SessionProbe> { auth }, context)
        val viewModel = ListsViewModel(handle, profile, auth, online)
        viewModel.ensureLoaded(viewModel.selectedTab)
        runCurrent()
        assertEquals(LIST_ID, viewModel.selectedList.value?.id)
        return viewModel
    }

    /** The Lists sub-tab, the list “Mine” open, and Reorder with the order being edited. */
    private fun savedState() = SavedStateHandle(
        mapOf(
            "lists_tab" to 4,
            "lists_open" to LIST_ID,
            "lists_reorder" to LIST_ID,
            "lists_reorder_ids" to EDITED.toLongArray()
        )
    )

    @Test
    fun titlesThatFailToLoadShowTheErrorAndKeepTheOrder() = runTest {
        offline += "getitems"
        val handle = savedState()
        val viewModel = restored(handle)
        assertEquals(ReorderState(LIST_ID, EDITED), viewModel.reorder.value)

        // The error with Try Again, not an empty Reorder that looks unchanged.
        val items = viewModel.selectedListItems.value
        assertNotNull(items.error)
        assertFalse(items.loaded)
        val reorder = viewModel.reorder.value!!
        assertTrue(viewModel.reorderChanged(reorder, items))

        // Done can't drop the order (or send anything) before the titles are back.
        viewModel.saveReorder()
        assertEquals(ReorderState(LIST_ID, EDITED), viewModel.reorder.value)
        assertTrue(handle.contains("lists_reorder"))
        assertTrue(handle.contains("lists_reorder_ids"))
        assertFalse("reorderlist" in sent)

        // Try Again: the titles come back in the order being edited.
        offline.clear()
        viewModel.loadListItems(LIST_ID)
        runCurrent()
        val loaded = viewModel.selectedListItems.value
        assertTrue(loaded.loaded)
        assertEquals(EDITED, viewModel.reorderRows(viewModel.reorder.value!!, loaded.items).map { it.id })
        assertTrue(viewModel.reorderChanged(viewModel.reorder.value!!, loaded))

        // Done now saves that order.
        viewModel.saveReorder()
        runCurrent()
        assertEquals("reorderlist", sent.last())
        assertNull(viewModel.reorder.value)
        assertEquals(EDITED, viewModel.selectedListItems.value.items.map { it.id })
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun anUnchangedOrderIsKnownOnlyOnceTheTitlesAreLoaded() = runTest {
        val viewModel = restored(SavedStateHandle(mapOf("lists_tab" to 4, "lists_open" to LIST_ID)))
        viewModel.startReorder()
        val reorder = viewModel.reorder.value!!
        // Loaded and not moved: ✕ and Back just leave.
        assertFalse(viewModel.reorderChanged(reorder, viewModel.selectedListItems.value))
        // Not loaded (yet): they ask first.
        assertTrue(viewModel.reorderChanged(reorder, PageState(isLoading = true)))
        assertTrue(viewModel.reorderChanged(reorder, PageState(error = IOException("connection lost"))))
        viewModel.viewModelScope.cancel()
    }

    private companion object {
        const val ONE = 101L
        const val TWO = 202L
        const val THREE = 303L
        const val LIST_ID = "5"
        val EDITED = listOf(THREE, ONE, TWO)
        const val LISTS = """{"lists":[{"id":"5","nama":"Mine","privacy":"private"}]}"""
        const val ITEMS = """{"items":[{"id":101,"nama":"One"},{"id":202,"nama":"Two"},{"id":303,"nama":"Three"}]}"""
    }
}
