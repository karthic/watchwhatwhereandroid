package com.watchwhatwhere.app.data.rooms

import kotlinx.serialization.json.JsonPrimitive
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F14.10: the room clock, the playback model, the echo window, the player bridge and errors. */
class RoomPlaybackTest {

    private val date = 1796702519000L

    @Test
    fun theClockOffsetComesFromTheDateHeader() {
        assertEquals(date, RoomClock.parseHttpDate("Tue, 08 Dec 2026 04:01:59 GMT"))
        assertNull(RoomClock.parseHttpDate("yesterday"))
        assertNull(RoomClock.parseHttpDate(null))
        // Within 2 s it is rounding: no correction.
        assertEquals(0.0, RoomClock.offsetSeconds(date, date + 500), 0.0)
        assertEquals(0.0, RoomClock.offsetSeconds(date, date - 1_900), 0.0)
        assertEquals(0.0, RoomClock.offsetSeconds(null, date), 0.0)
        // A phone 10 s behind the server, or 3.25 s ahead.
        assertEquals(10.0, RoomClock.offsetSeconds(date, date - 10_000), 1e-9)
        assertEquals(-3.25, RoomClock.offsetSeconds(date, date + 3_250), 1e-9)
    }

    @Test
    fun roomStateGivesThePlayback() {
        assertEquals(Playback.IDLE, Playback.of(null, 100.0))
        assertEquals(Playback.IDLE, Playback.of(CurrentVideo("dQw4w9WgXcQ", "Song", "idle", 5.0, 50.0, 0), 100.0))
        val paused = Playback.of(CurrentVideo("dQw4w9WgXcQ", "Song", "paused", 42.0, 50.0, 1), 100.0)
        assertEquals(PlayState.PAUSED, paused.state)
        assertEquals(42.0, paused.expectedPosition(500.0), 0.0)
        val playing = Playback.of(CurrentVideo("dQw4w9WgXcQ", "Song", "playing", 0.0, 70.0, 2), 100.0)
        assertEquals(PlayState.PLAYING, playing.state)
        assertEquals(2, playing.queueIndex)
        assertEquals(30.0, playing.expectedPosition(100.0), 1e-9)
        assertEquals(40.0, playing.expectedPosition(110.0), 1e-9)
        // A start in the future (clocks apart) starts at 0.
        assertEquals(0.0, Playback.loaded("dQw4w9WgXcQ", "Song", 0, startedAt = 130.0, now = 100.0).anchorPos, 0.0)
    }

    @Test
    fun playbackControlsMoveTheModel() {
        val playing = Playback.loaded("dQw4w9WgXcQ", "Song", 0, startedAt = 70.0, now = 100.0)
        val paused = playing.pausedAt(55.0, now = 120.0)
        assertEquals(PlayState.PAUSED, paused.state)
        assertEquals(55.0, paused.expectedPosition(999.0), 0.0)
        val resumed = paused.resumedAt(60.0, now = 130.0)
        assertEquals(PlayState.PLAYING, resumed.state)
        assertEquals(65.0, resumed.expectedPosition(135.0), 1e-9)
        val seeked = resumed.seekedTo(10.0, now = 140.0)
        assertEquals(PlayState.PLAYING, seeked.state)
        assertEquals(12.0, seeked.expectedPosition(142.0), 1e-9)
        // Nothing to move when idle.
        assertEquals(Playback.IDLE, Playback.IDLE.resumedAt(10.0, 1.0))
        assertTrue(Playback.IDLE.isIdle)
    }

    @Test
    fun theEchoWindow() {
        val echo = EchoWindow()
        assertFalse(echo.isOpen(0))
        echo.open(1_000)
        assertTrue(echo.isOpen(2_999))
        assertFalse(echo.isOpen(3_000))

        // A load holds it open until the player settles, at most 15 s.
        echo.openForLoad(10_000)
        assertTrue(echo.isOpen(20_000))
        echo.onPlayerState(PlayerStates.BUFFERING)
        assertTrue(echo.isOpen(20_000))
        echo.onPlayerState(PlayerStates.PLAYING)
        assertFalse(echo.isOpen(20_000))
        assertTrue(echo.isOpen(11_999))

        echo.openForLoad(30_000)
        assertTrue(echo.isOpen(44_999))
        assertFalse(echo.isOpen(45_000))
    }

    @Test
    fun driftingAndTheHostsReports() {
        assertTrue(PlaybackDecisions.drifted(PlayerStates.PAUSED, echoOpen = false, isActiveHost = false, roomIdle = false))
        assertTrue(PlaybackDecisions.drifted(PlayerStates.PLAYING, echoOpen = false, isActiveHost = false, roomIdle = false))
        assertFalse(PlaybackDecisions.drifted(PlayerStates.BUFFERING, echoOpen = false, isActiveHost = false, roomIdle = false))
        assertFalse(PlaybackDecisions.drifted(PlayerStates.PAUSED, echoOpen = true, isActiveHost = false, roomIdle = false))
        assertFalse(PlaybackDecisions.drifted(PlayerStates.PAUSED, echoOpen = false, isActiveHost = true, roomIdle = false))
        assertFalse(PlaybackDecisions.drifted(PlayerStates.PAUSED, echoOpen = false, isActiveHost = false, roomIdle = true))

        assertEquals("resume", PlaybackDecisions.hostReport(PlayerStates.PLAYING, echoOpen = false, isActiveHost = true))
        assertEquals("pause", PlaybackDecisions.hostReport(PlayerStates.PAUSED, echoOpen = false, isActiveHost = true))
        assertNull(PlaybackDecisions.hostReport(PlayerStates.BUFFERING, echoOpen = false, isActiveHost = true))
        assertNull(PlaybackDecisions.hostReport(PlayerStates.CUED, echoOpen = false, isActiveHost = true))
        assertNull(PlaybackDecisions.hostReport(PlayerStates.PLAYING, echoOpen = true, isActiveHost = true))
        assertNull(PlaybackDecisions.hostReport(PlayerStates.PLAYING, echoOpen = false, isActiveHost = false))
    }

