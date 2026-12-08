package com.watchwhatwhere.app.ui.screens

import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.TestContext
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.data.repository.AdultListSource
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.ProfilePhotoReader
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.SessionProbe
import com.watchwhatwhere.app.data.testJson
import com.watchwhatwhere.app.di.PersistentCookieJar
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.toList
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.io.File
import java.io.IOException
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

/**
 * Spec F12.5: “Skip for now”, a swipe down and Back close the welcome step at any time, also
 * while “Get started” saves. The save then goes on: saved → the session is checked again; not
 * saved → the app-wide Snackbar. A sign-out before it ends drops its result.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class WelcomeSaveTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** The updateprofile reply, sent when the test completes it. */
    private val reply = CompletableDeferred<ResponseBody>()
    /** The app stopped waiting for [reply] (its request was cancelled). */
    private var replyCancelled = false
    /** Every getdata.php POST other than the session check and sign-out. */
    private val posts = mutableListOf<Map<String, String>>()
    private var sessionChecks = 0

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                // A new account: the site says so in the first reply only.
                "checkSession" -> {
                    sessionChecks++
                    (if (sessionChecks == 1) NEW_ACCOUNT else ACCOUNT).toResponseBody()
                }
                "postAction" -> {
                    @Suppress("UNCHECKED_CAST")
                    posts += args!![0] as Map<String, String>
                    // A suspend function: answer when the test completes [reply].
                    @Suppress("UNCHECKED_CAST")
                    val continuation = args.last() as Continuation<Any?>
                    val waiting: suspend () -> Any? = {
                        try {
                            reply.await()
                        } catch (e: CancellationException) {
                            replyCancelled = true
                            throw e
                        }
                    }
                    waiting.startCoroutineUninterceptedOrReturn(continuation)
                }
                "logout" -> Response.success("".toResponseBody())
                else -> throw UnsupportedOperationException(method.name)
            }
        }
    ) as WatchWhatWhereApi

    private val online = object : NetworkStatus {
        override val isOnline: StateFlow<Boolean> = MutableStateFlow(true)
    }

    // The session check after a save runs in the app's scope (backgroundScope here), which
    // runCurrent() runs and advanceUntilIdle() doesn't.

    @Before
    fun setUp() {
        Dispatchers.setMain(UnconfinedTestDispatcher())
    }

    @After
    fun tearDown() {
        Dispatchers.resetMain()
    }

    /** The signed-in new account, its welcome step showing, and the Snackbar texts it sends. */
    private data class Setup(val auth: AuthRepository, val viewModel: WelcomeViewModel, val messages: List<String>)

    private suspend fun TestScope.signedInNewAccount(): Setup {
        val context = TestContext(tmp.newFolder())
        val auth = AuthRepository(api, testJson, PersistentCookieJar(context, testJson), emptySet(), backgroundScope, context)
        assertTrue(auth.checkSession() is AuthState.Authenticated)
        assertEquals("id:42", auth.pendingWelcome.value)
        val adultFilter = AdultFilter(File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() })
        val profile = ProfileRepository(api, testJson, adultFilter, dagger.Lazy<SessionProbe> { auth }, context)
        val viewModel = WelcomeViewModel(auth, profile, ProfilePhotoReader(context), online)
        val messages = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.messages.toList(messages) }
        runCurrent()
        assertEquals("id:42", viewModel.state.value.account)
        assertEquals("Ann", viewModel.state.value.name)
        return Setup(auth, viewModel, messages)
    }

    @Test
    fun skipWhileSavingClosesAtOnceAndTheSaveStillChecksTheSession() = runTest {
        val (auth, viewModel, messages) = signedInNewAccount()
        viewModel.setName("Ann B")
        viewModel.getStarted()
        assertTrue(viewModel.state.value.saving)
        assertEquals(1, posts.size)
        assertEquals("updateprofile", posts[0]["dowhat"])
        assertEquals("Ann B", posts[0]["profilename"])

        // Skip for now (also what a swipe down and Back call) works while it saves.
        viewModel.skip()
        assertNull(viewModel.state.value.account)
        assertNull(auth.pendingWelcome.value)
        assertFalse(replyCancelled)

        reply.complete(SAVED.toResponseBody())
        runCurrent()
        // Saved: the session is checked again; nothing else is sent and the step doesn't come back.
        assertEquals(2, sessionChecks)
        assertEquals(1, posts.size)
        assertTrue(messages.isEmpty())
        assertNull(viewModel.state.value.account)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aSaveThatFailsAfterTheSheetClosedStillShowsTheSnackbar() = runTest {
        val (_, viewModel, messages) = signedInNewAccount()
        viewModel.getStarted()
        viewModel.skip()
        assertNull(viewModel.state.value.account)

        reply.completeExceptionally(IOException("offline"))
        runCurrent()
        assertEquals(listOf(WelcomeViewModel.SAVE_FAILED), messages)
        assertEquals(1, sessionChecks)
        assertNull(viewModel.state.value.account)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aSignOutDuringTheSaveDropsItsResult() = runTest {
        val (auth, viewModel, messages) = signedInNewAccount()
        viewModel.getStarted()
        viewModel.skip()

        auth.logout()
        runCurrent()
        assertTrue(replyCancelled)

        reply.completeExceptionally(IOException("offline"))
        runCurrent()
        assertTrue(messages.isEmpty())
        assertEquals(1, sessionChecks)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun getStartedClosesTheSheetWhenTheSaveEnds() = runTest {
        val (auth, viewModel, messages) = signedInNewAccount()
        viewModel.setEmailOptIn(false)
        viewModel.getStarted()
        // Still open while it saves, showing “Saving…”.
        assertEquals("id:42", viewModel.state.value.account)
        assertTrue(viewModel.state.value.saving)
        assertEquals("0", posts[0]["emailoptin"])

        reply.complete(SAVED.toResponseBody())
        runCurrent()
        assertNull(viewModel.state.value.account)
        assertNull(auth.pendingWelcome.value)
        assertEquals(2, sessionChecks)
        assertTrue(messages.isEmpty())
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun skipWithoutSavingSendsNothing() = runTest {
        val (auth, viewModel, messages) = signedInNewAccount()
        viewModel.skip()
        runCurrent()
        assertNull(viewModel.state.value.account)
        assertNull(auth.pendingWelcome.value)
        assertTrue(posts.isEmpty())
        assertEquals(1, sessionChecks)
        assertTrue(messages.isEmpty())
        viewModel.viewModelScope.cancel()
    }

    private companion object {
        const val NEW_ACCOUNT =
            """{"myinfo":{"id":"42","name":"Ann","email":"ann@example.com","provider":"google","is_new":true},"servertime":1765000000}"""
        const val ACCOUNT =
            """{"myinfo":{"id":"42","name":"Ann B","email":"ann@example.com","provider":"google"},"servertime":1765000100}"""
        const val SAVED = """{"success":true,"profile":{"profilename":"Ann B","emailoptin":"1"}}"""
    }
}
