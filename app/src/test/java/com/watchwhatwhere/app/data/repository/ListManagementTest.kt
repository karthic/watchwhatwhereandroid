package com.watchwhatwhere.app.data.repository

import com.watchwhatwhere.app.data.model.PublicListItem
import com.watchwhatwhere.app.data.model.PublicUserListType
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.util.Locale
import java.util.TimeZone

/** Spec F10.4, F10.5, F11: privacy texts, share links, counts, ages and owner badges. */
class ListManagementTest {

    private val hash = "3f2a9c0d41e5b6a7c8d9e0f1a2b3c4d5"
    private val utc = TimeZone.getTimeZone("UTC")

    // ── privacy (F10.4) ─────────────────────────────────────────────────

    @Test
    fun theThreePrivacyOptionsReadAsTheSpecSays() {
        assertEquals(listOf("private", "link", "public"), ListPrivacy.VALUES)
        assertEquals(
            listOf("Private (only you)", "Anyone with the link", "Public"),
            ListPrivacy.VALUES.map(ListPrivacy::optionLabel)
        )
        assertEquals(
            listOf(
                "Only you can see it.",
                "Not listed in Community Lists. Anyone you send the link to can open it.",
                "Listed in Community Lists and on your public profile."
            ),
            ListPrivacy.VALUES.map(ListPrivacy::optionText)
        )
        assertEquals(listOf("Private", "Anyone with the link", "Public"), ListPrivacy.VALUES.map(ListPrivacy::rowLabel))
    }

    @Test
    fun anUnknownPrivacyCountsAsPrivate() {
        assertEquals("private", ListPrivacy.of(null))
        assertEquals("private", ListPrivacy.of(""))
        assertEquals("private", ListPrivacy.of("Public"))
        assertEquals("link", ListPrivacy.of("link"))
        assertEquals("Private", ListPrivacy.rowLabel(null))
        assertFalse(ListPrivacy.canShare(null))
        assertFalse(ListPrivacy.canShare("private"))
        assertTrue(ListPrivacy.canShare("link"))
        assertTrue(ListPrivacy.canShare("public"))
    }

    @Test
    fun theSavedPrivacySaysWhoCanSeeItNow() {
        assertEquals("Only you can see “Picks” now.", ListPrivacy.savedText("private", "Picks"))
        assertEquals("Anyone with the link can see “Picks” now.", ListPrivacy.savedText("link", "Picks"))
        assertEquals("“Picks” is public now.", ListPrivacy.savedText("public", "Picks"))
        assertEquals("Couldn't change who can see it.", ListPrivacy.CHANGE_FAILED)
    }

    // ── share link (F10.5, F11.6, §1.10) ────────────────────────────────

    @Test
    fun onlyLinkAndPublicListsAreShared() {
        assertEquals(ListShare.Send("https://watchwhatwhere.com/list/$hash"), ListShare.decide("link", hash))
        assertEquals(ListShare.Send("https://watchwhatwhere.com/list/$hash"), ListShare.decide("public", hash))
        assertEquals(ListShare.Private, ListShare.decide("private", hash))
        assertEquals(ListShare.Private, ListShare.decide(null, null))
        // No usable hash: say so.
        assertEquals(ListShare.NoLink, ListShare.decide("public", null))
        assertEquals(ListShare.NoLink, ListShare.decide("public", ""))
        assertEquals(ListShare.NoLink, ListShare.decide("link", "not/a-hash"))
        assertEquals("This list has no link yet. Pull to refresh and try again.", ListShare.NO_LINK)
    }

