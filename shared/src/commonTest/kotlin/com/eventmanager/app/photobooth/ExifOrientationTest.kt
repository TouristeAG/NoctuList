package com.eventmanager.app.photobooth

import kotlin.test.Test
import kotlin.test.assertEquals

/** The eight EXIF orientations on a 3 x 2 image whose pixels are A B C / D E F. */
class ExifOrientationTest {
    private val a = 1; private val b = 2; private val c = 3; private val d = 4; private val e = 5; private val f = 6
    private val stored = PhotoFrame(3, 2, intArrayOf(a, b, c, d, e, f))

    private fun rows(frame: PhotoFrame) = List(frame.height) { y -> List(frame.width) { x -> frame.argb[y * frame.width + x] } }

    @Test fun everyOrientationComesOutUpright() {
        val expected = mapOf(
            1 to listOf(listOf(a, b, c), listOf(d, e, f)),
            2 to listOf(listOf(c, b, a), listOf(f, e, d)),
            3 to listOf(listOf(f, e, d), listOf(c, b, a)),
            4 to listOf(listOf(d, e, f), listOf(a, b, c)),
            5 to listOf(listOf(a, d), listOf(b, e), listOf(c, f)),
            6 to listOf(listOf(d, a), listOf(e, b), listOf(f, c)),
            7 to listOf(listOf(f, c), listOf(e, b), listOf(d, a)),
            8 to listOf(listOf(c, f), listOf(b, e), listOf(a, d)),
        )
        for ((orientation, upright) in expected) {
            assertEquals(upright, rows(applyExifOrientation(stored, orientation)), "orientation $orientation")
        }
    }

    @Test fun unknownValuesLeaveTheImageAlone() {
        for (orientation in listOf(0, 9, -1)) assertEquals(rows(stored), rows(applyExifOrientation(stored, orientation)))
    }
}
