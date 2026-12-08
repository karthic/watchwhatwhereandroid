package com.watchwhatwhere.app.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.TestContext
import com.watchwhatwhere.app.data.api.MobileConfigApi
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.cache.ResponseCache
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.UserInfo
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.data.repository.AdultListSource
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.MobileConfigRepository
import com.watchwhatwhere.app.data.repository.ProfileRepository
import com.watchwhatwhere.app.data.repository.SessionProbe
import com.watchwhatwhere.app.data.repository.TitleRepository
import com.watchwhatwhere.app.data.testJson
import com.watchwhatwhere.app.di.PersistentCookieJar
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.launch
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
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.Response
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

/**
 * The title page's action bar and the session (spec F4, §1.9, F1.3): while the first session
 * check runs for an account remembered on this phone, the bar waits instead of offering sign-in,
 * and loads the tags once the check says signed in; with no account remembered it is signed out
 * at once. An action whose answer comes after the app signed out leaves the signed-out bar all
 * off.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TitleSessionTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** What the session check answers (the signed-in account, or "" for nobody). */
    private var session = ACCOUNT

    /** When set, the session check waits for this reply (the first check is still out). */
    private var heldSession: CompletableDeferred<String>? = null

    /** Every func=tag request ("do" and "tag" fields, e.g. "get/", "del/list"), in order. */
    private val tagRequests = mutableListOf<String>()

    /** Replies to tag changes by "do/tag" ("" = the site's “nobody is signed in”); others succeed. */
    private val tagReplies = mutableMapOf<String, String>()

    /** Tag changes whose reply waits until the test completes it, by "do/tag". */
    private val heldTags = mutableMapOf<String, CompletableDeferred<String>>()

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                "checkSession" -> answer(args!!, heldSession) { session }
                "postAction" -> {
                    @Suppress("UNCHECKED_CAST")
                    val fields = args!![0] as Map<String, String>
                    val tag = "${fields["do"]}/${fields["tag"].orEmpty()}"
                    if (fields["func"] == "tag") tagRequests += tag
                    when {
                        fields["func"] != "tag" -> """{"success":true}""".toResponseBody()
                        tag == "get/" -> TAGS.toResponseBody()
                        else -> answer(args, heldTags.remove(tag)) { tagReplies[tag] ?: """{"success":true}""" }
                    }
                }
                "getTitleDetail" -> Response.success(TITLE_JSON.toResponseBody())
                else -> throw UnsupportedOperationException(method.name)
            }
        }
    ) as WatchWhatWhereApi

    /** The reply now, or (with [held]) once the test completes it: a suspend call that waits. */
    private fun answer(args: Array<Any?>, held: CompletableDeferred<String>?, now: () -> String): Any? {
        if (held == null) return now().toResponseBody()
        @Suppress("UNCHECKED_CAST")
        val continuation = args.last() as Continuation<Any?>
        val waiting: suspend () -> Any? = { held.await().toResponseBody() }
        return waiting.startCoroutineUninterceptedOrReturn(continuation)
    }

    private val configApi = Proxy.newProxyInstance(
        MobileConfigApi::class.java.classLoader,
        arrayOf(MobileConfigApi::class.java),
        InvocationHandler { _, method, _ -> throw UnsupportedOperationException(method.name) }
    ) as MobileConfigApi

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

    private fun TestScope.authOn(context: TestContext) =
        AuthRepository(api, testJson, PersistentCookieJar(context, testJson), emptySet(), backgroundScope, context)

    /** The app started again on a phone where Ann was signed in at the last run. */
    private suspend fun TestScope.restartedWithAnnRemembered(context: TestContext): AuthRepository {
        assertTrue(authOn(context).checkSession() is AuthState.Authenticated)
        return authOn(context).also { assertTrue(it.hasRememberedUser()) }
    }

    private fun TestScope.titlePage(context: TestContext, auth: AuthRepository): TitleDetailViewModel {
        val adultFilter = AdultFilter(File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() })
        val config = MobileConfigRepository(configApi, testJson, context)
        val titles = TitleRepository(
            api = api,
            cache = ResponseCache(tmp.newFolder()),
            json = testJson,
            adultFilter = adultFilter,
            configRepository = config,
            sessionProbe = auth,
            appScope = backgroundScope
        )
        val profile = ProfileRepository(api, testJson, adultFilter, dagger.Lazy<SessionProbe> { auth }, context)
        return TitleDetailViewModel(SavedStateHandle(), titles, profile, config, auth, online, HiddenReviewers(context))
            .also { it.bind(TITLE_ID) }
    }

    /** The first session check, started as at app start; it answers when [reply] completes. */
    private fun TestScope.firstCheck(auth: AuthRepository, reply: CompletableDeferred<String>) {
        heldSession = reply
        backgroundScope.launch { auth.checkSession() }
        runCurrent()
    }

    @Test
    fun aRememberedAccountWaitsForTheSessionCheckThenLoadsItsTags() = runTest {
        val context = TestContext(tmp.newFolder())
        val auth = restartedWithAnnRemembered(context)
        val reply = CompletableDeferred<String>()
        firstCheck(auth, reply)
        assertEquals(AuthState.Unknown, auth.authState.value)

        val viewModel = titlePage(context, auth)
        assertEquals(TitleAccess.CHECKING, viewModel.access.value)
        // The bar's progress: no sign-in buttons, nothing to tap, no tags asked for yet.
        val waiting = viewModel.tagState.value
        assertFalse(waiting.requiresSignIn)
        assertTrue(waiting.isLoading)
        assertFalse(waiting.canRun(TagAction.VOTE))
        viewModel.toggleVote("up")
        viewModel.toggleWatchlist()
        assertEquals(emptyList<String>(), tagRequests)

        // The check answers: Ann is signed in, and her tags load once.
        reply.complete(ACCOUNT)
        runCurrent()
        assertEquals(TitleAccess.SIGNED_IN, viewModel.access.value)
        val tags = viewModel.tagState.value
        assertFalse(tags.requiresSignIn)
        assertFalse(tags.isLoading)
        assertEquals("up", tags.vote)
        assertTrue(tags.onWatchlist)
        assertEquals(listOf("get/"), tagRequests)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aRememberedAccountWhoseSessionEndedGetsTheSignInButtons() = runTest {
        val context = TestContext(tmp.newFolder())
        val auth = restartedWithAnnRemembered(context)
        val reply = CompletableDeferred<String>()
        firstCheck(auth, reply)
        val viewModel = titlePage(context, auth)
        assertTrue(viewModel.tagState.value.isLoading)

        // The site says nobody is signed in (the session expired meanwhile).
        reply.complete("")
        runCurrent()
        assertEquals(AuthState.Unauthenticated, auth.authState.value)
        assertEquals(TitleAccess.SIGNED_OUT, viewModel.access.value)
        assertEquals(TagState.SignedOut, viewModel.tagState.value)
        assertEquals(emptyList<String>(), tagRequests)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun withNoAccountRememberedThePageIsSignedOutAtOnce() = runTest {
        val context = TestContext(tmp.newFolder())
        val auth = authOn(context)
        assertFalse(auth.hasRememberedUser())
        val reply = CompletableDeferred<String>()
        firstCheck(auth, reply)

        val viewModel = titlePage(context, auth)
        // A guest doesn't wait for the check: the sign-in buttons show at once.
        assertEquals(TitleAccess.SIGNED_OUT, viewModel.access.value)
        assertEquals(TagState.SignedOut, viewModel.tagState.value)

        reply.complete("")
        runCurrent()
        assertEquals(AuthState.Unauthenticated, auth.authState.value)
        assertEquals(TagState.SignedOut, viewModel.tagState.value)
        assertEquals(emptyList<String>(), tagRequests)
        viewModel.viewModelScope.cancel()
    }

    /** Ann signed in, on the title page with her tags (liked, on her watchlist, seen) loaded. */
    private suspend fun TestScope.annOnTheTitlePage(): Pair<TitleDetailViewModel, List<String>> {
        val context = TestContext(tmp.newFolder())
        val auth = authOn(context)
        assertTrue(auth.checkSession() is AuthState.Authenticated)
        val viewModel = titlePage(context, auth)
        val messages = mutableListOf<String>()
        backgroundScope.launch(UnconfinedTestDispatcher(testScheduler)) { viewModel.messages.collect { messages += it.text } }
        val tags = viewModel.tagState.value
        assertEquals("up", tags.vote)
        assertTrue(tags.onWatchlist && tags.isSeen)
        return viewModel to messages
    }

    @Test
    fun anActionThatSignsTheAppOutLeavesTheSignedOutBarAllOff() = runTest {
        val (viewModel, messages) = annOnTheTitlePage()
        // Her session has ended on the site (expired, or signed out on the web).
        session = ""
        tagReplies["del/vote"] = ""

        // Un-like: the site answers "nobody is signed in", and the session check confirms it.
        viewModel.toggleVote("up")
        runCurrent()

        assertEquals(TitleAccess.SIGNED_OUT, viewModel.access.value)
        // Not the old vote put back: signed out, every button is off (spec F4).
        assertEquals(TagState.SignedOut, viewModel.tagState.value)
        assertEquals(listOf("Couldn't save your vote. You're signed out. Please sign in again."), messages)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun anActionAnsweredAfterAnotherOneSignedTheAppOutChangesNothing() = runTest {
        val (viewModel, messages) = annOnTheTitlePage()
        session = ""
        // Seen (remove) is still on its way when Watchlist (remove) signs the app out.
        val seenReply = CompletableDeferred<String>()
        heldTags["del/seen"] = seenReply
        tagReplies["del/list"] = ""
        viewModel.toggleSeen()
        viewModel.toggleWatchlist()
        runCurrent()
        assertEquals(TagState.SignedOut, viewModel.tagState.value)

        seenReply.complete("")
        runCurrent()
        assertEquals(TagState.SignedOut, viewModel.tagState.value)
        assertTrue(viewModel.tagState.value.busy.isEmpty())
        assertEquals(
            listOf(
                "Couldn't remove it from your watchlist. You're signed out. Please sign in again.",
                "Couldn't remove it from your seen list. You're signed out. Please sign in again."
            ),
            messages
        )
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aRefusedActionStillPutsBackWhatWasThere() = runTest {
        val (viewModel, messages) = annOnTheTitlePage()
        tagReplies["del/list"] = """{"success":false,"error":"Too many changes"}"""

        viewModel.toggleWatchlist()
        runCurrent()
        assertTrue(viewModel.tagState.value.onWatchlist)
        assertTrue(viewModel.tagState.value.busy.isEmpty())
        assertEquals(listOf("Couldn't remove it from your watchlist. Too many changes"), messages)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun theAccessFollowsTheSessionState() {
        assertEquals(TitleAccess.SIGNED_IN, TitleAccess.of(AuthState.Authenticated(ANN), rememberedUser = true))
        assertEquals(TitleAccess.SIGNED_IN, TitleAccess.of(AuthState.Authenticated(ANN, offline = true), rememberedUser = false))
        assertEquals(TitleAccess.CHECKING, TitleAccess.of(AuthState.Unknown, rememberedUser = true))
        assertEquals(TitleAccess.SIGNED_OUT, TitleAccess.of(AuthState.Unknown, rememberedUser = false))
        assertEquals(TitleAccess.SIGNED_OUT, TitleAccess.of(AuthState.Unauthenticated, rememberedUser = true))
    }

    private companion object {
        const val TITLE_ID = 8627357L
        const val TITLE_JSON = """{"id":8627357,"nama":"True Justice","typa":"tvSeries","genres":["Drama"]}"""
        const val ACCOUNT = """{"myinfo":{"id":"42","name":"Ann","email":"ann@example.com","provider":"google"},"servertime":1765000000}"""
        const val TAGS = """{"vote":"up","list":"1765000000","seen":"1765000000"}"""
        val ANN = UserInfo(name = "Ann", id = "42")
    }
}
