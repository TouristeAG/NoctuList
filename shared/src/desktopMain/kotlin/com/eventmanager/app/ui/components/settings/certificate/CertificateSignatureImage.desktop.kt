package com.eventmanager.app.ui.components.settings.certificate

import org.jetbrains.skia.EncodedImageFormat
import org.jetbrains.skia.Image
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.SamplingMode
import org.jetbrains.skia.Surface
import kotlin.math.roundToInt

internal actual fun resizeSignatureToPng(bytes: ByteArray, maxWidth: Int, maxHeight: Int): ByteArray? = try {
    val image = Image.makeFromEncoded(bytes)
    val scaled = if (image.width <= maxWidth && image.height <= maxHeight) {
        image
    } else {
        val scale = minOf(maxWidth.toDouble() / image.width, maxHeight.toDouble() / image.height)
        val width = maxOf(1, (image.width * scale).roundToInt())
        val height = maxOf(1, (image.height * scale).roundToInt())
        val surface = Surface.makeRasterN32Premul(width, height)
        surface.canvas.drawImageRect(
            image,
            Rect.makeWH(image.width.toFloat(), image.height.toFloat()),
            Rect.makeWH(width.toFloat(), height.toFloat()),
            SamplingMode.CATMULL_ROM,
            Paint(),
            true,
        )
        surface.makeImageSnapshot()
    }
    scaled.encodeToData(EncodedImageFormat.PNG)?.bytes
} catch (_: Exception) {
    null
}
