package com.eventmanager.app.photobooth

import java.time.ZoneId

enum class PhotoBoothMode(val shots: Int) { SINGLE(1), STRIP(4), GRID(4), POLAROID(1) }

/** Pre-rendered pictures printed on the final image. */
class PhotoOverlays(
    val logo: PhotoFrame? = null,
    val caption: PhotoFrame? = null,
    val logoPlacement: LogoPlacement = LogoPlacement.DEFAULT,
)

/** Turns the shots of a sequence into the final picture. */
object PhotoComposer {
    const val MAX_EDGE = 2400
    const val STRIP_WIDTH = 1100
    const val STRIP_HEIGHT = 3420
    const val GRID_WIDTH = 2400
    const val GRID_HEIGHT = 2044
    const val POLAROID_WIDTH = 2000
    const val POLAROID_HEIGHT = 2400
    const val THUMB_EDGE = 400
    const val STRIP_CELL_WIDTH = 1000
    const val STRIP_CELL_HEIGHT = 750
    const val GRID_CELL_WIDTH = 1110
    const val GRID_CELL_HEIGHT = 832

    private const val WHITE = 0xFFFFFFFF.toInt()
    private const val BLACK = 0xFF000000.toInt()

    fun availableModes(look: ResolvedLook, enabled: Set<PhotoBoothMode>): List<PhotoBoothMode> {
        val instant = look.frame == PrintFrame.INSTANT_SQUARE || look.frame == PrintFrame.INSTANT_MINI
        return PhotoBoothMode.entries.filter { it in enabled && !(instant && it == PhotoBoothMode.POLAROID) }
    }

    fun shotAspect(mode: PhotoBoothMode, look: ResolvedLook): Pair<Int, Int> = when (mode) {
        PhotoBoothMode.SINGLE -> look.format.w to look.format.h
        PhotoBoothMode.STRIP, PhotoBoothMode.GRID -> 4 to 3
        PhotoBoothMode.POLAROID -> 1 to 1
    }

    /** The size a strip or grid shot is printed at; null for the modes whose shot is not a cell. */
    fun cellSize(mode: PhotoBoothMode): Pair<Int, Int>? = when (mode) {
        PhotoBoothMode.STRIP -> STRIP_CELL_WIDTH to STRIP_CELL_HEIGHT
        PhotoBoothMode.GRID -> GRID_CELL_WIDTH to GRID_CELL_HEIGHT
        PhotoBoothMode.SINGLE, PhotoBoothMode.POLAROID -> null
    }

    /**
     * [scale] below 1 makes a small print for a live preview (see [compose]): the cell of a strip or a grid shrinks
     * with it. A single or a Polaroid shot already follows the size of [raw].
     */
    fun prepareShot(
        raw: PhotoFrame, mode: PhotoBoothMode, look: ResolvedLook, renderer: LookRenderer, seed: Int, scale: Float = 1f,
    ): PhotoFrame {
        // Strip and grid: brought to the cell first, so the look is rendered once at the size that is printed.
        cellSize(mode)?.let { (fullW, fullH) ->
            val cw = scaled(fullW, scale)
            val ch = scaled(fullH, scale)
            val sameShape = raw.width.toLong() * ch == raw.height.toLong() * cw
            val cell = if (sameShape) raw else PhotoFrameOps.centerCrop(raw, cw, ch)
            val sized = if (cell.width == cw && cell.height == ch) cell else PhotoFrameOps.scale(cell, cw, ch)
            return renderer.render(sized, RenderQuality.FINAL, seed)
        }
        val (aw, ah) = shotAspect(mode, look)
        val cropped = PhotoFrameOps.centerCrop(raw, aw, ah)
        // The limit binds the delivered file: a framed single is capped so that the shot plus its frame fits.
        val framed = mode == PhotoBoothMode.SINGLE && look.frame != PrintFrame.NONE
        val capped = PhotoFrameOps.scaleToMaxEdge(cropped, if (framed) shotCapForFrame(cropped.width, cropped.height, look.frame) else MAX_EDGE)
        return renderer.render(capped, RenderQuality.FINAL, seed)
    }

