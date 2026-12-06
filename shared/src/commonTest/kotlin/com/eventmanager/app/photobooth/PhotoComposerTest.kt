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
    @Test fun aScaledPrintIsTheSameLayoutSmaller() {
        val look = look("contax_t2")
        val grid = PhotoComposer.compose(PhotoBoothMode.GRID, four, look, PhotoOverlays(), 0L, zone, scale = 0.5f)
        assertEquals(1200, grid.width); assertEquals(1022, grid.height)
        assertEquals(0xFFFFFFFF.toInt(), grid.at(5, 5))
        assertEquals(0xFFFF0000.toInt(), grid.at(300, 240)); assertEquals(0xFF00FF00.toInt(), grid.at(900, 240))
        assertEquals(0xFF0000FF.toInt(), grid.at(300, 690)); assertEquals(0xFFFFFF00.toInt(), grid.at(900, 690))
        val strip = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look, PhotoOverlays(), 0L, zone, scale = 0.5f)
        assertEquals(550, strip.width); assertEquals(1710, strip.height)
        assertEquals(0xFFFF0000.toInt(), strip.at(275, 200)); assertEquals(0xFFFFFF00.toInt(), strip.at(275, 1385))
        val card = PhotoComposer.compose(PhotoBoothMode.POLAROID, listOf(four[0]), look, PhotoOverlays(), 0L, zone, scale = 0.5f)
        assertEquals(1000, card.width); assertEquals(1200, card.height)
        assertEquals(0xFFFF0000.toInt(), card.at(500, 500)); assertEquals(0xFFFFFFFF.toInt(), card.at(500, 1100))
    }
    @Test fun aScaledCellIsPreparedAtItsPrintedSize() {
        val cell = PhotoComposer.prepareShot(shot(-1, 640, 480), PhotoBoothMode.GRID, look("contax_t2"), LookRenderer(FilmLook.NONE), 0, scale = 0.5f)
        assertEquals(555, cell.width); assertEquals(416, cell.height)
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

    // ---- Fix round 1: overlays never collide, framed photos keep the size limit ----

    private val logoColor = 0xFFFF00FF.toInt()
    private val captionColor = 0xFF00FFFF.toInt()
    private val yellowStamp = 0xFFFFE23A.toInt()

    private class Box(val x0: Int, val y0: Int, val x1: Int, val y1: Int) {
        fun overlaps(o: Box) = x0 <= o.x1 && o.x0 <= x1 && y0 <= o.y1 && o.y0 <= y1
        fun inside(x: Int, y: Int, w: Int, h: Int) = x0 >= x && y0 >= y && x1 < x + w && y1 < y + h
    }

    private fun PhotoFrame.boxOf(color: Int): Box? {
        var x0 = Int.MAX_VALUE; var y0 = Int.MAX_VALUE; var x1 = -1; var y1 = -1
        for (i in argb.indices) if (argb[i] == color) {
            val x = i % width; val y = i / width
            if (x < x0) x0 = x; if (x > x1) x1 = x; if (y < y0) y0 = y; if (y > y1) y1 = y
        }
        return if (x1 < 0) null else Box(x0, y0, x1, y1)
    }

    private fun solid(w: Int, h: Int, color: Int) = PhotoFrameOps.filled(w, h, color)

    private class Footer(val mode: PhotoBoothMode, val look: ResolvedLook, val shots: List<PhotoFrame>, val x: Int, val y: Int, val w: Int, val h: Int)

    private fun footers(): Map<String, Footer> {
        val sq = listOf(shot(0xFF222222.toInt(), 1000, 1000))
        val dark = List(4) { shot(0xFF222222.toInt()) }
        return mapOf(
            "strip" to Footer(PhotoBoothMode.STRIP, look("contax_t2"), dark, 50, 3170, 1000, 250),
            "grid" to Footer(PhotoBoothMode.GRID, look("contax_t2"), dark, 60, 1784, 2280, 260),
            "polaroid" to Footer(PhotoBoothMode.POLAROID, look("contax_t2"), sq, 120, 1880, 1760, 520),
            "instant" to Footer(PhotoBoothMode.SINGLE, look("polaroid_sx70"), sq, 0, 1060, 1120, 220),
        )
    }

    @Test fun extremeLogosStayInsideTheFooter() {
        val sizes = listOf(5000 to 20, 20 to 5000, 1 to 1, 6000 to 4000)
        for ((name, f) in footers()) for ((lw, lh) in sizes) {
            val out = PhotoComposer.compose(f.mode, f.shots, f.look, PhotoOverlays(logo = solid(lw, lh, logoColor)), 0L, zone)
            val box = out.boxOf(logoColor)
            assertTrue(box != null, "$name ${lw}x$lh logo missing")
            assertTrue(box.inside(f.x, f.y, f.w, f.h), "$name ${lw}x$lh logo leaves the footer")
            val cap = PhotoComposer.compose(f.mode, f.shots, f.look, PhotoOverlays(caption = solid(lw, lh, captionColor)), 0L, zone)
            val cbox = cap.boxOf(captionColor)
            assertTrue(cbox != null, "$name ${lw}x$lh caption missing")
            assertTrue(cbox.inside(f.x, f.y, f.w, f.h), "$name ${lw}x$lh caption leaves the footer")
        }
    }

    /** Boxes of logo, caption and stamp: logo and caption each on their own render so that one cannot hide the other, the stamp (drawn last) with both present. */
    private fun separateBoxes(mode: PhotoBoothMode, shots: List<PhotoFrame>, look: ResolvedLook, logo: PhotoFrame, caption: PhotoFrame): Triple<Box?, Box?, Box?> {
        val t = 1_700_000_000_000L
        val stamped = look.copy(dateStamp = DateStampStyle.YELLOW_DIGITAL)
        val l = PhotoComposer.compose(mode, shots, stamped, PhotoOverlays(logo = logo), t, zone).boxOf(logoColor)
        val c = PhotoComposer.compose(mode, shots, stamped, PhotoOverlays(caption = caption), t, zone).boxOf(captionColor)
        val s = PhotoComposer.compose(mode, shots, stamped, PhotoOverlays(logo = logo, caption = caption), t, zone).boxOf(yellowStamp)
        return Triple(l, c, s)
    }

    @Test fun footerLogoCaptionAndStampNeverOverlap() {
        for ((name, f) in footers()) {
            val (l, c, s) = separateBoxes(f.mode, f.shots, f.look, solid(6000, 4000, logoColor), solid(5000, 20, captionColor))
            assertTrue(l != null && c != null && s != null, "$name missing overlay")
            assertFalse(l.overlaps(c), "$name logo/caption"); assertFalse(l.overlaps(s), "$name logo/stamp ${l.x0},${l.y0},${l.x1},${l.y1} vs ${s.x0},${s.y0},${s.x1},${s.y1}"); assertFalse(c.overlaps(s), "$name caption/stamp")
            assertTrue(s.inside(f.x, f.y, f.w, f.h), "$name stamp leaves the footer")
        }
    }

    @Test fun stampLandsInTheFooterOfStripAndInstantFrame() {
        for (name in listOf("strip", "instant")) {
            val f = footers().getValue(name)
            val out = PhotoComposer.compose(f.mode, f.shots, f.look.copy(dateStamp = DateStampStyle.YELLOW_DIGITAL), PhotoOverlays(), 1_700_000_000_000L, zone)
            val s = out.boxOf(yellowStamp)
            assertTrue(s != null, "$name stamp missing")
            assertTrue(s.inside(f.x, f.y, f.w, f.h), "$name stamp outside the footer")
        }
    }

    @Test fun singlePhotoLogoCaptionAndStampHaveTheirOwnBoxes() {
        val black = listOf(shot(0xFF000000.toInt(), 2400, 1600))
        val (l, c, s) = separateBoxes(PhotoBoothMode.SINGLE, black, look("contax_t2"), solid(2000, 200, logoColor), solid(2000, 200, captionColor))
        assertTrue(l != null && c != null && s != null)
        assertFalse(l.overlaps(c), "logo/caption"); assertFalse(l.overlaps(s), "logo/stamp"); assertFalse(c.overlaps(s), "caption/stamp")
    }

    @Test fun singlePhotoWithFrameOverlaysStayInsideThePhoto() {
        val out = PhotoComposer.compose(
            PhotoBoothMode.SINGLE, listOf(shot(0xFF000000.toInt(), 1200, 800)), look("hasselblad_500c").copy(frame = PrintFrame.THIN_WHITE),
            PhotoOverlays(logo = solid(6000, 4000, logoColor), caption = solid(5000, 20, captionColor)), 0L, zone,
        )
        val border = 24
        listOf(out.boxOf(logoColor), out.boxOf(captionColor)).forEach {
            assertTrue(it != null && it.inside(border, border, 1200, 800))
        }
    }

    @Test fun framedSinglesKeepTheLongEdgeLimit() {
        val raw = shot(0xFF445566.toInt(), 4000, 3000)
        val renderer = LookRenderer(FilmLook.NONE)
        for (id in listOf("contax_t2", "hasselblad_500c", "polaroid_sx70", "fuji_instax_mini")) {
            val l = look(id)
            val prepared = PhotoComposer.prepareShot(raw, PhotoBoothMode.SINGLE, l, renderer, 0)
            val out = PhotoComposer.compose(PhotoBoothMode.SINGLE, listOf(prepared), l, PhotoOverlays(), 0L, zone)
            val edge = maxOf(out.width, out.height)
            assertTrue(edge <= 2400, "$id long edge $edge")
            assertTrue(edge >= 2390, "$id shrunk too much: $edge")
        }
    }

    @Test fun framedSingleWithSquareAspectAndSmallShotsAreUnchanged() {
        val l = look("polaroid_sx70")
        val p = PhotoComposer.prepareShot(shot(-1, 1000, 1000), PhotoBoothMode.SINGLE, l, LookRenderer(FilmLook.NONE), 0)
        assertEquals(1000, p.width); assertEquals(1000, p.height)
    }

    // I1: strip and grid shots are rendered at the size of their cell, never at full size and shrunk afterwards.

    @Test fun stripAndGridShotsAreRenderedAtCellSize() {
        val raw = shot(0xFF808080.toInt(), 2400, 1800)
        val renderer = LookRenderer(look("contax_t2").look)
        val strip = PhotoComposer.prepareShot(raw, PhotoBoothMode.STRIP, look("contax_t2"), renderer, 0)
        assertEquals(1000 to 750, strip.width to strip.height)
        val grid = PhotoComposer.prepareShot(raw, PhotoBoothMode.GRID, look("contax_t2"), renderer, 0)
        assertEquals(1110 to 832, grid.width to grid.height)
    }

    @Test fun smallRawFramesAreBroughtUpToTheCellBeforeTheLook() {
        val raw = shot(0xFF808080.toInt(), 640, 480)
        val p = PhotoComposer.prepareShot(raw, PhotoBoothMode.STRIP, look("contax_t2"), LookRenderer(FilmLook.NONE), 0)
        assertEquals(1000 to 750, p.width to p.height)
    }

    @Test fun aCellSizedShotIsPlacedWithoutResampling() {
        val cell = PhotoFrame(1000, 750, IntArray(1000 * 750) { i -> if ((i % 1000 + i / 1000) % 2 == 0) -1 else 0xFF000000.toInt() })
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, List(4) { cell }, look("contax_t2"), PhotoOverlays(), 0L, zone)
        for ((x, y) in listOf(0 to 0, 1 to 0, 0 to 1, 517 to 333, 999 to 749)) {
            assertEquals(cell.at(x, y), out.at(50 + x, 50 + y), "pixel $x,$y")
        }
    }

    @Test fun finalSizesStayTheSameWithFullSizeRawFrames() {
        val raw = shot(0xFF808080.toInt(), 2400, 1800)
        val l = look("contax_t2")
        val r = LookRenderer(FilmLook.NONE)
        for ((mode, size) in listOf(
            PhotoBoothMode.STRIP to (1100 to 3420), PhotoBoothMode.GRID to (2400 to 2044), PhotoBoothMode.POLAROID to (2000 to 2400),
        )) {
            val prepared = List(mode.shots) { PhotoComposer.prepareShot(raw, mode, l, r, it) }
            val out = PhotoComposer.compose(mode, prepared, l, PhotoOverlays(), 0L, zone)
            assertEquals(size, out.width to out.height, "$mode")
        }
    }

    private fun litIn(out: PhotoFrame, color: Int, x0: Int, y0: Int, x1: Int, y1: Int) =
        (y0 until y1).flatMap { y -> (x0 until x1).filter { x -> out.at(x, y) == color }.map { x -> x to y } }

    @Test fun aWideLogoAndATallLogoBothFitTheFooter() {
        val magenta = 0xFFFF00FF.toInt()
        listOf(PhotoFrameOps.filled(600, 60, magenta), PhotoFrameOps.filled(60, 600, magenta)).forEach { logo ->
            val out = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("contax_t2"), PhotoOverlays(logo = logo), 0L, zone)
            val lit = litIn(out, magenta, 0, 0, out.width, out.height)
            assertTrue(lit.isNotEmpty(), "${logo.width}x${logo.height}")
            // Inside the footer (x 50..1050, y 3170..3420), never cropped: the whole shape is there.
            assertTrue(lit.all { (x, y) -> x in 50..1050 && y in 3170..3420 })
            val w = lit.maxOf { it.first } - lit.minOf { it.first } + 1
            val h = lit.maxOf { it.second } - lit.minOf { it.second } + 1
            assertTrue(Math.abs(w * logo.height - h * logo.width) <= maxOf(logo.width, logo.height), "shape kept: ${w}x$h")
            assertTrue(h <= 151)
        }
    }

    @Test fun aSmallLogoIsNeverEnlarged() {
        val magenta = 0xFFFF00FF.toInt()
        val out = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("contax_t2"), PhotoOverlays(logo = PhotoFrameOps.filled(40, 20, magenta)), 0L, zone)
        val lit = litIn(out, magenta, 0, 3170, out.width, out.height)
        assertEquals(40 * 20, lit.size)
    }

    @Test fun aHalfTransparentLogoPixelBlendsWithTheFooter() {
        // 50 % black over the white footer is mid grey; the same over the black strip stays black.
        val logo = PhotoFrameOps.filled(40, 20, 0x80000000.toInt())
        val onWhite = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("contax_t2"), PhotoOverlays(logo = logo), 0L, zone)
        val grey = onWhite.at(75, 3295)
        assertTrue((grey and 0xFF) in 0x7D..0x82 && (grey ushr 16 and 0xFF) in 0x7D..0x82 && grey ushr 24 == 255, "grey ${grey.toString(16)}")
        val onBlack = PhotoComposer.compose(PhotoBoothMode.STRIP, four, look("leica_m3"), PhotoOverlays(logo = logo), 0L, zone)
        assertEquals(0xFF000000.toInt(), onBlack.at(75, 3295))
    }

    @Test fun everyLogoPlaceStaysOnThePrintAndClearOfCaptionAndStamp() {
        val sizes = listOf(LogoPlacement.SIZE_MIN, 100, LogoPlacement.SIZE_MAX)
        val black = listOf(shot(0xFF000000.toInt(), 1200, 800))
        val prints = footers().map { (name, f) -> Triple(name, f.mode, f.shots to f.look) } +
            Triple("single", PhotoBoothMode.SINGLE, black to look("contax_t2"))
        prints.forEach { (name, mode, sl) ->
            val (shots, look) = sl
            val stamped = look.copy(dateStamp = DateStampStyle.YELLOW_DIGITAL)
            LogoPosition.entries.forEach { position ->
                sizes.forEach { size ->
                    val place = LogoPlacement(position, size)
                    val tag = "$name $position $size"
                    val t = 1_000_000_000_000L
                    val l = PhotoComposer.compose(mode, shots, stamped, PhotoOverlays(logo = solid(900, 300, logoColor), logoPlacement = place), t, zone).boxOf(logoColor)
                    assertTrue(l != null, "$tag logo missing")
                    val both = PhotoOverlays(logo = solid(900, 300, logoColor), caption = solid(5000, 20, captionColor), logoPlacement = place)
                    val out = PhotoComposer.compose(mode, shots, stamped, both, t, zone)
                    // Drawn before the logo's overlap could hide it: both are opaque and of their own colour.
                    val c = out.boxOf(captionColor)
                    if (mode != PhotoBoothMode.SINGLE || name == "instant") assertTrue(c != null, "$tag caption missing")
                    val l2 = out.boxOf(logoColor)
                    assertTrue(l2 != null, "$tag logo missing beside a caption")
                    if (c != null) assertFalse(l2.overlaps(c), "$tag logo/caption")
                    if (!position.top) {
                        val s = out.boxOf(yellowStamp)
                        if (s != null) assertFalse(l2.overlaps(s), "$tag logo/stamp")
                    }
                }
            }
        }
    }

    @Test fun aTopLogoIsPrintedOverThePictureAndABottomOneInTheFooter() {
        val f = footers().getValue(footers().keys.first())
        val top = PhotoComposer.compose(f.mode, f.shots, f.look, PhotoOverlays(logo = solid(300, 100, logoColor), logoPlacement = LogoPlacement(LogoPosition.TOP_RIGHT)), 0L, zone).boxOf(logoColor)!!
        val bottom = PhotoComposer.compose(f.mode, f.shots, f.look, PhotoOverlays(logo = solid(300, 100, logoColor), logoPlacement = LogoPlacement(LogoPosition.BOTTOM_RIGHT)), 0L, zone).boxOf(logoColor)!!
        assertTrue(top.y1 < f.y, "top logo above the footer")
        assertTrue(bottom.inside(f.x, f.y, f.w, f.h), "bottom logo in the footer")
    }

    @Test fun aLargerLogoIsPrintedLarger() {
        val black = listOf(shot(0xFF000000.toInt(), 1200, 800))
        fun height(size: Int) = PhotoComposer.compose(PhotoBoothMode.SINGLE, black, look("contax_t2"), PhotoOverlays(logo = solid(900, 300, logoColor), logoPlacement = LogoPlacement(LogoPosition.TOP_LEFT, size)), 0L, zone).boxOf(logoColor)!!.let { it.y1 - it.y0 }
        assertTrue(height(50) < height(100) && height(100) < height(200))
    }
}
