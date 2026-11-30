package com.watchwhatwhere.app.data.model

import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.JsonElement

/**
 * Auth state exposed to the UI.
 */
sealed class AuthState {
    /** Not known yet (startup, before the first session check). */
    object Unknown : AuthState()
    object Unauthenticated : AuthState()
    /** [offline] = shown from the last known session because the server couldn't be reached. */
    data class Authenticated(val user: UserInfo, val offline: Boolean = false) : AuthState()
}

/** Outcome of a sign-in attempt, for the login screen. */
sealed class SignInResult {
    object Success : SignInResult()
    object Cancelled : SignInResult()
    data class Failed(val message: String) : SignInResult()
}

/**
 * Minimal user info extracted from the login session check.
 */
@Serializable
data class UserInfo(
    val name: String,
    val email: String? = null,
    /** Absolute URL (custom profile images come from the server as site-relative paths). */
    val picture: String? = null,
    val provider: String? = null,
    val providerPrefs: List<ProviderPref> = emptyList()
)

/**
 * Response from POST /inputs/getdata.php with func=login, do=get.
 * Signed in: { "myinfo": { ... } }. Not signed in: an empty body.
 * A refused provider login: { "error": "<code>", "message": "<text for the user>" }.
 */
@Serializable
data class LoginCheckResponse(
    val myinfo: MyInfo? = null,
    val error: String? = null,
    val message: String? = null
)

@Serializable
data class MyInfo(
    val id: String? = null,
    val loginname: String? = null,
    val name: String? = null,
    val nama: String? = null,
    val email: String? = null,
    val picture: String? = null,
    val provider: String? = null,
    val level: String? = null,
    val hash: String? = null,
    val defaultshare: String? = null,
    @SerialName("providerPrefs")
    val providerprefs: JsonElement? = null
)

@Serializable
data class ProviderPref(
    val source: String,
    val status: String // "prio" or "hide"
)

@Serializable
data class Provider(
    val source: String,
    val viewcost: String? = null,
    val logo: String? = null,
    val label: String? = null
)

@Serializable
data class ProviderPrefsResponse(
    val success: Boolean? = null,
    val prefs: Map<String, String>? = null
)
