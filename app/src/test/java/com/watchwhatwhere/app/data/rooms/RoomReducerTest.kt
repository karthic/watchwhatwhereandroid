package com.watchwhatwhere.app.data.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F14.8-F14.11, F14.10.2: the room's state after each server message. */
class RoomReducerTest {

    private val now = 1_000.0
    private val room = RoomInfo("a1b2c3d4e5f6", "Movie Night", "Fridays", false, HostMode.ANYONE, "12", "Sam")

    private fun member(id: String, name: String, flags: RoleFlags = RoleFlags(), client: String = id) =
        RoomMember(client, id, name, RoomsJson.DEFAULT_AVATAR, flags)

    private fun roomState(
        video: CurrentVideo? = CurrentVideo("dQw4w9WgXcQ", "Song", "playing", 0.0, now - 30, 0),
        history: List<WireChat> = listOf(WireChat("12", "Sam", RoomsJson.DEFAULT_AVATAR, "hi", 990.5)),
        favorite: Boolean? = true
    ) = ServerMessage.RoomState(
        room = room,
        activeHostId = "12",
        members = listOf(member("12", "Sam", RoleFlags(isHost = true, isMod = true)), member("7", "Ann")),
        currentVideo = video,
        queue = listOf(QueueItem("dQw4w9WgXcQ", "Song", "Sam"), QueueItem("9bZkp7q19f0", "Other", "Ann")),
        currentQueueIndex = 0,
        chatHistory = history,
        isFavorite = favorite
    )

    private fun joined(): RoomModel =
        RoomReducer.reduce(RoomModel(myUserId = "7", isGuest = false), roomState(), now).model

    private fun RoomModel.lines(): List<String> = chat.rows.map {
        when (it) {
            is ChatRow.Message -> it.text
            is ChatRow.Whisper -> "w:" + it.text
            is ChatRow.System -> "s:" + it.text
        }
    }

    @Test
    fun roomStateFillsTheModelAndWelcomesOnce() {
        val first = RoomReducer.reduce(RoomModel(myUserId = "7", isGuest = false), roomState(), now)
        assertEquals(PlayerAction.APPLY, first.player)
        val model = first.model
        assertEquals(room, model.room)
        assertEquals("12", model.activeHostId)
        assertEquals(2, model.members.size)
        assertEquals(2, model.queue.size)
        assertTrue(model.isFavorite)
        assertEquals(PlayState.PLAYING, model.playback.state)
        assertEquals(30.0, model.playback.anchorPos, 1e-9)
        assertEquals(listOf("s:Welcome to Movie Night!", "s:Fridays", "hi"), model.lines())
        assertTrue(model.welcomed)
        assertEquals(0, model.playingIndex)

        // After a reconnect: the same history, one new message; no second welcome.
        val again = RoomReducer.reduce(
            model,
            roomState(
                history = listOf(
                    WireChat("12", "Sam", RoomsJson.DEFAULT_AVATAR, "hi", 990.5),
                    WireChat("7", "Ann", RoomsJson.DEFAULT_AVATAR, "back", 995.0)
                ),
                favorite = null
            ),
            now
        ).model
        assertEquals(listOf("s:Welcome to Movie Night!", "s:Fridays", "hi", "back"), again.lines())
        assertFalse(again.isFavorite)
    }

    @Test
    fun anIdleRoomShowsNothingPlaying() {
        val idle = RoomReducer.reduce(
            RoomModel(myUserId = "7", isGuest = false),
            roomState(video = CurrentVideo("dQw4w9WgXcQ", "Song", "idle", 0.0, 0.0, 0)),
            now
        ).model
        assertTrue(idle.playback.isIdle)
        assertEquals(-1, idle.playingIndex)
        val none = RoomReducer.reduce(RoomModel(), roomState(video = null), now).model
        assertTrue(none.playback.isIdle)
    }

    @Test
    fun nothingCountsBeforeTheRoomState() {
        val empty = RoomModel(myUserId = "7", isGuest = false)
        val reduction = RoomReducer.reduce(empty, ServerMessage.Chat(WireChat("12", "Sam", "", "early", 1.0)), now)
        assertEquals(empty, reduction.model)
        assertEquals(PlayerAction.NONE, reduction.player)
    }

    @Test
    fun membersComeAndGo() {
        val model = joined()
        val joinedUpdate = RoomReducer.reduce(
            model,
            ServerMessage.MembersUpdate(model.members + member("8", "Bo"), joined = UserRef("8", "Bo"), left = null, silent = false),
            now
        ).model
        assertEquals(3, joinedUpdate.members.size)
        assertEquals("s:Bo joined", joinedUpdate.lines().last())
        val left = RoomReducer.reduce(joinedUpdate, ServerMessage.MembersUpdate(model.members, null, UserRef("8", "Bo"), false), now).model
        assertEquals("s:Bo left", left.lines().last())
        val silent = RoomReducer.reduce(left, ServerMessage.MembersUpdate(model.members, null, null, silent = true), now).model
        assertEquals(left.chat, silent.chat)
    }

    @Test
    fun queueUpdates() {
        val model = joined()
        val update = RoomReducer.reduce(model, ServerMessage.QueueUpdate(listOf(QueueItem("9bZkp7q19f0", "Other", "Ann")), -1), now)
        assertEquals(PlayerAction.NONE, update.player)
        assertEquals(1, update.model.queue.size)
        // Removing the playing item doesn't stop it on the server.
        assertEquals(PlayState.PLAYING, update.model.playback.state)
        assertEquals("12", update.model.activeHostId)

        // An empty queue: the server went idle with no active host and says nothing more.
        val cleared = RoomReducer.reduce(model, ServerMessage.QueueUpdate(emptyList(), -1), now)
        assertEquals(PlayerAction.APPLY, cleared.player)
        assertTrue(cleared.model.playback.isIdle)
        assertNull(cleared.model.activeHostId)
    }

