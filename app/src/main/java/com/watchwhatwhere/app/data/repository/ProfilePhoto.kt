package com.watchwhatwhere.app.data.repository

import android.annotation.SuppressLint
import android.content.ContentResolver
import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Matrix
import android.graphics.Paint
import android.net.Uri
import android.util.Base64
import android.util.Log
import androidx.core.graphics.createBitmap
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.ByteArrayOutputStream
import java.io.InputStream
import javax.inject.Inject
import javax.inject.Singleton
import kotlin.math.roundToInt

/**
 * What [ProfilePhoto.encode] needs from the platform: the picked photo as an image ([F]) at a
 * given size, and JPEG bytes of it. A fake in unit tests; [ProfilePhotoReader] on the phone.
 */
interface PhotoEncoder<F> {
    /**
     * The photo upright (its EXIF orientation applied), scaled down so its longer side is
     * [maxSide] px (never scaled up); null when it can't be decoded.
     */
    fun scaled(maxSide: Int): F?

    /** [frame] as a JPEG at [quality] (0-100). */
    fun jpeg(frame: F, quality: Int): ByteArray

    /** [frame] is no longer needed (another size is tried). */
    fun release(frame: F)
}

/**
 * The profile photo steps (spec F12.3, the same in both apps): longer side 512 px, JPEG at
 * quality 85, then 75, 65, 55 and 45 until it is at most [MAX_BYTES]; if still too big, the same
 * once more at 384 px; then give up ([UNUSABLE]). The site takes at most 512,000 bytes.
 */
object ProfilePhoto {
    const val MAX_BYTES = 500_000
    val SIDES = listOf(512, 384)
    val QUALITIES = listOf(85, 75, 65, 55, 45)

    /** Shown under the photo when the picked one can't be decoded or made small enough. */
    const val UNUSABLE = "This photo can't be used. Please choose another."

    /** The photo at the size it was encoded at ([frame]) and its JPEG bytes. */
    class Encoded<F>(val frame: F, val jpeg: ByteArray)

    /** The photo as a JPEG of at most [MAX_BYTES], or null when it can't be used. */
    fun <F> encode(encoder: PhotoEncoder<F>): Encoded<F>? {
        for (side in SIDES) {
            val frame = encoder.scaled(side) ?: return null
            for (quality in QUALITIES) {
                val jpeg = encoder.jpeg(frame, quality)
                if (jpeg.size <= MAX_BYTES) return Encoded(frame, jpeg)
            }
            encoder.release(frame)
        }
        return null
    }

    /** [width] × [height] scaled so the longer side is at most [maxSide] (never scaled up). */
    fun scaledSize(width: Int, height: Int, maxSide: Int): Pair<Int, Int> {
        val longer = maxOf(width, height)
        if (longer <= maxSide) return width to height
        val scale = maxSide.toDouble() / longer
        val w = if (width >= height) maxSide else (width * scale).roundToInt().coerceIn(1, maxSide)
        val h = if (height > width) maxSide else (height * scale).roundToInt().coerceIn(1, maxSide)
        return w to h
    }

    /**
     * The largest power-of-two subsampling that still decodes the longer side at [maxSide] px or
     * more, so a big photo is never decoded whole.
     */
    fun sampleSize(width: Int, height: Int, maxSide: Int): Int {
        val longer = maxOf(width, height)
        var sample = 1
        while (longer / (sample * 2) >= maxSide) sample *= 2
        return sample
    }

    /** How to turn an image upright: rotate clockwise by [degrees], then mirror left to right. */
    data class Orientation(val degrees: Int, val mirrored: Boolean) {
        /** Width and height change places. */
        val swapsSides: Boolean get() = degrees % 180 != 0
    }

    /** The [Orientation] for an EXIF orientation value (1-8; anything else is upright). */
    fun orientation(exif: Int): Orientation = when (exif) {
        2 -> Orientation(0, mirrored = true)     // flip horizontal
        3 -> Orientation(180, mirrored = false)  // rotate 180
        4 -> Orientation(180, mirrored = true)   // flip vertical
        5 -> Orientation(90, mirrored = true)    // transpose
        6 -> Orientation(90, mirrored = false)   // rotate 90
        7 -> Orientation(270, mirrored = true)   // transverse
        8 -> Orientation(270, mirrored = false)  // rotate 270
        else -> Orientation(0, mirrored = false)
    }
}

