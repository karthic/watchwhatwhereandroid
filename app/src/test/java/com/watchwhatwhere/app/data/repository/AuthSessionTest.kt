package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.ProviderPref
import com.watchwhatwhere.app.data.model.UserInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** The session rules in AuthRepository.kt: what a session check may clear, and who is who. */
class AuthSessionTest {

    private val alice = UserInfo(name = "Alice", email = "alice@example.com", provider = "google")

    @Test
    fun aNoSessionAnswerClearsOnlyTheSessionItWasAbout() {
        assertTrue(noSessionAnswerApplies(sent = "abc", current = "abc"))
        assertTrue(noSessionAnswerApplies(sent = null, current = null))
        // Gone or expired meanwhile: nothing newer to keep.
        assertTrue(noSessionAnswerApplies(sent = "abc", current = null))
        // A sign-in finished while the check was out (the startup check sent no cookie, or the
        // old one): its new session must stay.
        assertFalse(noSessionAnswerApplies(sent = null, current = "new"))
        assertFalse(noSessionAnswerApplies(sent = "abc", current = "new"))
    }

    @Test
    fun anEndedSessionForgetsTheAccountOnlyIfThereWasOne() {
        assertTrue(accountEnded(AuthState.Authenticated(alice), rememberedUser = false))
        assertTrue(accountEnded(AuthState.Authenticated(alice, offline = true), rememberedUser = true))
        // Startup (state not known yet) with an account remembered from the last run.
        assertTrue(accountEnded(AuthState.Unknown, rememberedUser = true))
        assertFalse(accountEnded(AuthState.Unknown, rememberedUser = false))
        assertFalse(accountEnded(AuthState.Unauthenticated, rememberedUser = false))
    }

    @Test
    fun theAccountKeyFollowsTheAccountNotItsDetails() {
        val key = accountKey(alice)
        assertEquals(key, accountKey(alice.copy(name = "Alice B.")))
        assertEquals(key, accountKey(alice.copy(picture = "https://watchwhatwhere.com/p.jpg")))
        assertEquals(key, accountKey(alice.copy(providerPrefs = listOf(ProviderPref("netflix", "prio")))))
        assertNotEquals(key, accountKey(alice.copy(email = "bob@example.com")))
    }

    @Test
    fun accountsWithoutARealEmailAreKnownByName() {
        // Microsoft and Discord accounts: the site's placeholder email is not kept.
        val ms = UserInfo(name = "Carol", email = null, provider = "microsoft")
        assertEquals(accountKey(ms), accountKey(ms.copy(picture = "https://watchwhatwhere.com/c.jpg")))
        assertNotEquals(accountKey(ms), accountKey(ms.copy(name = "Dave")))
        // A name that looks like an email is not mixed up with that email's account.
        assertNotEquals(accountKey(alice), accountKey(UserInfo(name = "alice@example.com")))
    }

    @Test
    fun theSitesAccountIdWinsWhenThereIsOne() {
        val carol = UserInfo(name = "Carol", id = "42", provider = "discord")
        // Renamed on the site: still the same account.
        assertEquals(accountKey(carol), accountKey(carol.copy(name = "Carol D.")))
        assertEquals(accountKey(carol), accountKey(carol.copy(email = "carol@example.com")))
        assertNotEquals(accountKey(carol), accountKey(carol.copy(id = "43")))
        // An id never matches an email or a name that happens to look the same.
        assertNotEquals(accountKey(carol), accountKey(UserInfo(name = "42")))
        assertNotEquals(accountKey(carol), accountKey(UserInfo(name = "x", email = "42")))
    }
}
