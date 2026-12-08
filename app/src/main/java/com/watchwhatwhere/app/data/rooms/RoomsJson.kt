package com.watchwhatwhere.app.data.rooms

import com.watchwhatwhere.app.data.repository.ServerMessageException
import com.watchwhatwhere.app.data.repository.SiteJson
import com.watchwhatwhere.app.data.repository.UnexpectedResponseException
import com.watchwhatwhere.app.di.SITE_BASE_URL
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.longOrNull

/**
 * rooms.php answered {"success":false,"error":"Not logged in"}: the request carried no session.
 * The caller confirms it with a session check (spec §1.3) before it tells the user anything.
 */
class RoomsNotLoggedInException : Exception("Not logged in")

/**
 * Reading the replies of inputs/rooms.php, inputs/room_counts.php and inputs/youtube.php (spec
 * F14.2; checked against the PHP). Ids and counts come as numbers or numeric strings (PDO), so
 * every field is read leniently; a field of the wrong type counts as missing; a room without a
 * usable hash is skipped.
 */
object RoomsJson {

    const val NOT_LOGGED_IN = "Not logged in"

    /** youtube.php's title when it doesn't know a video (also the app's fallback, decision D18). */
    const val DEFAULT_VIDEO_TITLE = "YouTube Video"

    /** The site's default avatar (rooms.php, ws_server.py). */
    val DEFAULT_AVATAR: String = SITE_BASE_URL + "img/useravatars/defaultavatar.png"

    private val TOKEN = Regex("^[a-f0-9]{32}$")

    /** listrooms: {"success":true,"favorite_rooms":[...],"my_rooms":[...],"other_rooms":[...]}. */
    fun directory(body: String): RoomDirectory {
        val root = reply(body)
        return RoomDirectory(
            favorites = rooms(root["favorite_rooms"], withRole = true),
            mine = rooms(root["my_rooms"], withRole = true),
            others = rooms(root["other_rooms"], withRole = false)
        )
    }

    /** getauth / getguestauth: {"success":true,"token","userid",...}. */
    fun token(body: String, serverDateMillis: Long?, receivedAtMillis: Long): RoomToken {
        val root = reply(body)
        val token = J.string(root["token"])?.trim()?.takeIf { TOKEN.matches(it) }
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        val userId = J.id(root["userid"])
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        return RoomToken(
            token = token,
            userId = userId,
            isGuest = J.bool(root["is_guest"]) ?: RoomIds.isGuest(userId),
            serverDateMillis = serverDateMillis,
            receivedAtMillis = receivedAtMillis
        )
    }

    /** createroom: the new room's hash. */
    fun createdRoomHash(body: String): String {
        val room = reply(body)["room"] as? JsonObject
        return J.string(room?.get("hash"))?.trim()?.takeIf { RoomLinks.isHash(it) }
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
    }

    /** joinroom: the room's name (null when the reply has none). */
    fun joinedRoomName(body: String): String? {
        val room = reply(body)["room"] as? JsonObject
        return J.string(room?.get("nama"))?.trim()?.takeIf { it.isNotEmpty() }
    }

    /** updateroom and deleteroom: {"success":true,...}. */
    fun done(body: String) {
        reply(body)
    }

    /** togglefavorite: {"success":true,"isfavorite":"yes"/"no"}. */
    fun favorite(body: String): Boolean = J.yes(reply(body)["isfavorite"])

    /** room_counts.php: {"<hash>": <online count>, ...}; {} (or PHP's []) when none. */
    fun counts(body: String): Map<String, Int> = when (val root = SiteJson.parse(body)) {
        is JsonObject -> root.mapNotNull { (hash, value) ->
            val count = J.long(value)?.coerceIn(0L, Int.MAX_VALUE.toLong())?.toInt() ?: return@mapNotNull null
            if (RoomLinks.isHash(hash)) hash to count else null
        }.toMap()
        is JsonArray -> emptyMap()
        else -> throw UnexpectedResponseException("The site sent a reply the app can't read.")
    }

    /** youtube.php video_title: the title, or null when the site has none. */
    fun videoTitle(body: String): String? {
        val root = try {
            SiteJson.parse(body) as? JsonObject
        } catch (e: UnexpectedResponseException) {
            null
        } ?: return null
        if (J.bool(root["success"]) != true) return null
        return J.string(root["title"])?.trim()?.takeIf { it.isNotEmpty() }
    }

    /**
     * youtube.php playlist: {"success":true,"videos":[{video_id,title}]} (each video once, in
     * playlist order; entries without a valid id are skipped), or the site's reason as a
     * [PlaylistRefusedException] (its reason null when none was given).
     */
    fun playlist(body: String): List<PlaylistVideo> {
        val root = SiteJson.parse(body) as? JsonObject
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        if (J.bool(root["success"]) != true) {
            throw PlaylistRefusedException(J.string(root["error"])?.trim()?.takeIf { it.isNotEmpty() })
        }
        return (root["videos"] as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val id = J.string(obj["video_id"])?.trim()?.takeIf { YouTubeLinks.isVideoId(it) } ?: return@mapNotNull null
            PlaylistVideo(id, J.string(obj["title"])?.trim()?.takeIf { it.isNotEmpty() } ?: DEFAULT_VIDEO_TITLE)
        }
    }

