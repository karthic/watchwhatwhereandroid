package com.watchwhatwhere.app.ui.screens

import android.graphics.Bitmap
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.viewModelScope
import com.watchwhatwhere.app.data.TestContext
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.net.NetworkStatus
import com.watchwhatwhere.app.data.repository.AdultFilter
import com.watchwhatwhere.app.data.repository.AdultListSource
import com.watchwhatwhere.app.data.repository.AuthRepository
import com.watchwhatwhere.app.data.repository.PickedPhoto
import com.watchwhatwhere.app.data.repository.ProfilePhoto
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
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import java.io.File
import java.io.IOException
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy
import kotlin.coroutines.Continuation
import kotlin.coroutines.intrinsics.startCoroutineUninterceptedOrReturn

/**
 * Spec §1.7, F12.2: a photo picked while Edit profile is still loading its profile is kept. This
 * happens when the system closed the app while the photo picker was open: the picker's answer
 * arrives as the screen comes back, before the profile has loaded again. The loaded form then
 * shows the photo (or why it can't be used) and Save sends it.
 */
@OptIn(ExperimentalCoroutinesApi::class)
class EditProfilePhotoTest {

    @get:Rule
    val tmp = TemporaryFolder()

    /** The getprofile reply, sent when the test completes it (a new one for each Try Again). */
    private var profileReply = CompletableDeferred<String>()

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                "checkSession" -> ACCOUNT.toResponseBody()
                "postAction" -> {
                    @Suppress("UNCHECKED_CAST")
                    val fields = args!![0] as Map<String, String>
                    when (fields["dowhat"]) {
                        "getprofile" -> {
                            // A suspend function: answer when the test completes [profileReply].
                            val reply = profileReply
                            @Suppress("UNCHECKED_CAST")
                            val continuation = args.last() as Continuation<Any?>
                            val waiting: suspend () -> Any? = { reply.await().toResponseBody() }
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

    /** Ann signed in; Edit profile has just come back, and its profile is still loading. */
    private suspend fun TestScope.loadingTheProfile(): EditProfileViewModel {
        val context = TestContext(tmp.newFolder())
        val auth = AuthRepository(api, testJson, PersistentCookieJar(context, testJson), emptySet(), backgroundScope, context)
        assertTrue(auth.checkSession() is AuthState.Authenticated)
        val adultFilter = AdultFilter(File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() })
        val profile = ProfileRepository(api, testJson, adultFilter, dagger.Lazy<SessionProbe> { auth }, context)
        val viewModel = EditProfileViewModel(SavedStateHandle(), profile, auth, ProfilePhotoReader(context), online)
        runCurrent()
        assertTrue(viewModel.state.value.loading)
        assertFalse(viewModel.state.value.ready)
        return viewModel
    }

    @Test
    fun aPhotoReadyBeforeTheProfileIsKept() = runTest {
        val viewModel = loadingTheProfile()
        val photo = readyPhoto()

        viewModel.takePhoto { photo }
        runCurrent()
        profileReply.complete(PROFILE)
        runCurrent()

        val state = viewModel.state.value
        assertTrue(state.ready)
        assertSame(photo, state.photo)
        assertFalse(state.readingPhoto)
        assertNull(state.photoError)
        assertTrue(state.changed)
        assertTrue(state.canSave(online = true))
        assertEquals(EditProfileBack.CONFIRM, state.back)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aPhotoReadyAfterTheProfileIsKept() = runTest {
        val viewModel = loadingTheProfile()
        val reading = CompletableDeferred<PickedPhoto?>()

        viewModel.takePhoto { reading.await() }
        runCurrent()
        assertTrue(viewModel.state.value.readingPhoto)
        profileReply.complete(PROFILE)
        runCurrent()
        // The form shows with the photo still being prepared: no Save until it is ready.
        assertTrue(viewModel.state.value.ready)
        assertTrue(viewModel.state.value.readingPhoto)
        assertFalse(viewModel.state.value.canSave(online = true))

        val photo = readyPhoto()
        reading.complete(photo)
        runCurrent()
        val state = viewModel.state.value
        assertSame(photo, state.photo)
        assertFalse(state.readingPhoto)
        assertTrue(state.changed)
        assertTrue(state.canSave(online = true))
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aPhotoThatCantBeUsedSaysSoOnceTheProfileIsLoaded() = runTest {
        val viewModel = loadingTheProfile()

        viewModel.takePhoto { null }
        runCurrent()
        profileReply.complete(PROFILE)
        runCurrent()

        val state = viewModel.state.value
        assertTrue(state.ready)
        assertNull(state.photo)
        assertFalse(state.readingPhoto)
        assertEquals("This photo can't be used. Please choose another.", state.photoError)
        assertEquals(ProfilePhoto.UNUSABLE, state.photoError)
        assertFalse(state.changed)
        viewModel.viewModelScope.cancel()
    }

    @Test
    fun aPhotoPickedBeforeAFailedLoadIsKeptByTryAgain() = runTest {
        val viewModel = loadingTheProfile()
        val photo = readyPhoto()

        viewModel.takePhoto { photo }
        runCurrent()
        profileReply.completeExceptionally(IOException("offline"))
        runCurrent()
        assertNotNull(viewModel.state.value.loadError)
        assertFalse(viewModel.state.value.ready)

        profileReply = CompletableDeferred<String>().apply { complete(PROFILE) }
        viewModel.load()                                     // Try Again
        runCurrent()
        val state = viewModel.state.value
        assertTrue(state.ready)
        assertSame(photo, state.photo)
        assertTrue(state.changed)
        viewModel.viewModelScope.cancel()
    }

    /** A photo as the reader makes it ready (its preview isn't drawn in these tests). */
    private fun readyPhoto(): PickedPhoto = PickedPhoto(base64 = "/9j/4AAQ", preview = bitmapObject())

    /**
     * A Bitmap object for [PickedPhoto]. Unit tests run against the SDK's stub classes, where no
     * Bitmap can be made, so one is allocated without its constructor; nothing reads it here.
     */
    private fun bitmapObject(): Bitmap {
        val unsafeClass = Class.forName("sun.misc.Unsafe")
        val unsafe = unsafeClass.getDeclaredField("theUnsafe").apply { isAccessible = true }.get(null)
        return unsafeClass.getMethod("allocateInstance", Class::class.java).invoke(unsafe, Bitmap::class.java) as Bitmap
    }

    private companion object {
        const val ACCOUNT = """{"myinfo":{"id":"42","name":"Ann","email":"ann@example.com","provider":"google"},"servertime":1765000000}"""
        const val PROFILE = """{"success":true,"profile":{"email":"ann@example.com","userid":42,"name":"Ann","profilename":"Ann",
            "watchprivacy":"1","seenprivacy":"1","emailoptin":"1","provider":"google"}}"""
    }
}
