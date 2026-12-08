package com.watchwhatwhere.app.data.rooms

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonObjectBuilder
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.put

/** A message from the Rooms WebSocket server (spec Appendix B.2, from ws_server.py). */
sealed interface ServerMessage {
    data class AuthOk(val userId: String, val isGuest: Boolean) : ServerMessage

    data class Error(val message: String) : ServerMessage

    data class RoomState(
        val room: RoomInfo,
        val activeHostId: String?,
        val members: List<RoomMember>,
        val currentVideo: CurrentVideo?,
        val queue: List<QueueItem>,
        val currentQueueIndex: Int,
        val chatHistory: List<WireChat>,
        /** my_membership.isfavorite (registered users only; null for guests). */
        val isFavorite: Boolean?
    ) : ServerMessage

    data class MembersUpdate(
        val members: List<RoomMember>,
        val joined: UserRef?,
        val left: UserRef?,
        val silent: Boolean
    ) : ServerMessage

    data class Chat(val chat: WireChat) : ServerMessage

    data class Whisper(val whisper: WireWhisper) : ServerMessage

    data class QueueUpdate(val queue: List<QueueItem>, val currentQueueIndex: Int) : ServerMessage

    data class VideoLoaded(val videoId: String, val title: String, val startedAt: Double, val queueIndex: Int) : ServerMessage

    /** [action] is "pause", "resume" or "seek". */
    data class PlaybackControl(val action: String, val time: Double) : ServerMessage

    data object VideoEnded : ServerMessage

    data class ActiveHostChanged(val activeHostId: String?, val activeHostName: String?) : ServerMessage

    data class SyncRequest(val requester: String) : ServerMessage

    data class SyncResponse(val time: Double, val playing: Boolean) : ServerMessage

    data class HostsUpdate(val hostMode: HostMode) : ServerMessage

    /** [roles] null: the server sent {} (it couldn't read the row), so the old flags stay. */
    data class UserRoleUpdated(val userId: String, val roles: RoleFlags?) : ServerMessage

    data class RoomRefreshed(val room: RoomInfo) : ServerMessage

    data class MembersList(val members: List<ListedMember>, val total: Int, val page: Int, val filter: String) : ServerMessage

    data class Kicked(val message: String) : ServerMessage

    /** A type the app doesn't use (ignored). */
    data class Other(val type: String) : ServerMessage
}

/**
 * Reading the server's JSON text frames ([parse]) and writing the app's ([ClientMessages]).
 * Unknown types and fields are ignored; a frame that isn't a JSON object, or a message without
 * the fields it needs, is dropped (null).
 */
object RoomMessages {

    private const val FALLBACK_ERROR = "Something went wrong"

    fun parse(text: String): ServerMessage? {
        val root = try {
            Json.parseToJsonElement(text) as? JsonObject
        } catch (e: Exception) {
            null
        } ?: return null
        val type = J.string(root["type"]) ?: return null
        return when (type) {
            "auth_ok" -> J.id(root["userid"])?.let { id ->
                ServerMessage.AuthOk(id, J.bool(root["is_guest"]) ?: RoomIds.isGuest(id))
            }
            "error" -> ServerMessage.Error(J.string(root["message"])?.takeIf { it.isNotBlank() } ?: FALLBACK_ERROR)
            "room_state" -> roomState(root)
            "members_update" -> ServerMessage.MembersUpdate(
                members = members(root["members"]),
                joined = userRef(root["joined"]),
                left = userRef(root["left"]),
                silent = J.bool(root["silent"]) == true
            )
            "chat" -> chat(root)?.let { ServerMessage.Chat(it) }
            "whisper" -> whisper(root)?.let { ServerMessage.Whisper(it) }
            "queue_update" -> ServerMessage.QueueUpdate(queue(root["video_queue"]), J.int(root["current_queue_index"]) ?: -1)
            "video_loaded" -> {
                val id = videoId(root["video_id"]) ?: return null
                ServerMessage.VideoLoaded(
                    videoId = id,
                    title = title(root["title"]),
                    startedAt = J.double(root["started_at"]) ?: 0.0,
                    queueIndex = J.int(root["queue_index"]) ?: -1
                )
            }
            "playback_control" -> {
                val action = J.string(root["action"])?.takeIf { it == "pause" || it == "resume" || it == "seek" }
                    ?: return null
                ServerMessage.PlaybackControl(action, time(root["time"]))
            }
            "video_ended" -> ServerMessage.VideoEnded
            "active_host_changed" -> ServerMessage.ActiveHostChanged(
                activeHostId = J.id(root["active_host_id"]),
                activeHostName = J.string(root["active_host_name"])?.takeIf { it.isNotBlank() }
            )
            "sync_request" -> J.id(root["requester"])?.let { ServerMessage.SyncRequest(it) }
            "sync_response" -> ServerMessage.SyncResponse(time(root["time"]), J.bool(root["playing"]) == true)
            "hosts_update" -> ServerMessage.HostsUpdate(HostMode.of(J.string(root["host_mode"])))
            "user_role_updated" -> J.id(root["userid"])?.let { id ->
                val roles = root["roles"] as? JsonObject
                ServerMessage.UserRoleUpdated(
                    userId = id,
                    roles = if (roles.isNullOrEmpty()) null else RoleFlags(
                        isHost = J.yes(roles["ishost"]),
                        isMod = J.yes(roles["ismod"]),
                        isMuted = J.yes(roles["ismuted"]),
                        isBanned = J.yes(roles["isbanned"])
                    )
                )
            }
            "room_refreshed" -> room(root["room"])?.let { ServerMessage.RoomRefreshed(it) }
            "members_list" -> ServerMessage.MembersList(
                members = (root["members"] as? JsonArray).orEmpty().mapNotNull { listedMember(it) },
                total = J.int(root["total"])?.coerceAtLeast(0) ?: 0,
                page = J.int(root["page"])?.coerceAtLeast(0) ?: 0,
                filter = J.string(root["filter"]) ?: "all"
            )
            "kicked" -> ServerMessage.Kicked(
                J.string(root["message"])?.takeIf { it.isNotBlank() } ?: "You have been removed from this room"
            )
            else -> ServerMessage.Other(type)
        }
    }