    @Test
    fun theLinksAndSubjectsAreTheWebsites() {
        assertEquals("https://watchwhatwhere.com/list/$hash", ListLinks.list(hash))
        assertEquals("https://watchwhatwhere.com/user/5ade1931cf", ListLinks.profile("5ade1931cf"))
        assertEquals(
            "https://watchwhatwhere.com/user/5ade1931cf/watchlist",
            ListLinks.userList("5ade1931cf", PublicUserListType.WATCHLIST)
        )
        assertEquals(
            "https://watchwhatwhere.com/user/5ade1931cf/seenlist",
            ListLinks.userList("5ade1931cf", PublicUserListType.SEENLIST)
        )
        assertEquals("Picks - WatchWhatWhere", ListLinks.subject("Picks"))
        assertEquals("Sam's Watch List - WatchWhatWhere", ListLinks.userListSubject("Sam", PublicUserListType.WATCHLIST))
        assertEquals("Sam's Seen List - WatchWhatWhere", ListLinks.userListSubject("Sam", PublicUserListType.SEENLIST))
    }

    @Test
    fun hashesAreLowerCaseHex() {
        assertTrue(ListLinks.isHash(hash))
        assertTrue(ListLinks.isHash("5ade1931cf"))
        assertFalse(ListLinks.isHash("5ADE1931CF"))
        assertFalse(ListLinks.isHash(""))
        assertFalse(ListLinks.isHash(null))
        assertFalse(ListLinks.isHash("abc/def"))
        assertFalse(ListLinks.isHash("watchlist"))
    }

    @Test
    fun theListTypesAreTheSites() {
        assertEquals(PublicUserListType.WATCHLIST, PublicUserListType.fromKey("watchlist"))
        assertEquals(PublicUserListType.SEENLIST, PublicUserListType.fromKey("seenlist"))
        assertNull(PublicUserListType.fromKey("seen"))
        assertNull(PublicUserListType.fromKey(null))
        assertEquals("Watch List", PublicUserListType.WATCHLIST.title)
        assertEquals("Seen List", PublicUserListType.SEENLIST.title)
    }

    // ── counts, names, dates (F11.2-F11.5) ──────────────────────────────

    @Test
    fun countsAndFallbackNames() {
        assertEquals("0 titles", ListTexts.titleCount(0))
        assertEquals("1 title", ListTexts.titleCount(1))
        assertEquals("12 titles", ListTexts.titleCount(12))
        assertEquals("Untitled List", ListTexts.communityListName("  "))
        assertEquals("Picks", ListTexts.communityListName("Picks"))
        assertEquals("Untitled", ListTexts.profileListName(""))
        assertEquals("User", ListTexts.ownerName(null))
        assertEquals("User", ListTexts.ownerName(" "))
        assertEquals("Sam", ListTexts.ownerName("Sam"))
        assertEquals("S", ListTexts.initial("sam"))
        assertEquals("刘", ListTexts.initial("刘昱麟"))
        assertEquals("?", ListTexts.initial("  "))
    }

    @Test
    fun aFailedCommunityRefreshSaysWhy() {
        assertEquals(
            "Couldn't refresh the lists. No connection. Check your network and try again.",
            ListTexts.communityRefreshFailed(java.io.IOException("offline"))
        )
        assertEquals(
            "Couldn't refresh the lists. The site took too long to answer. Please try again.",
            ListTexts.communityRefreshFailed(java.net.SocketTimeoutException())
        )
        // The site's {"success":false}: its text isn't said twice.
        assertEquals(
            "Couldn't refresh the lists. Please try again later.",
            ListTexts.communityRefreshFailed(ServerMessageException(PublicListsJson.COMMUNITY_FAILED))
        )
    }

    @Test
    fun theDateIsMonthDayYear() {
        // 2026-12-03 10:00:00 UTC
        assertEquals("Dec 3, 2026", ListTexts.date(1796292000L, Locale.US, utc))
        assertNull(ListTexts.date(0L, Locale.US, utc))
        assertNull(ListTexts.date(-5L, Locale.US, utc))
    }

