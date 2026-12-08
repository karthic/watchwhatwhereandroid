package com.watchwhatwhere.app.data.rooms

/**
 * Watch Rooms (spec F14): the data the Rooms list and a room work with. Everything here is plain
 * Kotlin, read from the site's JSON by [RoomsJson] (REST) and [RoomMessages] (WebSocket).
 */

/** Who may queue videos and drive playback in a room (spec F14.1). */
enum class HostMode(
    /** The server's value (users_rooms.host_mode). */
    val key: String,
    /** The choice in the create and settings forms. */
    val label: String,
    /** The room screen's subtitle. */
    val subtitle: String
) {
    ANYONE("anyone", "Anyone can control playback", "Anyone can control"),
    HOST_ONLY("hostonly", "Anyone can host, host controls", "Anyone can host, host controls"),
    APPROVED("approved", "Only approved hosts", "Approved hosts only");

    companion object {
        /** The server's value; anything else is “anyone”, as rooms.php stores it. */
        fun of(value: String?): HostMode {
            val key = value?.trim()
            return entries.firstOrNull { it.key == key } ?: ANYONE
        }
    }
}

/** The user's role badge on a Favorites or My Rooms card (spec F14.4). */
enum class RoomRole(val label: String) {
    OWNER("Owner"),
    HOST("Host"),
    MOD("Mod"),
    MEMBER("Member")
}

/** A room card in the Rooms list (listrooms). */
data class RoomSummary(
    val hash: String,
    val name: String,
    val description: String,
    val isPrivate: Boolean,
    val hostMode: HostMode,
    val ownerName: String,
    /** The user's role (Favorites and My Rooms only), else null. */
    val role: RoomRole?
)

/** listrooms: the three sections of the Rooms list, each in the site's order. */
data class RoomDirectory(
    val favorites: List<RoomSummary> = emptyList(),
    val mine: List<RoomSummary> = emptyList(),
    val others: List<RoomSummary> = emptyList()
) {
    val isEmpty: Boolean get() = favorites.isEmpty() && mine.isEmpty() && others.isEmpty()
}

/**
 * A one-time WebSocket token (getauth / getguestauth): good for one `auth` within 60 s.
 * [serverDateMillis] is the reply's HTTP Date and [receivedAtMillis] the device time it arrived,
 * for the room clock ([RoomClock]).
 */
data class RoomToken(
    val token: String,
    val userId: String,
    val isGuest: Boolean,
    val serverDateMillis: Long?,
    val receivedAtMillis: Long
)

/** The fields of the create and settings forms (the password is kept apart: never saved). */
data class RoomForm(
    val name: String = "",
    val description: String = "",
    val isPrivate: Boolean = false,
    val hostMode: HostMode = HostMode.ANYONE
)

/** A room as the WebSocket describes it (room_state, room_refreshed). */
data class RoomInfo(
    val hash: String,
    val name: String,
    val description: String,
    val isPrivate: Boolean,
    val hostMode: HostMode,
    val ownerId: String,
    val ownerName: String
)

/** A member's role flags as the server keeps them in users_rooms_members. */
data class RoleFlags(
    val isHost: Boolean = false,
    val isMod: Boolean = false,
    val isMuted: Boolean = false,
    val isBanned: Boolean = false
)

/** One connection in a room (room_state / members_update `members`): a user on two devices is two. */
data class RoomMember(
    val clientId: String,
    val userId: String,
    val name: String,
    /** An absolute https URL (site-relative paths are made absolute; none: the site's default). */
    val picture: String,
    val flags: RoleFlags
) {
    val isGuest: Boolean get() = RoomIds.isGuest(userId)
}

/** A queued video. */
data class QueueItem(val videoId: String, val title: String, val addedBy: String)

/** A video of a playlist import (youtube.php playlist). */
data class PlaylistVideo(val videoId: String, val title: String)

/** room_state's current_video. */
data class CurrentVideo(
    val videoId: String,
    val title: String,
    /** "playing", "paused" or "idle". */
    val state: String,
    val time: Double,
    val startedAt: Double,
    val queueIndex: Int
)

/** A chat message as the server sends it (live, or in room_state's chat_history). */
data class WireChat(
    val userId: String,
    val name: String,
    val picture: String,
    val message: String,
    /** The server's time.time() (seconds, with a fraction): with [userId] it identifies the message. */
    val time: Double
)

/** A whisper as the server sends it (to the sender and to the target). */
data class WireWhisper(
    val fromUserId: String,
    val toUserId: String,
    val name: String,
    val toName: String,
    val message: String,
    val time: Double
)

/** Someone who joined or left (members_update). */
data class UserRef(val userId: String, val name: String)

/** A row of the moderators' Members panel (members_list). */
data class ListedMember(
    val userId: String,
    val name: String,
    val isOwner: Boolean,
    val flags: RoleFlags
)

/** User ids in the Rooms protocol are strings: digits for members, guest_<16 hex> for guests. */
object RoomIds {
    fun isGuest(userId: String?): Boolean = userId != null && userId.startsWith("guest_")
}
