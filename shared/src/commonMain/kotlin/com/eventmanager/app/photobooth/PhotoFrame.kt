package com.eventmanager.app.photobooth

/**
 * An upright, unmirrored picture: pixels are 0xAARRGGBB, row-major.
 * The array is owned by the frame and is mutated in place by [PhotoFrameOps.blit] and [PhotoFrameOps.fillRect].
 */
class PhotoFrame(val width: Int, val height: Int, val argb: IntArray) {
    init {
        require(argb.size == width * height) { "argb size ${argb.size} does not match ${width}x$height" }
    }
}

/**
 * Runs [body] over the rows 0 until [height], in one call for a small picture and in a few bands on several cores for
 * a large one. [body] gets a first row and an end row; bands never overlap, so a body that only writes its own rows
 * gives the same pixels either way.
 */
internal inline fun forRowBands(width: Int, height: Int, crossinline body: (from: Int, until: Int) -> Unit) {
    val bands = minOf(ROW_BANDS_MAX, Runtime.getRuntime().availableProcessors(), height)
    if (bands < 2 || width.toLong() * height < ROW_BANDS_MIN_PIXELS) {
        body(0, height)
        return
    }
    java.util.stream.IntStream.range(0, bands).parallel().forEach { band ->
        body((height.toLong() * band / bands).toInt(), (height.toLong() * (band + 1) / bands).toInt())
    }
}

internal const val ROW_BANDS_MAX = 4
internal const val ROW_BANDS_MIN_PIXELS = 60_000L

/** Pixel operations on [PhotoFrame]. None of them allocates per pixel, they are meant for 2400 px photos. */
object PhotoFrameOps {

    fun filled(width: Int, height: Int, color: Int): PhotoFrame {
        val pixels = IntArray(width * height)
        if (color != 0) pixels.fill(color)
        return PhotoFrame(width, height, pixels)
    }

    /** Largest centred area of [src] with the aspect ratio aspectW:aspectH. Always a new frame. */
    fun centerCrop(src: PhotoFrame, aspectW: Int, aspectH: Int): PhotoFrame {
        require(aspectW > 0 && aspectH > 0) { "aspect must be positive" }
        val srcW = src.width
        val srcH = src.height
        val cropW: Int
        val cropH: Int
        if (srcW.toLong() * aspectH > srcH.toLong() * aspectW) {
            cropH = srcH
            cropW = roundedRatio(srcH, aspectW, aspectH).coerceIn(1, srcW)
        } else {
            cropW = srcW
            cropH = roundedRatio(srcW, aspectH, aspectW).coerceIn(1, srcH)
        }
        val left = (srcW - cropW) / 2
        val top = (srcH - cropH) / 2
        val out = IntArray(cropW * cropH)
        for (y in 0 until cropH) {
            System.arraycopy(src.argb, (top + y) * srcW + left, out, y * cropW, cropW)
        }
        return PhotoFrame(cropW, cropH, out)
    }

    /**
     * Resizes to exactly [width] x [height]. Bilinear when the shrink is below 2x on both axes (or when enlarging),
     * area averaging otherwise. Always a new frame.
     */
    fun scale(src: PhotoFrame, width: Int, height: Int): PhotoFrame {
        require(width > 0 && height > 0) { "target size must be positive" }
        val out = IntArray(width * height)
        val shrinkX = src.width.toDouble() / width
        val shrinkY = src.height.toDouble() / height
        if (shrinkX >= 2.0 || shrinkY >= 2.0) {
            scaleByAreaAverage(src, out, width, height)
        } else {
            scaleBilinear(src, out, width, height)
        }
        return PhotoFrame(width, height, out)
    }

