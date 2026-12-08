package com.watchwhatwhere.app.data.rooms

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.text.ParseException
import java.text.SimpleDateFormat
import java.util.Locale
import java.util.TimeZone
import kotlin.math.abs
import kotlin.math.max

/**
 * The room clock (spec F14.10.1): the server's started_at values are its time.time(), so a phone
 * whose clock is off would start videos at the wrong place. The offset comes from the HTTP Date
 * of the token reply.
 */
object RoomClock {
    /** Smaller differences are rounding (the Date header has whole seconds): no correction. */
    private const val MIN_OFFSET_SECONDS = 2.0

    /**
     * Seconds to add to the device clock: (server Date, whole seconds) − (device time when the
     * reply arrived), when that is at least 2 s either way; else 0.
     */
    fun offsetSeconds(serverDateMillis: Long?, receivedAtMillis: Long): Double {
        if (serverDateMillis == null) return 0.0
        val offset = (serverDateMillis / 1000).toDouble() - receivedAtMillis / 1000.0
        return if (abs(offset) >= MIN_OFFSET_SECONDS) offset else 0.0
    }

    /** An HTTP Date header ("Tue, 08 Dec 2026 04:01:59 GMT"), or null when it can't be read. */
    fun parseHttpDate(value: String?): Long? {
        val text = value?.trim()?.takeIf { it.isNotEmpty() } ?: return null
        val format = SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US).apply {
            timeZone = TimeZone.getTimeZone("GMT")
            isLenient = false
        }
        return try {
            format.parse(text)?.time
        } catch (e: ParseException) {
            null
        }
    }
}

/** The room's playback as the app follows it (spec F14.10.2). */
enum class PlayState { PLAYING, PAUSED, IDLE }

/**
 * What the room is playing: [videoId] in [state], at [anchorPos] seconds at room time [anchorAt]
 * (server seconds, [RoomClock]). Nothing plays when [state] is IDLE.
 */
data class Playback(
    val videoId: String? = null,
    val title: String? = null,
    val queueIndex: Int = -1,
    val state: PlayState = PlayState.IDLE,
    val anchorPos: Double = 0.0,
    val anchorAt: Double = 0.0
) {
    val isIdle: Boolean get() = state == PlayState.IDLE || videoId == null

    /** Where the video should be at room time [now]. */
    fun expectedPosition(now: Double): Double =
        if (state == PlayState.PLAYING) max(0.0, anchorPos + (now - anchorAt)) else anchorPos

    /** `pause` at [time]. */
    fun pausedAt(time: Double, now: Double): Playback =
        if (isIdle) this else copy(state = PlayState.PAUSED, anchorPos = time, anchorAt = now)

    /** `resume` from [time] now. */
    fun resumedAt(time: Double, now: Double): Playback =
        if (isIdle) this else copy(state = PlayState.PLAYING, anchorPos = time, anchorAt = now)

    /** `seek` to [time] now (the state stays). */
    fun seekedTo(time: Double, now: Double): Playback =
        if (isIdle) this else copy(anchorPos = time, anchorAt = now)

    companion object {
        val IDLE = Playback()

        /** room_state's current_video: null or "idle" is IDLE (decision D20). */
        fun of(video: CurrentVideo?, now: Double): Playback {
            if (video == null) return IDLE
            return when (video.state) {
                "idle" -> IDLE
                "paused" -> Playback(video.videoId, video.title, video.queueIndex, PlayState.PAUSED, video.time, now)
                else -> loaded(video.videoId, video.title, video.queueIndex, video.startedAt, now)
            }
        }

        /** A video that started at room time [startedAt] (video_loaded, or a playing room_state). */
        fun loaded(videoId: String, title: String, queueIndex: Int, startedAt: Double, now: Double): Playback =
            Playback(videoId, title, queueIndex, PlayState.PLAYING, max(0.0, now - startedAt), now)
    }
}

/**
 * The echo window (spec F14.10.3): player state changes right after the app moved the player are
 * the app's own, not the user's. Every apply() opens it for 2 s; after a load it also stays open
 * until the player first settles (playing, paused, cued or ended), for at most 15 s. Times are
 * monotonic milliseconds (SystemClock.elapsedRealtime).
 */
