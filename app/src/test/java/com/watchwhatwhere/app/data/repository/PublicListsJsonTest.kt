package com.watchwhatwhere.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Spec F11.1, F11.7: reading the four public list replies, their refusals and odd shapes. */
class PublicListsJsonTest {

    private val listHash = "b53702132c86e32c31138c8af6aa42e5"

    private inline fun <reified E : Throwable> failsWith(block: () -> Unit): E {
        try {
            block()
        } catch (e: Throwable) {
            if (e is E) return e
            fail("Expected ${E::class.simpleName}, got $e")
        }
        fail("Expected ${E::class.simpleName}, nothing was thrown")
        throw AssertionError()
    }

    // ── Community Lists (getpubliclists.php) ────────────────────────────

    @Test
    fun communityListsAreRead() {
        val page = PublicListsJson.communityLists(
            """{"success":true,"lists":[
                {"nama":"My Shares","hash":"$listHash","updated_at":1796284931,"item_count":1,
                 "owner":{"name":"Sam","picture":"","hash":"53dedb8f6c"}},
                {"nama":"Picks","hash":"f8a7a4db6bb36158b6e72ff03da8daa9","updated_at":"1796155347","item_count":"9",
                 "owner":{"name":"Ann","picture":"/uploads/profiles/27.jpg?v=1773100682","hash":"5ade1931cf"}}
            ],"total":22,"page":1,"pages":1}""",
            requestedPage = 1
        )
        assertEquals(1, page.page)
        assertEquals(1, page.pages)
        assertEquals(2, page.lists.size)
        val first = page.lists[0]
        assertEquals("My Shares", first.nama)
        assertEquals(listHash, first.hash)
        assertEquals(1796284931L, first.updatedAt)
        assertEquals(1, first.itemCount)
        assertEquals("Sam", first.owner.name)
        assertNull(first.owner.pictureUrl)
        assertEquals("53dedb8f6c", first.owner.hash)
        // PDO strings are numbers too; a site-relative photo is made absolute.
        val second = page.lists[1]
        assertEquals(1796155347L, second.updatedAt)
        assertEquals(9, second.itemCount)
        assertEquals("https://watchwhatwhere.com/uploads/profiles/27.jpg?v=1773100682", second.owner.pictureUrl)
    }

    @Test
    fun phpFloatsAndMissingFieldsAreRead() {
        // ceil() is a float in PHP: "pages":3.0.
        val page = PublicListsJson.communityLists(
            """{"success":true,"lists":[{"hash":"abc123"},{"nama":"No hash"},{"nama":"Bad","hash":"ABC"},5],"page":"2","pages":3.0}""",
            requestedPage = 2
        )
        assertEquals(2, page.page)
        assertEquals(3, page.pages)
        // Lists without a usable hash can't be opened: left out.
        assertEquals(listOf("abc123"), page.lists.map { it.hash })
        val list = page.lists.single()
        assertEquals("", list.nama)
        assertEquals(0L, list.updatedAt)
        assertEquals(0, list.itemCount)
        assertEquals("", list.owner.name)
        assertEquals("", list.owner.hash)
        // No page number: the one asked for.
        assertEquals(4, PublicListsJson.communityLists("""{"success":true,"lists":[]}""", requestedPage = 4).page)
    }

    @Test
    fun aFailedCommunityPageSaysSo() {
        val e = failsWith<ServerMessageException> {
            PublicListsJson.communityLists("""{"success":false,"error":"Server error"}""", 1)
        }
        assertEquals("Couldn't load the lists. Please try again later.", e.userMessage())
        failsWith<UnexpectedResponseException> { PublicListsJson.communityLists("", 1) }
        failsWith<UnexpectedResponseException> { PublicListsJson.communityLists("[]", 1) }
        failsWith<UnexpectedResponseException> { PublicListsJson.communityLists("<html>", 1) }
    }

