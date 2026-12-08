package com.watchwhatwhere.app.ui.screens

import androidx.lifecycle.SavedStateHandle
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
 * Spec F12.2: Back on Edit profile. Unchanged: it leaves. Changed: “Discard changes?” first.
 * While a Save runs: nothing until the site answers (leaving would cancel the request half sent
 * and lose “Saved.” and the session check); then it leaves, or asks again if the Save failed.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditProfileBackTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** The updateprofile reply, sent when the test completes it. */
    private val saveReply = CompletableDeferred<String>()
    private var sessionChecks = 0

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                "checkSession" -> {
                    sessionChecks++
                    ACCOUNT.toResponseBody()
                }
                "postAction" -> {
                    @Suppress("UNCHECKED_CAST")
                    val fields = args!![0] as Map<String, String>
                    when (fields["dowhat"]) {
                        "getprofile" -> PROFILE.toResponseBody()
                        "updateprofile" -> {
                            // A suspend function: answer when the test completes [saveReply].
                            @Suppress("UNCHECKED_CAST")
                            val continuation = args.last() as Continuation<Any?>
                            val waiting: suspend () -> Any? = { saveReply.await().toResponseBody() }
                            waiting.startCoroutineUninterceptedOrReturn(continuation)
                        }
                        else -> throw UnsupportedOperationException(fields["dowhat"])
                    }
                }
                else -> throw UnsupportedOperationException(method.name)
            }
        }
    ) as WatchWhatWhereApi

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

    /** Ann signed in, on Edit profile with her profile loaded and her name changed to “Sam”. */
    private suspend fun TestScope.editingTheName(): EditProfileViewModel {
        val context = TestContext(tmp.newFolder())
        val auth = AuthRepository(api, testJson, PersistentCookieJar(context, testJson), emptySet(), backgroundScope, context)
        assertTrue(auth.checkSession() is AuthState.Authenticated)
        val adultFilter = AdultFilter(File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() })
        val profile = ProfileRepository(api, testJson, adultFilter, dagger.Lazy<SessionProbe> { auth }, context)
        val viewModel = EditProfileViewModel(SavedStateHandle(), profile, auth, ProfilePhotoReader(context), online)
        runCurrent()
        assertTrue(viewModel.state.value.ready)
        assertEquals(EditProfileBack.LEAVE, viewModel.state.value.back)

        viewModel.setName("Sam")
        assertEquals(EditProfileBack.CONFIRM, viewModel.state.value.back)
        return viewModel
    }

    @Test
    fun backWaitsForTheSaveThenLeaves() = runTest {
        val viewModel = editingTheName()
        val checksBefore = sessionChecks

        viewModel.save()
        runCurrent()
        // The site hasn't answered: Back does nothing (no “Discard changes?” over a Save).
        assertTrue(viewModel.state.value.saving)
        assertEquals(EditProfileBack.WAIT, viewModel.state.value.back)

        saveReply.complete(SAVED)
        runCurrent()
        val state = viewModel.state.value
        assertFalse(state.saving)
        assertEquals("Sam", state.form?.name)
        assertEquals(EditProfileBack.LEAVE, state.back)
        assertEquals("Saved.", viewModel.message.value?.text)
        // The save's own session check ran (the Account header shows the new name).
        assertEquals(checksBefore + 1, sessionChecks)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aRefusedSaveKeepsTheEditsAndBackAsksAgain() = runTest {
        val viewModel = editingTheName()

        viewModel.save()
        runCurrent()
        assertEquals(EditProfileBack.WAIT, viewModel.state.value.back)

        saveReply.complete("""{"success":false,"errors":["Name is too long"]}""")
        runCurrent()
        assertEquals("Sam", viewModel.state.value.form?.name)
        assertEquals(EditProfileBack.CONFIRM, viewModel.state.value.back)
        assertEquals("Name is too long", viewModel.message.value?.text)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun backDependsOnlyOnTheState() {
        val idle = EditProfileUiState(loading = false)
        assertEquals(EditProfileBack.LEAVE, idle.back)
        assertEquals(EditProfileBack.WAIT, idle.copy(saving = true).back)
    }

    private companion object {
        const val ACCOUNT = """{"myinfo":{"id":"42","name":"Ann","email":"ann@example.com","provider":"google"},"servertime":1765000000}"""
        const val PROFILE = """{"success":true,"profile":{"email":"ann@example.com","userid":42,"name":"Ann","profilename":"Ann",
            "watchprivacy":"1","seenprivacy":"1","emailoptin":"1","provider":"google"}}"""
        const val SAVED = """{"success":true,"profile":{"email":"ann@example.com","userid":42,"name":"Ann","profilename":"Sam",
            "watchprivacy":"1","seenprivacy":"1","emailoptin":"1","provider":"google"}}"""
    }
}
