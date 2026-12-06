package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class PhotoBoothBlankFrameTest {
    @Test fun theBlankFrameIsOpaqueGreyFromLightToDark() {
        val f = PhotoBoothBlankFrame.frame(320, 240)
        assertEquals(320, f.width)
        assertEquals(240, f.height)
        assertTrue(f.argb.all { p -> p ushr 24 == 255 && (p shr 16 and 0xFF) == (p shr 8 and 0xFF) && (p shr 8 and 0xFF) == (p and 0xFF) })
        assertEquals(0xD2, f.argb.first() and 0xFF)
        assertEquals(0x4E, f.argb.last() and 0xFF)
        // One grey per row.
        assertEquals(f.argb[0], f.argb[319])
    }
}
