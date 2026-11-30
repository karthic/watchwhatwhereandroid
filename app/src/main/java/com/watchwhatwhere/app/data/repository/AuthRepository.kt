package com.watchwhatwhere.app.data.repository

import android.content.Context
import android.net.Uri
import android.util.Base64
import android.util.Log
import com.watchwhatwhere.app.BuildConfig
import com.watchwhatwhere.app.data.api.WatchWhatWhereApi
import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.LoginCheckResponse
import com.watchwhatwhere.app.data.model.ProviderPref
import com.watchwhatwhere.app.data.model.SignInResult
import com.watchwhatwhere.app.data.model.UserInfo
import com.watchwhatwhere.app.di.ApplicationScope
import com.watchwhatwhere.app.di.PersistentCookieJar
import com.watchwhatwhere.app.di.SITE_BASE_URL
import com.watchwhatwhere.app.di.SignOutHook
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableSharedFlow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharedFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asSharedFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import retrofit2.HttpException
import java.io.IOException
import java.security.MessageDigest
import java.security.SecureRandom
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
 */
@Singleton
class AuthRepository @Inject constructor(
    private val api: WatchWhatWhereApi,
    private val json: Json,
    private val cookieJar: PersistentCookieJar,
    private val signOutHooks: Set<@JvmSuppressWildcards SignOutHook>,
    @ApplicationScope private val appScope: CoroutineScope,
    @ApplicationContext context: Context
) {
    companion object {
        private const val TAG = "AuthRepository"
        private const val PREFS = "auth"
        private const val KEY_USER = "last_user"
        private const val KEY_PENDING_VERIFIER = "pending_verifier"
        private const val KEY_PENDING_STATE = "pending_state"
        private const val KEY_PENDING_AT = "pending_at"
        private const val PENDING_MAX_AGE_MS = 15 * 60 * 1000L
        private val SESSION_COOKIES = setOf("loginname", "wwlogged")
        const val APP_LOGIN_URL = "${SITE_BASE_URL}app-login"
    }

    private val prefs = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE)
    private val random = SecureRandom()
    private val sessionMutex = Mutex()

    private val _authState = MutableStateFlow<AuthState>(AuthState.Unknown)
    val authState: StateFlow<AuthState> = _authState.asStateFlow()

    private val _signingIn = MutableStateFlow(false)
    /** True while a sign-in is being completed (show a progress indicator). */
    val signingIn: StateFlow<Boolean> = _signingIn.asStateFlow()

    private val _signInResults = MutableSharedFlow<SignInResult>(extraBufferCapacity = 4)
    /** Results of sign-ins that finish outside the login screen's own call (the handoff). */
    val signInResults: SharedFlow<SignInResult> = _signInResults.asSharedFlow()

    // ── Session ─────────────────────────────────────────────────────────────

    /**
     * Ask the server who is signed in. A network or server error keeps the current state (or
     * the last known user, marked offline) instead of signing the user out.
     */
    suspend fun checkSession(): AuthState = sessionMutex.withLock {
        val newState = try {
            val body = api.checkSession().string()
            val user = parseUser(body)
            if (user != null) {
                saveLastUser(user)
                AuthState.Authenticated(user)
            } else {
                // The server says there is no session (expired or signed out elsewhere).
                cookieJar.clear(SESSION_COOKIES)
                clearLastUser()
                AuthState.Unauthenticated
            }
        } catch (e: Exception) {
            if (e !is IOException && e !is HttpException) Log.e(TAG, "Session check failed", e)
            when (val current = _authState.value) {
                is AuthState.Authenticated -> current.copy(offline = true)
                AuthState.Unauthenticated -> current
                AuthState.Unknown -> loadLastUser()?.let { AuthState.Authenticated(it, offline = true) }
                    ?: AuthState.Unauthenticated
            }
        }
        _authState.value = newState
        newState
    }

    /** Sign out here and on the server, and forget per-account data on this device. */
    suspend fun logout() {
        try {
            api.logout()
        } catch (_: Exception) {
            // Offline: the server token expires on its own; the cookie is gone either way.
        }
        cookieJar.clear(SESSION_COOKIES)
        clearLastUser()
        clearPending()
        for (hook in signOutHooks) {
            try { hook.onSignedOut() } catch (e: Exception) { Log.e(TAG, "Sign-out hook failed", e) }
        }
        _authState.value = AuthState.Unauthenticated
    }

    // ── Google (Credential Manager ID token) ────────────────────────────────

    suspend fun signInWithGoogleIdToken(idToken: String): SignInResult {
        _signingIn.value = true
        try {
            val body = api.loginWithProvider(fields = mapOf("provider" to "google", "accesstoken" to idToken)).string()
            val response = decodeLogin(body)
            val user = parseUser(body)
            return when {
                user != null -> {
                    saveLastUser(user)
                    _authState.value = AuthState.Authenticated(user)
                    SignInResult.Success
                }
                response?.message != null -> SignInResult.Failed(response.message)
                else -> SignInResult.Failed("Google sign-in couldn't be verified. Please try again.")
            }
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
            val response = api.redeemSignInTicket(
                app = BuildConfig.APP_LOGIN_APP,
                ticket = ticket,
                verifier = verifier
            )
            response.body()?.close()
            response.errorBody()?.close()
            if (!response.isSuccessful) {
                return SignInResult.Failed("Sign-in didn't finish. Please try again.")
            }
            return when (checkSession()) {
                is AuthState.Authenticated -> SignInResult.Success
                else -> SignInResult.Failed("Sign-in didn't finish. Please try again.")
            }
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

    private fun parseUser(body: String): UserInfo? {
        val info = decodeLogin(body)?.myinfo ?: return null
        val name = listOf(info.name, info.nama, info.loginname, info.email).firstOrNull { !it.isNullOrBlank() }
            ?: return null
        return UserInfo(
            name = name,
            email = info.email?.takeUnless { it.endsWith("@ms.user") || it.endsWith("@discord.user") },
            picture = absoluteUrl(info.picture),
            provider = info.provider,
            providerPrefs = (info.providerprefs as? JsonObject)?.entries?.mapNotNull { (source, status) ->
                (status as? JsonPrimitive)?.content?.let { ProviderPref(source, it) }
            } ?: emptyList()
        )
    }

    private fun absoluteUrl(url: String?): String? = when {
        url.isNullOrBlank() -> null
        url.startsWith("https://") -> url
        url.startsWith("/") -> SITE_BASE_URL.trimEnd('/') + url
        else -> null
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
