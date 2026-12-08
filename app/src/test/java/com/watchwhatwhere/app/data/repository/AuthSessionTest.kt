package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.AuthState
import com.watchwhatwhere.app.data.model.MyInfo
import com.watchwhatwhere.app.data.model.ProviderPref
import com.watchwhatwhere.app.data.model.UserInfo
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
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

    // ── the user's hash and list privacy (spec F11.6) ───────────────────

    @Test
    fun theUsersHashAndListPrivacyComeFromMyinfo() {
        val user = userInfoOf(
            MyInfo(
                id = "42", name = "Ann", email = "ann@example.com", hash = "5ade1931cf",
                watchprivacy = JsonPrimitive("0"), seenprivacy = JsonPrimitive("1")
            )
        )!!
        assertEquals("5ade1931cf", user.hash)
        assertTrue(user.watchPrivate)
        assertFalse(user.seenPrivate)
    }

    @Test
    fun listsArePublicUnlessTheSiteSaysZero() {
        // Absent, empty or anything but "0": public (the site's viewuserlist rule).
        val plain = userInfoOf(MyInfo(name = "Ann"))!!
        assertFalse(plain.watchPrivate)
        assertFalse(plain.seenPrivate)
        assertEquals(null, plain.hash)
        val odd = userInfoOf(MyInfo(name = "Ann", watchprivacy = JsonPrimitive(""), seenprivacy = JsonNull))!!
        assertFalse(odd.watchPrivate)
        assertFalse(odd.seenPrivate)
        // A number 0 is "0" too.
        assertTrue(userInfoOf(MyInfo(name = "Ann", seenprivacy = JsonPrimitive(0)))!!.seenPrivate)
    }

    @Test
    fun aHashThatIsntOneIsDropped() {
        assertEquals(null, userInfoOf(MyInfo(name = "Ann", hash = "../x"))!!.hash)
        assertEquals(null, userInfoOf(MyInfo(name = "Ann", hash = ""))!!.hash)
        // Nobody named: no user.
        assertEquals(null, userInfoOf(MyInfo(hash = "5ade1931cf")))
    }

    @Test
    fun theHashAndPrivacyDontChangeWhoTheAccountIs() {
        val carol = UserInfo(name = "Carol", id = "42")
        assertEquals(accountKey(carol), accountKey(carol.copy(hash = "5ade1931cf", watchPrivate = true)))
    }

    // ── the site's placeholder emails ────────────────────────────────────

    @Test
    fun placeholderEmailsAreNeverTheAccountsEmail() {
        assertTrue(isPlaceholderEmail("1b2c@ms.user"))
        assertTrue(isPlaceholderEmail("1234567890@discord.user"))
        assertTrue(isPlaceholderEmail("0f3a9c@apple.user"))
        assertTrue(isPlaceholderEmail(" 0F3A9C@Apple.User "))
        assertFalse(isPlaceholderEmail("ann@example.com"))
        assertFalse(isPlaceholderEmail("ann@apple.com"))
        for (email in listOf("1b2c@ms.user", "1234567890@discord.user", "0f3a9c@apple.user")) {
            assertEquals(null, userInfoOf(MyInfo(id = "42", name = "Ann", email = email))!!.email)
        }
        assertEquals("ann@example.com", userInfoOf(MyInfo(id = "42", name = "Ann", email = "ann@example.com"))!!.email)
    }
}
