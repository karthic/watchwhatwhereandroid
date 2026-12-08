package com.watchwhatwhere.app.data.rooms

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Spec F14.5, F14.9, F14.12: the room forms and adding a playlist to the queue. */
class RoomFormsTest {

    @Test
    fun theRoomName() {
        assertEquals("Enter a room name.", RoomForms.nameError(""))
        assertEquals("Enter a room name.", RoomForms.nameError("   "))
        assertNull(RoomForms.nameError("Movie Night"))
        assertNull(RoomForms.nameError("a".repeat(100)))
        assertNull(RoomForms.nameError("  " + "a".repeat(100) + "  "))
        assertEquals("Room name is too long.", RoomForms.nameError("a".repeat(101)))
        // The server counts UTF-8 bytes: 50 two-byte letters fit, 51 don't; 26 emoji (4 bytes) don't.
        assertNull(RoomForms.nameError("é".repeat(50)))
        assertEquals("Room name is too long.", RoomForms.nameError("é".repeat(51)))
        assertEquals("Room name is too long.", RoomForms.nameError("🎬".repeat(26)))
    }

    @Test
    fun thePassword() {
        val privateRoom = RoomForm(name = "R", isPrivate = true)
        val publicRoom = RoomForm(name = "R", isPrivate = false)
        assertEquals("Enter a password for the private room.", RoomForms.passwordError(privateRoom, "", wasPrivate = false))
        assertEquals("Enter a password for the private room.", RoomForms.passwordError(privateRoom, "   ", wasPrivate = false))
        assertNull(RoomForms.passwordError(privateRoom, "secret", wasPrivate = false))
        // A room that stays private keeps its password when the field is blank.
        assertNull(RoomForms.passwordError(privateRoom, "", wasPrivate = true))
        assertNull(RoomForms.passwordError(publicRoom, "", wasPrivate = false))
    }

    @Test
    fun theFieldsSent() {
        val form = RoomForm(name = "  Movie Night ", description = " Fridays ", isPrivate = true, hostMode = HostMode.HOST_ONLY)
        assertEquals(
            mapOf(
                "dowhat" to "createroom",
                "nama" to "Movie Night",
                "description" to "Fridays",
                "privacy" to "private",
                "host_mode" to "hostonly",
                "password" to "secret"
            ),
            RoomForms.createFields(form, " secret ")
        )
        // A public room has no password.
        assertEquals(
            mapOf(
                "dowhat" to "updateroom",
                "hash" to "a1b2c3d4e5f6",
                "nama" to "Movie Night",
                "description" to "Fridays",
                "privacy" to "public",
                "host_mode" to "approved",
                "password" to ""
            ),
            RoomForms.updateFields("a1b2c3d4e5f6", form.copy(isPrivate = false, hostMode = HostMode.APPROVED), "secret")
        )
    }

    private fun queued(vararg ids: String) = ids.map { QueueItem(it, it, "Sam") }

    private fun videos(vararg ids: String) = ids.map { PlaylistVideo(it, "T-$it") }

    @Test
    fun aPlaylistSkipsDuplicatesAndKeepsTheQueueAtFiveHundred() {
        val plan = QueueAdd.plan(videos("a", "b", "c", "b", "d"), queued("a"))
        assertEquals(listOf("b", "c", "d"), plan.toAdd.map { it.videoId })
        assertEquals(2, plan.duplicates)
        assertEquals(0, plan.leftOut)
        assertEquals("📋 Added 3 videos from playlist (2 duplicates skipped)", QueueAdd.message(plan))

        val nearlyFull = (1..498).map { QueueItem("q$it", "Q", "Sam") }
        val capped = QueueAdd.plan(videos("x", "y", "z", "q1"), nearlyFull)
        assertEquals(listOf("x", "y"), capped.toAdd.map { it.videoId })
        assertEquals(1, capped.leftOut)
        assertEquals(1, capped.duplicates)
        assertEquals("📋 Added 2 videos from playlist (1 duplicate skipped) (1 left out: the queue holds 500 videos)", QueueAdd.message(capped))

        val one = QueueAdd.plan(videos("n"), emptyList())
        assertEquals("📋 Added 1 video from playlist", QueueAdd.message(one))

        val allThere = QueueAdd.plan(videos("a", "b"), queued("a", "b"))
        assertEquals("📋 All 2 videos from this playlist are already in the queue", QueueAdd.message(allThere))
    }

    @Test
    fun playlistFailures() {
        assertEquals("❌ Invalid playlist ID", QueueAdd.refused("Invalid playlist ID"))
        assertEquals("❌ No videos found in playlist", QueueAdd.refused(null))
        assertEquals("❌ No videos found in playlist", QueueAdd.refused(" "))
        assertEquals("❌ Failed to load playlist", QueueAdd.PLAYLIST_FAILED)
        assertEquals("Paste a YouTube video or playlist link.", QueueAdd.NOT_A_LINK)
        assertEquals("This video is already in the queue", QueueAdd.ALREADY_QUEUED)
    }
}
