package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.TagResponse
import com.watchwhatwhere.app.data.testJson
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

class SiteJsonTest {

    private inline fun <reified E : Throwable> assertThrows(block: () -> Unit): E {
        try {
            block()
        } catch (e: Throwable) {
            if (e is E) return e
            throw AssertionError("Expected ${E::class.simpleName}, got $e", e)
        }
        fail("Expected ${E::class.simpleName}")
        throw IllegalStateException()
    }

    // ── list blocks ────────────────────────────────────────────────────────

    @Test
    fun aMissingListIsAnEmptyListNotAnError() {
        // gettypejson.php / getprovjson.php / getprodjson.php echo {} when the list file is missing.
        val list = SiteJson.parseTitleList(testJson, "{}")
        assertTrue(list.items.isEmpty())
        assertEquals(0, list.rawCount)
        assertEquals(0, SiteJson.parseTitleList(testJson, " [] ").rawCount)
    }

    @Test
    fun wrappersAndPlainItemsAreRead() {
        val body = """[
            {"id":72909,"typa":"movie","nama":"A","data":{"id":72909,"nama":"A","typa":"movie","rating":1.5,
              "poster_path_small":"https://watchwhatwhere.com/cachedimagessmall/a.jpg","startYear":"1977","wu":[]}},
            {"id":5,"typa":"short","nama":"B","data":{"poster_path_small":"p.jpg"}},
            {"id":6,"nama":"C","typa":"video","startYear":""}
        ]"""
        val list = SiteJson.parseTitleList(testJson, body)
        assertEquals(3, list.rawCount)
        assertEquals(listOf(72909L, 5L, 6L), list.items.map { it.id })
        assertEquals("B", list.items[1].nama)            // from the wrapper when data lacks it
        assertEquals("p.jpg", list.items[1].posterPathSmall)
        assertEquals("C", list.items[2].displayTitle)    // a blank year isn't shown as "C ()"
    }

    @Test
    fun unreadableEntriesAreSkippedButAnUnreadableListIsAnError() {
        val list = SiteJson.parseTitleList(testJson, """[{"id":1,"nama":"A","typa":"movie"},{"nama":"no id"}]""")
        assertEquals(listOf(1L), list.items.map { it.id })
        assertEquals(2, list.rawCount)
        assertThrows<UnexpectedResponseException> { SiteJson.parseTitleList(testJson, """[{"x":1},{"y":2}]""") }
    }

    @Test
    fun repliesThatAreNotTheExpectedJsonAreErrors() {
        assertThrows<UnexpectedResponseException> { SiteJson.parseTitleList(testJson, "<html>Bad gateway</html>") }
        assertThrows<UnexpectedResponseException> { SiteJson.parseTitleList(testJson, "") }
        assertThrows<UnexpectedResponseException> { SiteJson.parseTitleList(testJson, """{"error":"x"}""") }
        assertThrows<UnexpectedResponseException> { SiteJson.actionReply("<html>Forbidden</html>") }
        assertThrows<UnexpectedResponseException> { SiteJson.parse("Error") }
        // A quoted string, a number and null are JSON (review get answers "[]" as a string).
        SiteJson.actionReply("\"[]\"")
        SiteJson.parse("12")
        SiteJson.parse("null")
    }

    @Test
    fun idsOfAList() {
        assertEquals(listOf(5L, 6L), SiteJson.parseIds("""[{"id":5,"nama":"a"},{"id":"6"},{"nama":"no id"}]"""))
        assertTrue(SiteJson.parseIds("{}").isEmpty())
    }

    // ── hidden / removed items ─────────────────────────────────────────────

    @Test
    fun theSitesErrorBodyIsRecognised() {
        assertTrue(SiteJson.isErrorBody(SiteJson.parse("""{"error":true,"a":1}""")))
        assertTrue(SiteJson.isErrorBody(SiteJson.parse("""{"error":"not found"}""")))
        assertFalse(SiteJson.isErrorBody(SiteJson.parse("""{"id":1,"nama":"A","typa":"movie"}""")))
        assertFalse(SiteJson.isErrorBody(SiteJson.parse("""{"error":false}""")))
        assertFalse(SiteJson.isErrorBody(SiteJson.parse("""{"error":null}""")))
        assertFalse(SiteJson.isErrorBody(SiteJson.parse("[]")))
    }

    // ── getdata.php action replies ─────────────────────────────────────────

    @Test
    fun refusalsCarryTheSitesMessage() {
        assertEquals(
            "Maximum of 10 share lists allowed",
            assertThrows<ServerMessageException> {
                SiteJson.actionReply("""{"success":false,"error":"Maximum of 10 share lists allowed"}""")
            }.message
        )
        assertEquals(
            "Invalid source",
            assertThrows<ServerMessageException> { SiteJson.actionReply("""{"success":false,"errors":["Invalid source"]}""") }.message
        )
        assertEquals(
            "Missing required fields",
            assertThrows<ServerMessageException> { SiteJson.actionReply("""{"error":"Missing required fields"}""") }.message
        )
        assertThrows<ServerMessageException> { SiteJson.actionReply("""{"success":false}""") }
    }

    @Test
    fun anEmptyReplyMeansSignedOut() {
        assertThrows<NotSignedInException> { SiteJson.actionReply("") }
        assertThrows<NotSignedInException> { SiteJson.actionReply("  \n") }
    }

    @Test
    fun acceptedRepliesComeBackParsed() {
        assertTrue(SiteJson.actionReply("""{"status":"updated"}""") is JsonObject)
        assertTrue(SiteJson.actionReply("""{"success":true,"list":{"id":"4","nama":"L"}}""") is JsonObject)
        assertTrue(SiteJson.actionReply("[]") is JsonArray)
    }

    @Test
    fun phpEmptyArraysForMapsAreEmptyMaps() {
        // provpref get with no preferences: {"success":true,"prefs":[]}
        val none = SiteJson.actionReply("""{"success":true,"prefs":[]}""") as JsonObject
        assertTrue(SiteJson.stringMap(none["prefs"]).isEmpty())
        val some = SiteJson.actionReply("""{"success":true,"prefs":{"netflix":"prio","hulu":"hide"}}""") as JsonObject
        assertEquals(mapOf("netflix" to "prio", "hulu" to "hide"), SiteJson.stringMap(some["prefs"]))
        assertTrue(SiteJson.stringMap(null).isEmpty())
    }

    @Test
    fun tagsDecodeIncludingTheNumericShareTimestamp() {
        val tags = testJson.decodeFromJsonElement(
            TagResponse.serializer(),
            SiteJson.actionReply("""{"vote":"up","list":"1700000000","star":"4","share":1732950000}""")
        )
        assertEquals("up", tags.vote)
        assertEquals("4", tags.star)
        assertEquals("1732950000", tags.share)
    }
}