    @Test
    fun videoLoadedAndEnded() {
        val model = joined()
        val loaded = RoomReducer.reduce(model, ServerMessage.VideoLoaded("9bZkp7q19f0", "Other", now - 5, 1), now)
        assertEquals(PlayerAction.APPLY, loaded.player)
        assertEquals("9bZkp7q19f0", loaded.model.playback.videoId)
        assertEquals(PlayState.PLAYING, loaded.model.playback.state)
        assertEquals(5.0, loaded.model.playback.anchorPos, 1e-9)
        assertEquals(1, loaded.model.currentQueueIndex)
        assertEquals("s:Now playing: Other", loaded.model.lines().last())

        val ended = RoomReducer.reduce(loaded.model, ServerMessage.VideoEnded, now)
        assertEquals(PlayerAction.APPLY, ended.player)
        assertTrue(ended.model.playback.isIdle)
        assertNull(ended.model.activeHostId)
        assertEquals("s:Video ended. Load another!", ended.model.lines().last())
    }

    @Test
    fun playbackControlsAppliedOnlyWhileSynced() {
        val model = joined()
        val paused = RoomReducer.reduce(model, ServerMessage.PlaybackControl("pause", 42.0), now)
        assertEquals(PlayerAction.APPLY_IF_SYNCED, paused.player)
        assertEquals(PlayState.PAUSED, paused.model.playback.state)
        assertEquals(42.0, paused.model.playback.anchorPos, 0.0)
        val resumed = RoomReducer.reduce(paused.model, ServerMessage.PlaybackControl("resume", 50.0), now)
        assertEquals(PlayState.PLAYING, resumed.model.playback.state)
        assertEquals(52.0, resumed.model.playback.expectedPosition(now + 2), 1e-9)
        val seeked = RoomReducer.reduce(paused.model, ServerMessage.PlaybackControl("seek", 10.0), now)
        assertEquals(PlayState.PAUSED, seeked.model.playback.state)
        assertEquals(10.0, seeked.model.playback.anchorPos, 0.0)
    }

    @Test
    fun syncAnswers() {
        val model = joined()
        val synced = RoomReducer.reduce(model, ServerMessage.SyncResponse(77.0, playing = false), now)
        assertEquals(PlayerAction.SYNCED, synced.player)
        assertEquals(PlayState.PAUSED, synced.model.playback.state)
        assertEquals(77.0, synced.model.playback.anchorPos, 0.0)
        assertEquals("s:Synced with host", synced.model.lines().last())
    }

    @Test
    fun theActiveHostMoves() {
        val model = joined()
        val named = RoomReducer.reduce(model, ServerMessage.ActiveHostChanged("7", "Ann"), now).model
        assertEquals("7", named.activeHostId)
        assertTrue(named.permissions.isActiveHost)
        assertEquals("s:👑 Ann is now the active host", named.lines().last())
        val cleared = RoomReducer.reduce(named, ServerMessage.ActiveHostChanged(null, null), now).model
        assertNull(cleared.activeHostId)
        assertEquals(named.chat, cleared.chat)
    }

    @Test
    fun rolesChangeOnEveryConnectionOfTheUser() {
        val model = joined().copy(
            members = listOf(member("12", "Sam"), member("7", "Ann"), member("7", "Ann", client = "second"))
        )
        val muted = RoomReducer.reduce(model, ServerMessage.UserRoleUpdated("7", RoleFlags(isMuted = true)), now).model
        assertTrue(muted.members.filter { it.userId == "7" }.all { it.flags.isMuted })
        assertFalse(muted.permissions.canChat)
        // {}: the old flags stay.
        val unknown = RoomReducer.reduce(muted, ServerMessage.UserRoleUpdated("7", null), now).model
        assertEquals(muted.members, unknown.members)
    }

    @Test
    fun theRoomChanges() {
        val model = joined()
        val refreshed = RoomReducer.reduce(
            model,
            ServerMessage.RoomRefreshed(room.copy(name = "New", description = "", isPrivate = true, hostMode = HostMode.APPROVED)),
            now
        ).model
        assertEquals("New", refreshed.room?.name)
        assertTrue(refreshed.room?.isPrivate == true)
        assertEquals(HostMode.APPROVED, refreshed.room?.hostMode)
        // Ann is a member: in approved mode she may no longer queue.
        assertFalse(refreshed.permissions.canQueue)
        val hosts = RoomReducer.reduce(model, ServerMessage.HostsUpdate(HostMode.HOST_ONLY), now).model
        assertEquals(HostMode.HOST_ONLY, hosts.room?.hostMode)
    }

    @Test
    fun kickedEndsTheRoom() {
        val reduction = RoomReducer.reduce(joined(), ServerMessage.Kicked("You have been banned from this room"), now)
        assertEquals(RoomEnd.Kicked("You have been banned from this room"), reduction.end)
    }

    @Test
    fun chatAndWhispersAreAdded() {
        val model = joined()
        val chatted = RoomReducer.reduce(model, ServerMessage.Chat(WireChat("12", "Sam", RoomsJson.DEFAULT_AVATAR, "yo", 999.0)), now).model
        assertEquals("yo", chatted.lines().last())
        val whispered = RoomReducer.reduce(chatted, ServerMessage.Whisper(WireWhisper("7", "12", "Ann", "Sam", "psst", 999.5)), now).model
        assertTrue((whispered.chat.rows.last() as ChatRow.Whisper).mine)
    }
}
