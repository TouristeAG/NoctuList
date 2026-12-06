package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoBoothSampleImageTest {
    @Test fun theSampleImageIsDeterministicAndHasTheAskedSize() {
        val a = PhotoBoothSampleImage.frame()
        val b = PhotoBoothSampleImage.frame()
        assertEquals(960, a.width)
        assertEquals(720, a.height)
        assertContentEquals(a.argb, b.argb)
        val small = PhotoBoothSampleImage.frame(320, 240)
        assertEquals(320, small.width)
        assertEquals(240, small.height)
        assertTrue(small.argb.all { (it ushr 24) == 0xFF }, "every pixel is opaque")
        assertTrue(small.argb.toSet().size > 500, "the picture is not flat")
    }

    @Test fun noGreyRampAlongTheBottomAndThePennantsAreInTheCentralZone() {
        val f = PhotoBoothSampleImage.frame()
        fun rgb(x: Int, y: Int) = f.argb[y * f.width + x].let { Triple((it shr 16) and 0xFF, (it shr 8) and 0xFF, it and 0xFF) }
        // The old ramp started with black steps: nothing in the bottom 6 % is that dark any more.
        for (y in (f.height * 0.94).toInt() until f.height) for (x in 0 until f.width) {
            val (r, g, b) = rgb(x, y)
            assertTrue(maxOf(r, g, b) >= 30, "dark pixel at $x,$y")
        }
        val x0 = (f.width * 0.15).toInt(); val x1 = (f.width * 0.85).toInt()
        val y0 = (f.height * 0.10).toInt(); val y1 = (f.height * 0.40).toInt()
        listOf(0xE03C31, 0xF28C28, 0xF7D23E, 0x3FA34D, 0x2F6FD0, 0x8A4FBF).forEach { c ->
            val near = (y0 until y1).any { y ->
                (x0 until x1).any { x ->
                    val (r, g, b) = rgb(x, y)
                    kotlin.math.abs(r - ((c shr 16) and 0xFF)) + kotlin.math.abs(g - ((c shr 8) and 0xFF)) + kotlin.math.abs(b - (c and 0xFF)) < 45
                }
            }
            assertTrue(near, "pennant ${c.toString(16)} is missing")
        }
    }
}
