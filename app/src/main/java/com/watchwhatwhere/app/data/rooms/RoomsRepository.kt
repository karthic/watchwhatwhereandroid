package com.watchwhatwhere.app.data.rooms

import com.watchwhatwhere.app.data.api.RoomsApi
import com.watchwhatwhere.app.data.repository.SessionProbe
import com.watchwhatwhere.app.data.repository.resultOf
import dagger.Lazy
import okhttp3.ResponseBody
import retrofit2.HttpException
import retrofit2.Response
import javax.inject.Inject
import javax.inject.Singleton

/**
 * Watch Rooms over HTTP (spec F14.2): the Rooms list, live counts, one-time WebSocket tokens and
 * the room actions. Nothing here is saved on the phone (rooms change all the time).
 *
 * Refusals carry the site's text ([com.watchwhatwhere.app.data.repository.ServerMessageException]).
 * rooms.php's “Not logged in” is confirmed with a session check before the user is told anything
 * (spec §1.3): the actions that need an account fail with what the check found
 * ([com.watchwhatwhere.app.data.repository.NotSignedInException] when the session ended, else
 * [com.watchwhatwhere.app.data.repository.ActionUnavailableException]); [joinRoom] and
 * [memberToken] fail with [RoomsNotLoggedInException] instead, because the room screen then goes
 * on as a guest (it confirms the session itself, [confirmNoSession]).
 */
@Singleton
class RoomsRepository @Inject constructor(
    private val api: RoomsApi,
    // Lazy: the session prober (AuthRepository) is built after the network layer.
    private val sessionProbe: Lazy<SessionProbe>
) {

    /** The Rooms list (signed out: the public rooms only). */
    suspend fun listRooms(): Result<RoomDirectory> = resultOf {
        RoomsJson.directory(post(mapOf("dowhat" to "listrooms")))
    }

    /** How many people are in each room right now (only rooms the user may see). */
    suspend fun roomCounts(): Result<Map<String, Int>> = resultOf {
        RoomsJson.counts(body(api.roomCounts()))
    }

    /** A token for a guest (anyone can have one; guests join public rooms only). */
    suspend fun guestToken(): Result<RoomToken> = resultOf { token("getguestauth") }

    /** A token for the signed-in account ([RoomsNotLoggedInException] without a session). */
    suspend fun memberToken(): Result<RoomToken> = resultOf { token("getauth") }

    /**
     * Become a member of [hash] (the owner and members need no [password]). Returns the room's
     * name. Refused with the site's text: “Room not found”, “Password required”, “Incorrect
     * password”; [RoomsNotLoggedInException] without a session.
     */
    suspend fun joinRoom(hash: String, password: String): Result<String?> = resultOf {
        RoomsJson.joinedRoomName(post(mapOf("dowhat" to "joinroom", "hash" to hash, "password" to password.trim())))
    }

    /** Create a room; returns its hash. Refused with the site's text (“Room name too long”...). */
    suspend fun createRoom(form: RoomForm, password: String): Result<String> = resultOf {
        signedIn(RoomForms.createFields(form, password), RoomsJson::createdRoomHash)
    }

    /** The owner's Room settings. */
    suspend fun updateRoom(hash: String, form: RoomForm, password: String): Result<Unit> = resultOf {
        signedIn(RoomForms.updateFields(hash, form, password), RoomsJson::done)
    }

    /** The owner deletes [hash] (people in it stay connected until they leave, spec F14.12). */
    suspend fun deleteRoom(hash: String): Result<Unit> = resultOf {
        signedIn(mapOf("dowhat" to "deleteroom", "hash" to hash), RoomsJson::done)
    }

    /** Star or unstar [hash]; returns whether it is a favorite now. */
    suspend fun toggleFavorite(hash: String): Result<Boolean> = resultOf {
        signedIn(mapOf("dowhat" to "togglefavorite", "hash" to hash), RoomsJson::favorite)
    }

    /**
     * rooms.php said “Not logged in”: a session check decides what happens (an ended session
     * signs the app out). Returns what it found, as [SessionProbe.confirmNoSession] does.
     */
    suspend fun confirmNoSession(): Exception = sessionProbe.get().confirmNoSession()

    /** A video's title through the site, or null when it has none (the app then says “YouTube Video”). */
    suspend fun videoTitle(videoId: String): String? = resultOf {
        RoomsJson.videoTitle(body(api.youtube("video_title", videoId)))
    }.getOrNull()

    /** A playlist's videos ([PlaylistRefusedException] with the site's reason when it has none). */
    suspend fun playlist(playlistId: String): Result<List<PlaylistVideo>> = resultOf {
        RoomsJson.playlist(body(api.youtube("playlist", playlistId)))
    }

    // ── internals ───────────────────────────────────────────────────────────

    private suspend fun token(dowhat: String): RoomToken {
        val response = api.rooms(mapOf("dowhat" to dowhat))
        val receivedAt = System.currentTimeMillis()
        val text = body(response)
        return RoomsJson.token(text, RoomClock.parseHttpDate(response.headers()["Date"]), receivedAt)
    }

    /** A call that needs an account, its reply read by [read]: “Not logged in” becomes what the session check found. */
    private suspend fun <T> signedIn(fields: Map<String, String>, read: (String) -> T): T {
        val text = post(fields)
        return try {
            read(text)
        } catch (e: RoomsNotLoggedInException) {
            throw sessionProbe.get().confirmNoSession()
        }
    }

    private suspend fun post(fields: Map<String, String>): String = body(api.rooms(fields))

    /** The reply's text; an HTTP error (403 CSRF, 5xx...) is an [HttpException]. */
    private fun body(response: Response<ResponseBody>): String {
        if (!response.isSuccessful) {
            response.errorBody()?.close()
            throw HttpException(response)
        }
        return response.body()?.use { it.string() }.orEmpty()
    }
}
