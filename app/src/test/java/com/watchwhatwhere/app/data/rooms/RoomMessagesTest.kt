package com.watchwhatwhere.app.data.rooms

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.boolean
import kotlinx.serialization.json.double
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec Appendix B: every server message type the app reads, and the messages it sends. */
class RoomMessagesTest {

    private fun parse(text: String): ServerMessage? = RoomMessages.parse(text)

    private fun sent(text: String): JsonObject = Json.parseToJsonElement(text).jsonObject

    private fun JsonObject.string(key: String): String = getValue(key).jsonPrimitive.content

    @Test
    fun authOkAndErrors() {
        assertEquals(ServerMessage.AuthOk("42", isGuest = false), parse("""{"type":"auth_ok","userid":"42","is_guest":false}"""))
        assertEquals(ServerMessage.AuthOk("42", isGuest = false), parse("""{"type":"auth_ok","userid":42}"""))
        assertEquals(
            ServerMessage.AuthOk("guest_0123456789abcdef", isGuest = true),
            parse("""{"type":"auth_ok","userid":"guest_0123456789abcdef","is_guest":true}""")
        )
        assertEquals(ServerMessage.Error("Room not found"), parse("""{"type":"error","message":"Room not found"}"""))
        assertEquals(ServerMessage.Error("Something went wrong"), parse("""{"type":"error"}"""))
    }

    @Test
    fun roomStateIsRead() {
        val state = parse(
            """{"type":"room_state",
              "room":{"hash":"a1b2c3d4e5f6","name":"Movie Night","description":"Fridays","privacy":"public","host_mode":"hostonly",
                "owner":{"userid":"12","name":"Sam"}},
              "active_host_id":"12",
              "members":[
                {"client_id":"140234","userid":"12","seat_index":3,"name":"Sam","picture":"/img/useravatars/a.png","role":"owner",
                 "ishost":true,"ismod":true,"ismuted":false,"isbanned":false,"is_active_host":true},
                {"client_id":"140235","userid":"guest_0123456789abcdef","seat_index":1,"name":"Guest",
                 "picture":"/img/useravatars/defaultavatar.png","role":"","ishost":false,"ismod":false,"ismuted":false,
                 "isbanned":false,"is_active_host":false}],
              "current_video":{"video_id":"dQw4w9WgXcQ","title":"Song","state":"playing","time":0,"started_at":1796700000.5,"queue_index":0},
              "video_queue":[{"video_id":"dQw4w9WgXcQ","title":"Song","added_by":"Sam"},{"video_id":"bad","title":"x","added_by":"y"}],
              "current_queue_index":0,
              "chat_history":[{"type":"chat","client_id":"1","userid":"12","name":"Sam","picture":"","message":"hi","time":1796700001.25}],
              "my_membership":{"isfavorite":"yes"}}"""
        ) as ServerMessage.RoomState
        assertEquals(
            RoomInfo("a1b2c3d4e5f6", "Movie Night", "Fridays", isPrivate = false, hostMode = HostMode.HOST_ONLY, ownerId = "12", ownerName = "Sam"),
            state.room
        )
        assertEquals("12", state.activeHostId)
        assertEquals(2, state.members.size)
        val owner = state.members[0]
        assertEquals("140234", owner.clientId)
        assertEquals("https://watchwhatwhere.com/img/useravatars/a.png", owner.picture)
        assertEquals(RoleFlags(isHost = true, isMod = true), owner.flags)
        assertTrue(state.members[1].isGuest)
        assertEquals(CurrentVideo("dQw4w9WgXcQ", "Song", "playing", 0.0, 1796700000.5, 0), state.currentVideo)
        // A queued item without a valid video id is skipped.
        assertEquals(listOf(QueueItem("dQw4w9WgXcQ", "Song", "Sam")), state.queue)
        assertEquals(0, state.currentQueueIndex)
        assertEquals(listOf(WireChat("12", "Sam", RoomsJson.DEFAULT_AVATAR, "hi", 1796700001.25)), state.chatHistory)
        assertEquals(true, state.isFavorite)
    }

    @Test
    fun anEmptyRoomStateIsRead() {
        val state = parse(
            """{"type":"room_state","room":{"hash":"a1","name":"R","description":"","privacy":"private","host_mode":"approved",
              "owner":{"userid":12,"name":"Sam"}},"active_host_id":null,"members":[],"current_video":null,"video_queue":[],
              "current_queue_index":-1,"chat_history":[]}"""
        ) as ServerMessage.RoomState
        assertTrue(state.room.isPrivate)
        assertEquals("12", state.room.ownerId)
        assertNull(state.activeHostId)
        assertNull(state.currentVideo)
        assertEquals(-1, state.currentQueueIndex)
        // Guests get no my_membership.
        assertNull(state.isFavorite)
        // Without a room there is no state.
        assertNull(parse("""{"type":"room_state"}"""))
    }

