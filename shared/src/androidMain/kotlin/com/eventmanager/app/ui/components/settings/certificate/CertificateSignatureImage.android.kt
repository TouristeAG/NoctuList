package com.eventmanager.app.ui.components.settings.certificate

import android.graphics.Bitmap
import com.eventmanager.app.utils.guestlistpdf.decodeLogoBitmap
import com.eventmanager.app.utils.guestlistpdf.readPdfImageSize
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

internal actual fun resizeSignatureToPng(bytes: ByteArray, maxWidth: Int, maxHeight: Int): ByteArray? = try {
    // Bounds first: a gallery photo can be 48 MP, far too large to decode at full resolution.
    val size = readPdfImageSize(bytes)
    if (size == null) {
        null
    } else {
        val fits = size.width <= maxWidth && size.height <= maxHeight
        val scale = if (fits) 1.0 else minOf(maxWidth.toDouble() / size.width, maxHeight.toDouble() / size.height)
        val targetWidth = maxOf(1, (size.width * scale).roundToInt())
        val targetHeight = maxOf(1, (size.height * scale).roundToInt())
        // Sampled to at most twice the final size, then scaled precisely to it.
        val bitmap = decodeLogoBitmap(bytes, maxOf(targetWidth, targetHeight))
        if (bitmap == null) {
            null
        } else {
            val scaled = if (bitmap.width == targetWidth && bitmap.height == targetHeight) {
                bitmap
            } else {
                Bitmap.createScaledBitmap(bitmap, targetWidth, targetHeight, true)
            }
            ByteArrayOutputStream().use { out ->
                scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
                out.toByteArray()
            }
        }
    }
} catch (_: Exception) {
    null
} catch (_: OutOfMemoryError) {
    null
}
