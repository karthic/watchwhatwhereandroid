package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.TestContext
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.Review
import com.watchwhatwhere.app.data.model.ReviewReportReason
import com.watchwhatwhere.app.data.testJson
import com.watchwhatwhere.app.di.PersistentCookieJar
import com.watchwhatwhere.app.di.SignOutHook
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runTest
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import retrofit2.HttpException
import retrofit2.Response
import java.io.File
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/**
 * Spec F1: when the app asks the server again who is signed in ([SessionCheckPolicy]), and the
 * confirming session check after a signed-in-only request got the site's empty "nobody is
 * signed in" reply ([SessionConfirmer], [AuthRepository.confirmNoSession]).
 */
class SessionChecksTest {

    @get:Rule
    val tmp = TemporaryFolder()

    // ── SessionCheckPolicy (5 minutes for the session, 15 for the config) ──────

    private val minute = 60_000L
    private val start = 1_000_000L

    @Test
    fun aRecentCheckAndConfigAreNotAskedAgain() {
        val decision = SessionCheckPolicy.decide(
            now = start + 4 * minute, lastSuccessAt = start, lastFailed = false, lastConfigAt = start
        )
        assertFalse(decision.checkSession)
        assertFalse(decision.refreshConfig)
    }

    @Test
    fun theSessionIsCheckedAfterFiveMinutesAndTheConfigAfterFifteen() {
        val five = SessionCheckPolicy.decide(start + 5 * minute, start, lastFailed = false, lastConfigAt = start)
        assertTrue(five.checkSession)
        assertFalse(five.refreshConfig)
        val almostFifteen = SessionCheckPolicy.decide(start + 15 * minute - 1, start, false, start)
        assertFalse(almostFifteen.refreshConfig)
        val fifteen = SessionCheckPolicy.decide(start + 15 * minute, start, false, start)
        assertTrue(fifteen.checkSession)
        assertTrue(fifteen.refreshConfig)
    }

    @Test
    fun aFailedCheckIsRepeatedAtOnce() {
        val decision = SessionCheckPolicy.decide(start + 1_000, lastSuccessAt = start, lastFailed = true, lastConfigAt = start)
        assertTrue(decision.checkSession)
        assertFalse(decision.refreshConfig)
    }

    @Test
    fun whatWasNeverDoneIsDue() {
        val decision = SessionCheckPolicy.decide(start, lastSuccessAt = null, lastFailed = false, lastConfigAt = null)
        assertTrue(decision.checkSession)
        assertTrue(decision.refreshConfig)
    }

    @Test
    fun aRotationRightAfterTheChecksIsFree() {
        // A rotation also brings the activity to ON_START.
        val decision = SessionCheckPolicy.decide(start + 2_000, start, false, start)
        assertEquals(SessionCheckPolicy.Decision(checkSession = false, refreshConfig = false), decision)
    }

    @Test
    fun aClockThatWentBackwardsMakesBothDue() {
        val decision = SessionCheckPolicy.decide(start - 1, start, false, start)
        assertTrue(decision.checkSession)
        assertTrue(decision.refreshConfig)
    }

    @Test
    fun theNetworkComingBackCountsOncePerChange() {
        assertTrue(SessionCheckPolicy.isNewNetworkBack(start, previousAt = null))
        assertFalse(SessionCheckPolicy.isNewNetworkBack(start + 1_999, previousAt = start))
        assertTrue(SessionCheckPolicy.isNewNetworkBack(start + 2_000, previousAt = start))
        assertTrue(SessionCheckPolicy.isNewNetworkBack(start - 5, previousAt = start))
    }

    // ── SessionConfirmer (checks within 30 s share one result) ─────────────────

    @Test
    fun checksWithinThirtySecondsShareOneResult() = runTest {
        var now = start
        var checks = 0
        val confirmer = SessionConfirmer(clock = { now })
        val check: suspend () -> SessionConfirmation = {
            checks++
            SessionConfirmation.SignedIn
        }
        assertSame(SessionConfirmation.SignedIn, confirmer.confirm(check))
        now += 29_999
        assertSame(SessionConfirmation.SignedIn, confirmer.confirm(check))
        assertEquals(1, checks)
        now = start + 30_000
        confirmer.confirm(check)
        assertEquals(2, checks)
    }

    @Test
    fun aResetForgetsTheLastResult() = runTest {
        var checks = 0
        val confirmer = SessionConfirmer(clock = { start })
        val check: suspend () -> SessionConfirmation = {
            checks++
            SessionConfirmation.SignedOut
        }
        confirmer.confirm(check)
        confirmer.reset()
        confirmer.confirm(check)
        assertEquals(2, checks)
    }

    // ── The confirming check, end to end (AuthRepository + ProfileRepository) ──

    private val myInfo = """{"myinfo":{"id":"42","name":"Alice","email":"alice@example.com","provider":"google"},"servertime":1765000000}"""

    /** The site's answer to func=login do=get (the session check); may throw. */
    private var loginReply: () -> String = { myInfo }
    private var loginCalls = 0

