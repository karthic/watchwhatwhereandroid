package com.watchwhatwhere.app.data.rooms

import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale
import java.util.TimeZone

/** A row of the room chat (spec F14.8). [seq] is unique in a room's log (a stable list key). */
sealed interface ChatRow {
    val seq: Long

    data class Message(
        override val seq: Long,
        val userId: String,
        val name: String,
        val picture: String,
        val text: String,
        /** The server's time (seconds): with [userId] it identifies the message. */
        val time: Double
    ) : ChatRow

    data class Whisper(
        override val seq: Long,
        val fromUserId: String,
        val toUserId: String,
        val fromName: String,
        val toName: String,
        val text: String,
        val time: Double,
        /** I sent it (it reads “Whisper to <to_name>”). */
        val mine: Boolean
    ) : ChatRow {
        /** The other person of the whisper (a tap whispers back to them). */
        val otherUserId: String get() = if (mine) toUserId else fromUserId
        val otherName: String get() = if (mine) toName else fromName
    }

    data class System(override val seq: Long, val text: String) : ChatRow
}

/**
 * The room's chat as the app keeps it: the last [MAX_ROWS] rows, oldest first. Every room_state
 * resends up to 50 past messages ([history]); a message already shown (same user, same server
 * time) is not added twice, and whispers and system lines received earlier stay.
 */
data class ChatLog(val rows: List<ChatRow> = emptyList(), val nextSeq: Long = 0) {

    fun system(text: String): ChatLog = add(ChatRow.System(nextSeq, text))

    /** A live chat message (dropped when it is already shown). */
    fun message(chat: WireChat): ChatLog = if (isShown(chat)) this else add(row(chat, nextSeq))

    fun whisper(whisper: WireWhisper, myUserId: String): ChatLog = add(
        ChatRow.Whisper(
            seq = nextSeq,
            fromUserId = whisper.fromUserId,
            toUserId = whisper.toUserId,
            fromName = whisper.name,
            toName = whisper.toName,
            text = whisper.message,
            time = whisper.time,
            mine = whisper.fromUserId == myUserId
        )
    )

    /** room_state's chat_history: the messages not shown yet, in their order. */
    fun history(messages: List<WireChat>): ChatLog {
        var log = this
        for (chat in messages) {
            if (!log.isShown(chat)) log = log.add(row(chat, log.nextSeq))
        }
        return log
    }

    /**
     * The rows to show: chat messages and whispers of [hidden] users are left out (whispers I
     * sent stay), so hiding someone also hides what they sent before.
     */
    fun visible(hidden: Set<String>): List<ChatRow> =
        if (hidden.isEmpty()) rows else rows.filter { isVisible(it, hidden) }

    private fun isShown(chat: WireChat): Boolean =
        rows.any { it is ChatRow.Message && it.userId == chat.userId && it.time == chat.time }

    private fun add(row: ChatRow): ChatLog {
        val all = rows + row
        return ChatLog(if (all.size > MAX_ROWS) all.takeLast(MAX_ROWS) else all, nextSeq + 1)
    }

    private fun row(chat: WireChat, seq: Long) =
        ChatRow.Message(seq, chat.userId, chat.name, chat.picture, chat.message, chat.time)

    companion object {
        const val MAX_ROWS = 300

        /** Whether [row] shows while [hidden] users are hidden. */
        fun isVisible(row: ChatRow, hidden: Set<String>): Boolean = when (row) {
            is ChatRow.Message -> row.userId !in hidden
            is ChatRow.Whisper -> row.mine || row.fromUserId !in hidden
            is ChatRow.System -> true
        }
    }
}

/**
 * The app's side of the server's chat limit (ws_server.py CHAT_MAX / CHAT_WINDOW): at most [max]
 * chat messages and whispers in any [windowMs]. Times are monotonic milliseconds.
 */
class ChatRateGuard(private val max: Int = 10, private val windowMs: Long = 10_000L) {
    private val sent = ArrayDeque<Long>()

    fun canSend(nowMs: Long): Boolean {
        prune(nowMs)
        return sent.size < max
    }

    fun record(nowMs: Long) {
        prune(nowMs)
        sent.addLast(nowMs)
    }

    /** When one more can be sent, or null when one can be sent now. */
    fun nextAllowedAt(nowMs: Long): Long? {
        prune(nowMs)
        return if (sent.size < max) null else sent.first() + windowMs
    }

    private fun prune(nowMs: Long) {
        while (sent.isNotEmpty() && nowMs - sent.first() >= windowMs) sent.removeFirst()
    }
}

/** Chat texts (spec F14.8, exact). */
object RoomTexts {
    const val TERMS_NOTICE = "Chat is public to everyone in this room. By chatting you agree to the Terms of Service."
    const val SLOW_DOWN = "Slow down! Too many messages."
    const val MUTED = "You are muted in this room."
    const val VIDEO_ENDED = "Video ended. Load another!"
    const val SYNCED = "Synced with host"
    const val ADDED_FAVORITE = "⭐ Added to favorites"
    const val REMOVED_FAVORITE = "☆ Removed from favorites"
    const val FAVORITE_FAILED = "Could not update favorites"
    const val SETTINGS_UPDATED = "Room settings updated"
    const val NO_HOST_TO_SYNC = "No host connected to sync from"

    fun welcome(roomName: String): String = "Welcome to $roomName!"
    fun joined(name: String): String = "$name joined"
    fun left(name: String): String = "$name left"
    fun nowPlaying(title: String): String = "Now playing: $title"
    fun activeHost(name: String): String = "👑 $name is now the active host"
    fun warning(message: String): String = "⚠️ $message"
}

/**
 * The details copied for a report (spec F14.14): reports go through the contact page, so the
 * user pastes these into their message.
 */
object RoomReport {
    const val NO_MESSAGE = "(no message selected)"

    fun text(roomName: String, hash: String, userName: String, userId: String, message: String?, timeMillis: Long): String {
        val time = SimpleDateFormat("yyyy-MM-dd HH:mm:ss", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("UTC")
        }.format(Date(timeMillis))
        return buildString {
            append("Report from the WatchWhatWhere Android app\n")
            append("Room: ").append(roomName).append(" (").append(RoomLinks.roomUrl(hash)).append(")\n")
            append("User: ").append(userName).append(" (user id ").append(userId).append(")\n")
            append("Message: ").append(message ?: NO_MESSAGE).append('\n')
            append("Time: ").append(time).append(" UTC")
        }
    }
}
