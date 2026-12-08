package com.watchwhatwhere.app.data.rooms

import com.watchwhatwhere.app.data.api.RoomsApi
import com.watchwhatwhere.app.data.repository.ActionUnavailableException
import com.watchwhatwhere.app.data.repository.NotSignedInException
import com.watchwhatwhere.app.data.repository.ServerMessageException
import com.watchwhatwhere.app.data.repository.SessionProbe
import kotlinx.coroutines.test.runTest
import okhttp3.Headers
import okhttp3.ResponseBody
import okhttp3.ResponseBody.Companion.toResponseBody
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import retrofit2.HttpException
import retrofit2.Response
import java.lang.reflect.InvocationHandler
import java.lang.reflect.Proxy

/** Spec F14.2, §1.3: what the Rooms repository sends, and how it reads “Not logged in”. */
class RoomsRepositoryTest {

    /** Every rooms.php POST, and every youtube.php GET as ("youtube", dowhat, id). */
    private val sent = mutableListOf<Map<String, String>>()
    private val youtube = mutableListOf<Pair<String, String>>()

    private var reply: (Map<String, String>) -> Response<ResponseBody> = { ok("""{"success":true}""") }
    private var youtubeReply: (String) -> Response<ResponseBody> = { ok("""{"success":true,"title":"Song"}""") }
    private var countsReply: Response<ResponseBody> = ok("{}")

    private fun ok(body: String, date: String? = null): Response<ResponseBody> {
        val headers = Headers.Builder().apply { if (date != null) add("Date", date) }.build()
        return Response.success(body.toResponseBody(), headers)
    }

    /** Suspend calls answered at once need no coroutine. */
    private val api = Proxy.newProxyInstance(
        RoomsApi::class.java.classLoader,
        arrayOf(RoomsApi::class.java),
        InvocationHandler { _, method, args ->
            when (method.name) {
                "rooms" -> {
                    @Suppress("UNCHECKED_CAST")
                    val fields = args!![0] as Map<String, String>
                    sent += fields
                    reply(fields)
                }
                "roomCounts" -> countsReply
                "youtube" -> {
                    youtube += (args!![0] as String) to (args[1] as String)
                    youtubeReply(args[0] as String)
                }
                else -> throw UnsupportedOperationException(method.name)
            }
        }
    ) as RoomsApi

    private var sessionAnswer: () -> Exception = { NotSignedInException() }
    private var sessionChecks = 0
    private val probe = object : SessionProbe {
        override suspend fun confirmNoSession(): Exception {
            sessionChecks++
            return sessionAnswer()
        }
    }

    private fun repository() = RoomsRepository(api, dagger.Lazy<SessionProbe> { probe })

    private val notLoggedIn = """{"success":false,"error":"Not logged in"}"""

    @Test
    fun theListAndTheCounts() = runTest {
        reply = { ok("""{"success":true,"favorite_rooms":[],"my_rooms":[],"other_rooms":[{"hash":"a1b2c3d4e5f6","nama":"Open"}]}""") }
        countsReply = ok("""{"a1b2c3d4e5f6":4}""")
        val repo = repository()
        assertEquals("Open", repo.listRooms().getOrThrow().others.single().name)
        assertEquals(mapOf("dowhat" to "listrooms"), sent.single())
        assertEquals(mapOf("a1b2c3d4e5f6" to 4), repo.roomCounts().getOrThrow())
    }

    @Test
    fun tokensCarryTheServersDate() = runTest {
        reply = {
            ok(
                """{"success":true,"token":"0123456789abcdef0123456789abcdef","userid":"guest_0123456789abcdef","name":"Guest","is_guest":true}""",
                date = "Tue, 08 Dec 2026 04:01:59 GMT"
            )
        }
        val token = repository().guestToken().getOrThrow()
        assertEquals(mapOf("dowhat" to "getguestauth"), sent.single())
        assertEquals(1796702519000L, token.serverDateMillis)
        assertTrue(token.receivedAtMillis > 0)
        assertTrue(token.isGuest)
    }

