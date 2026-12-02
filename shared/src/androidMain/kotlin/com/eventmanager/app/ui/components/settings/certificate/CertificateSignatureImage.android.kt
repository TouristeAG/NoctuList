package com.eventmanager.app.ui.components.settings.certificate

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import java.io.ByteArrayOutputStream
import kotlin.math.roundToInt

internal actual fun resizeSignatureToPng(bytes: ByteArray, maxWidth: Int, maxHeight: Int): ByteArray? = try {
    val bitmap = BitmapFactory.decodeByteArray(bytes, 0, bytes.size)
    if (bitmap == null) {
        null
    } else {
        val scaled = if (bitmap.width <= maxWidth && bitmap.height <= maxHeight) {
            bitmap
        } else {
            val scale = minOf(maxWidth.toDouble() / bitmap.width, maxHeight.toDouble() / bitmap.height)
            Bitmap.createScaledBitmap(
                bitmap,
                maxOf(1, (bitmap.width * scale).roundToInt()),
                maxOf(1, (bitmap.height * scale).roundToInt()),
                true,
            )
        }
        ByteArrayOutputStream().use { out ->
            scaled.compress(Bitmap.CompressFormat.PNG, 100, out)
            out.toByteArray()
        }
    }
} catch (_: Exception) {
    null
}
