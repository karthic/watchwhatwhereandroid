package com.watchwhatwhere.app.data.rooms

import com.watchwhatwhere.app.data.repository.ServerMessageException
import com.watchwhatwhere.app.data.repository.UnexpectedResponseException
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Assert.fail
import org.junit.Test

/** Spec F14.2, F14.4: reading rooms.php, room_counts.php and youtube.php replies. */
class RoomsJsonTest {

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

    @Test
    fun theThreeSectionsAndTheRolesAreRead() {
        val directory = RoomsJson.directory(
            """{"success":true,
              "favorite_rooms":[{"id":"7","hash":"a1b2c3d4e5f6","nama":"Movie Night","description":" Fridays ","privacy":"private",
                "host_mode":"approved","ownerid":"12","owner_name":"Sam","member_count":"4","ishost":"no","ismod":"no",
                "ismember":"yes","is_owner":1}],
              "my_rooms":[
                {"id":"8","hash":"0123456789ab","nama":"Docs","description":"","privacy":"public","host_mode":"hostonly",
                 "ownerid":"3","owner_name":"Ann","member_count":2,"ishost":"yes","ismod":"no","ismember":"yes","is_owner":"0"},
                {"id":"9","hash":"ffffffffffff","nama":"Mods","privacy":"public","host_mode":"anyone","ownerid":"3",
                 "owner_name":null,"ishost":"no","ismod":"yes","is_owner":0}],
              "other_rooms":[
                {"id":"10","hash":"NOT A HASH","nama":"Broken"},
                {"id":"11","hash":"abcdefabcdef","nama":"Open","privacy":"public","host_mode":"weird","owner_name":"Bo"}]}"""
        )
        val favorite = directory.favorites.single()
        assertEquals("a1b2c3d4e5f6", favorite.hash)
        assertEquals("Movie Night", favorite.name)
        assertEquals("Fridays", favorite.description)
        assertTrue(favorite.isPrivate)
        assertEquals(HostMode.APPROVED, favorite.hostMode)
        assertEquals("Sam", favorite.ownerName)
        assertEquals(RoomRole.OWNER, favorite.role)

        assertEquals(2, directory.mine.size)
        assertEquals(RoomRole.HOST, directory.mine[0].role)
        assertEquals(HostMode.HOST_ONLY, directory.mine[0].hostMode)
        assertEquals("", directory.mine[0].description)
        assertEquals(RoomRole.MOD, directory.mine[1].role)
        assertEquals("Unknown", directory.mine[1].ownerName)

        // A room without a usable hash is skipped; Browse Rooms has no role badge.
        val other = directory.others.single()
        assertEquals("abcdefabcdef", other.hash)
        assertNull(other.role)
        assertEquals(HostMode.ANYONE, other.hostMode)
        assertFalse(directory.isEmpty)
    }

    @Test
    fun aMemberWithoutAnotherRoleIsAMember() {
        val directory = RoomsJson.directory(
            """{"success":true,"favorite_rooms":[{"hash":"a1b2c3d4e5f6","nama":"R","is_owner":0,"ishost":"no","ismod":"no"}],
              "my_rooms":[],"other_rooms":[]}"""
        )
        assertEquals(RoomRole.MEMBER, directory.favorites.single().role)
    }

    @Test
    fun noRoomsIsEmpty() {
        assertTrue(RoomsJson.directory("""{"success":true,"favorite_rooms":[],"my_rooms":[],"other_rooms":[]}""").isEmpty)
        assertTrue(RoomsJson.directory("""{"success":true}""").isEmpty)
    }

    @Test
    fun tokensAreRead() {
        val guest = RoomsJson.token(
            """{"success":true,"token":"0123456789abcdef0123456789abcdef","userid":"guest_0123456789abcdef","name":"Guest","is_guest":true}""",
            serverDateMillis = 1796702519000L,
            receivedAtMillis = 1796702520000L
        )
        assertEquals("0123456789abcdef0123456789abcdef", guest.token)
        assertEquals("guest_0123456789abcdef", guest.userId)
        assertTrue(guest.isGuest)
        assertEquals(1796702519000L, guest.serverDateMillis)
        assertEquals(1796702520000L, guest.receivedAtMillis)

        val member = RoomsJson.token(
            """{"success":true,"token":"fedcba9876543210fedcba9876543210","userid":42,"name":"Sam","picture":"/img/a.png"}""",
            serverDateMillis = null,
            receivedAtMillis = 0L
        )
        assertEquals("42", member.userId)
        assertFalse(member.isGuest)
    }

    @Test
    fun aTokenThatIsNotThirtyTwoHexIsUnreadable() {
        failsWith<UnexpectedResponseException> {
            RoomsJson.token("""{"success":true,"token":"../../etc","userid":"1"}""", null, 0L)
        }
        failsWith<UnexpectedResponseException> {
            RoomsJson.token("""{"success":true,"token":"0123456789abcdef0123456789abcdef"}""", null, 0L)
        }
    }

