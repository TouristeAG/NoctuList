package com.eventmanager.app.photobooth.camera

import com.eventmanager.app.photobooth.PhotoFrame
import java.awt.image.BufferedImage
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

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

    @Test fun previewHasALongEdgeOf640AtMost() {
        val big = PhotoFrame(1920, 1080, IntArray(1920 * 1080) { 0xFF336699.toInt() })
        val preview = previewCopyOf(big)
        assertEquals(640, preview.width)
        assertEquals(360, preview.height)
    }

    @Test fun previewIsNotUpscaled() {
        val small = PhotoFrame(320, 240, IntArray(320 * 240))
        assertSame(small, previewCopyOf(small))
    }

    @Test fun captureFrameIsCappedAt2400() {
        val big = PhotoFrame(4000, 3000, IntArray(4000 * 3000))
        val out = captureCopyOf(big)
        assertEquals(2400, out.width)
        assertEquals(1800, out.height)
    }
}