    /** Largest long edge for a w x h shot such that the shot plus [frame] has a long edge of [MAX_EDGE] at most. */
    private fun shotCapForFrame(w: Int, h: Int, frame: PrintFrame): Int {
        val longEdge = maxOf(w, h)
        fun fits(cap: Int): Boolean {
            val sw = if (longEdge <= cap) w else maxOf(1, ((w.toLong() * cap + longEdge / 2) / longEdge).toInt())
            val sh = if (longEdge <= cap) h else maxOf(1, ((h.toLong() * cap + longEdge / 2) / longEdge).toInt())
            val (fw, fh) = framedSize(sw, sh, frame)
            return maxOf(fw, fh) <= MAX_EDGE
        }
        if (fits(MAX_EDGE)) return MAX_EDGE
        var lo = 1
        var hi = MAX_EDGE
        while (lo < hi) {
            val mid = (lo + hi + 1) / 2
            if (fits(mid)) lo = mid else hi = mid - 1
        }
        return lo
    }

    /** Size of a single photo of w x h once its print frame is added. */
    private fun framedSize(w: Int, h: Int, frame: PrintFrame): Pair<Int, Int> = when (frame) {
        PrintFrame.NONE -> w to h
        PrintFrame.THIN_WHITE -> {
            val border = tenthsOf(minOf(w, h), 30)
            (w + 2 * border) to (h + 2 * border)
        }
        PrintFrame.INSTANT_SQUARE, PrintFrame.INSTANT_MINI -> {
            val square = frame == PrintFrame.INSTANT_SQUARE
            val side = tenthsOf(w, if (square) 60 else 70)
            (w + 2 * side) to (h + side + tenthsOf(w, if (square) 220 else 200))
        }
    }

    fun compose(
        mode: PhotoBoothMode,
        shots: List<PhotoFrame>,
        look: ResolvedLook,
        overlays: PhotoOverlays,
        takenAtMillis: Long,
        zone: ZoneId,
        /** The caller hands the shots over: a single is drawn on its shot in place instead of on a copy. */
        shotsAreHandedOver: Boolean = false,
        /**
         * 1 for a photo. Below 1 the strip, the grid and the Polaroid card are laid out that much smaller, for a live
         * preview that costs a fraction of the photo; a single always has the size of its shot.
         */
        scale: Float = 1f,
    ): PhotoFrame {
        fun s(v: Int) = scaled(v, scale)
        require(shots.size == mode.shots) { "$mode needs ${mode.shots} shots, got ${shots.size}" }
        val stamp = DateStampRenderer.text(takenAtMillis, zone, look.dateStamp)
        return when (mode) {
            PhotoBoothMode.SINGLE -> single(shots[0], look, overlays, stamp, inPlace = shotsAreHandedOver)
            PhotoBoothMode.STRIP -> {
                val out = PhotoFrameOps.filled(s(STRIP_WIDTH), s(STRIP_HEIGHT), background(look))
                shots.forEachIndexed { i, shot ->
                    placeFilled(out, shot, s(50), s(50 + i * 790), s(STRIP_CELL_WIDTH), s(STRIP_CELL_HEIGHT))
                }
                drawLogoOverPicture(out, overlays, Rect(s(50), s(50), s(STRIP_CELL_WIDTH), s(STRIP_CELL_HEIGHT)))
                drawFooter(out, Rect(s(50), s(3170), s(1000), s(250)), overlays, stamp, look.dateStamp)
                out
            }
            PhotoBoothMode.GRID -> {
                val out = PhotoFrameOps.filled(s(GRID_WIDTH), s(GRID_HEIGHT), background(look))
                shots.forEachIndexed { i, shot ->
                    placeFilled(out, shot, s(if (i % 2 == 0) 60 else 1230), s(if (i < 2) 60 else 952), s(GRID_CELL_WIDTH), s(GRID_CELL_HEIGHT))
                }
                drawLogoOverPicture(out, overlays, Rect(s(60), s(60), s(2280), s(GRID_CELL_HEIGHT)))
                drawFooter(out, Rect(s(60), s(1784), s(2280), s(260)), overlays, stamp, look.dateStamp)
                out
            }
            PhotoBoothMode.POLAROID -> {
                val out = PhotoFrameOps.filled(s(POLAROID_WIDTH), s(POLAROID_HEIGHT), WHITE)
                placeFilled(out, shots[0], s(120), s(120), s(1760), s(1760))
                drawLogoOverPicture(out, overlays, Rect(s(120), s(120), s(1760), s(1760)))
                drawFooter(out, Rect(s(120), s(1880), s(1760), s(POLAROID_HEIGHT - 1880)), overlays, stamp, look.dateStamp)
                out
            }
        }
    }

