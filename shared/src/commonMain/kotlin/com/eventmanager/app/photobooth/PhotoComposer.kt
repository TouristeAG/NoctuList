package com.eventmanager.app.photobooth

import java.time.ZoneId

enum class PhotoBoothMode(val shots: Int) { SINGLE(1), STRIP(4), GRID(4), POLAROID(1) }

/** Pre-rendered pictures printed on the final image. */
class PhotoOverlays(val logo: PhotoFrame? = null, val caption: PhotoFrame? = null)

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

    fun prepareShot(raw: PhotoFrame, mode: PhotoBoothMode, look: ResolvedLook, renderer: LookRenderer, seed: Int): PhotoFrame {
        val (aw, ah) = shotAspect(mode, look)
        val cropped = PhotoFrameOps.centerCrop(raw, aw, ah)
        val capped = PhotoFrameOps.scaleToMaxEdge(cropped, MAX_EDGE)
        return renderer.render(capped, RenderQuality.FINAL, seed)
    }

    fun compose(
        mode: PhotoBoothMode,
        shots: List<PhotoFrame>,
        look: ResolvedLook,
        overlays: PhotoOverlays,
        takenAtMillis: Long,
        zone: ZoneId,
    ): PhotoFrame {
        require(shots.size == mode.shots) { "$mode needs ${mode.shots} shots, got ${shots.size}" }
        val stamp = DateStampRenderer.text(takenAtMillis, zone, look.dateStamp)
        return when (mode) {
            PhotoBoothMode.SINGLE -> single(shots[0], look, overlays, stamp)
            PhotoBoothMode.STRIP -> {
                val out = PhotoFrameOps.filled(STRIP_WIDTH, STRIP_HEIGHT, background(look))
                shots.forEachIndexed { i, s -> placeFilled(out, s, 50, 50 + i * 790, 1000, 750) }
                drawFooter(out, Rect(50, 3170, 1000, 250), overlays, stamp, look.dateStamp)
                out
            }
            PhotoBoothMode.GRID -> {
                val out = PhotoFrameOps.filled(GRID_WIDTH, GRID_HEIGHT, background(look))
                shots.forEachIndexed { i, s -> placeFilled(out, s, if (i % 2 == 0) 60 else 1230, if (i < 2) 60 else 952, 1110, 832) }
                drawFooter(out, Rect(60, 1784, 2280, 260), overlays, stamp, look.dateStamp)
                out
            }
            PhotoBoothMode.POLAROID -> {
                val out = PhotoFrameOps.filled(POLAROID_WIDTH, POLAROID_HEIGHT, WHITE)
                placeFilled(out, shots[0], 120, 120, 1760, 1760)
                drawFooter(out, Rect(120, 1880, 1760, POLAROID_HEIGHT - 1880), overlays, stamp, look.dateStamp)
                out
            }
        }
    }

    private class Rect(val x: Int, val y: Int, val w: Int, val h: Int)

    private fun background(look: ResolvedLook) = if (look.darkStrip) BLACK else WHITE

    // Percent of [value], rounded to the nearest pixel. [tenths] is in tenths of a percent.
    private fun tenthsOf(value: Int, tenths: Int): Int = ((value.toLong() * tenths + 500) / 1000).toInt()

    /** Crops [shot] to the cell's shape when needed, scales it to exactly fill the cell and draws it. */
    private fun placeFilled(dst: PhotoFrame, shot: PhotoFrame, x: Int, y: Int, w: Int, h: Int) {
        val fitted = if (shot.width == w && shot.height == h) shot else {
            PhotoFrameOps.scale(PhotoFrameOps.centerCrop(shot, w, h), w, h)
        }
        PhotoFrameOps.blit(dst, fitted, x, y)
    }

    private fun single(shot: PhotoFrame, look: ResolvedLook, overlays: PhotoOverlays, stamp: String): PhotoFrame {
        val w = shot.width
        val h = shot.height
        val short = minOf(w, h)
        val photo = PhotoFrame(w, h, shot.argb.copyOf())
        when (look.frame) {
            PrintFrame.NONE, PrintFrame.THIN_WHITE -> {
                val inset = tenthsOf(short, 40)
                val logoH = tenthsOf(short, 70)
                val bottom = h - inset - 1
                overlays.logo?.let { drawFitted(photo, it, inset, bottom - logoH + 1, w / 2 - inset, logoH, alignRight = false) }
                overlays.caption?.let {
                    drawFitted(photo, it, w / 4, bottom - logoH + 1, w / 2, logoH, alignRight = false, centered = true)
                }
                DateStampRenderer.draw(photo, stamp, look.dateStamp, w - inset - 1, bottom, tenthsOf(short, 35))
                if (look.frame == PrintFrame.NONE) return photo
                val border = tenthsOf(short, 30)
                val out = PhotoFrameOps.filled(w + 2 * border, h + 2 * border, WHITE)
                PhotoFrameOps.blit(out, photo, border, border)
                return out
            }
            PrintFrame.INSTANT_SQUARE, PrintFrame.INSTANT_MINI -> {
                val square = look.frame == PrintFrame.INSTANT_SQUARE
                val side = tenthsOf(w, if (square) 60 else 70)
                val top = side
                val bottomMargin = tenthsOf(w, if (square) 220 else 200)
                val out = PhotoFrameOps.filled(w + 2 * side, h + top + bottomMargin, WHITE)
                PhotoFrameOps.blit(out, photo, side, top)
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
        val hasImages = overlays.logo != null || overlays.caption != null
        val hasStamp = stamp.isNotEmpty()
        val maxH = tenthsOf(area.h, 600)
        val imagesTop = when {
            !hasStamp -> area.y + (area.h - maxH) / 2
            else -> area.y + tenthsOf(area.h, 60)
        }
        val half = area.w / 2 - tenthsOf(area.w, 20)
        val margin = tenthsOf(area.w, 20)
        overlays.logo?.let { drawFitted(dst, it, area.x + margin, imagesTop, half, maxH, alignRight = false) }
        overlays.caption?.let { drawFitted(dst, it, area.x + area.w - margin - half, imagesTop, half, maxH, alignRight = true) }
        if (hasStamp) {
            val digitH = if (hasImages) tenthsOf(area.h, 200) else tenthsOf(area.h, 350)
            val bottom = if (hasImages) area.y + tenthsOf(area.h, 940) else area.y + (area.h + digitH) / 2 - 1
            val right = area.x + (area.w + DateStampRenderer.width(stamp, digitH)) / 2 - 1
            DateStampRenderer.draw(dst, stamp, style, right, bottom, digitH)
        }
    }

    /** Scales [img] (keeping its shape) to fit the box and draws it at the left, right or centre of the box. */
    private fun drawFitted(
        dst: PhotoFrame, img: PhotoFrame, boxX: Int, boxY: Int, boxW: Int, boxH: Int,
        alignRight: Boolean, centered: Boolean = false,
    ) {
        if (boxW <= 0 || boxH <= 0) return
        val scale = minOf(boxW.toDouble() / img.width, boxH.toDouble() / img.height)
        val w = maxOf(1, Math.round(img.width * scale).toInt())
        val h = maxOf(1, Math.round(img.height * scale).toInt())
        val scaled = if (w == img.width && h == img.height) img else PhotoFrameOps.scale(img, w, h)
        val x = when {
            centered -> boxX + (boxW - w) / 2
            alignRight -> boxX + boxW - w
            else -> boxX
        }
        PhotoFrameOps.blit(dst, scaled, x, boxY + (boxH - h) / 2)
    }
}
