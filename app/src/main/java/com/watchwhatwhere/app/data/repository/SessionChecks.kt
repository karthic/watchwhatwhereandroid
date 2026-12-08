package com.watchwhatwhere.app.data.repository

import android.os.SystemClock
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock

/**
 * When the app asks the server again who is signed in and fetches the config again (spec F1.1,
 * the iPhone's values): the session when the last answered check is [SESSION_INTERVAL_MS] old
 * or more, or at once when the last check failed; the config when its last refresh is
 * [CONFIG_INTERVAL_MS] old or more. Times are [SystemClock.elapsedRealtime] values, so a changed
 * phone clock can't skip or repeat a check. Rotation also brings the app "to the front": these
 * rules make that free.
 */
object SessionCheckPolicy {
    const val SESSION_INTERVAL_MS = 5 * 60 * 1000L
    const val CONFIG_INTERVAL_MS = 15 * 60 * 1000L

    /** Network changes this close to the previous one are the same change (Wi-Fi to mobile...). */
    const val NETWORK_BACK_QUIET_MS = 2_000L

    data class Decision(val checkSession: Boolean, val refreshConfig: Boolean)

    /**
     * What to do when the app comes to the front at [now]. [lastSuccessAt]: when the server last
     * answered a session check (null: never in this run); [lastFailed]: the last check couldn't
     * reach the server; [lastConfigAt]: when the config was last fetched (null: never).
     */
    fun decide(now: Long, lastSuccessAt: Long?, lastFailed: Boolean, lastConfigAt: Long?): Decision = Decision(
        checkSession = lastFailed || isDue(now, lastSuccessAt, SESSION_INTERVAL_MS),
        refreshConfig = isDue(now, lastConfigAt, CONFIG_INTERVAL_MS)
    )

    /**
     * The network came back at [now]; the previous time it came back was [previousAt]. False when
     * that was less than [NETWORK_BACK_QUIET_MS] ago: one check per change.
     */
    fun isNewNetworkBack(now: Long, previousAt: Long?): Boolean =
        previousAt == null || now - previousAt !in 0 until NETWORK_BACK_QUIET_MS

    /** Due when never done, [interval] or more ago, or the clock went backwards. */
    private fun isDue(now: Long, last: Long?, interval: Long): Boolean = last == null || now - last !in 0 until interval
}

/** What a confirming session check found (spec F1.3). */
sealed interface SessionConfirmation {
    /** The server still knows the session: the request failed for another reason. */
    data object SignedIn : SessionConfirmation

    /** The session ended: the app has moved to signed out. */
    data object SignedOut : SessionConfirmation

    /** The check itself couldn't be done ([error]: offline, timeout, server trouble). */
    data class Failed(val error: Exception) : SessionConfirmation
}

/**
 * A signed-in-only request got the site's "nobody is signed in" reply (an empty body). The
 * repository asks this before telling the user anything: an empty reply can also mean the site
 * doesn't run that function right now (the c0 report outage), and then "signed out" would be
 * wrong. Implemented by [AuthRepository].
 */
interface SessionProbe {
    /**
     * Confirms with a session check (checks within 30 s of the previous one share its result)
     * and returns the error to report: [NotSignedInException] when the session ended (the app
     * moved to signed out, so the account's screens close), [ActionUnavailableException] when the
     * user is still signed in, or the check's own error (network, HTTP) when it couldn't be done.
     */
    suspend fun confirmNoSession(): Exception
}

/**
 * Runs confirming session checks one at a time; a call within [reuseMs] of the last check gets
 * its result instead of a new check, so a screen full of failing requests causes one check.
 */
class SessionConfirmer(
    private val clock: () -> Long = SystemClock::elapsedRealtime,
    private val reuseMs: Long = REUSE_MS
) {
    private val mutex = Mutex()
    @Volatile private var lastAt: Long = 0L
    @Volatile private var lastOutcome: SessionConfirmation? = null

    suspend fun confirm(check: suspend () -> SessionConfirmation): SessionConfirmation = mutex.withLock {
        val previous = lastOutcome
        if (previous != null && clock() - lastAt in 0 until reuseMs) return@withLock previous
        val outcome = check()
        lastAt = clock()
        lastOutcome = outcome
        outcome
    }

    /** Forget the last result (someone signed in or out: it was about another session). */
    fun reset() {
        lastOutcome = null
    }

    companion object {
        const val REUSE_MS = 30_000L
    }
}