    private class Rect(val x: Int, val y: Int, val w: Int, val h: Int)

    // A length of the full-size layout at [scale], rounded, at least one pixel.
    private fun scaled(value: Int, scale: Float): Int = if (scale == 1f) value else maxOf(1, Math.round(value * scale))

    private fun background(look: ResolvedLook) = if (look.darkStrip) BLACK else WHITE

    // Percent of [value], rounded to the nearest pixel. [tenths] is in tenths of a percent.
    private fun tenthsOf(value: Int, tenths: Int): Int = ((value.toLong() * tenths + 500) / 1000).toInt()

    /** Draws [shot] in the cell: copied as is when prepared at the cell's size, else cropped and scaled to fill it. */
    private fun placeFilled(dst: PhotoFrame, shot: PhotoFrame, x: Int, y: Int, w: Int, h: Int) {
        val fitted = if (shot.width == w && shot.height == h) shot else {
            PhotoFrameOps.scale(PhotoFrameOps.centerCrop(shot, w, h), w, h)
        }
        PhotoFrameOps.blit(dst, fitted, x, y)
    }

    private fun single(shot: PhotoFrame, look: ResolvedLook, overlays: PhotoOverlays, stamp: String, inPlace: Boolean): PhotoFrame {
        val w = shot.width
        val h = shot.height
        val short = minOf(w, h)
        val photo = if (inPlace) shot else PhotoFrame(w, h, shot.argb.copyOf())
        when (look.frame) {
            PrintFrame.NONE, PrintFrame.THIN_WHITE -> {
                val inset = tenthsOf(short, 40)
                val logoH = tenthsOf(short, 70)
                val bottom = h - inset - 1
                val digitH = tenthsOf(short, 35)
                // Three disjoint boxes: logo left third, caption middle third, stamp at the right edge.
                // Logo and caption stop short of the stamp so that none of them can collide.
                val stampLeft = if (stamp.isEmpty()) w else w - inset - DateStampRenderer.width(stamp, digitH)
                val gap = inset
                val logoRight = minOf(w / 3 - gap / 2, stampLeft - gap)
                val captionLeft = w / 3 + gap / 2
                val captionRight = minOf(2 * w / 3 - gap / 2, stampLeft - gap)
                val place = overlays.logoPlacement
                overlays.logo?.let {
                    if (place == LogoPlacement.DEFAULT) {
                        drawFitted(photo, it, inset, bottom - logoH + 1, logoRight - inset, logoH, alignRight = false, canEnlarge = false)
                    } else {
                        // A bottom logo that would reach the date or the caption is printed above them.
                        val bottomPlace = !place.position.top
                        val larger = place.sizePercent > 100
                        val meetsStamp = bottomPlace && stamp.isNotEmpty() &&
                            (place.position.side == LogoSide.RIGHT || (place.position.side == LogoSide.CENTER && larger))
                        val meetsCaption = bottomPlace && overlays.caption != null && (place.position.side == LogoSide.CENTER || larger)
                        val lift = maxOf(if (meetsStamp) digitH + inset / 2 else 0, if (meetsCaption) logoH + inset / 2 else 0)
                        drawLogoIn(photo, it, Rect(0, 0, w, h), place, lift)
                    }
                }
                overlays.caption?.let {
                    drawFitted(photo, it, captionLeft, bottom - logoH + 1, captionRight - captionLeft, logoH, alignRight = false, centered = true)
                }
                DateStampRenderer.draw(photo, stamp, look.dateStamp, w - inset - 1, bottom, digitH)
                if (look.frame == PrintFrame.NONE) return photo
                val border = tenthsOf(short, 30)
                val (ow, oh) = framedSize(w, h, look.frame)
                val out = PhotoFrameOps.filled(ow, oh, WHITE)
                PhotoFrameOps.blit(out, photo, border, border)
                return out
            }
            PrintFrame.INSTANT_SQUARE, PrintFrame.INSTANT_MINI -> {
                val square = look.frame == PrintFrame.INSTANT_SQUARE
                val side = tenthsOf(w, if (square) 60 else 70)
                val top = side
                val bottomMargin = tenthsOf(w, if (square) 220 else 200)
                val (ow, oh) = framedSize(w, h, look.frame)
                val out = PhotoFrameOps.filled(ow, oh, WHITE)
                PhotoFrameOps.blit(out, photo, side, top)
                drawLogoOverPicture(out, overlays, Rect(side, top, w, h))
                drawFooter(out, Rect(0, top + h, out.width, bottomMargin), overlays, stamp, look.dateStamp)
                return out
            }
        }
    }

