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
}
