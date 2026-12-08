package com.watchwhatwhere.app.data.rooms

import com.watchwhatwhere.app.data.repository.ServerMessageException
import com.watchwhatwhere.app.data.repository.UnexpectedResponseException
import org.junit.Assert.assertEquals
import org.junit.Test
import java.io.IOException

/** Spec F14.6, F14.13, Appendix B.4: what joinroom's answers and the server's errors lead to. */
class RoomFlowTest {

    @Test
    fun theReconnectSchedule() {
        assertEquals(listOf(1, 2, 4, 8, 16, 30, 30, 30), (1..RoomFlow.MAX_RECONNECT_ATTEMPTS).map { RoomFlow.reconnectDelaySeconds(it) })
        assertEquals(8, RoomFlow.MAX_RECONNECT_ATTEMPTS)
        assertEquals(30, RoomFlow.reconnectDelaySeconds(100))
        assertEquals(1, RoomFlow.reconnectDelaySeconds(0))
    }

    @Test
    fun joinRoomAnswers() {
        assertEquals(JoinRoomOutcome.AskPassword(null), RoomFlow.joinRoomOutcome(ServerMessageException("Password required")))
        assertEquals(
            JoinRoomOutcome.AskPassword("Incorrect password"),
            RoomFlow.joinRoomOutcome(ServerMessageException("Incorrect password"))
        )
        assertEquals(JoinRoomOutcome.NotFound, RoomFlow.joinRoomOutcome(ServerMessageException("Room not found")))
        assertEquals(JoinRoomOutcome.NotLoggedIn, RoomFlow.joinRoomOutcome(RoomsNotLoggedInException()))
        assertEquals(JoinRoomOutcome.NetworkError, RoomFlow.joinRoomOutcome(IOException("offline")))
        assertEquals(JoinRoomOutcome.NetworkError, RoomFlow.joinRoomOutcome(UnexpectedResponseException("x")))
        assertEquals(JoinRoomOutcome.Refused("Invalid action"), RoomFlow.joinRoomOutcome(ServerMessageException("Invalid action")))
    }

    @Test
    fun errorsBeforeTheRoomShowedTheFirstTime() {
        val stage = JoinStage.FIRST_OPEN
        assertEquals(JoinErrorAction.End(RoomEnd.NotFound), RoomFlow.joinError("Room not found", stage))
        assertEquals(JoinErrorAction.End(RoomEnd.NotFound), RoomFlow.joinError("Missing room hash", stage))
        assertEquals(JoinErrorAction.End(RoomEnd.SignInRequired), RoomFlow.joinError("Guests can only join public rooms", stage))
        assertEquals(
            JoinErrorAction.End(RoomEnd.Banned("You are banned from this room")),
            RoomFlow.joinError("You are banned from this room", stage)
        )
        assertEquals(
            JoinErrorAction.End(RoomEnd.CannotJoin("Could not join the room right now. Please try again.", canRetry = true)),
            RoomFlow.joinError(RoomFlow.JOIN_RETRY, stage)
        )
        assertEquals(
            JoinErrorAction.End(RoomEnd.CannotJoin("Not a member of this room", canRetry = false)),
            RoomFlow.joinError("Not a member of this room", stage)
        )
        assertEquals(JoinErrorAction.Retry, RoomFlow.joinError("Not authenticated", stage))
    }

    @Test
    fun errorsDuringAReconnectAttempt() {
        val stage = JoinStage.RECONNECT
        // Retryable: the next attempt follows the schedule.
        assertEquals(JoinErrorAction.Retry, RoomFlow.joinError(RoomFlow.JOIN_RETRY, stage))
        assertEquals(JoinErrorAction.Retry, RoomFlow.joinError("Invalid or expired auth token", stage))
        assertEquals(JoinErrorAction.Retry, RoomFlow.joinError("Not authenticated", stage))
        // Everything else ends the room.
        assertEquals(JoinErrorAction.End(RoomEnd.NotFound), RoomFlow.joinError("Room not found", stage))
        assertEquals(JoinErrorAction.End(RoomEnd.SignInRequired), RoomFlow.joinError("Guests can only join public rooms", stage))
        assertEquals(
            JoinErrorAction.End(RoomEnd.Banned("You are banned from this room")),
            RoomFlow.joinError("You are banned from this room", stage)
        )
        assertEquals(
            JoinErrorAction.End(RoomEnd.CannotJoin("Not a member of this room", canRetry = false)),
            RoomFlow.joinError("Not a member of this room", stage)
        )
    }

    @Test
    fun errorsInAJoinedRoomAreChatLines() {
        val stage = JoinStage.JOINED
        assertEquals(JoinErrorAction.Notice("⚠️ User is not online"), RoomFlow.joinError("User is not online", stage))
        assertEquals(
            JoinErrorAction.Notice("⚠️ No host connected to sync from"),
            RoomFlow.joinError("No host connected to sync from", stage)
        )
        assertEquals(
            JoinErrorAction.Notice("⚠️ Cannot modify someone at or above your rank"),
            RoomFlow.joinError("Cannot modify someone at or above your rank", stage)
        )
        assertEquals(JoinErrorAction.Notice("⚠️ Too many messages, slow down."), RoomFlow.joinError("Too many messages, slow down.", stage))
        // Except a ban and a room that no longer exists.
        assertEquals(
            JoinErrorAction.End(RoomEnd.Banned("You are banned from this room")),
            RoomFlow.joinError("You are banned from this room", stage)
        )
        assertEquals(JoinErrorAction.End(RoomEnd.NotFound), RoomFlow.joinError("Room not found", stage))
    }
}
