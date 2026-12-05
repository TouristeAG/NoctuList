package com.eventmanager.app.photobooth

import java.time.ZoneId
import java.time.ZonedDateTime
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class PhotoComposerTest {
    private val zone = ZoneId.of("Europe/Zurich")
    private fun look(id: String) = PhotoBoothAppearance.Camera(id).resolve()
    private fun shot(color: Int, w: Int = 1200, h: Int = 900) = PhotoFrameOps.filled(w, h, color)
    private val four = listOf(0xFFFF0000, 0xFF00FF00, 0xFF0000FF, 0xFFFFFF00).map { shot(it.toInt()) }
    private fun PhotoFrame.at(x: Int, y: Int) = argb[y * width + x]

    @Test fun polaroidModeIsHiddenForInstantCameras() {
        val all = PhotoBoothMode.entries.toSet()
        assertEquals(PhotoBoothMode.entries.toList(), PhotoComposer.availableModes(look("contax_t2"), all))
        assertFalse(PhotoBoothMode.POLAROID in PhotoComposer.availableModes(look("polaroid_sx70"), all))
        assertFalse(PhotoBoothMode.POLAROID in PhotoComposer.availableModes(look("fuji_instax_mini"), all))
        assertEquals(listOf(PhotoBoothMode.STRIP), PhotoComposer.availableModes(look("contax_t2"), setOf(PhotoBoothMode.STRIP)))
    }
    @Test fun shotAspects() {
        assertEquals(3 to 2, PhotoComposer.shotAspect(PhotoBoothMode.SINGLE, look("contax_t2")))
        assertEquals(1 to 1, PhotoComposer.shotAspect(PhotoBoothMode.SINGLE, look("hasselblad_500c")))
        assertEquals(4 to 3, PhotoComposer.shotAspect(PhotoBoothMode.STRIP, look("hasselblad_500c")))
        assertEquals(1 to 1, PhotoComposer.shotAspect(PhotoBoothMode.POLAROID, look("contax_t2")))
    }
    @Test fun prepareShotCropsAndCapsTheSize() {
        val out = PhotoComposer.prepareShot(shot(-1, 4000, 3000), PhotoBoothMode.SINGLE, look("contax_t2"), LookRenderer(FilmLook.NONE), 0)
        assertEquals(2400, out.width); assertEquals(1600, out.height)
    }
    @Test fun stripPlacesFourShotsTopToBottom() {
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("contax_t2"), PhotoOverlays(), 0L, zone)
        assertEquals(1100, out.width); assertEquals(3420, out.height)
        assertEquals(0xFFFFFFFF.toInt(), out.at(10, 10))
        assertEquals(0xFFFF0000.toInt(), out.at(550, 400)); assertEquals(0xFF00FF00.toInt(), out.at(550, 1190))
        assertEquals(0xFF0000FF.toInt(), out.at(550, 1980)); assertEquals(0xFFFFFF00.toInt(), out.at(550, 2770))
    }
    @Test fun darkStripCamerasGetABlackStrip() {
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("leica_m3"), PhotoOverlays(), 0L, zone)
        assertEquals(0xFF000000.toInt(), out.at(10, 10))
    }
    @Test fun gridPlacesFourShotsInASquare() {
        val out = PhotoComposer.compose(PhotoBoothMode.GRID, four, look("contax_t2"), PhotoOverlays(), 0L, zone)
        assertEquals(2400, out.width); assertEquals(2044, out.height)
        assertEquals(0xFFFF0000.toInt(), out.at(600, 400)); assertEquals(0xFF00FF00.toInt(), out.at(1800, 400))
        assertEquals(0xFF0000FF.toInt(), out.at(600, 1300)); assertEquals(0xFFFFFF00.toInt(), out.at(1800, 1300))
    }
    @Test fun smallShotsFillTheirCell() {
        val small = List(4) { shot(0xFF123456.toInt(), 320, 240) }
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, small, look("contax_t2"), PhotoOverlays(), 0L, zone)
        listOf(55 to 55, 1045 to 795, 55 to 795, 1045 to 55).forEach { (x, y) -> assertEquals(0xFF123456.toInt(), out.at(x, y)) }
    }
    @Test fun polaroidCard() {
        val out = PhotoComposer.compose(PhotoBoothMode.POLAROID, listOf(shot(0xFF112233.toInt(), 1000, 1000)), look("contax_t2"), PhotoOverlays(), 0L, zone)
        assertEquals(2000, out.width); assertEquals(2400, out.height)
        assertEquals(0xFFFFFFFF.toInt(), out.at(60, 60)); assertEquals(0xFF112233.toInt(), out.at(1000, 1000)); assertEquals(0xFFFFFFFF.toInt(), out.at(1000, 2200))
    }
    @Test fun instantCameraFramesASinglePhoto() {
        val out = PhotoComposer.compose(PhotoBoothMode.SINGLE, listOf(shot(0xFF112233.toInt(), 1000, 1000)), look("polaroid_sx70"), PhotoOverlays(), 0L, zone)
        assertEquals(1120, out.width); assertEquals(1280, out.height)
        assertEquals(0xFFFFFFFF.toInt(), out.at(5, 5)); assertEquals(0xFF112233.toInt(), out.at(560, 560))
    }
    @Test fun dateStampOnlyForCamerasThatHadOne() {
        val black = listOf(shot(0xFF000000.toInt(), 1200, 800))
        val t = ZonedDateTime.of(2026, 12, 5, 23, 41, 0, 0, zone).toInstant().toEpochMilli()
        val stamped = PhotoComposer.compose(PhotoBoothMode.SINGLE, black, look("olympus_mju2"), PhotoOverlays(), t, zone)
        assertTrue(stamped.argb.any { it == 0xFFFF8A1E.toInt() })
        assertTrue(stamped.argb.indices.filter { stamped.argb[it] == 0xFFFF8A1E.toInt() }.all { it % 1200 > 600 && it / 1200 > 400 })
        val plain = PhotoComposer.compose(PhotoBoothMode.SINGLE, black, look("contax_t2"), PhotoOverlays(), t, zone)
        assertTrue(plain.argb.all { it == 0xFF000000.toInt() })
    }
    @Test fun logoGoesBottomLeftOfASinglePhoto() {
        val logo = PhotoFrameOps.filled(200, 100, 0xFFFF00FF.toInt())
        val out = PhotoComposer.compose(PhotoBoothMode.SINGLE, listOf(shot(0xFF000000.toInt(), 1200, 800)), look("contax_t2"), PhotoOverlays(logo = logo), 0L, zone)
        val lit = out.argb.indices.filter { out.argb[it] == 0xFFFF00FF.toInt() }
        assertTrue(lit.isNotEmpty()); assertTrue(lit.all { it % 1200 < 600 && it / 1200 > 400 })
    }
    @Test fun wrongNumberOfShotsIsRejected() {
        assertFailsWith<IllegalArgumentException> { PhotoComposer.compose(PhotoBoothMode.STRIP, four.take(3), look("contax_t2"), PhotoOverlays(), 0L, zone) }
    }
}
