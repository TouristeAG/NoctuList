package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertSame
import kotlin.test.assertTrue

class PhotoFrameOpsTest {
    private fun frame(w: Int, h: Int, pixel: (x: Int, y: Int) -> Int) =
        PhotoFrame(w, h, IntArray(w * h) { pixel(it % w, it / w) })

    @Test fun centerCropKeepsTheMiddle() {
        val src = frame(4, 2) { x, _ -> 0xFF000000.toInt() or x }
        val out = PhotoFrameOps.centerCrop(src, 1, 1)
        assertEquals(2, out.width); assertEquals(2, out.height)
        assertEquals(0xFF000001.toInt(), out.argb[0]); assertEquals(0xFF000002.toInt(), out.argb[1])
    }
    @Test fun scaleToMaxEdgeKeepsAspectAndNeverEnlarges() {
        val big = PhotoFrameOps.scaleToMaxEdge(PhotoFrameOps.filled(4000, 3000, -1), 2400)
        assertEquals(2400, big.width); assertEquals(1800, big.height)
        val small = PhotoFrameOps.filled(320, 240, -1)
        assertSame(small, PhotoFrameOps.scaleToMaxEdge(small, 2400))
    }
    @Test fun scaleOfAFlatFrameStaysFlat() {
        val out = PhotoFrameOps.scale(PhotoFrameOps.filled(7, 5, 0xFF336699.toInt()), 20, 13)
        assertTrue(out.argb.all { it == 0xFF336699.toInt() })
    }
    @Test fun mirrorSwapsColumns() {
        val out = PhotoFrameOps.mirror(frame(3, 1) { x, _ -> x })
        assertContentEquals(intArrayOf(2, 1, 0), out.argb)
    }
    @Test fun blitClipsOutsideTheDestination() {
        val dst = PhotoFrameOps.filled(4, 4, 0xFFFFFFFF.toInt())
        PhotoFrameOps.blit(dst, PhotoFrameOps.filled(3, 3, 0xFF000000.toInt()), -1, -1)
        assertEquals(0xFF000000.toInt(), dst.argb[0]); assertEquals(0xFFFFFFFF.toInt(), dst.argb[2])
    }
    @Test fun blitBlendsAlpha() {
        val dst = PhotoFrameOps.filled(1, 1, 0xFFFFFFFF.toInt())
        PhotoFrameOps.blit(dst, PhotoFrameOps.filled(1, 1, 0x00000000), 0, 0)
        assertEquals(0xFFFFFFFF.toInt(), dst.argb[0])
        PhotoFrameOps.blit(dst, PhotoFrameOps.filled(1, 1, 0x80000000.toInt()), 0, 0)
        assertTrue((dst.argb[0] and 0xFF) in 125..130)
    }
    @Test fun cropAndScaleRoundToTheNearestPixel() {
        val cropped = PhotoFrameOps.centerCrop(PhotoFrameOps.filled(4000, 3000, -1), 3, 2)
        assertEquals(4000, cropped.width); assertEquals(2667, cropped.height)
        val out = PhotoFrameOps.scaleToMaxEdge(PhotoFrameOps.filled(4000, 2667, -1), 2400)
        assertEquals(2400, out.width); assertEquals(1600, out.height)
    }
    @Test fun shrinkingByMoreThanTwoAveragesAreas() {
        val src = frame(8, 1) { x, _ -> if (x < 4) 0xFF000000.toInt() else 0xFFFFFFFF.toInt() }
        val out = PhotoFrameOps.scale(src, 2, 1)
        assertEquals(0xFF000000.toInt(), out.argb[0]); assertEquals(0xFFFFFFFF.toInt(), out.argb[1])
    }

    @Test fun scalingWithAlphaKeepsTheColourOfTheCoveredPart() {
        // One opaque white pixel next to one clear black pixel, reduced to one pixel: half covered white, not grey.
        val out = PhotoFrameOps.scaleWithAlpha(PhotoFrame(2, 1, intArrayOf(-1, 0)), 1, 1)
        val p = out.argb[0]
        assertTrue((p ushr 24) in 127..128, "alpha ${p ushr 24}")
        assertEquals(0xFFFFFF, p and 0xFFFFFF)
        // An opaque picture scales as before.
        val opaque = PhotoFrame(2, 1, intArrayOf(0xFF000000.toInt(), 0xFFFFFFFF.toInt()))
        assertEquals(PhotoFrameOps.scale(opaque, 1, 1).argb[0], PhotoFrameOps.scaleWithAlpha(opaque, 1, 1).argb[0])
    }
}
