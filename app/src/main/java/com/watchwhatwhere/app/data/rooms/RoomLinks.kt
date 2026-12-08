package com.watchwhatwhere.app.data.rooms

import com.watchwhatwhere.app.di.SITE_BASE_URL
import java.util.Locale

/** Room links and codes (spec F14.5, §1.10). */
object RoomLinks {
    /** The Rooms WebSocket (Apache proxies it to ws_server.py). Opened without cookies. */
    const val SOCKET_URL = "wss://watchwhatwhere.com/websocket"

    /** Hashes as the server accepts them (createroom mints 12; ws_server.py takes 1-64 lower-case hex). */
    private val HASH = Regex("^[a-f0-9]{1,64}$")

    /** What “Join a room” says for anything that isn't a room link or code. */
    const val NOT_A_LINK = "That isn't a room link or code."

    fun isHash(value: String?): Boolean = value != null && HASH.matches(value)

    /** https://watchwhatwhere.com/rooms/<hash> */
    fun roomUrl(hash: String): String = SITE_BASE_URL + "rooms/" + hash

    /** The share sheet's text (spec F14.12). */
    fun shareText(roomName: String, hash: String): String =
        "Join me in “$roomName” on WatchWhatWhere: ${roomUrl(hash)}"

    /**
     * The room hash in what the user pasted into “Join a room”: a link to
     * watchwhatwhere.com/rooms/<hash> (with or without the scheme, with www., a trailing slash, a
     * query or a fragment) or a bare code. Lower-cased; null when it isn't one.
     */
    fun parseRoomLink(input: String): String? {
        var text = input.trim()
        if (text.isEmpty()) return null
        val lower = text.lowercase(Locale.ROOT)
        val schemeEnd = when {
            lower.startsWith("https://") -> "https://".length
            lower.startsWith("http://") -> "http://".length
            else -> 0
        }
        text = text.substring(schemeEnd)
        if (text.lowercase(Locale.ROOT).startsWith("www.")) text = text.substring(4)
        val code = if (text.lowercase(Locale.ROOT).startsWith("watchwhatwhere.com/")) {
            val path = text.substring("watchwhatwhere.com/".length)
                .substringBefore('#')
                .substringBefore('?')
                .trimEnd('/')
            val segments = path.split('/')
            if (segments.size != 2 || !segments[0].equals("rooms", ignoreCase = true)) return null
            segments[1]
        } else {
            // A bare code: no scheme, no other host, nothing else around it.
            if (schemeEnd != 0 || text.contains('/')) return null
            text
        }
        return code.lowercase(Locale.ROOT).takeIf { isHash(it) }
    }
}

/**
 * YouTube links in the queue's “Add” field, exactly as the website's room.js reads them
 * (extractYouTubeId / extractPlaylistId, both case-insensitive, on the trimmed text). The
 * website's JavaScript `\w` and `\b` are ASCII-only, so they are spelled out here as
 * [A-Za-z0-9_] (Android's ICU regexes would otherwise match letters of every script).
 */
object YouTubeLinks {
    private val BARE_ID = Regex("^[A-Za-z0-9_-]{11}$")

    private val VIDEO = Regex(
        "^(?:https?://)?(?:www\\.|m\\.)?(?:youtube(?:-nocookie)?\\.com|youtu\\.be)/" +
            "(?:(?:.*?(?:(?<![A-Za-z0-9_])v=|(?<![A-Za-z0-9_])vi=|v%3D|vi%3D))|(?:embed|v|e|shorts|vi)(?:/|%2F)|watch/)?" +
            "([A-Za-z0-9_-]{11})(?:[^A-Za-z0-9_-].*)?$",
        RegexOption.IGNORE_CASE
    )

    private val PLAYLIST = Regex(
        "^(?:https?://)?(?:www\\.|m\\.|music\\.)?(?:youtube(?:-nocookie)?\\.com|youtu\\.be)/" +
            "(?:(?:.*?(?:(?<![A-Za-z0-9_])list=|list%3D))|embed/videoseries(?:/|\\?list=)?)" +
            "([A-Za-z0-9_-]+)(?:[^A-Za-z0-9_-].*)?$",
        RegexOption.IGNORE_CASE
    )

    /** A video id as the server accepts it (ws_server.py _VIDEO_ID_RE). */
    fun isVideoId(value: String?): Boolean = value != null && BARE_ID.matches(value)

    /**
     * The video id in [text]: a bare 11-character id or a YouTube video link; else null. An
     * embed/videoseries link gives no video id (its 11 letters are not one): it is a playlist.
     */
    fun videoId(text: String): String? {
        val value = text.trim()
        if (value.isEmpty()) return null
        if (BARE_ID.matches(value)) return value
        return VIDEO.find(value)?.groupValues?.get(1)?.takeUnless { it.equals(VIDEOSERIES, ignoreCase = true) }
    }

    private const val VIDEOSERIES = "videoseries"

    /** The playlist id in a YouTube playlist link; else null. */
    fun playlistId(text: String): String? {
        val value = text.trim()
        if (value.isEmpty()) return null
        return PLAYLIST.find(value)?.groupValues?.get(1)
    }
}