class EchoWindow(private val lengthMs: Long = LENGTH_MS, private val loadHoldMs: Long = LOAD_HOLD_MS) {
    private var openUntil = Long.MIN_VALUE
    private var loadHoldUntil = Long.MIN_VALUE

    fun open(nowMs: Long) {
        openUntil = nowMs + lengthMs
    }

    /** A video is being loaded: open until it settles. */
    fun openForLoad(nowMs: Long) {
        open(nowMs)
        loadHoldUntil = nowMs + loadHoldMs
    }

    fun isOpen(nowMs: Long): Boolean = nowMs < openUntil || nowMs < loadHoldUntil

    /** The player reported [state]: a settled state ends the hold of a load (after this change). */
    fun onPlayerState(state: Int) {
        if (state in PlayerStates.SETTLED) loadHoldUntil = Long.MIN_VALUE
    }

    companion object {
        const val LENGTH_MS = 2_000L
        const val LOAD_HOLD_MS = 15_000L
    }
}

/** YouTube's player states (the IFrame API's numbers). */
object PlayerStates {
    const val UNSTARTED = -1
    const val ENDED = 0
    const val PLAYING = 1
    const val PAUSED = 2
    const val BUFFERING = 3
    const val CUED = 5

    /** The states a load ends in. */
    val SETTLED = setOf(PLAYING, PAUSED, CUED, ENDED)
}

/** What the player tells the app (spec F14.10.4, F14.10.5). */
object PlaybackDecisions {
    /**
     * Someone who is not the active host moved the player themselves (play or pause outside the
     * echo window while the room has a video): they are no longer synced.
     */
    fun drifted(state: Int, echoOpen: Boolean, isActiveHost: Boolean, roomIdle: Boolean): Boolean =
        !isActiveHost && !echoOpen && !roomIdle && (state == PlayerStates.PLAYING || state == PlayerStates.PAUSED)

    /**
     * The active host's report of [state] to the room ("resume" or "pause"), or null: nothing for
     * other states, inside the echo window, or when not the active host.
     */
    fun hostReport(state: Int, echoOpen: Boolean, isActiveHost: Boolean): String? = when {
        !isActiveHost || echoOpen -> null
        state == PlayerStates.PLAYING -> "resume"
        state == PlayerStates.PAUSED -> "pause"
        else -> null
    }

    /**
     * A video loaded at [start] seconds was already over ([duration] known): the website's check
     * after a load. Only for starts of 1 s or more.
     */
    fun alreadyOver(start: Double, duration: Double): Boolean =
        start >= 1.0 && duration > 0.0 && start >= duration - 1.0

    /** apply() seeks when the player is more than this many seconds off. */
    const val SEEK_TOLERANCE = 2.0

    fun isOff(playerTime: Double, expected: Double): Boolean = abs(playerTime - expected) > SEEK_TOLERANCE
}

/** Something the player page reported (rooms_player.html `ww.poll()` events). */
sealed interface PlayerEvent {
    data object Ready : PlayerEvent
    data class StateChange(val state: Int, val time: Double) : PlayerEvent
    data class Error(val code: Int) : PlayerEvent
    data object ApiError : PlayerEvent
}

/** One `ww.poll()` result. */
data class PlayerStatus(
    val ready: Boolean,
    val state: Int?,
    val time: Double,
    val duration: Double,
    val videoId: String?,
    val events: List<PlayerEvent>
)

/** A command for the player page (spec Appendix C). */
sealed interface PlayerCommand {
    data class Load(val videoId: String, val start: Double, val play: Boolean) : PlayerCommand
    data object Play : PlayerCommand
    data object Pause : PlayerCommand
    data class Seek(val seconds: Double) : PlayerCommand
    data object Stop : PlayerCommand
}

/** The bridge to the player page: the scripts the app runs and the poll it reads (spec Appendix C). */
object PlayerBridge {
    const val POLL = "ww.poll()"

