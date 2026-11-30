package com.watchwhatwhere.app.data.model

import com.watchwhatwhere.app.data.testJson
import kotlinx.serialization.json.Json
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

class ReviewReportsTest {

    private val utc = TimeZone.getTimeZone("UTC")

    /** A member review as the title page has it (reviews_site, marked "user"). */
    private val member = Review(author = "Sam", content = "Too long.", source = "user", tima = 1732900000L)

    /** A TMDB review as the title JSON has it. */
    private val tmdb = Review(author = "Jesse M. Hoffer", content = "Part Two...", data = "2026-11-19", source = "tmdb")

    // ── what the site is sent ──────────────────────────────────────────────

    @Test
    fun aMemberReviewIsNamedByItsTimaAndAuthor() {
        assertEquals(
            mapOf(
                "func" to "report", "do" to "put", "titleid" to "7217391", "reason" to "spam",
                "author" to "Sam", "tima" to "1732900000"
            ),
            ReviewReports.fields(7217391, member, ReviewReportReason.SPAM)
        )
    }

    @Test
    fun aTmdbReviewIsNamedBySourceAuthorAndDate() {
        assertEquals(
            mapOf(
                "func" to "report", "do" to "put", "titleid" to "7217391", "reason" to "spoilers",
                "author" to "Jesse M. Hoffer", "source" to "tmdb", "date" to "2026-11-19"
            ),
            ReviewReports.fields(7217391, tmdb, ReviewReportReason.SPOILERS)
        )
    }

    @Test
    fun aMemberReviewWithoutTimaCantBeSent() {
        // The site finds member reviews by tima: without it the contact page is the way.
        assertFalse(ReviewReports.canSend(member.copy(tima = null)))
        assertFalse(ReviewReports.canSend(member.copy(tima = 0)))
        assertNull(ReviewReports.fields(1, member.copy(tima = null), ReviewReportReason.OTHER))
        // A TMDB review needs none.
        assertTrue(ReviewReports.canSend(tmdb.copy(data = null)))
    }

    @Test
    fun theAuthorIsTrimmedLikeTheSiteDoes() {
        assertEquals("Sam", ReviewReports.authorOf(member.copy(author = " \tSam\n ")))
        // PHP's trim() keeps other spaces, so the lookup on the site still matches.
        assertEquals(" Sam", ReviewReports.authorOf(member.copy(author = " Sam")))
    }

    @Test
    fun blankOrTooLongAuthorsCantBeSent() {
        assertFalse(ReviewReports.canSend(member.copy(author = null)))
        assertFalse(ReviewReports.canSend(member.copy(author = "   ")))
        assertFalse(ReviewReports.canSend(member.copy(author = "a".repeat(101))))
        assertTrue(ReviewReports.canSend(member.copy(author = "a".repeat(100))))
        // The site counts characters, not UTF-16 units: 100 emoji are fine.
        assertTrue(ReviewReports.canSend(member.copy(author = "🎬".repeat(100))))
    }

    @Test
    fun aTitleIdIsNeeded() {
        assertNull(ReviewReports.fields(0, member, ReviewReportReason.SPAM))
    }

    @Test
    fun theReasonsAreTheSitesValues() {
        assertEquals(
            listOf("spam", "harassment", "sexual", "spoilers", "other"),
            ReviewReportReason.entries.map { it.value }
        )
        assertEquals(
            listOf("Spam", "Harassment or hate", "Sexual content", "Spoilers", "Something else"),
            ReviewReportReason.entries.map { it.label }
        )
    }

    // ── TMDB dates ────────────────────────────────────────────────────────

    @Test
    fun tmdbDatesTheSiteAcceptsAreSentAsTheyAre() {
        assertEquals("2026-11-19", ReviewReports.tmdbDate("2026-11-19"))
        assertEquals("2026-11-19 08:30", ReviewReports.tmdbDate("2026-11-19 08:30"))
        assertEquals("2026-11-19T08:30:15", ReviewReports.tmdbDate("2026-11-19T08:30:15"))
        assertEquals("2026-11-19", ReviewReports.tmdbDate(" 2026-11-19 "))
    }

    @Test
    fun otherTmdbDatesAreCutToTheDayOrLeftOut() {
        assertEquals("2026-11-19", ReviewReports.tmdbDate("2026-11-19T08:30:15.123Z"))
        assertEquals("2026-11-19", ReviewReports.tmdbDate("2026-11-19 8:30"))
        assertEquals("", ReviewReports.tmdbDate("19/11/2026"))
        assertEquals("", ReviewReports.tmdbDate("2026-1-19"))
        assertEquals("", ReviewReports.tmdbDate(""))
        assertEquals("", ReviewReports.tmdbDate(null))
        assertEquals("", ReviewReports.fields(1, tmdb.copy(data = "yesterday"), ReviewReportReason.OTHER)?.get("date"))
    }

    // ── the date shown ────────────────────────────────────────────────────

    @Test
    fun aMemberReviewShowsTheDayOfItsTima() {
        assertEquals("Nov 29, 2024", member.dateText(Locale.US, utc))
        assertEquals("Nov 30, 2024", member.dateText(Locale.US, TimeZone.getTimeZone("Asia/Tokyo")))
    }

    @Test
    fun aTmdbReviewShowsItsOwnDate() {
        assertEquals("2026-11-19", tmdb.dateText(Locale.US, utc))
        assertEquals("2026-11-19", tmdb.copy(data = "2026-11-19T08:30:15.123Z").dateText(Locale.US, utc))
        // Its own date wins over a tima.
        assertEquals("2026-11-19", tmdb.copy(tima = 1732900000L).dateText(Locale.US, utc))
    }

    @Test
    fun noDateWithoutDataOrTima() {
        assertNull(Review(author = "A", content = "c").dateText(Locale.US, utc))
        assertNull(Review(author = "A", data = " ", tima = 0).dateText(Locale.US, utc))
    }

    // ── decoding ──────────────────────────────────────────────────────────

    private val titleJson = """
        {"id":7217391,"nama":"Dune: Part Two","typa":"movie",
         "reviews_site":[
           {"author":"Sam","authorimage":"","content":"Too long.","tima":1732900000},
           {"author":"Kim","authorimage":"","content":"Great.","tima":"1732900001"}
         ],
         "reviews":[{"author":"Jesse M. Hoffer","content":"Part Two...","data":"2026-11-19"}]}
    """.trimIndent()

    @Test
    fun timaDecodesFromANumberOrANumericString() {
        // As the title page reads it (SiteJson parses, then the tree is decoded) and from text.
        val fromTree = testJson.decodeFromJsonElement(TitleDetail.serializer(), Json.parseToJsonElement(titleJson))
        val fromText = testJson.decodeFromString(TitleDetail.serializer(), titleJson)
        for (detail in listOf(fromTree, fromText)) {
            assertEquals(listOf(1732900000L, 1732900001L), detail.reviewsSite?.map { it.tima })
            assertNull(detail.reviews?.single()?.tima)
            assertEquals("2026-11-19", detail.reviews?.single()?.data)
        }
    }
}