    @Test
    fun membersUpdatesAreRead() {
        val joined = parse(
            """{"type":"members_update","members":[{"client_id":"1","userid":"7","name":"Ann","picture":"","ishost":false,
              "ismod":false,"ismuted":true,"isbanned":false}],"joined":{"userid":"7","name":"Ann"}}"""
        ) as ServerMessage.MembersUpdate
        assertEquals(UserRef("7", "Ann"), joined.joined)
        assertNull(joined.left)
        assertFalse(joined.silent)
        assertTrue(joined.members.single().flags.isMuted)

        val left = parse("""{"type":"members_update","members":[],"left":{"userid":7,"name":"Ann"}}""") as ServerMessage.MembersUpdate
        assertEquals(UserRef("7", "Ann"), left.left)

        val silent = parse("""{"type":"members_update","members":[],"silent":true}""") as ServerMessage.MembersUpdate
        assertTrue(silent.silent)
    }

    @Test
    fun chatAndWhispersAreRead() {
        assertEquals(
            ServerMessage.Chat(WireChat("12", "Sam", "https://watchwhatwhere.com/p.png", "line 1\nline 2", 1796700002.0)),
            parse("""{"type":"chat","client_id":"1","userid":"12","name":"Sam","picture":"/p.png","message":"line 1\nline 2","time":1796700002}""")
        )
        assertEquals(
            ServerMessage.Whisper(WireWhisper("12", "7", "Sam", "Ann", "psst", 1796700003.5)),
            parse("""{"type":"whisper","from_userid":"12","to_userid":7,"name":"Sam","to_name":"Ann","message":"psst","time":1796700003.5}""")
        )
        assertNull(parse("""{"type":"chat","name":"Sam","message":"no user"}"""))
    }

    @Test
    fun queueAndPlaybackMessagesAreRead() {
        assertEquals(
            ServerMessage.QueueUpdate(listOf(QueueItem("dQw4w9WgXcQ", "YouTube Video", "")), -1),
            parse("""{"type":"queue_update","video_queue":[{"video_id":"dQw4w9WgXcQ"}],"current_queue_index":-1}""")
        )
        assertEquals(
            ServerMessage.VideoLoaded("dQw4w9WgXcQ", "Song", 1796700000.25, 3),
            parse("""{"type":"video_loaded","video_id":"dQw4w9WgXcQ","title":"Song","started_at":1796700000.25,"queue_index":3}""")
        )
        assertNull(parse("""{"type":"video_loaded","video_id":"nope"}"""))
        assertEquals(ServerMessage.PlaybackControl("pause", 42.5), parse("""{"type":"playback_control","action":"pause","time":42.5}"""))
        assertEquals(ServerMessage.PlaybackControl("seek", 0.0), parse("""{"type":"playback_control","action":"seek","time":-3}"""))
        assertNull(parse("""{"type":"playback_control","action":"stop","time":1}"""))
        assertEquals(ServerMessage.VideoEnded, parse("""{"type":"video_ended"}"""))
        assertEquals(ServerMessage.ActiveHostChanged("7", "Ann"), parse("""{"type":"active_host_changed","active_host_id":"7","active_host_name":"Ann"}"""))
        assertEquals(ServerMessage.ActiveHostChanged(null, null), parse("""{"type":"active_host_changed","active_host_id":null,"active_host_name":null}"""))
        assertEquals(ServerMessage.SyncRequest("7"), parse("""{"type":"sync_request","requester":"7"}"""))
        assertEquals(ServerMessage.SyncResponse(12.0, true), parse("""{"type":"sync_response","time":12,"playing":true}"""))
    }