    @Test
    fun notLoggedInIsItsOwnError() {
        val reply = """{"success":false,"error":"Not logged in"}"""
        failsWith<RoomsNotLoggedInException> { RoomsJson.token(reply, null, 0L) }
        failsWith<RoomsNotLoggedInException> { RoomsJson.joinedRoomName(reply) }
        failsWith<RoomsNotLoggedInException> { RoomsJson.favorite(reply) }
        failsWith<RoomsNotLoggedInException> { RoomsJson.createdRoomHash(reply) }
    }

    @Test
    fun refusalsCarryTheSiteText() {
        assertEquals(
            "Incorrect password",
            failsWith<ServerMessageException> { RoomsJson.joinedRoomName("""{"success":false,"error":"Incorrect password"}""") }.message
        )
        assertEquals(
            "Room name too long",
            failsWith<ServerMessageException> { RoomsJson.createdRoomHash("""{"success":false,"error":"Room name too long"}""") }.message
        )
        assertEquals(
            "The site couldn't do that.",
            failsWith<ServerMessageException> { RoomsJson.done("""{"success":false}""") }.message
        )
        failsWith<UnexpectedResponseException> { RoomsJson.done("<html>") }
        failsWith<UnexpectedResponseException> { RoomsJson.done("[]") }
    }

    @Test
    fun roomActionsAreRead() {
        assertEquals(
            "a1b2c3d4e5f6",
            RoomsJson.createdRoomHash(
                """{"success":true,"room":{"id":"7","hash":"a1b2c3d4e5f6","nama":"R","description":"","privacy":"public",
                  "host_mode":"anyone","ownerid":"12","owner_name":"Sam"}}"""
            )
        )
        failsWith<UnexpectedResponseException> { RoomsJson.createdRoomHash("""{"success":true,"room":{"hash":"XYZ"}}""") }
        assertEquals("Movie Night", RoomsJson.joinedRoomName("""{"success":true,"room":{"id":"7","hash":"a1","nama":"Movie Night"}}"""))
        assertNull(RoomsJson.joinedRoomName("""{"success":true,"room":{"nama":""}}"""))
        assertTrue(RoomsJson.favorite("""{"success":true,"isfavorite":"yes"}"""))
        assertFalse(RoomsJson.favorite("""{"success":true,"isfavorite":"no"}"""))
        RoomsJson.done("""{"success":true}""")
    }

    @Test
    fun liveCountsAreRead() {
        assertEquals(
            mapOf("a1b2c3d4e5f6" to 3, "0123456789ab" to 2),
            RoomsJson.counts("""{"a1b2c3d4e5f6":3,"0123456789ab":"2","NOT HEX":5,"abcdef":"x"}""")
        )
        assertEquals(emptyMap<String, Int>(), RoomsJson.counts("{}"))
        assertEquals(emptyMap<String, Int>(), RoomsJson.counts("[]"))
        failsWith<UnexpectedResponseException> { RoomsJson.counts("") }
    }

    @Test
    fun videoTitlesAreRead() {
        assertEquals("Song", RoomsJson.videoTitle("""{"success":true,"video_id":"dQw4w9WgXcQ","title":"Song"}"""))
        assertNull(RoomsJson.videoTitle("""{"error":"Invalid video ID"}"""))
        assertNull(RoomsJson.videoTitle("""{"success":true,"title":"  "}"""))
        assertNull(RoomsJson.videoTitle("not json"))
    }

    @Test
    fun playlistsAreRead() {
        val videos = RoomsJson.playlist(
            """{"success":true,"playlist_id":"PL1","count":3,"videos":[
              {"video_id":"dQw4w9WgXcQ","title":"One"},{"video_id":"bad","title":"Broken"},{"video_id":"9bZkp7q19f0","title":""}]}"""
        )
        assertEquals(listOf(PlaylistVideo("dQw4w9WgXcQ", "One"), PlaylistVideo("9bZkp7q19f0", "YouTube Video")), videos)
        assertEquals(emptyList<PlaylistVideo>(), RoomsJson.playlist("""{"success":true,"videos":[]}"""))
        assertEquals(
            "Invalid playlist ID",
            failsWith<PlaylistRefusedException> { RoomsJson.playlist("""{"error":"Invalid playlist ID"}""") }.reason
        )
        assertNull(failsWith<PlaylistRefusedException> { RoomsJson.playlist("""{"error":""}""") }.reason)
    }

    @Test
    fun avatarsAreAbsolute() {
        assertEquals(RoomsJson.DEFAULT_AVATAR, RoomsJson.avatarUrl(null))
        assertEquals(RoomsJson.DEFAULT_AVATAR, RoomsJson.avatarUrl(""))
        assertEquals("https://watchwhatwhere.com/img/useravatars/a.png", RoomsJson.avatarUrl("/img/useravatars/a.png"))
        assertEquals("https://lh3.example.com/p.jpg", RoomsJson.avatarUrl("https://lh3.example.com/p.jpg"))
        assertEquals("https://cdn.example.com/p.jpg", RoomsJson.avatarUrl("//cdn.example.com/p.jpg"))
        assertEquals(RoomsJson.DEFAULT_AVATAR, RoomsJson.avatarUrl("http://insecure.example.com/p.jpg"))
        assertEquals("https://watchwhatwhere.com/img/useravatars/defaultavatar.png", RoomsJson.DEFAULT_AVATAR)
    }
}
