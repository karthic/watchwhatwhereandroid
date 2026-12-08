package com.watchwhatwhere.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Edit profile's requests and replies (spec F12.1), from getdata.php getData::profile. */
class ProfileSettingsTest {

    // ── getprofile / updateprofile replies ───────────────────────────────

    @Test
    fun aFullProfileIsRead() {
        val settings = ProfileSettingsJson.settings(
            """{"success":true,"profile":{"email":"ann@example.com","userid":42,"name":"Ann G.",
               "profilename":"Ann","fixedname":"yes","watchprivacy":"0","seenprivacy":"1","emailoptin":"0",
               "defaultshare":"12","provider":"google","avatar_image":"/img/useravatars/a/b/c.png?v=1",
               "custom_picture":"/uploads/profiles/42.jpg?v=1733000000",
               "provider_picture":"https://lh3.googleusercontent.com/a/photo"}}"""
        )
        assertEquals(
            ProfileSettings(
                name = "Ann",
                email = "ann@example.com",
                provider = "google",
                pictureUrl = "https://watchwhatwhere.com/uploads/profiles/42.jpg?v=1733000000",
                watchPublic = false,
                seenPublic = true,
                emailOptIn = false
            ),
            settings
        )
    }

    @Test
    fun absentValuesAreWhatTheWebsiteShows() {
        // Public watch and seen lists, subscribed to emails; no name, photo or provider.
        val settings = ProfileSettingsJson.settings("""{"success":true,"profile":{"email":"ann@example.com","userid":"42"}}""")
        assertTrue(settings.watchPublic)
        assertTrue(settings.seenPublic)
        assertTrue(settings.emailOptIn)
        assertNull(settings.name)
        assertNull(settings.pictureUrl)
        assertNull(settings.provider)
    }

    @Test
    fun onlyOneIsOnAsOnTheWebsite() {
        // profile.js: checked only when the value is "1" (a number 1 is the same text).
        val settings = ProfileSettingsJson.settings(
            """{"success":true,"profile":{"watchprivacy":1,"seenprivacy":"yes","emailoptin":""}}"""
        )
        assertTrue(settings.watchPublic)
        assertFalse(settings.seenPublic)
        // An empty value counts as absent.
        assertTrue(settings.emailOptIn)
    }

    @Test
    fun theNameIsTheProfileNameElseTheName() {
        assertEquals("Ann G.", ProfileSettingsJson.settings("""{"success":true,"profile":{"name":"Ann G.","profilename":"  "}}""").name)
        assertEquals("Ann", ProfileSettingsJson.settings("""{"success":true,"profile":{"name":"Ann G.","profilename":" Ann "}}""").name)
    }

    @Test
    fun thePhotoIsTheUploadElseTheProvidersElseNone() {
        val provider = ProfileSettingsJson.settings(
            """{"success":true,"profile":{"provider_picture":"https://cdn.discordapp.com/avatars/1/2.png"}}"""
        )
        assertEquals("https://cdn.discordapp.com/avatars/1/2.png", provider.pictureUrl)
        // Only https: a plain http photo is not loaded.
        assertNull(ProfileSettingsJson.settings("""{"success":true,"profile":{"provider_picture":"http://x.example/p.png"}}""").pictureUrl)
        assertNull(ProfileSettingsJson.settings("""{"success":true,"profile":{"custom_picture":""}}""").pictureUrl)
    }

    @Test
    fun placeholderEmailsAreNotShown() {
        for (address in listOf("0f3a@apple.user", "abc-123@ms.user", "1234@discord.user", "X@Apple.User")) {
            val settings = ProfileSettingsJson.settings("""{"success":true,"profile":{"email":"$address","provider":"apple"}}""")
            assertNull(address, settings.email)
            // The provider line stays.
            assertEquals("apple", settings.provider)
        }
        assertEquals("ann@example.com", ProfileSettingsJson.settings("""{"success":true,"profile":{"email":"ann@example.com"}}""").email)
    }

    @Test
    fun anEmptyMapProfileIsAnEmptyProfile() {
        val settings = ProfileSettingsJson.settings("""{"success":true,"profile":[]}""")
        assertTrue(settings.watchPublic)
        assertNull(settings.email)
    }