    /** The JavaScript for [command] (arguments JSON-encoded). */
    fun script(command: PlayerCommand): String = when (command) {
        is PlayerCommand.Load -> "ww.load(${JsonPrimitive(command.videoId)}, ${number(command.start)}, ${command.play})"
        PlayerCommand.Play -> "ww.play()"
        PlayerCommand.Pause -> "ww.pause()"
        is PlayerCommand.Seek -> "ww.seek(${number(command.seconds)})"
        PlayerCommand.Stop -> "ww.stop()"
    }

    /**
     * The value evaluateJavascript hands back for `ww.poll()`: the poll returns a JSON string, so
     * this is a JSON string literal holding JSON (decoded twice). Null when the page isn't there
     * yet ("null") or the value can't be read.
     */
    fun parsePoll(raw: String?): PlayerStatus? {
        if (raw.isNullOrBlank()) return null
        return try {
            val outer = Json.parseToJsonElement(raw) as? JsonPrimitive ?: return null
            if (!outer.isString) return null
            val obj = Json.parseToJsonElement(outer.content) as? JsonObject ?: return null
            PlayerStatus(
                ready = J.bool(obj["ready"]) == true,
                state = J.int(obj["state"]),
                time = J.double(obj["time"])?.coerceAtLeast(0.0) ?: 0.0,
                duration = J.double(obj["duration"])?.coerceAtLeast(0.0) ?: 0.0,
                videoId = J.string(obj["videoId"])?.takeIf { YouTubeLinks.isVideoId(it) },
                events = (obj["events"] as? JsonArray).orEmpty().mapNotNull { entry ->
                    val event = entry as? JsonObject ?: return@mapNotNull null
                    when (J.string(event["type"])) {
                        "ready" -> PlayerEvent.Ready
                        "state" -> J.int(event["state"])?.let {
                            PlayerEvent.StateChange(it, J.double(event["time"])?.coerceAtLeast(0.0) ?: 0.0)
                        }
                        "error" -> PlayerEvent.Error(J.int(event["code"]) ?: 0)
                        "apierror" -> PlayerEvent.ApiError
                        else -> null
                    }
                }
            )
        } catch (e: Exception) {
            null
        }
    }

    private fun number(value: Double): String = if (value.isFinite()) value.coerceAtLeast(0.0).toString() else "0"
}

/** Player error texts and what the active host does about them (spec F14.10.6, room.js). */
object PlayerErrors {
    const val REMOVING = "🗑️ Removing from queue and skipping…"
    const val SKIPPING = "⏭️ Skipping to next video…"
    const val GUARD = "⚠️ Videos can't play on this phone right now, so it no longer skips them for the room."
    const val PLAYER_FAILED = "Couldn't load the YouTube player. Check your connection."

    /** The active host reports an error this long after it (as the website does). */
    const val REPORT_DELAY_MS = 1_250L

    fun text(code: Int): String = when (code) {
        101, 150 -> "⚠️ This video cannot be played here — embed disabled by the video owner."
        100 -> "⚠️ Video not found (removed or private)."
        2 -> "⚠️ Invalid video ID."
        5 -> "⚠️ Video cannot be played in this player."
        else -> "⚠️ Video playback error (code $code)."
    }

    /** The video can't be played anywhere: removed from the queue (video_unavailable), else skipped (video_ended). */
    fun removesVideo(code: Int): Boolean = code == 100 || code == 101 || code == 150
}

/**
 * Decision D21: a phone whose player can't play YouTube must not empty a room's queue. Errors on
 * the first [limit] − 1 different videos in a row are reported; the error on the [limit]th
 * different video trips the guard (not reported), and nothing is reported until a video plays.
 */
class PlayerErrorGuard(private val limit: Int = 3) {
    private val failedVideos = LinkedHashSet<String>()
    private var noticeShown = false

    val isTripped: Boolean get() = failedVideos.size >= limit

    /** A player error on [videoId]: true when this phone may still report it to the room. */
    fun onError(videoId: String?): Boolean {
        if (videoId != null) failedVideos += videoId
        return !isTripped
    }

    /** The guard's notice, the first time it is due (then null until it trips again). */
    fun takeNotice(): String? {
        if (!isTripped || noticeShown) return null
        noticeShown = true
        return PlayerErrors.GUARD
    }

    /** A video plays: the count starts again. */
    fun onPlaying() {
        failedVideos.clear()
        noticeShown = false
    }
}