    private fun roomState(root: JsonObject): ServerMessage.RoomState? {
        val room = room(root["room"]) ?: return null
        val membership = root["my_membership"] as? JsonObject
        return ServerMessage.RoomState(
            room = room,
            activeHostId = J.id(root["active_host_id"]),
            members = members(root["members"]),
            currentVideo = currentVideo(root["current_video"]),
            queue = queue(root["video_queue"]),
            currentQueueIndex = J.int(root["current_queue_index"]) ?: -1,
            chatHistory = (root["chat_history"] as? JsonArray).orEmpty().mapNotNull { (it as? JsonObject)?.let(::chat) },
            isFavorite = membership?.let { J.yes(it["isfavorite"]) }
        )
    }

    private fun room(element: JsonElement?): RoomInfo? {
        val obj = element as? JsonObject ?: return null
        val owner = obj["owner"] as? JsonObject
        return RoomInfo(
            hash = J.string(obj["hash"])?.trim().orEmpty(),
            name = J.string(obj["name"])?.trim().orEmpty(),
            description = J.string(obj["description"])?.trim().orEmpty(),
            isPrivate = J.string(obj["privacy"])?.trim() == "private",
            hostMode = HostMode.of(J.string(obj["host_mode"])),
            ownerId = J.id(owner?.get("userid")).orEmpty(),
            ownerName = J.string(owner?.get("name"))?.trim().orEmpty()
        )
    }