    @Test
    fun joinRoomAndTheMemberTokenLeaveNotLoggedInToTheRoom() = runTest {
        reply = { ok(notLoggedIn) }
        val repo = repository()
        assertTrue(repo.joinRoom("a1b2c3d4e5f6", " secret ").exceptionOrNull() is RoomsNotLoggedInException)
        assertEquals(mapOf("dowhat" to "joinroom", "hash" to "a1b2c3d4e5f6", "password" to "secret"), sent.last())
        assertTrue(repo.memberToken().exceptionOrNull() is RoomsNotLoggedInException)
        assertEquals(mapOf("dowhat" to "getauth"), sent.last())
        assertEquals(0, sessionChecks)
    }

    @Test
    fun actionsConfirmNotLoggedInWithASessionCheck() = runTest {
        reply = { ok(notLoggedIn) }
        val repo = repository()
        assertTrue(repo.toggleFavorite("a1b2c3d4e5f6").exceptionOrNull() is NotSignedInException)
        assertEquals(1, sessionChecks)
        sessionAnswer = { ActionUnavailableException() }
        assertTrue(repo.deleteRoom("a1b2c3d4e5f6").exceptionOrNull() is ActionUnavailableException)
        assertTrue(repo.createRoom(RoomForm(name = "R"), "").exceptionOrNull() is ActionUnavailableException)
        assertTrue(repo.updateRoom("a1b2c3d4e5f6", RoomForm(name = "R"), "").exceptionOrNull() is ActionUnavailableException)
        assertEquals(4, sessionChecks)
    }

    @Test
    fun roomActionsSendTheirFields() = runTest {
        val repo = repository()
        reply = { ok("""{"success":true,"room":{"hash":"0123456789ab","nama":"Movie Night"}}""") }
        assertEquals("0123456789ab", repo.createRoom(RoomForm(name = "Movie Night", isPrivate = true), "pw").getOrThrow())
        assertEquals("createroom", sent.last()["dowhat"])
        assertEquals("private", sent.last()["privacy"])
        assertEquals("pw", sent.last()["password"])

        reply = { ok("""{"success":true,"isfavorite":"yes"}""") }
        assertTrue(repo.toggleFavorite("0123456789ab").getOrThrow())
        assertEquals(mapOf("dowhat" to "togglefavorite", "hash" to "0123456789ab"), sent.last())

        reply = { ok("""{"success":true}""") }
        repo.deleteRoom("0123456789ab").getOrThrow()
        assertEquals(mapOf("dowhat" to "deleteroom", "hash" to "0123456789ab"), sent.last())

        reply = { ok("""{"success":false,"error":"Not authorized"}""") }
        assertEquals("Not authorized", repo.updateRoom("0123456789ab", RoomForm(name = "X"), "").exceptionOrNull()?.message)
        assertTrue(repo.updateRoom("0123456789ab", RoomForm(name = "X"), "").exceptionOrNull() is ServerMessageException)
        assertEquals(0, sessionChecks)
    }

    @Test
    fun httpErrorsAreHttpExceptions() = runTest {
        reply = { Response.error(403, """{"error":"CSRF validation failed"}""".toResponseBody()) }
        val error = repository().listRooms().exceptionOrNull()
        assertTrue(error is HttpException)
        assertEquals(403, (error as HttpException).code())
    }

    @Test
    fun youTubeDetails() = runTest {
        val repo = repository()
        assertEquals("Song", repo.videoTitle("dQw4w9WgXcQ"))
        assertEquals("video_title" to "dQw4w9WgXcQ", youtube.last())
        youtubeReply = { ok("""{"error":"Invalid video ID"}""") }
        assertNull(repo.videoTitle("dQw4w9WgXcQ"))
        youtubeReply = { Response.error(500, "".toResponseBody()) }
        assertNull(repo.videoTitle("dQw4w9WgXcQ"))

        youtubeReply = { ok("""{"success":true,"videos":[{"video_id":"dQw4w9WgXcQ","title":"One"}]}""") }
        assertEquals(listOf(PlaylistVideo("dQw4w9WgXcQ", "One")), repo.playlist("PL1").getOrThrow())
        assertEquals("playlist" to "PL1", youtube.last())
        youtubeReply = { ok("""{"error":"Invalid playlist ID"}""") }
        assertEquals("Invalid playlist ID", (repo.playlist("PL1").exceptionOrNull() as PlaylistRefusedException).reason)
    }
}
