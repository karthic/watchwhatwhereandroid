package com.watchwhatwhere.app.data.repository

import android.content.Context
import android.net.Uri
import android.os.SystemClock
import android.util.Base64
import android.util.Log
import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.LoginCheckResponse
import com.watchwhatwhere.app.data.model.MyInfo
import com.watchwhatwhere.app.data.model.ProviderPref
import com.watchwhatwhere.app.data.model.SignInResult
import com.watchwhatwhere.app.data.model.UserInfo
import com.watchwhatwhere.app.di.ApplicationScope
import com.watchwhatwhere.app.di.PersistentCookieJar
import com.watchwhatwhere.app.di.SITE_BASE_URL
import com.watchwhatwhere.app.di.SignOutHook
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.NonCancellable
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import okhttp3.HttpUrl.Companion.toHttpUrl
import retrofit2.HttpException
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
import java.util.Locale
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Sign-in state and the ways to sign in.
 *
 * The session is the website's own: the loginname (HttpOnly) cookie the server sets, kept in
 * [PersistentCookieJar]. Two ways to get it, neither needing a provider SDK in the app:
 *  - Google: Android's Credential Manager gives a Google ID token, which the server verifies
 *    (POST getdata.php func=login provider=google accesstoken=<ID token>).
 *  - Everything (Google fallback, Microsoft, Facebook, Discord): the website handoff. The app
 *    opens https://watchwhatwhere.com/app-login in an Auth Tab / Custom Tab with a PKCE-style
 *    challenge; the site signs the browser in with its normal web logins and redirects back to
 *    <scheme>://auth with a one-time ticket, which only this app can redeem because only it
 *    knows the verifier (server: inputs/app_auth_lib.php).
 *
 * The session is checked at startup, again when the app comes back to the front or the network
 * comes back (AppNavigation, [SessionCheckPolicy]), and to confirm the "nobody is signed in"
 * reply a signed-in-only request got ([SessionProbe]): a session that ended on the server (7-day
 * expiry, signed out or deleted elsewhere) moves the app to signed out instead of leaving every
 * action failing.
 */
