package com.watchwhatwhere.app.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Spec F2: when "A new version of WatchWhatWhere is available." shows. */
class UpdateBannerTest {

    @Test
    fun aNewerVersionOnTheStoreIsOffered() {
        assertTrue(UpdateBanner.shouldShow(installed = "1.1.0", latest = "1.2.0", minVersion = "1.0.6", dismissed = null))
        assertTrue(UpdateBanner.shouldShow("1.1.0-debug", "1.1.1", "1.0.6", null))
        assertTrue(UpdateBanner.shouldShow("1.1.0", " 1.10 ", "", null))
    }

    @Test
    fun theSameOrAnOlderVersionIsNot() {
        assertFalse(UpdateBanner.shouldShow("1.1.0", "1.1.0", "1.0.6", null))
        assertFalse(UpdateBanner.shouldShow("1.1.0-debug", "1.1.0", "1.0.6", null))
        // Today's server value: app.version 1.0.8 is below the 1.1.0 build.
        assertFalse(UpdateBanner.shouldShow("1.1.0", "1.0.8", "1.0.6", null))
        assertFalse(UpdateBanner.shouldShow("1.1.0", "", "1.0.6", null))
        assertFalse(UpdateBanner.shouldShow("1.1.0", "   ", "1.0.6", null))
    }

    @Test
    fun theForcedUpdateScreenWins() {
        assertFalse(UpdateBanner.shouldShow("1.1.0", "1.3.0", "1.2.0", null))
    }

    @Test
    fun aDismissedVersionStaysDismissedUntilANewerOne() {
        assertFalse(UpdateBanner.shouldShow("1.1.0", "1.2.0", "1.0.6", dismissed = "1.2.0"))
        assertFalse(UpdateBanner.shouldShow("1.1.0", " 1.2.0", "1.0.6", dismissed = "1.2.0 "))
        assertTrue(UpdateBanner.shouldShow("1.1.0", "1.2.1", "1.0.6", dismissed = "1.2.0"))
        // Dismissed long ago, and the store now has a version that is again newer than this one.
        assertTrue(UpdateBanner.shouldShow("1.1.0", "1.1.5", "1.0.6", dismissed = "1.0.9"))
    }
}