    private fun members(element: JsonElement?): List<RoomMember> =
        (element as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val userId = J.id(obj["userid"]) ?: return@mapNotNull null
            RoomMember(
                clientId = J.string(obj["client_id"]).orEmpty(),
                userId = userId,
                name = J.string(obj["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "User",
                picture = RoomsJson.avatarUrl(J.string(obj["picture"])),
                flags = RoleFlags(
                    isHost = J.bool(obj["ishost"]) == true,
                    isMod = J.bool(obj["ismod"]) == true,
                    isMuted = J.bool(obj["ismuted"]) == true,
                    isBanned = J.bool(obj["isbanned"]) == true
                )
            )
        }

    private fun listedMember(element: JsonElement): ListedMember? {
        val obj = element as? JsonObject ?: return null
        val userId = J.id(obj["userid"]) ?: return null
        return ListedMember(
            userId = userId,
            name = J.string(obj["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "User $userId",
            isOwner = J.bool(obj["isowner"]) == true,
            flags = RoleFlags(
                isHost = J.yes(obj["ishost"]),
                isMod = J.yes(obj["ismod"]),
                isMuted = J.yes(obj["ismuted"]),
                isBanned = J.yes(obj["isbanned"])
            )
        )
    }

    private fun currentVideo(element: JsonElement?): CurrentVideo? {
        val obj = element as? JsonObject ?: return null
        val id = videoId(obj["video_id"]) ?: return null
        return CurrentVideo(
            videoId = id,
            title = title(obj["title"]),
            state = J.string(obj["state"])?.trim() ?: "idle",
            time = time(obj["time"]),
            startedAt = J.double(obj["started_at"]) ?: 0.0,
            queueIndex = J.int(obj["queue_index"]) ?: -1
        )
    }

    private fun queue(element: JsonElement?): List<QueueItem> =
        (element as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            QueueItem(
                videoId = videoId(obj["video_id"]) ?: return@mapNotNull null,
                title = title(obj["title"]),
                addedBy = J.string(obj["added_by"])?.trim().orEmpty()
            )
        }

    private fun chat(obj: JsonObject): WireChat? {
        val userId = J.id(obj["userid"]) ?: return null
        val message = J.string(obj["message"]) ?: return null
        return WireChat(
            userId = userId,
            name = J.string(obj["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "User",
            picture = RoomsJson.avatarUrl(J.string(obj["picture"])),
            message = message,
            time = J.double(obj["time"]) ?: 0.0
        )
    }

    private fun whisper(obj: JsonObject): WireWhisper? {
        val from = J.id(obj["from_userid"]) ?: return null
        val to = J.id(obj["to_userid"]) ?: return null
        return WireWhisper(
            fromUserId = from,
            toUserId = to,
            name = J.string(obj["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "User",
            toName = J.string(obj["to_name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "User",
            message = J.string(obj["message"]) ?: return null,
            time = J.double(obj["time"]) ?: 0.0
        )
    }

    private fun userRef(element: JsonElement?): UserRef? {
        val obj = element as? JsonObject ?: return null
        val id = J.id(obj["userid"]) ?: return null
        return UserRef(id, J.string(obj["name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "Someone")
    }

    private fun videoId(element: JsonElement?): String? = J.string(element)?.trim()?.takeIf { YouTubeLinks.isVideoId(it) }

    private fun title(element: JsonElement?): String =
        J.string(element)?.trim()?.takeIf { it.isNotEmpty() } ?: RoomsJson.DEFAULT_VIDEO_TITLE

    /** A playback time in seconds, never negative (0 when missing). */
    private fun time(element: JsonElement?): Double = (J.double(element) ?: 0.0).coerceAtLeast(0.0)
}

/** The app's messages to the Rooms WebSocket server (spec Appendix B.1). */
object ClientMessages {
    fun auth(token: String): String = message("auth") { put("token", token) }

    fun joinRoom(hash: String): String = message("join_room") { put("room_hash", hash) }

    fun leaveRoom(): String = message("leave_room") {}

    fun chat(text: String): String = message("chat") { put("message", text) }

    fun whisper(targetUserId: String, text: String): String = message("whisper") {
        put("target_userid", targetUserId)
        put("message", text)
    }

    fun queueVideo(videoId: String, title: String): String = message("queue_video") {
        put("video_id", videoId)
        put("title", title)
    }

    fun removeQueue(index: Int): String = message("remove_queue") { put("index", index) }

    fun clearQueue(): String = message("clear_queue") {}

    fun playAtIndex(index: Int): String = message("play_at_index") { put("index", index) }

    /** [action] "pause", "resume" or "seek"; [time] in seconds. */
    fun playbackControl(action: String, time: Double): String = message("playback_control") {
        put("action", action)
        put("time", seconds(time))
    }

    fun videoEnded(): String = message("video_ended") {}

    fun videoUnavailable(): String = message("video_unavailable") {}

    fun requestSync(): String = message("request_sync") {}

    fun syncResponse(requester: String, time: Double, playing: Boolean): String = message("sync_response") {
        put("requester", requester)
        put("time", seconds(time))
        put("playing", playing)
    }

    fun refreshRoom(): String = message("refresh_room") {}

    /** [role] "ishost", "ismod", "ismuted" or "isbanned". */
    fun setUserRole(userId: String, role: String, value: Boolean): String = message("set_user_role") {
        put("userid", userId)
        put("role", role)
        put("value", value)
    }

    fun kickUser(userId: String): String = message("kick_user") { put("userid", userId) }

    fun makeHost(userId: String): String = message("make_host") { put("userid", userId) }

    /** [filter] "all", "mods", "hosts", "banned" or "muted"; [page] from 0. */
    fun getMembersList(filter: String, page: Int): String = message("get_members_list") {
        put("filter", filter)
        put("page", page)
    }

    /** A finite, non-negative number of seconds (the server refuses NaN and infinities). */
    private fun seconds(value: Double): Double = if (value.isFinite()) value.coerceAtLeast(0.0) else 0.0

    private fun message(type: String, fields: JsonObjectBuilder.() -> Unit): String =
        buildJsonObject {
            put("type", type)
            fields()
        }.toString()
}
