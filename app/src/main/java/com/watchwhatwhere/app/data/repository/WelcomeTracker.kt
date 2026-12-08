package com.watchwhatwhere.app.data.repository

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull

/**
 * The welcome step of a new account (spec F12.5). The site says an account is new
 * (myinfo.is_new) once, in the first session reply after the account was made, and then forgets
 * it. A welcome is then pending for that account until it is shown and closed ([done]), it signs
 * out, or another account signs in. Memory only (decision D9): if the app is closed before it
 * shows, it doesn't come back. An account that was welcomed is never welcomed again in this run.
 */
class WelcomeTracker {

    private val _pending = MutableStateFlow<String?>(null)
    /** The account (its [accountKey]) waiting for its welcome step, or null. */
    val pending: StateFlow<String?> = _pending.asStateFlow()

    private val welcomed = HashSet<String>()

    /** A session reply named [account] (the signed-in account) and said whether it is [isNew]. */
    @Synchronized
    fun onSignedIn(account: String, isNew: Boolean) {
        val current = _pending.value
        when {
            isNew && account !in welcomed -> _pending.value = account
            // Another account is signed in now: the old one's welcome is dropped.
            current != null && current != account -> _pending.value = null
        }
    }

    /** The welcome step of [account] was closed (saved or skipped): it never comes back. */
    @Synchronized
    fun done(account: String) {
        welcomed += account
        if (_pending.value == account) _pending.value = null
    }

    /** Nobody is signed in any more: a pending welcome is dropped. */
    @Synchronized
    fun signedOut() {
        _pending.value = null
    }

    companion object {
        /** myinfo.is_new: the site sends true (a JSON boolean) only for a new account. */
        fun isNewAccount(value: JsonElement?): Boolean {
            val flag = value as? JsonPrimitive ?: return false
            return !flag.isString && flag.booleanOrNull == true
        }
    }
}
