package com.watchwhatwhere.app.data.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F14.8, F14.14: the chat log, its de-duplication, hiding, the rate guard and report details. */
class RoomChatTest {

    private fun chat(userId: String, text: String, time: Double) = WireChat(userId, "U$userId", RoomsJson.DEFAULT_AVATAR, text, time)

    private fun ChatLog.texts(): List<String> = rows.map {
        when (it) {
            is ChatRow.Message -> it.text
            is ChatRow.Whisper -> "w:" + it.text
            is ChatRow.System -> "s:" + it.text
        }
    }

    @Test
    fun historyIsNotAddedTwice() {
        val first = ChatLog()
            .system("Welcome to R!")
            .history(listOf(chat("1", "a", 10.5), chat("2", "b", 11.0)))
            .whisper(WireWhisper("2", "1", "U2", "U1", "psst", 11.5), myUserId = "1")
        // A reconnect's room_state resends the history with what came since.
        val second = first.history(listOf(chat("1", "a", 10.5), chat("2", "b", 11.0), chat("3", "c", 12.0)))
        assertEquals(listOf("s:Welcome to R!", "a", "b", "w:psst", "c"), second.texts())
        // Same user and time = the same message; another time is another message.
        assertEquals(5, second.message(chat("3", "c", 12.0)).rows.size)
        assertEquals(6, second.message(chat("3", "c", 12.5)).rows.size)
        // Every row has its own key.
        assertEquals(second.rows.size, second.rows.map { it.seq }.toSet().size)
    }

    @Test
    fun onlyTheLastThreeHundredRowsAreKept() {
        var log = ChatLog()
        repeat(305) { log = log.system("line $it") }
        assertEquals(ChatLog.MAX_ROWS, log.rows.size)
        assertEquals("s:line 5", log.texts().first())
        assertEquals(305L, log.nextSeq)
    }

    @Test
    fun whispersKnowTheOtherPerson() {
        val log = ChatLog()
            .whisper(WireWhisper("1", "2", "Me", "Ann", "hi", 1.0), myUserId = "1")
            .whisper(WireWhisper("2", "1", "Ann", "Me", "hey", 2.0), myUserId = "1")
        val mine = log.rows[0] as ChatRow.Whisper
        val theirs = log.rows[1] as ChatRow.Whisper
        assertTrue(mine.mine)
        assertEquals("2", mine.otherUserId)
        assertEquals("Ann", mine.otherName)
        assertFalse(theirs.mine)
        assertEquals("2", theirs.otherUserId)
        assertEquals("Ann", theirs.otherName)
    }

    @Test
    fun hiddenUsersDisappearAlsoFromWhatCameBefore() {
        val log = ChatLog()
            .message(chat("5", "spam", 1.0))
            .message(chat("6", "fine", 2.0))
            .whisper(WireWhisper("5", "1", "U5", "Me", "spam whisper", 3.0), myUserId = "1")
            .whisper(WireWhisper("1", "5", "Me", "U5", "my reply", 4.0), myUserId = "1")
            .system("U5 joined")
        assertEquals(listOf("spam", "fine", "w:spam whisper", "w:my reply", "s:U5 joined"), log.texts())
        val visible = log.visible(setOf("5")).map {
            when (it) {
                is ChatRow.Message -> it.text
                is ChatRow.Whisper -> "w:" + it.text
                is ChatRow.System -> "s:" + it.text
            }
        }
        assertEquals(listOf("fine", "w:my reply", "s:U5 joined"), visible)
        assertEquals(log.rows, log.visible(emptySet()))
    }

    @Test
    fun theRateGuardFollowsTheServersLimit() {
        val guard = ChatRateGuard()
        for (t in 0L until 10L) {
            assertTrue(guard.canSend(t * 100))
            guard.record(t * 100)
        }
        assertFalse(guard.canSend(950))
        assertEquals(10_000L, guard.nextAllowedAt(950))
        // The first message leaves the 10 s window.
        assertTrue(guard.canSend(10_000))
        assertNull(guard.nextAllowedAt(10_000))
    }

    @Test
    fun reportDetailsAreExact() {
        assertEquals(
            "Report from the WatchWhatWhere Android app\n" +
                "Room: Movie Night (https://watchwhatwhere.com/rooms/a1b2c3d4e5f6)\n" +
                "User: Ann (user id 7)\n" +
                "Message: you are all wrong\n" +
                "Time: 2026-12-08 04:01:59 UTC",
            RoomReport.text("Movie Night", "a1b2c3d4e5f6", "Ann", "7", "you are all wrong", 1796702519000L)
        )
        assertTrue(
            RoomReport.text("R", "a1", "Ann", "7", null, 0L).contains("Message: (no message selected)\nTime: 1970-01-01 00:00:00 UTC")
        )
    }

    @Test
    fun chatTexts() {
        assertEquals("Welcome to Movie Night!", RoomTexts.welcome("Movie Night"))
        assertEquals("Ann joined", RoomTexts.joined("Ann"))
        assertEquals("Ann left", RoomTexts.left("Ann"))
        assertEquals("Now playing: Song", RoomTexts.nowPlaying("Song"))
        assertEquals("👑 Ann is now the active host", RoomTexts.activeHost("Ann"))
        assertEquals("⚠️ User is not online", RoomTexts.warning("User is not online"))
    }
}
