package com.watchwhatwhere.app.data.repository

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** The profile photo steps (spec F12.3) with a fake encoder in place of Bitmap. */
class ProfilePhotoTest {

    /**
     * A photo that decodes (unless [decodes] is false) and encodes to [sizeAt] bytes for a side
     * and quality. Records what was asked and released.
     */
    private class FakeEncoder(
        private val decodes: Boolean = true,
        private val sizeAt: (side: Int, quality: Int) -> Int
    ) : PhotoEncoder<Int> {
        val scaledTo = mutableListOf<Int>()
        val qualities = mutableListOf<Pair<Int, Int>>()
        val released = mutableListOf<Int>()

        override fun scaled(maxSide: Int): Int? {
            scaledTo += maxSide
            return if (decodes) maxSide else null
        }

        override fun jpeg(frame: Int, quality: Int): ByteArray {
            qualities += frame to quality
            return ByteArray(sizeAt(frame, quality))
        }

        override fun release(frame: Int) {
            released += frame
        }
    }

    @Test
    fun aSmallPhotoIsDoneAtTheFirstQuality() {
        val encoder = FakeEncoder { _, _ -> 80_000 }
        val result = ProfilePhoto.encode(encoder)
        assertNotNull(result)
        assertEquals(512, result!!.frame)
        assertEquals(80_000, result.jpeg.size)
        assertEquals(listOf(512), encoder.scaledTo)
        assertEquals(listOf(512 to 85), encoder.qualities)
        assertTrue(encoder.released.isEmpty())
    }

    @Test
    fun theQualityStepsDownUntilItFits() {
        // 85 and 75 are too big; 65 fits (exactly the limit counts as fitting).
        val encoder = FakeEncoder { _, quality -> if (quality >= 75) 600_000 else ProfilePhoto.MAX_BYTES }
        val result = ProfilePhoto.encode(encoder)
        assertEquals(ProfilePhoto.MAX_BYTES, result!!.jpeg.size)
        assertEquals(listOf(512 to 85, 512 to 75, 512 to 65), encoder.qualities)
    }

    @Test
    fun tooBigAt512IsTriedOnceMoreAt384() {
        val encoder = FakeEncoder { side, quality -> if (side == 512 || quality > 55) 700_000 else 300_000 }
        val result = ProfilePhoto.encode(encoder)
        assertEquals(384, result!!.frame)
        assertEquals(listOf(512, 384), encoder.scaledTo)
        assertEquals(
            listOf(85, 75, 65, 55, 45).map { 512 to it } + listOf(384 to 85, 384 to 75, 384 to 65, 384 to 55),
            encoder.qualities
        )
        // The 512 px image was let go before the smaller one.
        assertEquals(listOf(512), encoder.released)
    }

    @Test
    fun stillTooBigCantBeUsed() {
        val encoder = FakeEncoder { _, _ -> ProfilePhoto.MAX_BYTES + 1 }
        assertNull(ProfilePhoto.encode(encoder))
        assertEquals(listOf(512, 384), encoder.scaledTo)
        assertEquals(10, encoder.qualities.size)
        assertEquals(listOf(512, 384), encoder.released)
    }

    @Test
    fun aPhotoThatDoesntDecodeCantBeUsed() {
        val encoder = FakeEncoder(decodes = false) { _, _ -> 1 }
        assertNull(ProfilePhoto.encode(encoder))
        assertEquals(listOf(512), encoder.scaledTo)
        assertTrue(encoder.qualities.isEmpty())
        assertEquals("This photo can't be used. Please choose another.", ProfilePhoto.UNUSABLE)
    }

    @Test
    fun theLongerSideBecomesTheLimitAndNothingIsScaledUp() {
        assertEquals(512 to 384, ProfilePhoto.scaledSize(4000, 3000, 512))
        assertEquals(384 to 512, ProfilePhoto.scaledSize(3000, 4000, 512))
        assertEquals(512 to 512, ProfilePhoto.scaledSize(1080, 1080, 512))
        assertEquals(384 to 288, ProfilePhoto.scaledSize(4000, 3000, 384))
        // Small photos keep their size.
        assertEquals(300 to 200, ProfilePhoto.scaledSize(300, 200, 512))
        assertEquals(512 to 100, ProfilePhoto.scaledSize(512, 100, 512))
        // A very thin panorama keeps at least one pixel.
        assertEquals(512 to 1, ProfilePhoto.scaledSize(100_000, 10, 512))
    }

    @Test
    fun bigPhotosAreDecodedSubsampledButNeverBelowTheLimit() {
        // 4000 px / 4 = 1000 >= 512, / 8 = 500 < 512.
        assertEquals(4, ProfilePhoto.sampleSize(4000, 3000, 512))
        assertEquals(4, ProfilePhoto.sampleSize(3000, 4000, 512))
        assertEquals(2, ProfilePhoto.sampleSize(1080, 1920, 512))
        assertEquals(1, ProfilePhoto.sampleSize(1000, 800, 512))
        assertEquals(1, ProfilePhoto.sampleSize(300, 200, 512))
        assertEquals(8, ProfilePhoto.sampleSize(4000, 3000, 384))
    }

    @Test
    fun exifOrientationsTurnThePhotoUpright() {
        assertEquals(ProfilePhoto.Orientation(0, mirrored = false), ProfilePhoto.orientation(1))
        assertEquals(ProfilePhoto.Orientation(0, mirrored = true), ProfilePhoto.orientation(2))
        assertEquals(ProfilePhoto.Orientation(180, mirrored = false), ProfilePhoto.orientation(3))
        assertEquals(ProfilePhoto.Orientation(180, mirrored = true), ProfilePhoto.orientation(4))
        assertEquals(ProfilePhoto.Orientation(90, mirrored = true), ProfilePhoto.orientation(5))
        assertEquals(ProfilePhoto.Orientation(90, mirrored = false), ProfilePhoto.orientation(6))
        assertEquals(ProfilePhoto.Orientation(270, mirrored = true), ProfilePhoto.orientation(7))
        assertEquals(ProfilePhoto.Orientation(270, mirrored = false), ProfilePhoto.orientation(8))
        // Unknown (0) or out of range: as it is.
        assertEquals(ProfilePhoto.Orientation(0, mirrored = false), ProfilePhoto.orientation(0))
        assertEquals(ProfilePhoto.Orientation(0, mirrored = false), ProfilePhoto.orientation(9))
        // A quarter turn swaps width and height.
        assertTrue(ProfilePhoto.orientation(6).swapsSides)
        assertTrue(ProfilePhoto.orientation(5).swapsSides)
        assertFalse(ProfilePhoto.orientation(3).swapsSides)
    }
}
