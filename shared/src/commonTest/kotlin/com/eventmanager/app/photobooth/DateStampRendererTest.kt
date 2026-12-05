package com.eventmanager.app.photobooth

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

class DateStampRendererTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private val t = ZonedDateTime.of(2026, 12, 5, 23, 41, 0, 0, zone).toInstant().toEpochMilli()
    @Test fun texts() {
        assertEquals("'26 12 05", DateStampRenderer.text(t, zone, DateStampStyle.ORANGE_SEGMENTS))
        assertEquals("2026/12/05 23:41", DateStampRenderer.text(t, zone, DateStampStyle.YELLOW_DIGITAL))
        assertEquals("", DateStampRenderer.text(t, zone, DateStampStyle.NONE))
    }
    @Test fun drawsOnlyInsideItsBoxAndInItsColour() {
        val dst = PhotoFrameOps.filled(400, 100, 0xFF000000.toInt())
        DateStampRenderer.draw(dst, "'26 12 05", DateStampStyle.ORANGE_SEGMENTS, rightX = 390, bottomY = 90, digitHeight = 30)
        val lit = dst.argb.indices.filter { dst.argb[it] != 0xFF000000.toInt() }
        assertTrue(lit.isNotEmpty()); assertTrue(lit.all { dst.argb[it] == 0xFFFF8A1E.toInt() })
        assertTrue(lit.all { it % 400 <= 390 && it / 400 in 60..90 })
    }
    @Test fun eightLightsMoreSegmentsThanOne() {
        fun lit(s: String) = PhotoFrameOps.filled(60, 60, 0xFF000000.toInt()).also {
            DateStampRenderer.draw(it, s, DateStampStyle.YELLOW_DIGITAL, 55, 55, 40) }.argb.count { it != 0xFF000000.toInt() }
        assertTrue(lit("8") > lit("1") * 2)
    }
}