    @Test
    fun rolesAndRoomChangesAreRead() {
        assertEquals(ServerMessage.HostsUpdate(HostMode.APPROVED), parse("""{"type":"hosts_update","host_mode":"approved","message":"Host mode changed to approved"}"""))
        assertEquals(
            ServerMessage.UserRoleUpdated("7", RoleFlags(isHost = true, isMod = false, isMuted = true, isBanned = false)),
            parse("""{"type":"user_role_updated","userid":"7","roles":{"ishost":"yes","ismod":"no","ismuted":"yes","isbanned":"no"}}""")
        )
        // {}: the server couldn't read the row; the old flags stay.
        assertEquals(ServerMessage.UserRoleUpdated("7", null), parse("""{"type":"user_role_updated","userid":"7","roles":{}}"""))
        val refreshed = parse(
            """{"type":"room_refreshed","room":{"hash":"a1","name":"New name","description":"New","privacy":"private",
              "host_mode":"anyone","owner":{"userid":"12","name":"Sam"}}}"""
        ) as ServerMessage.RoomRefreshed
        assertEquals("New name", refreshed.room.name)
        assertTrue(refreshed.room.isPrivate)
        assertEquals(ServerMessage.Kicked("You have been kicked from this room"), parse("""{"type":"kicked","message":"You have been kicked from this room"}"""))
    }

    @Test
    fun membersListsAreRead() {
        val list = parse(
            """{"type":"members_list","members":[
              {"userid":"12","name":"Sam","ismod":"yes","ishost":"yes","ismuted":"no","isbanned":"no","isowner":true},
              {"userid":"7","name":"ann","ismod":"no","ishost":"no","ismuted":"no","isbanned":"yes","isowner":false}],
              "total":41,"page":2,"filter":"banned"}"""
        ) as ServerMessage.MembersList
        assertEquals(41, list.total)
        assertEquals(2, list.page)
        assertEquals("banned", list.filter)
        assertEquals(ListedMember("12", "Sam", isOwner = true, flags = RoleFlags(isHost = true, isMod = true)), list.members[0])
        assertTrue(list.members[1].flags.isBanned)
    }

    @Test
    fun otherFramesAreIgnored() {
        assertEquals(ServerMessage.Other("change_seat"), parse("""{"type":"change_seat"}"""))
        assertNull(parse("not json"))
        assertNull(parse("""["type","chat"]"""))
        assertNull(parse("""{"message":"no type"}"""))
    }

    @Test
    fun theAppsMessagesAreWritten() {
        assertEquals("auth", sent(ClientMessages.auth("abc")).string("type"))
        assertEquals("abc", sent(ClientMessages.auth("abc")).string("token"))
        assertEquals("a1b2c3d4e5f6", sent(ClientMessages.joinRoom("a1b2c3d4e5f6")).string("room_hash"))
        assertEquals(setOf("type"), sent(ClientMessages.leaveRoom()).keys)
        assertEquals("hi \"you\"", sent(ClientMessages.chat("hi \"you\"")).string("message"))
        val whisper = sent(ClientMessages.whisper("7", "psst"))
        assertEquals("7", whisper.string("target_userid"))
        assertEquals("psst", whisper.string("message"))
        val queued = sent(ClientMessages.queueVideo("dQw4w9WgXcQ", "Song"))
        assertEquals("dQw4w9WgXcQ", queued.string("video_id"))
        assertEquals("Song", queued.string("title"))
        assertEquals(3, sent(ClientMessages.removeQueue(3)).getValue("index").jsonPrimitive.int)
        assertEquals(2, sent(ClientMessages.playAtIndex(2)).getValue("index").jsonPrimitive.int)
        val control = sent(ClientMessages.playbackControl("pause", 42.5))
        assertEquals("pause", control.string("action"))
        assertEquals(42.5, control.getValue("time").jsonPrimitive.double, 0.0)
        assertEquals(0.0, sent(ClientMessages.playbackControl("seek", Double.NaN)).getValue("time").jsonPrimitive.double, 0.0)
        val sync = sent(ClientMessages.syncResponse("7", 12.25, playing = true))
        assertEquals("7", sync.string("requester"))
        assertTrue(sync.getValue("playing").jsonPrimitive.boolean)
        val role = sent(ClientMessages.setUserRole("7", "ismuted", true))
        assertEquals("ismuted", role.string("role"))
        assertTrue(role.getValue("value").jsonPrimitive.boolean)
        assertEquals("7", sent(ClientMessages.kickUser("7")).string("userid"))
        assertEquals("7", sent(ClientMessages.makeHost("7")).string("userid"))
        val members = sent(ClientMessages.getMembersList("mods", 1))
        assertEquals("mods", members.string("filter"))
        assertEquals(1, members.getValue("page").jsonPrimitive.int)
        listOf(
            ClientMessages.clearQueue() to "clear_queue",
            ClientMessages.videoEnded() to "video_ended",
            ClientMessages.videoUnavailable() to "video_unavailable",
            ClientMessages.requestSync() to "request_sync",
            ClientMessages.refreshRoom() to "refresh_room"
        ).forEach { (text, type) -> assertEquals(type, sent(text).string("type")) }
    }
}
