package com.eventmanager.app.photobooth

/**
 * Gives a [PhotoFrame] the look of film. The same instance renders the live preview and the final photo:
 * [colorOnly] is the single colour path for both, only grain quality and halation depend on [RenderQuality].
 * The per-pixel work uses integer maths and tables built once in the constructor and allocates nothing.
 */
class LookRenderer(private val look: FilmLook) {

    private val mix: IntArray? = look.channelMix?.let { m ->
        require(m.size == 9) { "channelMix needs 9 values, got ${m.size}" }
        IntArray(9) { m[it].toFixed(MIX_SCALE) }
    }
    private val satQ = look.saturation.toFixed(256)
    private val applySaturation = !look.monochrome && satQ != 256

    private val lutR: IntArray
    private val lutG: IntArray
    private val lutB: IntArray

    private val applyTint = look.tintStrength > 0f
    private val shadowR = (look.shadowTint shr 16) and 0xFF
    private val shadowG = (look.shadowTint shr 8) and 0xFF
    private val shadowB = look.shadowTint and 0xFF
    private val highR = (look.highlightTint shr 16) and 0xFF
    private val highG = (look.highlightTint shr 8) and 0xFF
    private val highB = look.highlightTint and 0xFF
    private val shadowWeight = IntArray(256)
    private val highWeight = IntArray(256)

    private val grainWeight = IntArray(256)

    init {
        val base = look.curve.lut()
        val cr = look.curveR.lut()
        val cg = look.curveG.lut()
        val cb = look.curveB.lut()
        val fade = look.fade.coerceIn(0f, 0.25f)
        fun fold(channel: IntArray) = IntArray(256) { v ->
            val o = channel[base[v]]
            if (fade == 0f) o else (o * (1f - fade) + 255f * fade + 0.5f).toInt().coerceIn(0, 255)
        }
        lutR = fold(cr)
        lutG = fold(cg)
        lutB = fold(cb)

        val strength = look.tintStrength.coerceIn(0f, 1f)
        for (l in 0..255) {
            shadowWeight[l] = ((255 - l) / 255f * strength * 256f + 0.5f).toInt()
            highWeight[l] = (l / 255f * strength * 256f + 0.5f).toInt()
            // zero-mean noise n in -255..255, delta = n * grainWeight >> 16: peak swing is grain * GRAIN_PEAK levels at mid-tones
            val mid = 4f * (l / 255f) * (1f - l / 255f)
            grainWeight[l] = (look.grain.coerceAtLeast(0f) * GRAIN_PEAK * mid / 255f * 65536f + 0.5f).toInt()
        }
    }

    /** The colour stage for one pixel: channel mix, saturation or monochrome, curves and fade, tint. Alpha is forced to 0xFF. */
    fun colorOnly(argb: Int): Int {
        var r = (argb shr 16) and 0xFF
        var g = (argb shr 8) and 0xFF
        var b = argb and 0xFF
        val m = mix
        if (m != null) {
            val nr = (m[0] * r + m[1] * g + m[2] * b + MIX_HALF) shr MIX_SHIFT
            val ng = (m[3] * r + m[4] * g + m[5] * b + MIX_HALF) shr MIX_SHIFT
            val nb = (m[6] * r + m[7] * g + m[8] * b + MIX_HALF) shr MIX_SHIFT
            r = clamp(nr); g = clamp(ng); b = clamp(nb)
        }
        if (look.monochrome) {
            val l = luma(r, g, b)
            r = l; g = l; b = l
        } else if (applySaturation) {
            val l = luma(r, g, b)
            r = clamp(l + (((r - l) * satQ + 128) shr 8))
            g = clamp(l + (((g - l) * satQ + 128) shr 8))
            b = clamp(l + (((b - l) * satQ + 128) shr 8))
        }
        r = lutR[r]; g = lutG[g]; b = lutB[b]
        if (applyTint) {
            val l = luma(r, g, b)
            val ws = shadowWeight[l]
            val wh = highWeight[l]
            r = clamp(r + (((shadowR - r) * ws + (highR - r) * wh + 128) shr 8))
            g = clamp(g + (((shadowG - g) * ws + (highG - g) * wh + 128) shr 8))
            b = clamp(b + (((shadowB - b) * ws + (highB - b) * wh + 128) shr 8))
        }
        return OPAQUE or (r shl 16) or (g shl 8) or b
    }

