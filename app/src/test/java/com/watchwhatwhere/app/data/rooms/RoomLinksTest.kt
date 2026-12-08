package com.watchwhatwhere.app.data.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F14.5, F14.9: YouTube video and playlist links (room.js's regexes) and room links. */
class RoomLinksTest {

    private val id = "dQw4w9WgXcQ"

    @Test
    fun videoIdsFromEveryKindOfLink() {
        val links = listOf(
            id,
            "  $id  ",
            "https://www.youtube.com/watch?v=$id",
            "https://www.youtube.com/watch?v=$id&t=42s",
            "https://m.youtube.com/watch?feature=share&v=$id",
            "HTTPS://WWW.YOUTUBE.COM/WATCH?V=$id",
            "youtube.com/watch?v=$id",
            "https://youtu.be/$id?t=42",
            "https://www.youtube.com/shorts/$id",
            "https://www.youtube-nocookie.com/embed/$id?rel=0",
            "https://www.youtube.com/v/$id",
            "https://www.youtube.com/e/$id",
            "https://www.youtube.com/watch/$id",
            "https://www.youtube.com/watch?vi=$id",
            "https://www.youtube.com/attribution_link?u=%2Fwatch%3Fv%3D$id%26feature%3Dshare",
            "https://www.youtube.com/watch?v=$id&list=PL123abc"
        )
        for (link in links) assertEquals(link, id, YouTubeLinks.videoId(link))
    }

    @Test
    fun notVideoLinks() {
        listOf(
            "",
            "   ",
            "https://vimeo.com/12345678901",
            "https://youtu.be/${id}xx",
            "https://www.youtube.com/watch?vv=$id",
            "https://www.youtube.com/watch?xv=$id",
            "https://www.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG",
            // Its 11 letters are not a video: it is a playlist link.
            "https://www.youtube.com/embed/videoseries?list=PL123abc",
            "watch this: https://youtu.be/$id"
        ).forEach { assertNull(it, YouTubeLinks.videoId(it)) }
    }

    @Test
    fun playlistIds() {
        assertEquals("PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG", YouTubeLinks.playlistId("https://www.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG"))
        assertEquals("PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG", YouTubeLinks.playlistId("https://music.youtube.com/playlist?list=PLx0sYbCqOb8TBPRdmBHs5Iftvv9TPboYG&si=abc"))
        assertEquals("PL123abc", YouTubeLinks.playlistId("https://www.youtube.com/embed/videoseries?list=PL123abc"))
        assertEquals("PL123abc", YouTubeLinks.playlistId("YOUTUBE.COM/WATCH?V=$id&LIST=PL123abc"))
        assertEquals("PL1", YouTubeLinks.playlistId("https://www.youtube.com/attribution_link?u=%2Fplaylist%3Flist%3DPL1"))
        assertNull(YouTubeLinks.playlistId("https://www.youtube.com/watch?blist=PL1"))
        assertNull(YouTubeLinks.playlistId("https://example.com/playlist?list=PL1"))
        assertNull(YouTubeLinks.playlistId(""))
    }

    @Test
    fun onlyAsciiCountsAsAWordCharacter() {
        // JavaScript's \w and \b are ASCII-only: an accented letter before v= is a boundary.
        assertEquals(id, YouTubeLinks.videoId("https://www.youtube.com/watch?év=$id"))
        assertEquals(id, YouTubeLinks.videoId("https://www.youtube.com/watch?v=${id}é"))
    }

    @Test
    fun videoIdsAsTheServerTakesThem() {
        assertTrue(YouTubeLinks.isVideoId(id))
        assertTrue(YouTubeLinks.isVideoId("a-b_c-d_e-f"))
        assertFalse(YouTubeLinks.isVideoId("short"))
        assertFalse(YouTubeLinks.isVideoId("$id!"))
        assertFalse(YouTubeLinks.isVideoId(null))
    }

    @Test
    fun roomLinksAndCodes() {
        val hash = "1a2b3c4d5e6f"
        listOf(
            hash,
            " 1A2B3C4D5E6F ",
            "https://watchwhatwhere.com/rooms/$hash",
            "https://www.watchwhatwhere.com/rooms/$hash/",
            "http://watchwhatwhere.com/rooms/$hash?ref=share",
            "watchwhatwhere.com/rooms/$hash#chat",
            "WatchWhatWhere.com/Rooms/1A2B3C4D5E6F"
        ).forEach { assertEquals(it, hash, RoomLinks.parseRoomLink(it)) }
        listOf(
            "",
            "https://watchwhatwhere.com/rooms",
            "https://watchwhatwhere.com/rooms/$hash/extra",
            "https://watchwhatwhere.com/list/$hash",
            "https://example.com/rooms/$hash",
            "https://$hash",
            "not a code",
            "xyz123",
            "a".repeat(65)
        ).forEach { assertNull(it, RoomLinks.parseRoomLink(it)) }
        assertEquals("a".repeat(64), RoomLinks.parseRoomLink("a".repeat(64)))
    }

    @Test
    fun linksAndShareText() {
        assertEquals("https://watchwhatwhere.com/rooms/a1b2c3d4e5f6", RoomLinks.roomUrl("a1b2c3d4e5f6"))
        assertEquals(
            "Join me in “Movie Night” on WatchWhatWhere: https://watchwhatwhere.com/rooms/a1b2c3d4e5f6",
            RoomLinks.shareText("Movie Night", "a1b2c3d4e5f6")
        )
        assertTrue(RoomLinks.isHash("0"))
        assertFalse(RoomLinks.isHash("ABC"))
        assertFalse(RoomLinks.isHash(""))
    }
}
