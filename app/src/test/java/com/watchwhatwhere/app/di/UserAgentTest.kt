package com.watchwhatwhere.app.di

import okhttp3.Request
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

/** UserAgentInterceptor.userAgent: the header value OkHttp gets must never make it throw. */
class UserAgentTest {

    private fun requestWith(userAgent: String) =
        Request.Builder().url("https://watchwhatwhere.com/").header("User-Agent", userAgent).build()

    @Test
    fun asciiModelIsKeptAsIs() {
        val ua = UserAgentInterceptor.userAgent("1.1.0", "16", "Pixel 9 Pro")
        assertEquals("WatchWhatWhere-Android/1.1.0 (Android 16; Pixel 9 Pro)", ua)
        assertEquals(ua, requestWith(ua).header("User-Agent"))
    }

    @Test
    fun nonAsciiModelBecomesUnderscores() {
        // The unsanitized value is what used to crash the OkHttp dispatcher on such phones.
        assertThrows(IllegalArgumentException::class.java) {
            requestWith("WatchWhatWhere-Android/1.1.0 (Android 14; 红米 Note 12)")
        }
        val ua = UserAgentInterceptor.userAgent("1.1.0", "14", "红米 Note 12")
        assertEquals("WatchWhatWhere-Android/1.1.0 (Android 14; __ Note 12)", ua)
        assertEquals(ua, requestWith(ua).header("User-Agent"))
    }

    @Test
    fun controlCharactersBecomeUnderscores() {
        val ua = UserAgentInterceptor.userAgent("1.1.0", "13\u0000", "Phone\nX\u007f\u00e9")
        assertEquals("WatchWhatWhere-Android/1.1.0 (Android 13_; Phone_X__)", ua)
        assertEquals(ua, requestWith(ua).header("User-Agent"))
    }

    @Test
    fun missingValuesStillGiveAValidHeader() {
        val ua = UserAgentInterceptor.userAgent("1.1.0-debug", null, null)
        assertEquals("WatchWhatWhere-Android/1.1.0-debug (Android null; null)", ua)
        assertEquals(ua, requestWith(ua).header("User-Agent"))
    }

    @Test
    fun headerSafeKeepsTabAndPrintableAsciiOnly() {
        assertEquals("a\tb ~", UserAgentInterceptor.headerSafe("a\tb ~"))
        assertEquals("_", UserAgentInterceptor.headerSafe("\u001f"))
        assertEquals("__", UserAgentInterceptor.headerSafe("\uD83D\uDE00"))   // one emoji = two chars
    }
}