    /** Colour stage, then vignette, grain and (FINAL only) halation. [seed] makes the grain pattern reproducible. */
    fun render(src: PhotoFrame, quality: RenderQuality, seed: Int = 0): PhotoFrame {
        val w = src.width
        val h = src.height
        val sa = src.argb
        val out = IntArray(w * h)
        val strongHash = quality == RenderQuality.FINAL
        val useVignette = look.vignette > 0f
        val useGrain = look.grain > 0f
        val vignette = look.vignette
        // The same film at any size: a strip cell, the preview and a single show grain of the same relative size.
        val cell = grainCell(look.grainSize, maxOf(w, h))

        val colD = FloatArray(if (useVignette) w else 0)
        var invNorm = 0f
        if (useVignette) {
            val hw = w / 2f
            val hh = h / 2f
            invNorm = 1f / (hw * hw + hh * hh)
            for (x in 0 until w) {
                val dx = x + 0.5f - hw
                colD[x] = dx * dx * invNorm
            }
        }
        val colCell = IntArray(if (useGrain) w else 0)
        if (useGrain) for (x in 0 until w) colCell[x] = x / cell

        forRowBands(w, h) { from, until -> for (y in from until until) {
            val row = y * w
            var rowD = 0f
            if (useVignette) {
                val dy = y + 0.5f - h / 2f
                rowD = dy * dy * invNorm
            }
            val cellY = y / cell
            for (x in 0 until w) {
                val p = colorOnly(sa[row + x])
                if (!useVignette && !useGrain) {
                    out[row + x] = p
                    continue
                }
                var r = (p shr 16) and 0xFF
                var g = (p shr 8) and 0xFF
                var b = p and 0xFF
                if (useVignette) {
                    val f = 1f - vignette * (colD[x] + rowD)
                    val fi = if (f <= 0f) 0 else (f * 256f + 0.5f).toInt()
                    if (fi < 256) {
                        r = (r * fi + 128) shr 8
                        g = (g * fi + 128) shr 8
                        b = (b * fi + 128) shr 8
                    }
                }
                if (useGrain) {
                    val n = hash(colCell[x], cellY, seed, strongHash) * 2 - 255
                    val d = (n * grainWeight[luma(r, g, b)] + 32768) shr 16
                    r = clamp(r + d); g = clamp(g + d); b = clamp(b + d)
                }
                out[row + x] = OPAQUE or (r shl 16) or (g shl 8) or b
            }
        } }
        if (quality == RenderQuality.FINAL && look.halation > 0f) applyHalation(out, w, h)
        return PhotoFrame(w, h, out)
    }

    // Red-orange glow around pixels brighter than 0.85 luma: highlights are measured on a coarse grid, blurred, and added back.
    private fun applyHalation(px: IntArray, w: Int, h: Int) {
        val block = maxOf(2, maxOf(w, h) / 150)
        val gw = (w + block - 1) / block
        val gh = (h + block - 1) / block
        var grid = FloatArray(gw * gh)
        var any = false
        for (gy in 0 until gh) {
            val y0 = gy * block
            val y1 = minOf(h, y0 + block)
            for (gx in 0 until gw) {
                val x0 = gx * block
                val x1 = minOf(w, x0 + block)
                var sum = 0
                for (y in y0 until y1) {
                    val row = y * w
                    for (x in x0 until x1) {
                        val p = px[row + x]
                        val over = luma((p shr 16) and 0xFF, (p shr 8) and 0xFF, p and 0xFF) - HALATION_THRESHOLD
                        if (over > 0) sum += over
                    }
                }
                if (sum > 0) {
                    any = true
                    grid[gy * gw + gx] = sum.toFloat() / ((x1 - x0) * (y1 - y0) * (255 - HALATION_THRESHOLD))
                }
            }
        }
        if (!any) return
        val radius = maxOf(1, maxOf(gw, gh) / 80)
        var tmp = FloatArray(gw * gh)
        repeat(2) {
            boxBlurRows(grid, tmp, gw, gh, radius)
            boxBlurColumns(tmp, grid, gw, gh, radius)
        }
        val amp = look.halation.coerceIn(0f, 1f) * HALATION_PEAK
        val colLo = IntArray(w)
        val colHi = IntArray(w)
        val colFrac = FloatArray(w)
        for (x in 0 until w) {
            val pos = ((x + 0.5f) / block - 0.5f).coerceIn(0f, (gw - 1).toFloat())
            val lo = pos.toInt()
            colLo[x] = lo
            colHi[x] = minOf(lo + 1, gw - 1)
            colFrac[x] = pos - lo
        }
        for (y in 0 until h) {
            val pos = ((y + 0.5f) / block - 0.5f).coerceIn(0f, (gh - 1).toFloat())
            val lo = pos.toInt()
            val fy = pos - lo
            val rowLo = lo * gw
            val rowHi = minOf(lo + 1, gh - 1) * gw
            val row = y * w
            for (x in 0 until w) {
                val fx = colFrac[x]
                val top = grid[rowLo + colLo[x]] * (1f - fx) + grid[rowLo + colHi[x]] * fx
                val bottom = grid[rowHi + colLo[x]] * (1f - fx) + grid[rowHi + colHi[x]] * fx
                val glow = (top * (1f - fy) + bottom * fy) * amp
                if (glow < 0.5f) continue
                val p = px[row + x]
                val r = clamp(((p shr 16) and 0xFF) + (glow + 0.5f).toInt())
                val g = clamp(((p shr 8) and 0xFF) + (glow * 0.35f + 0.5f).toInt())
                val b = clamp((p and 0xFF) + (glow * 0.08f + 0.5f).toInt())
                px[row + x] = OPAQUE or (r shl 16) or (g shl 8) or b
            }
        }
    }