    @Test
    fun theAgeFollowsTheWebsite() {
        val updated = 1796292000L
        val at = { seconds: Long -> (updated + seconds) * 1000 }
        assertEquals("just now", ListTexts.age(updated, at(0), Locale.US, utc))
        assertEquals("just now", ListTexts.age(updated, at(59), Locale.US, utc))
        // A time ahead of the phone's clock.
        assertEquals("just now", ListTexts.age(updated, at(-3600), Locale.US, utc))
        assertEquals("1m ago", ListTexts.age(updated, at(60), Locale.US, utc))
        assertEquals("59m ago", ListTexts.age(updated, at(3599), Locale.US, utc))
        assertEquals("1h ago", ListTexts.age(updated, at(3600), Locale.US, utc))
        assertEquals("23h ago", ListTexts.age(updated, at(86_399), Locale.US, utc))
        assertEquals("1d ago", ListTexts.age(updated, at(86_400), Locale.US, utc))
        assertEquals("6d ago", ListTexts.age(updated, at(604_799), Locale.US, utc))
        assertEquals("Dec 3, 2026", ListTexts.age(updated, at(604_800), Locale.US, utc))
        // Left out when the site has no time.
        assertNull(ListTexts.age(0L, at(0), Locale.US, utc))
    }

    @Test
    fun theSpokenAgeUsesWholeWords() {
        val updated = 1796292000L
        val at = { seconds: Long -> (updated + seconds) * 1000 }
        assertEquals("just now", ListTexts.spokenAge(updated, at(5), Locale.US, utc))
        assertEquals("1 minute ago", ListTexts.spokenAge(updated, at(60), Locale.US, utc))
        assertEquals("5 minutes ago", ListTexts.spokenAge(updated, at(300), Locale.US, utc))
        assertEquals("1 hour ago", ListTexts.spokenAge(updated, at(3600), Locale.US, utc))
        assertEquals("3 days ago", ListTexts.spokenAge(updated, at(3 * 86_400), Locale.US, utc))
        assertEquals("Dec 3, 2026", ListTexts.spokenAge(updated, at(8 * 86_400), Locale.US, utc))
        assertNull(ListTexts.spokenAge(0L, at(0), Locale.US, utc))
    }

    // ── owner badges (F11.3) ────────────────────────────────────────────

    @Test
    fun eachOwnerBadgeHasItsPhrase() {
        val item = PublicListItem(
            id = 1, nama = "Heat", wu = listOf("free", "sub"),
            ownerVote = "up", ownerList = true, ownerSeen = true, ownerReview = true
        )
        assertEquals(
            listOf("Sam liked this", "Sam wants to watch this", "Sam has seen this", "Sam reviewed this"),
            OwnerBadges.phrases(item, "Sam")
        )
        assertEquals(
            "free, Sam liked this, Sam wants to watch this, Sam has seen this, Sam reviewed this",
            OwnerBadges.stateDescription(item, "Sam")
        )
        assertEquals(listOf("Sam disliked this"), OwnerBadges.phrases(PublicListItem(id = 2, ownerVote = "down"), "Sam"))
    }

    @Test
    fun aTitleWithNoBadgesHasNoStateDescription() {
        assertNull(OwnerBadges.stateDescription(PublicListItem(id = 1, wu = listOf("sub")), "Sam"))
        // "ads" isn't free (the website's rule).
        assertNull(OwnerBadges.stateDescription(PublicListItem(id = 1, wu = listOf("ads")), "Sam"))
        assertEquals("free", OwnerBadges.stateDescription(PublicListItem(id = 1, wu = listOf("free")), "Sam"))
    }

    @Test
    fun aTitleReadsAsItsNameAndYear() {
        assertEquals("Heat (1995)", PublicListItem(id = 1, nama = "Heat", startYear = "1995").displayTitle)
        assertEquals("Heat", PublicListItem(id = 1, nama = "Heat", startYear = "").displayTitle)
        // No name: its id, as the website shows it.
        assertEquals("77", PublicListItem(id = 77).displayTitle)
    }
}
