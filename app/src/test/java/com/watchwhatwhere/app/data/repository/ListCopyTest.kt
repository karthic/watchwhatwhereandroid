package com.watchwhatwhere.app.data.repository

import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Test

/** Spec F10.6: Copy titles in sends only a list's hash, and says how many titles came in. */
class ListCopyTest {

    private val hash = "3f2a9c0d41e5b6a7c8d9e0f1a2b3c4d5"

    private fun hashOf(input: String) = ListCopy.parseLink(input)

    @Test
    fun aFullLinkGivesItsHash() {
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/$hash"))
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://www.watchwhatwhere.com/list/$hash"))
        assertEquals(ListCopy.Link.Hash(hash), hashOf("watchwhatwhere.com/list/$hash"))
        assertEquals(ListCopy.Link.Hash(hash), hashOf("  https://watchwhatwhere.com/list/$hash \n"))
    }

    @Test
    fun aBareHashIsItself() {
        assertEquals(ListCopy.Link.Hash(hash), hashOf(hash))
    }

    @Test
    fun trailingSlashesQueriesAndFragmentsAreCutOff() {
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/$hash/"))
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/$hash//"))
        // The site would have kept the 1 of x=1 (abc?x=1 → abc1): the app sends the hash alone.
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/$hash?x=1"))
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/$hash#top"))
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/$hash/?utm_source=a/b#c?d"))
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/$hash#a?b=1"))
    }

    @Test
    fun upperCaseHexIsLowerCased() {
        // The site drops upper-case letters; the app sends them lower-cased instead.
        assertEquals(ListCopy.Link.Hash(hash), hashOf("https://watchwhatwhere.com/list/${hash.uppercase()}"))
    }

    @Test
    fun anEmptyFieldAsksForALink() {
        assertEquals(ListCopy.Link.Missing, hashOf(""))
        assertEquals(ListCopy.Link.Missing, hashOf("   "))
        assertEquals("Paste a list link.", ListCopy.MISSING_LINK)
    }

    @Test
    fun whatIsntAListLinkIsRefused() {
        // The bare words would copy the user's OWN watchlist or seen list on the site.
        assertEquals(ListCopy.Link.Invalid, hashOf("watchlist"))
        assertEquals(ListCopy.Link.Invalid, hashOf("seen"))
        // Someone's watch or seen list can't be copied (copyitems only reads /list/<hash> lists).
        assertEquals(ListCopy.Link.Invalid, hashOf("https://watchwhatwhere.com/user/$hash/watchlist"))
        assertEquals(ListCopy.Link.Invalid, hashOf("https://watchwhatwhere.com/user/$hash/seenlist"))
        assertEquals(ListCopy.Link.Invalid, hashOf("https://watchwhatwhere.com/"))
        assertEquals(ListCopy.Link.Invalid, hashOf("https://watchwhatwhere.com/list/"))
        assertEquals(ListCopy.Link.Invalid, hashOf("https://watchwhatwhere.com/list/?x=1"))
        assertEquals(ListCopy.Link.Invalid, hashOf("?$hash"))
        assertEquals(ListCopy.Link.Invalid, hashOf("https://watchwhatwhere.com/list/${hash}zz"))
        assertEquals(ListCopy.Link.Invalid, hashOf("my list"))
        assertEquals("That isn't a list link.", ListCopy.INVALID_LINK)
    }

    @Test
    fun theSourcesAreTheSitesWords() {
        assertEquals("watchlist", ListCopy.WATCHLIST)
        assertEquals("seen", ListCopy.SEEN)
    }

    @Test
    fun theCountIsANumberOrANumericString() {
        assertEquals(3, ListCopy.countOf(Json.parseToJsonElement("""{"success":true,"count":3}""")))
        assertEquals(12, ListCopy.countOf(Json.parseToJsonElement("""{"success":true,"count":"12"}""")))
        assertEquals(0, ListCopy.countOf(Json.parseToJsonElement("""{"success":true,"count":0}""")))
        assertEquals(0, ListCopy.countOf(Json.parseToJsonElement("""{"success":true}""")))
        assertEquals(0, ListCopy.countOf(Json.parseToJsonElement("""{"success":true,"count":null}""")))
        assertEquals(0, ListCopy.countOf(Json.parseToJsonElement("""[]""")))
    }

    @Test
    fun theResultSaysHowManyCameIn() {
        assertEquals("Copied 1 title into “Weekend”.", ListCopy.resultText(1, "Weekend"))
        assertEquals("Copied 14 titles into “Weekend”.", ListCopy.resultText(14, "Weekend"))
        assertEquals("No new titles to copy.", ListCopy.resultText(0, "Weekend"))
    }
}