/** A picked profile photo ready to send: [base64] for profileimage, [preview] to show meanwhile. */
class PickedPhoto(val base64: String, val preview: Bitmap)

/**
 * Turns a photo from the system photo picker (a content URI; no storage permission) into the
 * profile photo the site takes ([ProfilePhoto]). Platform code only: BitmapFactory, Bitmap and
 * the platform ExifInterface (spec §1.12).
 */
@Singleton
class ProfilePhotoReader @Inject constructor(@ApplicationContext private val context: Context) {

    /** [uri] as a profile photo, or null when it can't be used. Runs off the main thread. */
    suspend fun read(uri: Uri): PickedPhoto? = withContext(Dispatchers.IO) {
        try {
            ProfilePhoto.encode(BitmapPhotoEncoder(context.contentResolver, uri))?.let {
                PickedPhoto(base64 = Base64.encodeToString(it.jpeg, Base64.NO_WRAP), preview = it.frame)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            // Gone, unreadable or not an image: the user picks another one.
            Log.w(TAG, "Photo can't be read: ${e.javaClass.simpleName}")
            null
        } catch (_: OutOfMemoryError) {
            Log.w(TAG, "Photo too large to read")
            null
        }
    }

    private companion object {
        const val TAG = "ProfilePhoto"
    }
}

/** [PhotoEncoder] over a content URI: subsampled decoding, EXIF orientation, JPEG encoding. */
private class BitmapPhotoEncoder(private val resolver: ContentResolver, private val uri: Uri) : PhotoEncoder<Bitmap> {

    private val orientation: ProfilePhoto.Orientation by lazy { ProfilePhoto.orientation(readExifOrientation()) }

    override fun scaled(maxSide: Int): Bitmap? {
        val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
        open().use { BitmapFactory.decodeStream(it, null, bounds) }
        if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
        val options = BitmapFactory.Options().apply {
            inSampleSize = ProfilePhoto.sampleSize(bounds.outWidth, bounds.outHeight, maxSide)
        }
        val decoded = open().use { BitmapFactory.decodeStream(it, null, options) } ?: return null
        try {
            val (w, h) = ProfilePhoto.scaledSize(decoded.width, decoded.height, maxSide)
            val turn = orientation
            val outWidth = if (turn.swapsSides) h else w
            val outHeight = if (turn.swapsSides) w else h
            // Scale, turn upright around the centre, then move back to the origin.
            val matrix = Matrix().apply {
                setScale(w.toFloat() / decoded.width, h.toFloat() / decoded.height)
                postRotate(turn.degrees.toFloat(), w / 2f, h / 2f)
                if (turn.mirrored) postScale(-1f, 1f, w / 2f, h / 2f)
                postTranslate((outWidth - w) / 2f, (outHeight - h) / 2f)
            }
            val out = createBitmap(outWidth, outHeight, Bitmap.Config.ARGB_8888)
            Canvas(out).apply {
                // JPEG has no transparency: transparent parts become white, not black.
                drawColor(Color.WHITE)
                drawBitmap(decoded, matrix, Paint(Paint.FILTER_BITMAP_FLAG))
            }
            return out
        } finally {
            decoded.recycle()
        }
    }

    override fun jpeg(frame: Bitmap, quality: Int): ByteArray {
        val out = ByteArrayOutputStream()
        frame.compress(Bitmap.CompressFormat.JPEG, quality, out)
        return out.toByteArray()
    }

    override fun release(frame: Bitmap) {
        frame.recycle()
    }

    private fun open(): InputStream =
        resolver.openInputStream(uri) ?: throw IllegalStateException("The photo can't be opened.")

    /**
     * The photo's EXIF orientation (1 when it has none or it can't be read). Lint suggests
     * AndroidX ExifInterface, a library the app doesn't have; the spec keeps to the platform one
     * (§1.12), whose InputStream constructor exists from API 24, the app's minSdk. It only reads
     * the orientation tag of a photo the user picked. Named in full here (no import), so the
     * suppression covers every use.
     */
    @SuppressLint("ExifInterface")
    private fun readExifOrientation(): Int = try {
        open().use {
            android.media.ExifInterface(it).getAttributeInt(
                android.media.ExifInterface.TAG_ORIENTATION,
                android.media.ExifInterface.ORIENTATION_NORMAL
            )
        }
    } catch (_: Exception) {
        android.media.ExifInterface.ORIENTATION_NORMAL
    }
}
