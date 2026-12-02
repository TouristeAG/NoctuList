package com.eventmanager.app.utils.guestlistpdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class ImageDecodeSamplingTest {
    @Test
    fun sampleSizeKeepsLongestSideWithinTwiceTheTarget() {
        assertEquals(4, decodeSampleSize(8000, 6000, 1024))
        assertEquals(4, decodeSampleSize(6000, 8000, 1024))
        // 48 MP photo for a 1024 px logo: decoded at 2000 px instead of 8000.
        for ((w, h) in listOf(8000 to 6000, 4096 to 4096, 2049 to 10, 12000 to 9000, 1500 to 900)) {
            val sample = decodeSampleSize(w, h, 1024)
            val decodedLongest = maxOf(w, h) / sample
            assertTrue(decodedLongest <= 2 * 1024, "$w x $h -> $sample")
            assertTrue(decodedLongest >= 1024, "sampling never goes below the target: $w x $h -> $sample")
        }
    }

    @Test
    fun smallOrInvalidImagesAreNotSampled() {
        assertEquals(1, decodeSampleSize(800, 600, 1024))
        assertEquals(1, decodeSampleSize(2047, 100, 1024))
        assertEquals(1, decodeSampleSize(0, 0, 1024))
        assertEquals(1, decodeSampleSize(5000, 5000, 0))
    }
}