    @Test
    fun aVideoAlreadyOverAndTheSeekTolerance() {
        assertTrue(PlaybackDecisions.alreadyOver(start = 99.5, duration = 100.0))
        assertTrue(PlaybackDecisions.alreadyOver(start = 400.0, duration = 100.0))
        assertFalse(PlaybackDecisions.alreadyOver(start = 50.0, duration = 100.0))
        assertFalse(PlaybackDecisions.alreadyOver(start = 0.5, duration = 1.0))
        assertFalse(PlaybackDecisions.alreadyOver(start = 400.0, duration = 0.0))
        assertTrue(PlaybackDecisions.isOff(10.0, 12.5))
        assertFalse(PlaybackDecisions.isOff(10.0, 12.0))
    }

    @Test
    fun thePollIsDecodedTwice() {
        val inner = """{"ready":true,"events":[{"type":"ready","at":1},{"type":"state","state":1,"time":12.5,"at":2},
            {"type":"error","code":150,"at":3},{"type":"apierror","at":4},{"type":"other","at":5}],
            "state":1,"time":12.5,"duration":212,"videoId":"dQw4w9WgXcQ","title":"Song"}"""
        val status = PlayerBridge.parsePoll(JsonPrimitive(inner).toString())!!
        assertTrue(status.ready)
        assertEquals(1, status.state)
        assertEquals(12.5, status.time, 0.0)
        assertEquals(212.0, status.duration, 0.0)
        assertEquals("dQw4w9WgXcQ", status.videoId)
        assertEquals(
            listOf(PlayerEvent.Ready, PlayerEvent.StateChange(1, 12.5), PlayerEvent.Error(150), PlayerEvent.ApiError),
            status.events
        )

        val notReady = PlayerBridge.parsePoll(JsonPrimitive("""{"ready":false,"events":[]}""").toString())!!
        assertFalse(notReady.ready)
        assertNull(notReady.state)
        assertNull(notReady.videoId)
        assertEquals(0.0, notReady.time, 0.0)

        // The page isn't there yet, or the value isn't a JSON string of an object.
        assertNull(PlayerBridge.parsePoll("null"))
        assertNull(PlayerBridge.parsePoll(null))
        assertNull(PlayerBridge.parsePoll(JsonPrimitive("not json").toString()))
        assertNull(PlayerBridge.parsePoll("""{"ready":true}"""))
    }

    @Test
    fun commandsBecomeScripts() {
        assertEquals("ww.load(\"dQw4w9WgXcQ\", 12.5, true)", PlayerBridge.script(PlayerCommand.Load("dQw4w9WgXcQ", 12.5, true)))
        assertEquals("ww.load(\"dQw4w9WgXcQ\", 0.0, false)", PlayerBridge.script(PlayerCommand.Load("dQw4w9WgXcQ", -4.0, false)))
        assertEquals("ww.play()", PlayerBridge.script(PlayerCommand.Play))
        assertEquals("ww.pause()", PlayerBridge.script(PlayerCommand.Pause))
        assertEquals("ww.seek(30.0)", PlayerBridge.script(PlayerCommand.Seek(30.0)))
        assertEquals("ww.seek(0)", PlayerBridge.script(PlayerCommand.Seek(Double.NaN)))
        assertEquals("ww.stop()", PlayerBridge.script(PlayerCommand.Stop))
    }

    @Test
    fun playerErrorTextsAndActions() {
        assertEquals("⚠️ This video cannot be played here — embed disabled by the video owner.", PlayerErrors.text(101))
        assertEquals("⚠️ This video cannot be played here — embed disabled by the video owner.", PlayerErrors.text(150))
        assertEquals("⚠️ Video not found (removed or private).", PlayerErrors.text(100))
        assertEquals("⚠️ Invalid video ID.", PlayerErrors.text(2))
        assertEquals("⚠️ Video cannot be played in this player.", PlayerErrors.text(5))
        assertEquals("⚠️ Video playback error (code 7).", PlayerErrors.text(7))
        assertTrue(PlayerErrors.removesVideo(100))
        assertTrue(PlayerErrors.removesVideo(101))
        assertTrue(PlayerErrors.removesVideo(150))
        assertFalse(PlayerErrors.removesVideo(2))
        assertFalse(PlayerErrors.removesVideo(5))
    }

    @Test
    fun theGuardStopsReportsAfterThreeVideos() {
        val guard = PlayerErrorGuard()
        assertTrue(guard.onError("aaaaaaaaaaa"))
        // A second error on a video already counted doesn't count again.
        assertTrue(guard.onError("aaaaaaaaaaa"))
        assertTrue(guard.onError("bbbbbbbbbbb"))
        assertNull(guard.takeNotice())
        // The third different video trips it: not reported, the notice once.
        assertFalse(guard.onError("ccccccccccc"))
        assertTrue(guard.isTripped)
        assertEquals(PlayerErrors.GUARD, guard.takeNotice())
        assertNull(guard.takeNotice())
        assertFalse(guard.onError("ddddddddddd"))
        // A video plays: it starts again.
        guard.onPlaying()
        assertFalse(guard.isTripped)
        assertTrue(guard.onError("ccccccccccc"))
    }
}
