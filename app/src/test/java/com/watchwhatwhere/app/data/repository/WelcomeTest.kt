package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.LoginCheckResponse
import com.watchwhatwhere.app.data.testJson
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F12.5: the welcome step of a new account, pending once, and what it saves. */
class WelcomeTest {

    @Test
    fun aNewAccountsWelcomeIsPendingOnce() {
        val tracker = WelcomeTracker()
        tracker.onSignedIn("id:1", isNew = false)
        assertNull(tracker.pending.value)
        tracker.onSignedIn("id:1", isNew = true)
        assertEquals("id:1", tracker.pending.value)
        // The next session check (the site forgot the flag) keeps it pending until it is shown.
        tracker.onSignedIn("id:1", isNew = false)
        assertEquals("id:1", tracker.pending.value)
        tracker.done("id:1")
        assertNull(tracker.pending.value)
        // Never again for that account in this run, even if a reply said so again.
        tracker.onSignedIn("id:1", isNew = true)
        assertNull(tracker.pending.value)
    }

    @Test
    fun signingOutOrAnotherAccountDropsIt() {
        val tracker = WelcomeTracker()
        tracker.onSignedIn("id:1", isNew = true)
        tracker.signedOut()
        assertNull(tracker.pending.value)

        tracker.onSignedIn("id:2", isNew = true)
        tracker.onSignedIn("id:3", isNew = false)
        assertNull(tracker.pending.value)

        // A new account after one that was welcomed.
        tracker.done("id:3")
        tracker.onSignedIn("id:4", isNew = true)
        assertEquals("id:4", tracker.pending.value)
    }

    @Test
    fun onlyTheJsonTrueMeansNew() {
        assertTrue(WelcomeTracker.isNewAccount(JsonPrimitive(true)))
        assertFalse(WelcomeTracker.isNewAccount(JsonPrimitive(false)))
        assertFalse(WelcomeTracker.isNewAccount(JsonPrimitive("true")))
        assertFalse(WelcomeTracker.isNewAccount(JsonPrimitive(1)))
        assertFalse(WelcomeTracker.isNewAccount(JsonNull))
        assertFalse(WelcomeTracker.isNewAccount(null))
    }

    @Test
    fun theSessionReplyCarriesTheFlag() {
        val reply = testJson.decodeFromString(
            LoginCheckResponse.serializer(),
            """{"myinfo": {"id": "42", "name": "Ann", "is_new": true, "providerPrefs": [], "userLists": []}, "servertime": 1}"""
        )
        assertTrue(WelcomeTracker.isNewAccount(reply.myinfo?.isNew))
        val later = testJson.decodeFromString(
            LoginCheckResponse.serializer(),
            """{"myinfo": {"id": "42", "name": "Ann", "providerPrefs": {}}}"""
        )
        assertFalse(WelcomeTracker.isNewAccount(later.myinfo?.isNew))
    }

    @Test
    fun theWelcomeSavesTheNameAndEmailChoiceOnly() {
        assertEquals(
            mapOf(
                "func" to "profile",
                "do" to "get",
                "dowhat" to "updateprofile",
                "profilename" to "Ann Lee",
                "emailoptin" to "1"
            ),
            ProfileSettingsJson.welcomeFields(" Ann Lee ", emailOptIn = true, photoBase64 = null)
        )
        val withPhoto = ProfileSettingsJson.welcomeFields("Ann", emailOptIn = false, photoBase64 = "/9j/4AAQ")
        assertEquals("0", withPhoto["emailoptin"])
        assertEquals("/9j/4AAQ", withPhoto["profileimage"])
        // No privacy fields, as on the website: the lists keep what they have.
        assertFalse(withPhoto.containsKey("watchprivacy"))
        assertFalse(withPhoto.containsKey("seenprivacy"))
    }

    @Test
    fun aBlankNameIsSavedAsUser() {
        assertEquals("User", ProfileSettingsJson.welcomeFields("   ", emailOptIn = true, photoBase64 = null)["profilename"])
        assertEquals("User", ProfileSettingsJson.welcomeFields("", emailOptIn = true, photoBase64 = "")["profilename"])
        assertFalse(ProfileSettingsJson.welcomeFields("", emailOptIn = true, photoBase64 = "").containsKey("profileimage"))
    }
}