    /**
     * Logo on the left, caption on the right, date stamp centred under them, each fitted to 60 % of the footer height.
     * Without a logo or caption the stamp is centred in the footer; without a stamp they are centred vertically.
     */
    private fun drawFooter(dst: PhotoFrame, area: Rect, overlays: PhotoOverlays, stamp: String, style: DateStampStyle) {
        val place = overlays.logoPlacement
        // A logo placed at the top is printed over the picture, not here.
        val logo = overlays.logo.takeUnless { place.position.top }
        val caption = overlays.caption
        val hasImages = logo != null || caption != null
        val hasStamp = stamp.isNotEmpty()
        val maxH = tenthsOf(area.h, 600)
        val imagesTop = when {
            !hasStamp -> area.y + (area.h - maxH) / 2
            else -> area.y + tenthsOf(area.h, 60)
        }
        val half = area.w / 2 - tenthsOf(area.w, 20)
        val margin = tenthsOf(area.w, 20)
        val third = area.w / 3 - margin
        val side = if (logo == null) LogoSide.LEFT else place.position.side
        logo?.let {
            // Larger than usual, it grows around its usual place and stops at the date and at the footer's edges.
            val boxH = minOf(percentOf(maxH, place.sizePercent), tenthsOf(area.h, if (hasStamp) 700 else 960))
            val boxTop = imagesTop - (boxH - maxH) / 2
            val wide = minOf(area.w - 2 * margin, percentOf(half, maxOf(100, place.sizePercent)))
            when (side) {
                LogoSide.LEFT -> {
                    val boxW = if (caption != null) half else wide
                    drawFitted(dst, it, area.x + margin, boxTop, boxW, boxH, alignRight = false, canEnlarge = false)
                }
                LogoSide.RIGHT -> {
                    val boxW = if (caption != null) half else wide
                    drawFitted(dst, it, area.x + area.w - margin - boxW, boxTop, boxW, boxH, alignRight = true, canEnlarge = false)
                }
                LogoSide.CENTER -> {
                    val boxW = if (caption != null) third else area.w - 2 * margin
                    drawFitted(dst, it, area.x + (area.w - boxW) / 2, boxTop, boxW, boxH, alignRight = false, centered = true, canEnlarge = false)
                }
            }
        }
        caption?.let {
            when (side) {
                LogoSide.LEFT -> drawFitted(dst, it, area.x + area.w - margin - half, imagesTop, half, maxH, alignRight = true)
                LogoSide.RIGHT -> drawFitted(dst, it, area.x + margin, imagesTop, half, maxH, alignRight = false)
                LogoSide.CENTER -> drawFitted(dst, it, area.x + area.w - margin - third, imagesTop, third, maxH, alignRight = true)
            }
        }
        if (hasStamp) {
            val digitH = if (hasImages) tenthsOf(area.h, 200) else tenthsOf(area.h, 350)
            val bottom = if (hasImages) area.y + tenthsOf(area.h, 940) else area.y + (area.h + digitH) / 2 - 1
            val right = area.x + (area.w + DateStampRenderer.width(stamp, digitH)) / 2 - 1
            DateStampRenderer.draw(dst, stamp, style, right, bottom, digitH)
        }
    }

