package com.eventmanager.app.photobooth.camera

import com.eventmanager.app.photobooth.PhotoFrame
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue
import kotlin.time.TimeSource

class DesktopCameraFrameTest {
    @Test fun conversionKeepsSizeAndColourAndForcesOpaqueAlpha() {
        val image = BufferedImage(3, 2, BufferedImage.TYPE_INT_ARGB)
        image.setRGB(0, 0, 0x00112233)
        image.setRGB(2, 1, 0x80FF8000.toInt())
        val frame = image.toPhotoFrame()
        assertEquals(3, frame.width)
        assertEquals(2, frame.height)
        assertEquals(0xFF112233.toInt(), frame.argb[0])
        assertEquals(0xFFFF8000.toInt(), frame.argb[5])
        assertTrue(frame.argb.all { (it ushr 24) == 0xFF })
    }

    @Test fun conversionHandlesBgrFrames() {
        val image = BufferedImage(2, 2, BufferedImage.TYPE_3BYTE_BGR)
        image.setRGB(1, 0, 0x0A141E)
        val frame = image.toPhotoFrame()
        assertEquals(0xFF0A141E.toInt(), frame.argb[1])
    }

    private fun halves(w: Int, h: Int, type: Int): BufferedImage {
        val img = BufferedImage(w, h, type)
        for (y in 0 until h) for (x in 0 until w) img.setRGB(x, y, if (x < w / 2) 0xFF0000 else 0x0000FF)
        return img
    }

    private val types = listOf(BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_INT_ARGB, BufferedImage.TYPE_BYTE_GRAY)

    @Test fun previewOfFullHdIs640x360() {
        for (t in types) {
            val p = previewFrameFrom(BufferedImage(1920, 1080, t))
            assertEquals(640, p.width, "type $t")
            assertEquals(360, p.height, "type $t")
        }
    }

    @Test fun previewOfSmallImageKeepsItsSize() {
        for (t in types) {
            val p = previewFrameFrom(BufferedImage(320, 240, t))
            assertEquals(320, p.width)
            assertEquals(240, p.height)
        }
    }

    @Test fun previewKeepsAFlatColourExactly() {
        for (t in listOf(BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_INT_ARGB)) {
            val img = BufferedImage(1920, 1080, t)
            for (y in 0 until 1080) for (x in 0 until 1920) img.setRGB(x, y, 0xFF336699.toInt())
            val p = previewFrameFrom(img)
            assertTrue(p.argb.all { it == 0xFF336699.toInt() }, "type $t")
        }
    }

    @Test fun previewIsNotMirrored() {
        for (t in listOf(BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_INT_RGB, BufferedImage.TYPE_INT_ARGB)) {
            for (size in listOf(1920 to 1080, 320 to 240)) {
                val p = previewFrameFrom(halves(size.first, size.second, t))
                val mid = p.height / 2
                assertEquals(0xFFFF0000.toInt(), p.argb[mid * p.width], "left type $t")
                assertEquals(0xFF0000FF.toInt(), p.argb[mid * p.width + p.width - 1], "right type $t")
            }
        }
    }

    @Test fun previewOfOddWidthImageIsOpaqueAndSized() {
        val p = previewFrameFrom(BufferedImage(1001, 563, BufferedImage.TYPE_3BYTE_BGR))
        assertEquals(640, p.width)
        assertEquals(360, p.height)
        assertTrue(p.argb.all { (it ushr 24) == 0xFF })
    }

    @Test fun previewIsFastEnoughAtFullHd() {
        for (t in listOf(BufferedImage.TYPE_3BYTE_BGR, BufferedImage.TYPE_INT_RGB)) {
            val img = BufferedImage(1920, 1080, t)
            repeat(5) { previewFrameFrom(img) }
            val start = TimeSource.Monotonic.markNow()
            repeat(30) { previewFrameFrom(img) }
            val ms = start.elapsedNow().inWholeMilliseconds
            println("previewFrameFrom type $t: 30 calls in $ms ms")
            // 10x the 600 ms budget: catches an order-of-magnitude slowdown, never a loaded machine.
            assertTrue(ms < 6_000, "30 previews took $ms ms")
        }
    }

    @Test fun captureFrameIsCappedAt2400() {
        val big = PhotoFrame(4000, 3000, IntArray(4000 * 3000))
        val out = captureCopyOf(big)
        assertEquals(2400, out.width)
        assertEquals(1800, out.height)
    }
}
