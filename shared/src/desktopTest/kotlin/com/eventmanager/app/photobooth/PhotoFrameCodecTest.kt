package com.eventmanager.app.photobooth

import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import javax.imageio.ImageIO
import kotlin.math.abs
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoFrameCodecTest {
    @Test fun jpegRoundTripKeepsSizeAndColour() {
        val bytes = PhotoFrameCodec.encodeJpeg(PhotoFrameOps.filled(120, 80, 0xFF3366CC.toInt()))
        val back = PhotoFrameCodec.decode(bytes, 2400)!!
        assertEquals(120, back.width); assertEquals(80, back.height)
        val c = back.argb[40 * 120 + 60]
        assertTrue(abs(((c shr 16) and 0xFF) - 0x33) < 6 && abs(((c shr 8) and 0xFF) - 0x66) < 6 && abs((c and 0xFF) - 0xCC) < 6)
        assertEquals(0xFF, (c ushr 24) and 0xFF)
    }

    @Test fun decodeScalesDown() { assertEquals(100, PhotoFrameCodec.decode(PhotoFrameCodec.encodeJpeg(PhotoFrameOps.filled(400, 200, -1)), 100)!!.width) }

    @Test fun decodeOfGarbageIsNull() { assertNull(PhotoFrameCodec.decode(byteArrayOf(1, 2, 3), 100)) }

    @Test fun decodeOfEmptyBytesIsNull() { assertNull(PhotoFrameCodec.decode(ByteArray(0), 100)) }

    @Test fun imageBitmapHasTheSameSize() {
        val bmp = PhotoFrameCodec.toImageBitmap(PhotoFrameOps.filled(12, 7, -1))
        assertEquals(12, bmp.width); assertEquals(7, bmp.height)
    }

    @Test fun pngDecodes() {
        val image = BufferedImage(30, 20, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 20) for (x in 0 until 30) image.setRGB(x, y, 0xFF336699.toInt())
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        val frame = PhotoFrameCodec.decode(out.toByteArray(), 2400)!!
        assertEquals(30, frame.width); assertEquals(20, frame.height)
        assertEquals(0xFF336699.toInt(), frame.argb[5 * 30 + 5])
    }

    @Test fun exifOrientationSixRotatesTheImage() {
        val jpeg = PhotoFrameCodec.encodeJpeg(PhotoFrameOps.filled(40, 20, 0xFFCC3333.toInt()))
        val rotated = PhotoFrameCodec.decode(withExifOrientation(jpeg, 6), 2400)!!
        assertEquals(20, rotated.width); assertEquals(40, rotated.height)
        assertEquals(40, PhotoFrameCodec.decode(withExifOrientation(jpeg, 1), 2400)!!.width)
    }

    @Test fun exifOrientationSixMovesPixelsLikeAClockwiseQuarterTurn() {
        // Top-left red, everything else blue; after a clockwise quarter turn red sits top-right.
        val src = PhotoFrameOps.filled(32, 16, 0xFF0000FF.toInt())
        for (y in 0 until 8) for (x in 0 until 8) src.argb[y * 32 + x] = 0xFFFF0000.toInt()
        val jpeg = PhotoFrameCodec.encodeJpeg(src, 100)
        val r = PhotoFrameCodec.decode(withExifOrientation(jpeg, 6), 2400)!!
        val topRight = r.argb[2 * 16 + 13]
        val topLeft = r.argb[2 * 16 + 2]
        assertTrue(((topRight shr 16) and 0xFF) > 180 && (topRight and 0xFF) < 80)
        assertTrue(((topLeft shr 16) and 0xFF) < 80 && (topLeft and 0xFF) > 180)
    }

    @Test fun decodedSizeFollowsTheScaleToMaxEdgeRule() {
        assertEquals(2400 to 1800, decodedSize(4000, 3000, 2400))
        assertEquals(1800 to 2400, decodedSize(3000, 4000, 2400))
        assertEquals(2400 to 2, decodedSize(4001, 3, 2400))
        assertEquals(100 to 50, decodedSize(100, 50, 2400))
        assertEquals(100 to 1, decodedSize(5000, 1, 100))
    }

    /** Inserts a minimal EXIF APP1 segment (big-endian TIFF, one orientation tag) right after the SOI marker. */
    private fun withExifOrientation(jpeg: ByteArray, orientation: Int): ByteArray {
        val tiff = byteArrayOf(
            'M'.code.toByte(), 'M'.code.toByte(), 0, 42, 0, 0, 0, 8,
            0, 1,
            0x01, 0x12, 0, 3, 0, 0, 0, 1, 0, orientation.toByte(), 0, 0,
            0, 0, 0, 0,
        )
        val payload = "Exif".toByteArray() + byteArrayOf(0, 0) + tiff
        val length = payload.size + 2
        val segment = byteArrayOf(0xFF.toByte(), 0xE1.toByte(), (length shr 8).toByte(), length.toByte()) + payload
        return jpeg.copyOfRange(0, 2) + segment + jpeg.copyOfRange(2, jpeg.size)
    }
}
