package com.watchwhatwhere.app.data.repository

import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** MobileConfigRepository.isUpdateRequired (the forced-update check against config minVersion). */
class VersionsTest {

    @Test
    fun olderVersionsMustUpdate() {
        assertTrue(Versions.isUpdateRequired("1.0.6", "1.1.0"))
        assertTrue(Versions.isUpdateRequired("1.2", "1.10"))        // numbers, not text
        assertTrue(Versions.isUpdateRequired("1.1.0", "1.1.1"))
        assertTrue(Versions.isUpdateRequired("1.1", "1.1.1"))
    }

    @Test
    fun sameOrNewerVersionsDoNot() {
        assertFalse(Versions.isUpdateRequired("1.1.0", "1.1.0"))
        assertFalse(Versions.isUpdateRequired("1.1.0-debug", "1.1.0"))
        assertFalse(Versions.isUpdateRequired("1.1", "1.1.0"))
        assertFalse(Versions.isUpdateRequired("2.0", "1.9.9"))
        assertFalse(Versions.isUpdateRequired("1.1.0", "1.0.6"))
    }

    @Test
    fun oddValuesDoNotForceAnUpdate() {
        assertFalse(Versions.isUpdateRequired("1.1.0", ""))
        assertFalse(Versions.isUpdateRequired("1.1.0", " 1.1.0 "))
        assertFalse(Versions.isUpdateRequired("1.1.0", "1.x"))
    }
}
