package com.eventmanager.app.photobooth

import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asComposeImageBitmap
import java.awt.image.BufferedImage
import java.io.ByteArrayInputStream
import java.io.ByteArrayOutputStream
import javax.imageio.IIOImage
import javax.imageio.ImageIO
import javax.imageio.ImageWriteParam
import org.jetbrains.skia.Bitmap
import org.jetbrains.skia.ColorAlphaType
import org.jetbrains.skia.ImageInfo

actual object PhotoFrameCodec {
    actual fun encodeJpeg(frame: PhotoFrame, quality: Int): ByteArray {
        val image = BufferedImage(frame.width, frame.height, BufferedImage.TYPE_INT_RGB)
        image.setRGB(0, 0, frame.width, frame.height, frame.argb, 0, frame.width)
        val writer = ImageIO.getImageWritersByFormatName("jpeg").next()
        val out = ByteArrayOutputStream()
        try {
            ImageIO.createImageOutputStream(out).use { ios ->
                writer.output = ios
                val param = writer.defaultWriteParam
                if (param.canWriteCompressed()) {
                    param.compressionMode = ImageWriteParam.MODE_EXPLICIT
                    param.compressionQuality = quality.coerceIn(1, 100) / 100f
                }
                writer.write(null, IIOImage(image, null, null), param)
            }
        } finally {
            writer.dispose()
        }
        return out.toByteArray()
    }

    actual fun decode(bytes: ByteArray, maxEdge: Int): PhotoFrame? {
        require(maxEdge >= 1) { "maxEdge must be at least 1" }
        if (bytes.isEmpty()) return null
        return runCatching {
            val image = ImageIO.read(ByteArrayInputStream(bytes)) ?: return null
            val argb = IntArray(image.width * image.height)
            image.getRGB(0, 0, image.width, image.height, argb, 0, image.width)
            for (i in argb.indices) argb[i] = argb[i] or (0xFF shl 24)
            val scaled = PhotoFrameOps.scaleToMaxEdge(PhotoFrame(image.width, image.height, argb), maxEdge)
            applyExifOrientation(scaled, readExifOrientation(bytes))
        }.getOrNull()
    }

    actual fun toImageBitmap(frame: PhotoFrame): ImageBitmap {
        val bgra = ByteArray(frame.argb.size * 4)
        for (i in frame.argb.indices) {
            val c = frame.argb[i]
            bgra[i * 4] = c.toByte()
            bgra[i * 4 + 1] = (c shr 8).toByte()
            bgra[i * 4 + 2] = (c shr 16).toByte()
            bgra[i * 4 + 3] = (c ushr 24).toByte()
        }
        val info = ImageInfo.makeS32(frame.width, frame.height, ColorAlphaType.UNPREMUL)
        val bitmap = Bitmap()
        check(bitmap.allocPixels(info) && bitmap.installPixels(info, bgra, info.minRowBytes)) { "Cannot build bitmap" }
        return bitmap.asComposeImageBitmap()
    }
}

/** EXIF orientation (1..8) of a JPEG, read from its APP1 segment; 1 for anything else or unparseable. */
private fun readExifOrientation(b: ByteArray): Int {
    fun u8(i: Int) = b[i].toInt() and 0xFF
    if (b.size < 4 || u8(0) != 0xFF || u8(1) != 0xD8) return 1
    var pos = 2
    while (pos + 4 <= b.size && u8(pos) == 0xFF) {
        val marker = u8(pos + 1)
        if (marker == 0xDA || marker == 0xD9) return 1
        val length = (u8(pos + 2) shl 8) or u8(pos + 3)
        val start = pos + 4
        val end = pos + 2 + length
        if (length < 2 || end > b.size) return 1
        if (marker == 0xE1 && end - start >= 14 &&
            b[start] == 'E'.code.toByte() && b[start + 1] == 'x'.code.toByte() &&
            b[start + 2] == 'i'.code.toByte() && b[start + 3] == 'f'.code.toByte()
        ) {
            val tiff = start + 6
            val little = u8(tiff) == 'I'.code
            fun u16(i: Int) = if (little) u8(i) or (u8(i + 1) shl 8) else (u8(i) shl 8) or u8(i + 1)
            fun u32(i: Int) = if (little) u16(i) or (u16(i + 2) shl 16) else (u16(i) shl 16) or u16(i + 2)
            if (tiff + 8 > end || u16(tiff + 2) != 42) return 1
            val ifd = tiff + u32(tiff + 4)
            if (ifd < tiff || ifd + 2 > end) return 1
            val count = u16(ifd)
            for (n in 0 until count) {
                val entry = ifd + 2 + n * 12
                if (entry + 12 > end) return 1
                if (u16(entry) == 0x0112) return u16(entry + 8).takeIf { it in 1..8 } ?: 1
            }
            return 1
        }
        pos = end
    }
    return 1
}