    @Test
    fun photosAreHttpsOnly() {
        assertNull(PublicListsJson.pictureUrl(""))
        assertNull(PublicListsJson.pictureUrl(null))
        assertNull(PublicListsJson.pictureUrl("http://example.com/a.jpg"))
        assertEquals("https://lh3.googleusercontent.com/a/x", PublicListsJson.pictureUrl("https://lh3.googleusercontent.com/a/x"))
        assertEquals("https://cdn.example.com/a.jpg", PublicListsJson.pictureUrl("//cdn.example.com/a.jpg"))
        assertEquals("https://watchwhatwhere.com/uploads/profiles/7.jpg?v=1", PublicListsJson.pictureUrl("/uploads/profiles/7.jpg?v=1"))
    }

    // ── public profile (getpublicprofile.php) ───────────────────────────

    @Test
    fun aProfileIsRead() {
        val profile = PublicListsJson.publicProfile(
            """{"success":true,"name":"Ann","picture":"/uploads/profiles/27.jpg?v=1","hash":"5ade1931cf",
                "watchlistPublic":true,"seenlistPublic":false,"watchCount":12,"seenCount":"0",
                "lists":[{"nama":"Picks","hash":"$listHash","updated_at":1796155347,"item_count":4},
                         {"nama":"Broken"}]}""",
            requestedHash = "5ade1931cf"
        )
        assertEquals("Ann", profile.name)
        assertEquals("https://watchwhatwhere.com/uploads/profiles/27.jpg?v=1", profile.pictureUrl)
        assertEquals("5ade1931cf", profile.hash)
        assertTrue(profile.watchlistPublic)
        assertFalse(profile.seenlistPublic)
        assertEquals(12, profile.watchCount)
        assertEquals(0, profile.seenCount)
        assertEquals(1, profile.lists.size)
        assertEquals("Picks", profile.lists[0].nama)
        assertEquals(4, profile.lists[0].itemCount)
        assertEquals(1796155347L, profile.lists[0].updatedAt)
    }

    @Test
    fun aProfileWithMissingFieldsHasNothingPublic() {
        val profile = PublicListsJson.publicProfile("""{"success":true}""", requestedHash = "5ade1931cf")
        assertEquals("", profile.name)
        assertNull(profile.pictureUrl)
        assertEquals("5ade1931cf", profile.hash)
        assertFalse(profile.watchlistPublic)
        assertFalse(profile.seenlistPublic)
        assertTrue(profile.lists.isEmpty())
    }

    @Test
    fun aRefusedProfileCarriesTheSitesText() {
        for (text in listOf("User not found", "Missing user hash")) {
            val e = failsWith<ServerMessageException> { PublicListsJson.publicProfile("""{"error":"$text"}""", "x") }
            assertEquals(text, e.userMessage())
        }
        val e = failsWith<ServerMessageException> {
            PublicListsJson.publicProfile("""{"success":false,"error":"Server error"}""", "x")
        }
        assertEquals("Server error", e.userMessage())
        val bare = failsWith<ServerMessageException> { PublicListsJson.publicProfile("""{"success":false}""", "x") }
        assertEquals("User not found", bare.userMessage())
        failsWith<UnexpectedResponseException> { PublicListsJson.publicProfile("", "x") }
    }

    // ── list page (getdata.php viewlist) ────────────────────────────────