    /** The site's answer to every other getdata.php POST. */
    private var actionReply: (Map<String, String>) -> String = { """{"success":true}""" }
    private val actions = mutableListOf<Map<String, String>>()

    private var signOutHookRuns = 0

    private val api = Proxy.newProxyInstance(
        WatchWhatWhereApi::class.java.classLoader,
        arrayOf(WatchWhatWhereApi::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                "checkSession" -> {
                    loginCalls++
                    loginReply().toResponseBody()
                }
                "postAction" -> {
                    @Suppress("UNCHECKED_CAST")
                    val fields = args!![0] as Map<String, String>
                    actions += fields
                    actionReply(fields).toResponseBody()
                }
                else -> throw UnsupportedOperationException(method.name)
            }
        }
    ) as WatchWhatWhereApi

    private fun TestScope.signedIn(): Pair<AuthRepository, ProfileRepository> {
        val context = TestContext(tmp.newFolder())
        val hook = object : SignOutHook {
            override suspend fun onSignedOut() {
                signOutHookRuns++
            }
        }
        val auth = AuthRepository(
            api = api,
            json = testJson,
            cookieJar = PersistentCookieJar(context, testJson),
            signOutHooks = setOf(hook),
            appScope = backgroundScope,
            context = context
        )
        val profile = ProfileRepository(
            api = api,
            json = testJson,
            adultFilter = AdultFilter(File(tmp.root, "adult.json"), testJson, AdultListSource { _, _ -> emptyList() }),
            sessionProbe = dagger.Lazy<SessionProbe> { auth },
            context = context
        )
        return auth to profile
    }

    private val review = Review(author = "Sam", content = "Too long.", source = "user", tima = 1732900000L)

    @Test
    fun anEmptyReportReplyWhileStillSignedInSaysTheSiteCouldntDoIt() = runTest {
        val (auth, profile) = signedIn()
        assertTrue(auth.checkSession() is AuthState.Authenticated)
        // func=report is not running on the site (c0): an empty body, but the session is fine.
        actionReply = { fields -> if (fields["func"] == "report") "" else """{"success":true}""" }

        val error = profile.reportReview(7217391, review, ReviewReportReason.SPAM).exceptionOrNull()

        assertTrue(error is ActionUnavailableException)
        assertEquals("The site couldn't do that right now. Please try again later.", error?.userMessage())
        assertTrue(auth.authState.value is AuthState.Authenticated)
        assertEquals(2, loginCalls)     // the first check and the confirming one
        assertEquals(0, signOutHookRuns)
    }

    @Test
    fun anEmptyReplyAfterTheSessionEndedSignsTheAppOut() = runTest {
        val (auth, profile) = signedIn()
        assertTrue(auth.checkSession() is AuthState.Authenticated)
        // The session expired on the server: every signed-in call and the check answer nothing.
        loginReply = { "" }
        actionReply = { "" }

        val error = profile.tagTitle("1", "seen").exceptionOrNull()

        assertTrue(error is NotSignedInException)
        assertEquals("You're signed out. Please sign in again.", error?.userMessage())
        assertEquals(AuthState.Unauthenticated, auth.authState.value)
        assertFalse(auth.hasRememberedUser())
        assertEquals(1, signOutHookRuns)
        assertEquals(ProfileChanges(), profile.changes.value)
    }

    @Test
    fun manyFailingRequestsCauseOneConfirmingCheck() = runTest {
        val (auth, profile) = signedIn()
        auth.checkSession()
        actionReply = { "" }
        assertTrue(profile.tagTitle("1", "seen").exceptionOrNull() is ActionUnavailableException)
        assertTrue(profile.tagTitle("2", "list").exceptionOrNull() is ActionUnavailableException)
        assertTrue(profile.getUserLists().exceptionOrNull() is ActionUnavailableException)
        assertEquals(2, loginCalls)
    }

    @Test
    fun aConfirmingCheckThatFailsReportsItsOwnErrorAndKeepsTheUser() = runTest {
        val (auth, profile) = signedIn()
        auth.checkSession()
        actionReply = { "" }
        loginReply = { throw HttpException(Response.error<Any>(503, "".toResponseBody())) }

        val error = profile.submitReview("1", "Good").exceptionOrNull()

        assertTrue(error is HttpException)
        assertEquals("The site is having trouble right now. Please try again later.", error?.userMessage())
        val state = auth.authState.value
        assertTrue(state is AuthState.Authenticated && state.offline)
        assertTrue(auth.lastCheckFailed)
    }

    @Test
    fun anAnsweredCheckClearsTheFailure() = runTest {
        val (auth, _) = signedIn()
        loginReply = { throw HttpException(Response.error<Any>(500, "".toResponseBody())) }
        auth.checkSession()
        assertTrue(auth.lastCheckFailed)
        loginReply = { myInfo }
        val state = auth.checkSession()
        assertTrue(state is AuthState.Authenticated && !state.offline)
        assertFalse(auth.lastCheckFailed)
    }
}