@Singleton
class AuthRepository @Inject constructor(
    private val api: WatchWhatWhereApi,
    private val json: Json,
    private val cookieJar: PersistentCookieJar,
    private val signOutHooks: Set<@JvmSuppressWildcards SignOutHook>,
    @ApplicationScope private val appScope: CoroutineScope,
    @ApplicationContext context: Context
) : SessionProbe {
    companion object {
        private const val TAG = "AuthRepository"
        private const val PREFS = "auth"
        private const val KEY_USER = "last_user"
        private const val KEY_PENDING_VERIFIER = "pending_verifier"
        private const val KEY_PENDING_STATE = "pending_state"
        private const val KEY_PENDING_AT = "pending_at"
        private const val PENDING_MAX_AGE_MS = 15 * 60 * 1000L
        private const val SESSION_COOKIE = "loginname"
        private val SESSION_COOKIES = setOf(SESSION_COOKIE, "wwlogged")
        private val SITE_URL = SITE_BASE_URL.toHttpUrl()
        const val APP_LOGIN_URL = "${SITE_BASE_URL}app-login"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val random = SecureRandom()
    // Held by everything that asks the server for the session or changes it (check, sign-in,
    // sign-out), so an answer about an old cookie can never land after a newer change.
    private val sessionMutex = Mutex()

    private val _authState = MutableStateFlow<AuthState>(AuthState.Unknown)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _signingIn = MutableStateFlow(false)
    /** True while a sign-in is being completed (show a progress indicator). */
    val signingIn: StateFlow<Boolean> = _signingIn.asStateFlow()

    private val _signInResults = MutableSharedFlow<SignInResult>(extraBufferCapacity = 4)
    /** Results of sign-ins that finish outside the login screen's own call (the handoff). */
    val signInResults: SharedFlow<SignInResult> = _signInResults.asSharedFlow()

    @Volatile private var lastAnsweredAt: Long? = null
    @Volatile private var lastCheckError: Exception? = null
    private val confirmer = SessionConfirmer()
    private val welcome = WelcomeTracker()

    /**
     * The account ([accountKey]) whose welcome step is waiting to be shown (spec F12.5): the site
     * said in this run that it was just made. Null when there is none.
     */
    val pendingWelcome: StateFlow<String?> = welcome.pending

    /**
     * When the server last answered a session check or a sign-in ([SystemClock.elapsedRealtime]),
     * or null when it hasn't in this run.
     */
    val lastSuccessfulCheckAt: Long? get() = lastAnsweredAt

    /** The last session check couldn't reach the server (or failed): check again at the next chance. */
    val lastCheckFailed: Boolean get() = lastCheckError != null

    // ── Session ─────────────────────────────────────────────────────────────

    /**
     * Ask the server who is signed in. A network or server error keeps the current state (or
     * the last known user, marked offline) instead of signing the user out.
     */
    suspend fun checkSession(): AuthState = sessionMutex.withLock { checkSessionLocked() }

    /**
     * Check the session again in the background, for example after the profile changed (the
     * Account screen then shows the new name and photo). Finishes even if the screen that asked
     * is closed meanwhile.
     */
    fun recheckSession() {
        appScope.launch { checkSession() }
    }

    /** A signed-in account is remembered on this device (it was signed in at the last check). */
    fun hasRememberedUser(): Boolean = prefs.contains(KEY_USER)

    /** The welcome step of [account] was saved or skipped: it doesn't come back. */
    fun welcomeDone(account: String) {
        welcome.done(account)
    }

    /**
     * [SessionProbe]: a signed-in-only request got the "nobody is signed in" reply. A session
     * check decides what the user is told (and an ended session signs the app out, as at startup).
     */
    override suspend fun confirmNoSession(): Exception =
        when (val outcome = confirmer.confirm { sessionMutex.withLock { runCheckLocked() }.confirmation() }) {
            SessionConfirmation.SignedIn -> ActionUnavailableException()
            SessionConfirmation.SignedOut -> NotSignedInException()
            is SessionConfirmation.Failed -> outcome.error
        }

    /** [checkSession] for a caller that already holds [sessionMutex]. */
    private suspend fun checkSessionLocked(): AuthState = runCheckLocked().state

    /** A session check's new state, and the error when the server couldn't be asked. */
    private data class CheckResult(val state: AuthState, val error: Exception? = null) {
        fun confirmation(): SessionConfirmation = when {
            error != null -> SessionConfirmation.Failed(error)
            state is AuthState.Authenticated -> SessionConfirmation.SignedIn
            else -> SessionConfirmation.SignedOut
        }
    }

    /** The session check itself (caller holds [sessionMutex]). */
    private suspend fun runCheckLocked(): CheckResult {
        // The session this request carries: a "nobody is signed in" answer is about it only.
        val sentSession = sessionCookie()
        val result = try {
            val body = api.checkSession().string()
            val reply = parseSession(body)
            when {
                reply != null -> {
                    saveLastUser(reply.user)
                    answered()
                    welcome.onSignedIn(accountKey(reply.user), reply.isNew)
                    CheckResult(AuthState.Authenticated(reply.user))
                }
                !noSessionAnswerApplies(sentSession, sessionCookie()) ->
                    // A sign-in set a new session while this request was out: keep it.
                    CheckResult(keptState())
                else -> {
                    // The server says there is no session (expired or signed out elsewhere).
                    val hadAccount = accountEnded(_authState.value, hasRememberedUser())
                    cookieJar.clear(SESSION_COOKIES)
                    clearLastUser()
                    welcome.signedOut()
                    // Forget that account's data as Sign out does. A website sign-in that is
                    // under way (its verifier) is kept: it is not that account's.
                    if (hadAccount) runSignOutHooks()
                    answered()
                    CheckResult(AuthState.Unauthenticated)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            if (e !is IOException && e !is HttpException) Log.e(TAG, "Session check failed", e)
            lastCheckError = e
            CheckResult(keptState(), e)
        }
        _authState.value = result.state
        return result
    }

    /** The server just answered a session check or a sign-in. */
    private fun answered() {
        lastAnsweredAt = SystemClock.elapsedRealtime()
        lastCheckError = null
    }

    /** The state when the server's answer can't be used: as it was, or the last known user. */
    private fun keptState(): AuthState = when (val current = _authState.value) {
        is AuthState.Authenticated -> current.copy(offline = true)
        AuthState.Unauthenticated -> current
        AuthState.Unknown -> loadLastUser()?.let { AuthState.Authenticated(it, offline = true) }
            ?: AuthState.Unauthenticated
    }

    private fun sessionCookie(): String? = cookieJar.value(SITE_URL, SESSION_COOKIE)

    /**
     * Sign out here and on the server, and forget per-account data on this device. Finishes
     * even if the screen that asked is closed meanwhile.
     */
    suspend fun logout() = withContext(NonCancellable) {
        sessionMutex.withLock {
            try {
                api.logout()
            } catch (_: Exception) {
                // Offline: the server token expires on its own; the cookie is gone either way.
            }
            cookieJar.clear(SESSION_COOKIES)
            clearLastUser()
            clearPending()
            welcome.signedOut()
            runSignOutHooks()
            confirmer.reset()
            _authState.value = AuthState.Unauthenticated
        }
    }

    /**
     * Let everything that holds per-account data forget it (never half done). Runs under
     * [sessionMutex], so a hook must not call back into the session (check, sign-in, sign-out).
     */
    private suspend fun runSignOutHooks() = withContext(NonCancellable) {
        for (hook in signOutHooks) {
            try { hook.onSignedOut() } catch (e: Exception) { Log.e(TAG, "Sign-out hook failed", e) }
        }
    }

    // ── Google (Credential Manager ID token) ────────────────────────────────

    suspend fun signInWithGoogleIdToken(idToken: String): SignInResult {
        // Never ask the server to sign in with an empty token.
        if (idToken.isBlank()) return SignInResult.Failed(GOOGLE_NOT_VERIFIED)
        _signingIn.value = true
        try {
            // Locked until the new session is recorded, so a session check that is in flight
            // (sent without the new cookie) can't answer "signed out" afterwards and clear it.
            return sessionMutex.withLock {
                val body = api.loginWithProvider(fields = mapOf("provider" to "google", "accesstoken" to idToken)).string()
                val reply = parseSession(body)
                if (reply != null) {
                    val user = reply.user
                    saveLastUser(user)
                    answered()
                    confirmer.reset()
                    // A new Google account: the sign-in reply is the one that says so (spec F12.5).
                    welcome.onSignedIn(accountKey(user), reply.isNew)
                    _authState.value = AuthState.Authenticated(user)
                    SignInResult.Success
                } else {
                    // A refused token: {"error":"google_token_invalid","message":"..."} (HTTP 200).
                    SignInResult.Failed(decodeLogin(body)?.message?.takeIf { it.isNotBlank() } ?: GOOGLE_NOT_VERIFIED)
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return SignInResult.Failed("Couldn't reach WatchWhatWhere. Check your connection and try again.")
        } catch (e: Exception) {
            Log.e(TAG, "Google sign-in failed", e)
            return SignInResult.Failed("Sign-in failed. Please try again.")
        } finally {
            _signingIn.value = false
        }
    }

    // ── Website handoff ─────────────────────────────────────────────────────

    /**
     * Start a website sign-in: remember a fresh verifier/state (kept on disk, so it survives
     * the app being killed while the browser tab is open) and return the page to open.
     * [provider] = google | microsoft | facebook | discord, or null for the choice page.
     */
    fun startWebSignIn(provider: String?): Uri {
        val verifier = randomUrlSafe(32)
        val state = randomUrlSafe(32)
        prefs.edit()
            .putString(KEY_PENDING_VERIFIER, verifier)
            .putString(KEY_PENDING_STATE, state)
            .putLong(KEY_PENDING_AT, System.currentTimeMillis())
            .commit()
        return Uri.parse(APP_LOGIN_URL).buildUpon()
            .appendQueryParameter("app", BuildConfig.APP_LOGIN_APP)
            .appendQueryParameter("challenge", challengeFor(verifier))
            .appendQueryParameter("state", state)
            .apply { if (provider != null) appendQueryParameter("provider", provider) }
            .build()
    }

    /** Is this the app's own sign-in callback (<scheme>://auth?...)? */
    fun isSignInCallback(uri: Uri?): Boolean =
        uri != null && uri.scheme == BuildConfig.AUTH_SCHEME && uri.host == "auth"

    /** Finish a website sign-in in the background; the result arrives on [signInResults]. */
    fun completeWebSignIn(callback: Uri) {
        appScope.launch {
            _signInResults.emit(finishWebSignIn(callback))
        }
    }

    /**
     * The browser tab was closed without a result. The pending attempt is kept: with a browser
     * that has no Auth Tab, the ticket still comes in through the intent filter after this.
     */
    fun cancelWebSignIn() {
        _signInResults.tryEmit(SignInResult.Cancelled)
    }

    private suspend fun finishWebSignIn(callback: Uri): SignInResult {
        val ticket = callback.getQueryParameter("ticket")
        val state = callback.getQueryParameter("state")
        val verifier = prefs.getString(KEY_PENDING_VERIFIER, null)
        val expected = prefs.getString(KEY_PENDING_STATE, null)
        val startedAt = prefs.getLong(KEY_PENDING_AT, 0L)
        // A callback we didn't ask for (or an old one) is ignored: the ticket is useless
        // without our verifier anyway, and the pending attempt stays usable.
        if (ticket.isNullOrBlank() || state.isNullOrBlank() || verifier == null || expected == null ||
            !MessageDigest.isEqual(state.toByteArray(), expected.toByteArray())
        ) {
            return SignInResult.Failed("That sign-in link didn't come from this app. Please try again.")
        }
        clearPending()
        if (System.currentTimeMillis() - startedAt > PENDING_MAX_AGE_MS) {
            return SignInResult.Failed("Sign-in took too long. Please try again.")
        }
        _signingIn.value = true
        try {
            // The redeem and the check after it hold the lock together: a startup session check
            // sent without the new cookie can't answer in between and clear it.
            return sessionMutex.withLock {
                val response = api.redeemSignInTicket(
                    app = BuildConfig.APP_LOGIN_APP,
                    ticket = ticket,
                    verifier = verifier
                )
                response.body()?.close()
                response.errorBody()?.close()
                when {
                    !response.isSuccessful -> SignInResult.Failed("Sign-in didn't finish. Please try again.")
                    checkSessionLocked() is AuthState.Authenticated -> {
                        confirmer.reset()
                        SignInResult.Success
                    }
                    else -> SignInResult.Failed("Sign-in didn't finish. Please try again.")
                }
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: IOException) {
            return SignInResult.Failed("Couldn't reach WatchWhatWhere. Check your connection and try again.")
        } catch (e: Exception) {
            Log.e(TAG, "Sign-in handoff failed", e)
            return SignInResult.Failed("Sign-in failed. Please try again.")
        } finally {
            _signingIn.value = false
        }
    }

    // ── Helpers ─────────────────────────────────────────────────────────────

    private fun decodeLogin(body: String): LoginCheckResponse? =
        if (body.isBlank()) null else try {
            json.decodeFromString(LoginCheckResponse.serializer(), body)
        } catch (_: Exception) {
            null
        }

    /** A session reply's signed-in user and whether the site says the account is new. */
    private class SessionReply(val user: UserInfo, val isNew: Boolean)

    private fun parseSession(body: String): SessionReply? {
        val info = decodeLogin(body)?.myinfo ?: return null
        val user = userInfoOf(info) ?: return null
        return SessionReply(user, WelcomeTracker.isNewAccount(info.isNew))
    }

    private fun saveLastUser(user: UserInfo) {
        prefs.edit().putString(KEY_USER, json.encodeToString(UserInfo.serializer(), user)).apply()
    }

    private fun loadLastUser(): UserInfo? = prefs.getString(KEY_USER, null)?.let {
        try { json.decodeFromString(UserInfo.serializer(), it) } catch (_: Exception) { null }
    }

    private fun clearLastUser() {
        prefs.edit().remove(KEY_USER).apply()
    }

    private fun clearPending() {
        prefs.edit().remove(KEY_PENDING_VERIFIER).remove(KEY_PENDING_STATE).remove(KEY_PENDING_AT).apply()
    }

    private fun randomUrlSafe(bytes: Int): String {
        val b = ByteArray(bytes).also(random::nextBytes)
        return Base64.encodeToString(b, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }

    /** RFC 7636 S256: base64url(SHA-256(verifier)) without padding (43 characters). */
    private fun challengeFor(verifier: String): String {
        val digest = MessageDigest.getInstance("SHA-256").digest(verifier.toByteArray(Charsets.US_ASCII))
        return Base64.encodeToString(digest, Base64.URL_SAFE or Base64.NO_PADDING or Base64.NO_WRAP)
    }
}

private const val GOOGLE_NOT_VERIFIED = "Google sign-in couldn't be verified. Please try again."

/**
 * The signed-in user from a session check's myinfo, or null when it names nobody. The site's
 * placeholder emails ([isPlaceholderEmail]) are left out; a site-relative photo is made
 * absolute; the watch and seen lists are private only when the site says "0" (spec F11.6).
 */
internal fun userInfoOf(info: MyInfo): UserInfo? {
    val name = listOf(info.name, info.nama, info.loginname, info.email).firstOrNull { !it.isNullOrBlank() }
        ?: return null
    return UserInfo(
        name = name,
        id = info.id?.takeIf { it.isNotBlank() },
        email = info.email?.takeUnless { isPlaceholderEmail(it) },
        picture = absoluteUrl(info.picture),
        provider = info.provider,
        providerPrefs = (info.providerprefs as? JsonObject)?.entries?.mapNotNull { (source, status) ->
            (status as? JsonPrimitive)?.content?.let { ProviderPref(source, it) }
        } ?: emptyList(),
        hash = info.hash?.trim()?.takeIf { ListLinks.isHash(it) },
        watchPrivate = isPrivateSetting(info.watchprivacy),
        seenPrivate = isPrivateSetting(info.seenprivacy)
    )
}

/**
 * An address the site made up for an account whose provider gave it none (getuser.php):
 * <oid>@ms.user (Microsoft), <id>@discord.user (Discord), <hash>@apple.user (Sign in with Apple
 * without a shared email). Never shown as the account's email.
 */
internal fun isPlaceholderEmail(email: String): Boolean {
    val address = email.trim().lowercase(Locale.ROOT)
    return PLACEHOLDER_EMAIL_DOMAINS.any { address.endsWith(it) }
}

private val PLACEHOLDER_EMAIL_DOMAINS = listOf("@ms.user", "@discord.user", "@apple.user")

/** A users_data privacy value: private only when it is "0" (as viewuserlist reads it). */
private fun isPrivateSetting(value: JsonElement?): Boolean =
    (value as? JsonPrimitive)?.takeUnless { it is JsonNull }?.content?.trim() == "0"

private fun absoluteUrl(url: String?): String? = when {
    url.isNullOrBlank() -> null
    url.startsWith("https://") -> url
    url.startsWith("/") -> SITE_BASE_URL.trimEnd('/') + url
    else -> null
}

/**
 * A session check's "nobody is signed in" answer is about the session cookie that request
 * carried ([sent]). If there is a different one now ([current]), a sign-in set a new session
 * meanwhile, and the answer must not clear it.
 */
internal fun noSessionAnswerApplies(sent: String?, current: String?): Boolean = current == null || current == sent

/**
 * The server has no session: was someone signed in here before ([previous] state, or an
 * account remembered from an earlier run)? Then that account's data on the device must go.
 */
internal fun accountEnded(previous: AuthState, rememberedUser: Boolean): Boolean =
    previous is AuthState.Authenticated || rememberedUser

/**
 * Which account [user] is, as a key that changes only when the account does: not with the name
 * shown, the picture, the streaming preferences or being offline. The site's account id; for a
 * user remembered by an older app version (no id), the email, or the name for accounts the site
 * keeps no real email for (Microsoft, Discord).
 */
internal fun accountKey(user: UserInfo): String =
    user.id?.let { "id:$it" } ?: user.email?.let { "email:$it" } ?: "name:${user.name}"