    /**
     * Like [scale], for a picture with transparency: the colours are weighted by their opacity, so a clear pixel
     * (whatever colour it carries) never darkens or tints the edge of the shape next to it. Always a new frame.
     */
    fun scaleWithAlpha(src: PhotoFrame, width: Int, height: Int): PhotoFrame {
        if (src.argb.all { it ushr 24 == 255 }) return scale(src, width, height)
        val premultiplied = IntArray(src.argb.size) { i ->
            val p = src.argb[i]
            val a = p ushr 24
            if (a == 255) p else {
                val r = (((p ushr 16) and 0xFF) * a + 127) / 255
                val g = (((p ushr 8) and 0xFF) * a + 127) / 255
                val b = ((p and 0xFF) * a + 127) / 255
                (a shl 24) or (r shl 16) or (g shl 8) or b
            }
        }
        val scaled = scale(PhotoFrame(src.width, src.height, premultiplied), width, height)
        for (i in scaled.argb.indices) {
            val p = scaled.argb[i]
            val a = p ushr 24
            if (a == 0) { scaled.argb[i] = 0; continue }
            if (a == 255) continue
            val r = minOf(255, (((p ushr 16) and 0xFF) * 255 + a / 2) / a)
            val g = minOf(255, (((p ushr 8) and 0xFF) * 255 + a / 2) / a)
            val b = minOf(255, ((p and 0xFF) * 255 + a / 2) / a)
            scaled.argb[i] = (a shl 24) or (r shl 16) or (g shl 8) or b
        }
        return scaled
    }

    /** Fits the longest edge to [maxEdge], keeping the aspect ratio. Returns [src] itself when it already fits. */
    fun scaleToMaxEdge(src: PhotoFrame, maxEdge: Int): PhotoFrame {
        require(maxEdge > 0) { "maxEdge must be positive" }
        val longEdge = maxOf(src.width, src.height)
        if (longEdge <= maxEdge) return src
        val newW = roundedRatio(src.width, maxEdge, longEdge).coerceAtLeast(1)
        val newH = roundedRatio(src.height, maxEdge, longEdge).coerceAtLeast(1)
        return scale(src, newW, newH)
    }

    /** Horizontal flip, as a new frame. */
    fun mirror(src: PhotoFrame): PhotoFrame {
        val w = src.width
        val out = IntArray(src.argb.size)
        for (y in 0 until src.height) {
            val row = y * w
            for (x in 0 until w) out[row + x] = src.argb[row + w - 1 - x]
        }
        return PhotoFrame(w, src.height, out)
    }

    /** Draws [src] over [dst] with its top left corner at (x, y), alpha blended and clipped to [dst]. */
    fun blit(dst: PhotoFrame, src: PhotoFrame, x: Int, y: Int) {
        val x0 = maxOf(x, 0)
        val y0 = maxOf(y, 0)
        val x1 = minOf(x + src.width, dst.width)
        val y1 = minOf(y + src.height, dst.height)
        if (x0 >= x1 || y0 >= y1) return
        for (dy in y0 until y1) {
            var s = (dy - y) * src.width + (x0 - x)
            var d = dy * dst.width + x0
            for (dx in x0 until x1) {
                val sp = src.argb[s]
                val sa = sp ushr 24
                if (sa == 255) {
                    dst.argb[d] = sp
                } else if (sa != 0) {
                    dst.argb[d] = blendOver(sp, sa, dst.argb[d])
                }
                s++
                d++
            }
        }
    }

    /** Overwrites a rectangle of [dst] with [color] (no blending), clipped to [dst]. */
    fun fillRect(dst: PhotoFrame, x: Int, y: Int, w: Int, h: Int, color: Int) {
        val x0 = maxOf(x, 0)
        val y0 = maxOf(y, 0)
        val x1 = minOf(x.toLong() + w, dst.width.toLong()).toInt()
        val y1 = minOf(y.toLong() + h, dst.height.toLong()).toInt()
        if (x0 >= x1 || y0 >= y1) return
        for (dy in y0 until y1) {
            val row = dy * dst.width
            dst.argb.fill(color, row + x0, row + x1)
        }
    }

    // value * numerator / denominator, rounded to the nearest integer
    private fun roundedRatio(value: Int, numerator: Int, denominator: Int): Int =
        ((value.toLong() * numerator + denominator / 2) / denominator).toInt()