    /**
     * A member's photo as an absolute https URL: site paths (/img/..., /uploads/...) are made
     * absolute, provider photos are kept, and none (or anything else) is the site's default avatar.
     */
    fun avatarUrl(raw: String?): String {
        val url = raw?.trim()
        return when {
            url.isNullOrEmpty() -> DEFAULT_AVATAR
            url.startsWith("https://") -> url
            url.startsWith("//") -> "https:$url"
            url.startsWith("/") -> SITE_BASE_URL.trimEnd('/') + url
            else -> DEFAULT_AVATAR
        }
    }

    // ── internals ───────────────────────────────────────────────────────────

    /**
     * A rooms.php reply as an object: {"success":false,"error":"Not logged in"} is
     * [RoomsNotLoggedInException], any other refusal a [ServerMessageException] with the site's
     * text, and anything that isn't a JSON object an [UnexpectedResponseException].
     */
    private fun reply(body: String): JsonObject {
        val root = SiteJson.parse(body) as? JsonObject
            ?: throw UnexpectedResponseException("The site sent a reply the app can't read.")
        val success = J.bool(root["success"])
        val error = J.string(root["error"])?.trim()?.takeIf { it.isNotEmpty() }
        if (success != true) {
            if (error == NOT_LOGGED_IN) throw RoomsNotLoggedInException()
            if (success == false || error != null) throw ServerMessageException(error ?: "The site couldn't do that.")
            throw UnexpectedResponseException("The site sent a reply the app can't read.")
        }
        return root
    }

    private fun rooms(element: JsonElement?, withRole: Boolean): List<RoomSummary> =
        (element as? JsonArray).orEmpty().mapNotNull { entry ->
            val obj = entry as? JsonObject ?: return@mapNotNull null
            val hash = J.string(obj["hash"])?.trim()?.takeIf { RoomLinks.isHash(it) } ?: return@mapNotNull null
            RoomSummary(
                hash = hash,
                name = J.string(obj["nama"])?.trim().orEmpty(),
                description = J.string(obj["description"])?.trim().orEmpty(),
                isPrivate = J.string(obj["privacy"])?.trim() == "private",
                hostMode = HostMode.of(J.string(obj["host_mode"])),
                ownerName = J.string(obj["owner_name"])?.trim()?.takeIf { it.isNotEmpty() } ?: "Unknown",
                role = if (withRole) role(obj) else null
            )
        }.distinctBy { it.hash }

    /** “Owner” (is_owner 1 or "1"), else “Host” (ishost yes), else “Mod” (ismod yes), else “Member”. */
    private fun role(obj: JsonObject): RoomRole = when {
        J.bool(obj["is_owner"]) == true -> RoomRole.OWNER
        J.yes(obj["ishost"]) -> RoomRole.HOST
        J.yes(obj["ismod"]) -> RoomRole.MOD
        else -> RoomRole.MEMBER
    }
}

/** youtube.php refused a playlist; [reason] is its text (“Invalid playlist ID”, a YouTube message) or null. */
class PlaylistRefusedException(val reason: String?) : Exception(reason ?: "No videos found in playlist")

/** Lenient readers for the site's JSON fields (numbers as strings, "yes"/"no", 1/"1"). */
internal object J {
    /** A string, or a number's or boolean's text; null for null, objects and arrays. */
    fun string(element: JsonElement?): String? =
        (element as? JsonPrimitive)?.takeUnless { it is JsonNull }?.contentOrNull

    /** A user id: a non-empty string or a number, as text (ids are compared as strings). */
    fun id(element: JsonElement?): String? {
        val p = element as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        val long = if (p.isString) null else p.longOrNull
        return (long?.toString() ?: p.content).trim().takeIf { it.isNotEmpty() }
    }

    fun long(element: JsonElement?): Long? {
        val p = element as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        p.longOrNull?.let { return it }
        val text = p.content.trim()
        text.toLongOrNull()?.let { return it }
        return text.toDoubleOrNull()?.takeIf { it.isFinite() }?.toLong()
    }

    fun int(element: JsonElement?): Int? =
        long(element)?.coerceIn(Int.MIN_VALUE.toLong(), Int.MAX_VALUE.toLong())?.toInt()

    /** A finite number (also from a numeric string). */
    fun double(element: JsonElement?): Double? {
        val p = element as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        val value = p.doubleOrNull ?: p.content.trim().toDoubleOrNull() ?: return null
        return value.takeIf { it.isFinite() }
    }

    /** true/false, also 1/0 and "1"/"0"; null when absent or something else. */
    fun bool(element: JsonElement?): Boolean? {
        val p = element as? JsonPrimitive ?: return null
        if (p is JsonNull) return null
        p.booleanOrNull?.let { return it }
        return when (p.content.trim()) {
            "1" -> true
            "0" -> false
            else -> null
        }
    }

    /** users_rooms_members flags: "yes" (also true) is set, anything else is not. */
    fun yes(element: JsonElement?): Boolean {
        val p = element as? JsonPrimitive ?: return false
        if (p is JsonNull) return false
        return p.booleanOrNull == true || p.content.trim().equals("yes", ignoreCase = true)
    }
}
