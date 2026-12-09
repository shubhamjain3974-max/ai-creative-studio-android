package com.aicreativestudio.app

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream

/** Helpers for shrinking/normalizing images picked by the user before upload. */
object ImageUtils {

    private const val MAX_DIMENSION = 1536

    /**
     * Decodes arbitrary image bytes (jpg/png/webp/heic - whatever the device's
     * BitmapFactory supports) and re-encodes as a JPEG no larger than
     * MAX_DIMENSION on its longest side. This keeps uploads fast on mobile
     * data and gives the AI providers a predictable input format.
     */
    fun normalizeToJpeg(sourceBytes: ByteArray, quality: Int = 88): ByteArray {
        val original = BitmapFactory.decodeByteArray(sourceBytes, 0, sourceBytes.size)
            ?: throw IllegalArgumentException("Could not decode image data.")
        val scaled = scaleDown(original)
        val out = ByteArrayOutputStream()
        scaled.compress(Bitmap.CompressFormat.JPEG, quality, out)
        if (scaled !== original) {
            original.recycle()
        }
        scaled.recycle()
        return out.toByteArray()
    }

    private fun scaleDown(bitmap: Bitmap): Bitmap {
        val w = bitmap.width
        val h = bitmap.height
        val longest = maxOf(w, h)
        if (longest <= MAX_DIMENSION) return bitmap
        val scale = MAX_DIMENSION.toFloat() / longest.toFloat()
        val newW = (w * scale).toInt().coerceAtLeast(1)
        val newH = (h * scale).toInt().coerceAtLeast(1)
        return Bitmap.createScaledBitmap(bitmap, newW, newH, true)
    }
}