    // Source over destination, straight (non premultiplied) alpha, sa in 1..254.
    private fun blendOver(sp: Int, sa: Int, dp: Int): Int {
        val da = dp ushr 24
        val dstWeight = da * (255 - sa)               // 0..65025
        val outA255 = sa * 255 + dstWeight            // alpha scaled by 255
        if (outA255 == 0) return 0
        val outA = (outA255 + 127) / 255
        var out = outA shl 24
        var shift = 16
        while (shift >= 0) {
            val sc = (sp ushr shift) and 0xFF
            val dc = (dp ushr shift) and 0xFF
            val c = (sc * sa * 255 + dc * dstWeight + outA255 / 2) / outA255
            out = out or (c.coerceAtMost(255) shl shift)
            shift -= 8
        }
        return out
    }

    private fun scaleBilinear(src: PhotoFrame, out: IntArray, width: Int, height: Int) {
        val sw = src.width
        val sh = src.height
        val xLo = IntArray(width)
        val xHi = IntArray(width)
        val xFrac = IntArray(width)   // 0..256
        for (dx in 0 until width) {
            val pos = ((dx + 0.5) * sw / width - 0.5).coerceIn(0.0, (sw - 1).toDouble())
            val lo = pos.toInt()
            xLo[dx] = lo
            xHi[dx] = minOf(lo + 1, sw - 1)
            xFrac[dx] = ((pos - lo) * 256 + 0.5).toInt()
        }
        forRowBands(width, height) { from, until -> for (dy in from until until) {
            val pos = ((dy + 0.5) * sh / height - 0.5).coerceIn(0.0, (sh - 1).toDouble())
            val lo = pos.toInt()
            val hi = minOf(lo + 1, sh - 1)
            val fy = ((pos - lo) * 256 + 0.5).toInt()
            val rowLo = lo * sw
            val rowHi = hi * sw
            val outRow = dy * width
            for (dx in 0 until width) {
                out[outRow + dx] = interpolate(
                    src.argb[rowLo + xLo[dx]], src.argb[rowLo + xHi[dx]],
                    src.argb[rowHi + xLo[dx]], src.argb[rowHi + xHi[dx]],
                    xFrac[dx], fy,
                )
            }
        } }
    }

    private fun interpolate(p00: Int, p10: Int, p01: Int, p11: Int, fx: Int, fy: Int): Int {
        var out = 0
        var shift = 0
        while (shift < 32) {
            val top = ((p00 ushr shift) and 0xFF) * (256 - fx) + ((p10 ushr shift) and 0xFF) * fx
            val bottom = ((p01 ushr shift) and 0xFF) * (256 - fx) + ((p11 ushr shift) and 0xFF) * fx
            val c = (top * (256 - fy) + bottom * fy + 32768) ushr 16
            out = out or (c shl shift)
            shift += 8
        }
        return out
    }

    // Each destination pixel is the plain average of the source pixels it covers (whole pixels, at least one).
    private fun scaleByAreaAverage(src: PhotoFrame, out: IntArray, width: Int, height: Int) {
        val sw = src.width
        val sh = src.height
        val colStart = IntArray(width)
        val colEnd = IntArray(width)
        for (dx in 0 until width) {
            val start = (dx.toLong() * sw / width).toInt()
            colStart[dx] = start
            colEnd[dx] = maxOf(start + 1, minOf(sw, (((dx + 1).toLong() * sw + width - 1) / width).toInt()))
        }
        for (dy in 0 until height) {
            val rowStart = (dy.toLong() * sh / height).toInt()
            val rowEnd = maxOf(rowStart + 1, minOf(sh, (((dy + 1).toLong() * sh + height - 1) / height).toInt()))
            val outRow = dy * width
            for (dx in 0 until width) {
                var a = 0L
                var r = 0L
                var g = 0L
                var b = 0L
                for (sy in rowStart until rowEnd) {
                    val row = sy * sw
                    for (sx in colStart[dx] until colEnd[dx]) {
                        val p = src.argb[row + sx]
                        a += p ushr 24
                        r += (p ushr 16) and 0xFF
                        g += (p ushr 8) and 0xFF
                        b += p and 0xFF
                    }
                }
                val n = ((rowEnd - rowStart) * (colEnd[dx] - colStart[dx])).toLong()
                val half = n / 2
                out[outRow + dx] = ((((a + half) / n).toInt()) shl 24) or
                    ((((r + half) / n).toInt()) shl 16) or
                    ((((g + half) / n).toInt()) shl 8) or
                    (((b + half) / n).toInt())
            }
        }
    }
}