    private fun percentOf(value: Int, percent: Int): Int = maxOf(1, ((value.toLong() * percent + 50) / 100).toInt())

    /** The logo over the picture in [region], when its placement is a top one. */
    private fun drawLogoOverPicture(dst: PhotoFrame, overlays: PhotoOverlays, region: Rect) {
        val place = overlays.logoPlacement
        if (place.position.top) overlays.logo?.let { drawLogoIn(dst, it, region, place, 0) }
    }

    /**
     * The logo near the top or bottom edge of [region], at the left, centre or right, sized from the region's short
     * side. [lift] raises a bottom logo by that many pixels.
     */
    private fun drawLogoIn(dst: PhotoFrame, logo: PhotoFrame, region: Rect, place: LogoPlacement, lift: Int) {
        val short = minOf(region.w, region.h)
        val inset = tenthsOf(short, 40)
        val boxH = minOf(percentOf(tenthsOf(short, 70), place.sizePercent), region.h - 2 * inset - lift)
        val boxW = minOf(region.w - 2 * inset, percentOf(region.w / 3 - inset, maxOf(100, place.sizePercent)))
        val x = when (place.position.side) {
            LogoSide.LEFT -> region.x + inset
            LogoSide.CENTER -> region.x + (region.w - boxW) / 2
            LogoSide.RIGHT -> region.x + region.w - inset - boxW
        }
        val y = if (place.position.top) region.y + inset else region.y + region.h - inset - boxH - lift
        drawFitted(
            dst, logo, x, y, boxW, boxH,
            alignRight = place.position.side == LogoSide.RIGHT, centered = place.position.side == LogoSide.CENTER, canEnlarge = false,
        )
    }

    /**
     * Scales [img] (keeping its shape, never cropping it) to fit the box and draws it at the left, right or centre of
     * the box. A logo is never enlarged; the caption is rasterised for its box and may be fitted either way.
     */
    private fun drawFitted(
        dst: PhotoFrame, img: PhotoFrame, boxX: Int, boxY: Int, boxW: Int, boxH: Int,
        alignRight: Boolean, centered: Boolean = false, canEnlarge: Boolean = true,
    ) {
        if (boxW <= 0 || boxH <= 0) return
        val fit = minOf(boxW.toDouble() / img.width, boxH.toDouble() / img.height)
        val scale = if (canEnlarge) fit else minOf(1.0, fit)
        val w = maxOf(1, Math.round(img.width * scale).toInt())
        val h = maxOf(1, Math.round(img.height * scale).toInt())
        val scaled = if (w == img.width && h == img.height) img else PhotoFrameOps.scaleWithAlpha(img, w, h)
        val x = when {
            centered -> boxX + (boxW - w) / 2
            alignRight -> boxX + boxW - w
            else -> boxX
        }
        PhotoFrameOps.blit(dst, scaled, x, boxY + (boxH - h) / 2)
    }
}