    @Test
    fun aListPageIsRead() {
        val page = PublicListsJson.viewList(
            """{"success":true,"list":{"nama":"Picks","owner":"Ann","ownerHash":"5ade1931cf","privacy":"link"},
                "items":[
                  {"id":"1443950","nama":"All In","startYear":"2019","poster_path_small":"https://watchwhatwhere.com/cachedimagessmall/a.jpg","wu":["free","sub"],"owner_vote":"up","owner_list":true,"owner_seen":true,"owner_review":true},
                  {"id":8627357,"nama":"True Justice","startYear":2010,"owner_vote":"down"},
                  {"id":"8627357","nama":"Again"},
                  {"nama":"No id"},
                  {"id":"55","nama":"55","owner_vote":"meh","owner_list":false}
                ]}"""
        )
        assertEquals("Picks", page.name)
        assertEquals("Ann", page.owner)
        assertEquals("5ade1931cf", page.ownerHash)
        assertEquals("link", page.privacy)
        assertEquals(listOf(1443950L, 8627357L, 55L), page.items.map { it.id })
        val first = page.items[0]
        assertEquals("All In (2019)", first.displayTitle)
        assertTrue(first.isFree)
        assertEquals("up", first.ownerVote)
        assertTrue(first.ownerList && first.ownerSeen && first.ownerReview)
        assertEquals("https://watchwhatwhere.com/cachedimagessmall/a.jpg", first.posterUrl)
        val second = page.items[1]
        assertEquals("True Justice (2010)", second.displayTitle)
        assertEquals("down", second.ownerVote)
        assertFalse(second.ownerList)
        // An unknown vote is no badge.
        assertNull(page.items[2].ownerVote)
    }

    @Test
    fun aListPageWithMissingPartsIsEmpty() {
        val page = PublicListsJson.viewList("""{"success":true}""")
        assertEquals("", page.name)
        assertEquals("", page.ownerHash)
        assertTrue(page.items.isEmpty())
        // A hash that isn't one gives no profile link.
        assertEquals("", PublicListsJson.viewList("""{"success":true,"list":{"ownerHash":"<b>"}}""").ownerHash)
    }

    @Test
    fun aRefusedListPageCarriesTheSitesText() {
        for (text in listOf("Missing hash", "List not found", "This list is private")) {
            val e = failsWith<ServerMessageException> { PublicListsJson.viewList("""{"success":false,"error":"$text"}""") }
            assertEquals(text, e.userMessage())
        }
        val bare = failsWith<ServerMessageException> { PublicListsJson.viewList("""{"success":false}""") }
        assertEquals("This list could not be found or is private.", bare.userMessage())
        // Neither a success nor a reason.
        failsWith<ServerMessageException> { PublicListsJson.viewList("{}") }
    }

    @Test
    fun anEmptyPublicReplyIsUnavailableNotSignedOut() {
        // Spec §1.3: viewlist and viewuserlist need no account, so "" is never a sign-out.
        val list = failsWith<ContentUnavailableException> { PublicListsJson.viewList("") }
        assertEquals("The site couldn't load this right now. Please try again later.", list.userMessage())
        failsWith<ContentUnavailableException> { PublicListsJson.viewList("  \n") }
        failsWith<ContentUnavailableException> { PublicListsJson.viewUserList("") }
    }

    // ── public watch/seen list (getdata.php viewuserlist) ───────────────

    @Test
    fun aPublicUserListIsRead() {
        val list = PublicListsJson.viewUserList(
            """{"name":"Ann","items":[{"id":"12","nama":"Heat","startYear":"1995","owner_seen":true}],"updated":"1796155347"}"""
        )
        assertEquals("Ann", list.name)
        assertEquals(listOf(12L), list.items.map { it.id })
        assertTrue(list.items[0].ownerSeen)
        assertEquals(1796155347L, list.updated)
    }

    @Test
    fun aPublicUserListWithoutNameOrTimeUsesTheDefaults() {
        val list = PublicListsJson.viewUserList("""{"name":"","items":[],"updated":null}""")
        assertEquals("User", list.name)
        assertTrue(list.items.isEmpty())
        assertNull(list.updated)
        assertNull(PublicListsJson.viewUserList("""{"name":"Ann","updated":0}""").updated)
    }

    @Test
    fun aRefusedPublicUserListCarriesTheSitesText() {
        for (text in listOf("Invalid request", "User not found", "This list is private")) {
            val e = failsWith<ServerMessageException> { PublicListsJson.viewUserList("""{"error":"$text"}""") }
            assertEquals(text, e.userMessage())
        }
        val bare = failsWith<ServerMessageException> { PublicListsJson.viewUserList("""{"error":true}""") }
        assertEquals("This list is private or does not exist", bare.userMessage())
        failsWith<UnexpectedResponseException> { PublicListsJson.viewUserList("[]") }
    }
}
