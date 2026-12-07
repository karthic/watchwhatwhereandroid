package com.watchwhatwhere.app.ui.screens

import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.TestContext
import com.watchwhatwhere.app.data.api.MobileConfigApi
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.cache.ResponseCache
import com.watchwhatwhere.app.data.model.AuthState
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
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.cancel
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.resetMain
import kotlinx.coroutines.test.runTest
import kotlinx.coroutines.test.setMain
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
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * Spec F4: signed out, a title page offers the action bar (Like, Dislike, Seen, Watchlist, Share
 * list), all off, each opening sign-in; the site is never asked for tags and no action is sent.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class TitleSignedOutTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** Every getdata.php POST other than the session check. */
    private val posts = mutableListOf<Map<String, String>>()

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                // Nobody is signed in on the site.
                "checkSession" -> "".toResponseBody()
                "postAction" -> {
                    @Suppress("UNCHECKED_CAST")
                    posts += args!![0] as Map<String, String>
                    """{"success":true}""".toResponseBody()
                }
                "getTitleDetail" -> Response.success(
                    """{"id":8627357,"nama":"True Justice","typa":"tvSeries","genres":["Drama"]}""".toResponseBody()
                )
                else -> throw UnsupportedOperationException(method.name)
            }
        }
    ) as WatchWhatWhereApi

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

    @Test
    fun signedOutTheButtonsAskForSignInAndNoTagsAreRequested() = runTest {
        val context = TestContext(tmp.newFolder())
        val auth = AuthRepository(api, testJson, PersistentCookieJar(context, testJson), emptySet(), backgroundScope, context)
        assertEquals(AuthState.Unauthenticated, auth.checkSession())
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
        val viewModel = TitleDetailViewModel(
            SavedStateHandle(), titles, profile, config, auth, online, HiddenReviewers(context)
        )

        // The page for title 8627357 (it loads tags for a signed-in user).
        viewModel.bind(8627357)
        val state = viewModel.tagState.value
        assertTrue(state.requiresSignIn)
        assertFalse(state.isLoading)
        assertNull(state.loadError)
        assertNull(state.vote)
        assertFalse(state.onWatchlist || state.isSeen || state.isShared)

        // Taps on the buttons open sign-in in the UI; the ViewModel sends nothing.
        viewModel.toggleVote("up")
        viewModel.toggleVote("down")
        viewModel.toggleSeen()
        viewModel.toggleWatchlist()
        viewModel.onShareClick()
        viewModel.setStarRating(4)
        viewModel.retryTags()
        viewModel.openReviewEditor()

        assertTrue(viewModel.tagState.value.requiresSignIn)
        assertNull(viewModel.editor.value)
        assertTrue(posts.none { it["func"] == "tag" || it["func"] == "review" })
        viewModel.viewModelScope.cancel()
    }
}
