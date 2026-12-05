package com.eventmanager.app.photobooth

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.media.ExifInterface
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import com.eventmanager.app.data.sync.AppLogger
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import kotlin.math.max

actual object PhotoFrameCodec {
    actual fun encodeJpeg(frame: PhotoFrame, quality: Int): ByteArray {
        val bitmap = Bitmap.createBitmap(frame.argb, frame.width, frame.height, Bitmap.Config.ARGB_8888)
        try {
            val out = ByteArrayOutputStream()
            bitmap.compress(Bitmap.CompressFormat.JPEG, quality.coerceIn(1, 100), out)
            return out.toByteArray()
        } finally {
            bitmap.recycle()
        }
    }

    actual fun decode(bytes: ByteArray, maxEdge: Int): PhotoFrame? {
        require(maxEdge >= 1) { "maxEdge must be at least 1" }
        if (bytes.isEmpty()) return null
        return runCatching {
            val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
            BitmapFactory.decodeByteArray(bytes, 0, bytes.size, bounds)
            if (bounds.outWidth <= 0 || bounds.outHeight <= 0) return null
            // Subsample by powers of two while the long edge stays at or above maxEdge, then finish exactly.
            val longEdge = max(bounds.outWidth, bounds.outHeight)
            var sample = 1
            while (longEdge / (sample * 2) >= maxEdge) sample *= 2
            val options = BitmapFactory.Options().apply {
                inSampleSize = sample
                inPreferredConfig = Bitmap.Config.ARGB_8888
            }
            val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options) ?: return null
            val (width, height) = decodedSize(bitmap.width, bitmap.height, maxEdge)
            // Shrink on the bitmap so the full-size pixel array never exists.
            val small = if (width == bitmap.width && height == bitmap.height) bitmap
            else Bitmap.createScaledBitmap(bitmap, width, height, true)
            if (small !== bitmap) bitmap.recycle()
            val argb = IntArray(width * height)
            small.getPixels(argb, 0, width, 0, 0, width, height)
            small.recycle()
            for (i in argb.indices) argb[i] = argb[i] or (0xFF shl 24)
            val scaled = PhotoFrame(width, height, argb)
            applyExifOrientation(scaled, readOrientation(bytes))
        }.getOrElse { error ->
            // An out-of-memory failure is not an unreadable photo: make it visible in the logs.
            if (error is OutOfMemoryError) AppLogger.e("PhotoBooth", "Out of memory while decoding a photo", error)
            null
        }
    }

    actual fun toImageBitmap(frame: PhotoFrame): ImageBitmap =
        Bitmap.createBitmap(frame.argb, frame.width, frame.height, Bitmap.Config.ARGB_8888).asImageBitmap()

    private fun readOrientation(bytes: ByteArray): Int = runCatching {
        ExifInterface(ByteArrayInputStream(bytes))
            .getAttributeInt(ExifInterface.TAG_ORIENTATION, ExifInterface.ORIENTATION_NORMAL)
    }.getOrDefault(ExifInterface.ORIENTATION_NORMAL)
}