    @Test
    fun aRefusalJoinsEveryReason() {
        val error = refusalOf("""{"success":false,"errors":["Name cannot be empty","Image must be under 500KB"]}""")
        assertEquals("Name cannot be empty, Image must be under 500KB", error.userMessage())
        assertEquals("File is not a valid image", refusalOf("""{"success":false,"errors":["File is not a valid image"]}""").message)
        assertEquals("Server error", refusalOf("""{"success":false,"error":"Server error"}""").message)
        assertEquals("Server error", refusalOf("""{"error":"Server error"}""").message)
        assertEquals(ProfileSettingsJson.REFUSED, refusalOf("""{"success":false}""").message)
    }

    @Test
    fun anEmptyReplyIsNobodySignedIn() {
        for (body in listOf("", "  \n")) {
            try {
                ProfileSettingsJson.settings(body)
                fail("an empty reply is not a profile")
            } catch (_: NotSignedInException) {
            }
        }
    }

    @Test
    fun anythingElseIsUnexpected() {
        for (body in listOf("<html>", "[]", "true", """{"success":true}""", """{"success":true,"profile":"x"}""")) {
            try {
                ProfileSettingsJson.settings(body)
                fail("$body is not a profile")
            } catch (_: UnexpectedResponseException) {
            }
        }
    }

    // ── the form and the request ─────────────────────────────────────────

    @Test
    fun saveSendsEveryField() {
        val form = ProfileForm(name = "  Ann  ", watchPublic = false, seenPublic = true, emailOptIn = true)
        assertEquals(
            mapOf(
                "func" to "profile", "do" to "get", "dowhat" to "updateprofile", "profilename" to "Ann",
                "watchprivacy" to "0", "seenprivacy" to "1", "emailoptin" to "1"
            ),
            ProfileSettingsJson.updateFields(form, photoBase64 = null)
        )
    }

    @Test
    fun aPickedPhotoIsSentToo() {
        val form = ProfileForm(name = "Ann", watchPublic = true, seenPublic = false, emailOptIn = false)
        val fields = ProfileSettingsJson.updateFields(form, photoBase64 = "/9j/4AAQSkZJRg==")
        assertEquals("/9j/4AAQSkZJRg==", fields["profileimage"])
        assertEquals("1", fields["watchprivacy"])
        assertEquals("0", fields["seenprivacy"])
        assertEquals("0", fields["emailoptin"])
        assertFalse("profileimage" in ProfileSettingsJson.updateFields(form, photoBase64 = ""))
    }

    @Test
    fun theFormStartsFromTheSettings() {
        val settings = ProfileSettings(
            name = null, email = null, provider = null, pictureUrl = null,
            watchPublic = true, seenPublic = false, emailOptIn = true
        )
        // No name on the site: the signed-in name.
        assertEquals(ProfileForm("Ann", watchPublic = true, seenPublic = false, emailOptIn = true), settings.form("Ann"))
        assertEquals("Bo", settings.copy(name = "Bo").form("Ann").name)
    }

    @Test
    fun onlyRealChangesCount() {
        val saved = ProfileForm("Ann", watchPublic = true, seenPublic = true, emailOptIn = true)
        assertFalse(saved.copy(name = " Ann ").differsFrom(saved))
        assertTrue(saved.copy(name = "Anne").differsFrom(saved))
        assertTrue(saved.copy(watchPublic = false).differsFrom(saved))
        assertTrue(saved.copy(seenPublic = false).differsFrom(saved))
        assertTrue(saved.copy(emailOptIn = false).differsFrom(saved))
        assertTrue(saved.copy(name = "   ").nameIsBlank)
    }

    @Test
    fun theNameIsOneLineOfAtMostAHundredCharacters() {
        assertEquals("Ann Lee", ProfileSettingsJson.cleanName("Ann\nLee"))
        // Each line break or tab is a space.
        assertEquals("a b  c", ProfileSettingsJson.cleanName("a\tb\r\nc"))
        val long = "x".repeat(120)
        assertEquals(100, ProfileSettingsJson.cleanName(long).length)
        // The site counts characters (mb_strlen): an emoji is one, and is never cut in half.
        val emoji = "🍿"
        val name = emoji.repeat(101)
        val cut = ProfileSettingsJson.cleanName(name)
        assertEquals(100, ProfileSettingsJson.nameLength(cut))
        assertEquals(emoji.repeat(100), cut)
        assertEquals(3, ProfileSettingsJson.nameLength("A${emoji}B"))
    }

    private fun refusalOf(body: String): ServerMessageException = try {
        ProfileSettingsJson.settings(body)
        throw AssertionError("$body is a refusal")
    } catch (e: ServerMessageException) {
        e
    }
}
