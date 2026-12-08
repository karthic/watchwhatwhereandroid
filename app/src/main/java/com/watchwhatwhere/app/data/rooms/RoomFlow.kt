package com.watchwhatwhere.app.data.rooms

import com.watchwhatwhere.app.data.repository.ServerMessageException
import kotlin.math.min

/** Why a room ended for the user (spec F14.6): the screen says so and never reconnects. */
sealed interface RoomEnd {
    /** “Room not found”: the room doesn't exist (any more). */
    data object NotFound : RoomEnd

    /** A guest at a private room: “Sign in to join this room”. */
    data object SignInRequired : RoomEnd

    /** The server says the user is banned ([message] is its text). */
    data class Banned(val message: String) : RoomEnd

    /** A moderator kicked or banned the user ([message] is the server's text). */
    data class Kicked(val message: String) : RoomEnd

    /** “Cannot join room” with [message]; [canRetry]: offer “Try again”. */
    data class CannotJoin(val message: String, val canRetry: Boolean) : RoomEnd
}

/** What joinroom's answer leads to (spec F14.6, steps 1 and 2). */
sealed interface JoinRoomOutcome {
    /** A member now: connect as the account. */
    data object Connect : JoinRoomOutcome

    /** A private room: ask for the password ([error] under the field). */
    data class AskPassword(val error: String?) : JoinRoomOutcome

    data object NotFound : JoinRoomOutcome

    /** “Not logged in”: confirm with a session check, then go on as a guest. */
    data object NotLoggedIn : JoinRoomOutcome

    /** The phone couldn't reach the site (or the reply couldn't be read). */
    data object NetworkError : JoinRoomOutcome

    /** Any other refusal, with the site's text. */
    data class Refused(val message: String) : JoinRoomOutcome
}

/** Where the open flow is when the server reports an error before room_state. */
enum class JoinStage {
    /** The first connection of this visit. */
    FIRST_OPEN,

    /** A reconnect attempt (or a rejoin): the room was shown before. */
    RECONNECT,

    /** After room_state: the room shows. */
    JOINED
}

/** What a server `error` leads to (spec F14.6 steps 5-6, F14.13, Appendix B.4). */
sealed interface JoinErrorAction {
    /** A failed attempt: close this socket, the next reconnect attempt follows the schedule. */
    data object Retry : JoinErrorAction

    /** The room ends for the user. */
    data class End(val end: RoomEnd) : JoinErrorAction

    /** A system line in the chat (“⚠️ <message>”). */
    data class Notice(val text: String) : JoinErrorAction
}

object RoomFlow {
    const val INVALID_TOKEN = "Invalid or expired auth token"
    const val NOT_AUTHENTICATED = "Not authenticated"
    const val ROOM_NOT_FOUND = "Room not found"
    const val MISSING_HASH = "Missing room hash"
    const val GUESTS_PUBLIC_ONLY = "Guests can only join public rooms"
    const val PASSWORD_REQUIRED = "Password required"
    const val INCORRECT_PASSWORD = "Incorrect password"

    /** ws_server.py JOIN_RETRY_MESSAGE (written for the website's “reload the page”). */
    const val JOIN_RETRY = "Could not join the room right now. Please reload the page to try again."

    /** What the app says for [JOIN_RETRY]. */
    const val JOIN_RETRY_TEXT = "Could not join the room right now. Please try again."

    const val MAX_RECONNECT_ATTEMPTS = 8

    /** Reconnect attempt [attempt] (1…8) waits min(30, 2^(attempt−1)) seconds: 1, 2, 4, 8, 16, 30, 30, 30. */
    fun reconnectDelaySeconds(attempt: Int): Int {
        val n = attempt.coerceIn(1, 31)
        return min(30, 1 shl (n - 1))
    }

    /** joinroom refused or failed with [error]. */
    fun joinRoomOutcome(error: Throwable): JoinRoomOutcome = when (error) {
        is RoomsNotLoggedInException -> JoinRoomOutcome.NotLoggedIn
        is ServerMessageException -> when (val message = error.message.orEmpty()) {
            PASSWORD_REQUIRED -> JoinRoomOutcome.AskPassword(null)
            INCORRECT_PASSWORD -> JoinRoomOutcome.AskPassword(INCORRECT_PASSWORD)
            ROOM_NOT_FOUND -> JoinRoomOutcome.NotFound
            else -> JoinRoomOutcome.Refused(message.ifBlank { "The site couldn't do that." })
        }
        else -> JoinRoomOutcome.NetworkError
    }

    /** The server's error [message] at [stage]. (An invalid token on `auth` is retried once before this.) */
    fun joinError(message: String, stage: JoinStage): JoinErrorAction {
        if (message.contains("banned", ignoreCase = true)) return JoinErrorAction.End(RoomEnd.Banned(message))
        if (message == ROOM_NOT_FOUND || message == MISSING_HASH) return JoinErrorAction.End(RoomEnd.NotFound)
        if (stage == JoinStage.JOINED) return JoinErrorAction.Notice(RoomTexts.warning(message))
        return when (message) {
            GUESTS_PUBLIC_ONLY -> JoinErrorAction.End(RoomEnd.SignInRequired)
            JOIN_RETRY -> if (stage == JoinStage.RECONNECT) JoinErrorAction.Retry
                else JoinErrorAction.End(RoomEnd.CannotJoin(JOIN_RETRY_TEXT, canRetry = true))
            NOT_AUTHENTICATED, INVALID_TOKEN -> JoinErrorAction.Retry
            else -> JoinErrorAction.End(RoomEnd.CannotJoin(message, canRetry = false))
        }
    }
}