    private fun boxBlurRows(src: FloatArray, dst: FloatArray, w: Int, h: Int, radius: Int) {
        val inv = 1f / (2 * radius + 1)
        for (y in 0 until h) {
            val row = y * w
            var sum = 0f
            for (i in -radius..radius) sum += src[row + i.coerceIn(0, w - 1)]
            for (x in 0 until w) {
                dst[row + x] = sum * inv
                sum += src[row + minOf(x + radius + 1, w - 1)] - src[row + maxOf(x - radius, 0)]
            }
        }
    }

    private fun boxBlurColumns(src: FloatArray, dst: FloatArray, w: Int, h: Int, radius: Int) {
        val inv = 1f / (2 * radius + 1)
        for (x in 0 until w) {
            var sum = 0f
            for (i in -radius..radius) sum += src[i.coerceIn(0, h - 1) * w + x]
            for (y in 0 until h) {
                dst[y * w + x] = sum * inv
                sum += src[minOf(y + radius + 1, h - 1) * w + x] - src[maxOf(y - radius, 0) * w + x]
            }
        }
    }

    companion object {
        /** Long edge at which a look's grain size is used as is. */
        const val GRAIN_REFERENCE_EDGE = 2400

        /** Grain cell in pixels for a frame of [longEdge]: [grainSize] scaled to the edge, rounded, at least 1. */
        fun grainCell(grainSize: Int, longEdge: Int): Int =
            maxOf(1, ((grainSize.toLong() * longEdge + GRAIN_REFERENCE_EDGE / 2) / GRAIN_REFERENCE_EDGE).toInt())

        private const val OPAQUE = -0x1000000 // 0xFF000000
        private const val MIX_SHIFT = 10
        private const val MIX_SCALE = 1 shl MIX_SHIFT
        private const val MIX_HALF = MIX_SCALE / 2
        private const val GRAIN_PEAK = 64f
        private const val HALATION_THRESHOLD = 217 // 0.85 * 255
        private const val HALATION_PEAK = 320f

        private fun clamp(v: Int): Int = if (v < 0) 0 else if (v > 255) 255 else v

        // Rec. 601 luma, weights 0.299 / 0.587 / 0.114 in 1/1024ths
        private fun luma(r: Int, g: Int, b: Int): Int = (306 * r + 601 * g + 117 * b + 512) shr 10

        // 0..255. The cheap variant (one multiply round) is enough for the live preview.
        private fun hash(cx: Int, cy: Int, seed: Int, strong: Boolean): Int {
            var h = cx * 0x27d4eb2d + cy * 0x165667b1 + seed * -0x61c88647
            h = h xor (h ushr 15)
            h *= -0x7a143595
            if (strong) {
                h = h xor (h ushr 13)
                h *= -0x3d4d51cb
            }
            h = h xor (h ushr 16)
            return h and 0xFF
        }
    }
}
