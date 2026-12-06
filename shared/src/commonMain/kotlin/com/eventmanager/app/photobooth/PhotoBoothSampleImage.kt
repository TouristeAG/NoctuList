package com.eventmanager.app.photobooth

import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * A picture drawn in code, used wherever the admin needs to see a look without a camera: a soft warm-to-cool
 * background, a small group of people with different skin tones, a few bright lights on a dark corner and a discreet
 * grey ramp along the bottom edge. Nothing is random, so the same size always gives the same pixels.
 */
object PhotoBoothSampleImage {

    private class Person(
        val x: Float, val headY: Float, val scale: Float,
        val skin: Int, val hair: Int, val top: Int,
    )

    // Positions are fractions of the width and of the height. The middle of the picture holds the group, so a
    // square or an instant mini crop still shows everybody.
    private val people = listOf(
        Person(0.435f, 0.40f, 0.86f, 0xB57A55, 0x1C1410, 0xD9A441),
        Person(0.715f, 0.42f, 0.88f, 0xF0C7A4, 0x6B4A2B, 0x3E5C9A),
        Person(0.290f, 0.47f, 1.00f, 0xE3AE86, 0x2A1B12, 0x2F8F83),
        Person(0.570f, 0.50f, 1.05f, 0x5C3A28, 0x0E0B09, 0xC4553F),
    )

    private val lights = listOf(
        Triple(0.915f, 0.075f, 0xFFF2C8), Triple(0.855f, 0.150f, 0xFFB38A), Triple(0.955f, 0.185f, 0xBFE0FF),
        Triple(0.800f, 0.060f, 0xFFE9A8), Triple(0.900f, 0.275f, 0xFFC6E0),
    )

    fun frame(width: Int = 960, height: Int = 720): PhotoFrame {
        require(width > 0 && height > 0) { "the size must be positive" }
        val px = IntArray(width * height)
        background(px, width, height)
        lights.forEachIndexed { i, (fx, fy, color) -> glow(px, width, height, fx * width, fy * height, if (i % 2 == 0) 0.016f else 0.011f, color) }
        for (p in people) person(px, width, height, p)
        ramp(px, width, height)
        return PhotoFrame(width, height, px)
    }

    private fun background(px: IntArray, w: Int, h: Int) {
        val warm = intArrayOf(0xF3, 0xC9, 0x9E)
        val cool = intArrayOf(0x86, 0xA6, 0xC8)
        val reach = 0.62f * w
        for (y in 0 until h) {
            val fy = y.toFloat() / h
            for (x in 0 until w) {
                val t = (0.65f * x / w + 0.35f * fy).coerceIn(0f, 1f)
                // Darker towards the bottom and strongly darker in the top right corner, where the lights are.
                val dx = (w - x).toFloat()
                val dy = y.toFloat()
                val corner = (1f - sqrt(dx * dx + dy * dy) / reach).coerceIn(0f, 1f)
                val k = (1f - 0.18f * fy) * (1f - 0.80f * corner * corner * (3f - 2f * corner))
                val r = (warm[0] + (cool[0] - warm[0]) * t) * k
                val g = (warm[1] + (cool[1] - warm[1]) * t) * k
                val b = (warm[2] + (cool[2] - warm[2]) * t) * k
                px[y * w + x] = pack(r, g, b)
            }
        }
    }

    private fun glow(px: IntArray, w: Int, h: Int, cx: Float, cy: Float, coreFraction: Float, color: Int) {
        val core = coreFraction * h
        val reach = core * 4.5f
        val x0 = max(0, (cx - reach).toInt())
        val x1 = min(w - 1, (cx + reach).toInt())
        val y0 = max(0, (cy - reach).toInt())
        val y1 = min(h - 1, (cy + reach).toInt())
        val cr = (color shr 16) and 0xFF
        val cg = (color shr 8) and 0xFF
        val cb = color and 0xFF
        for (y in y0..y1) for (x in x0..x1) {
            val dx = x - cx
            val dy = y - cy
            val d = sqrt(dx * dx + dy * dy)
            val halo = (1f - d / reach).coerceIn(0f, 1f)
            val a = max(0.45f * halo * halo, ((core + 1f - d)).coerceIn(0f, 1f))
            if (a <= 0f) continue
            mix(px, y * w + x, cr.toFloat(), cg.toFloat(), cb.toFloat(), a)
        }
    }

    private fun person(px: IntArray, w: Int, h: Int, p: Person) {
        val u = h * p.scale
        val cx = p.x * w
        val headY = p.headY * h
        // Shoulders first (they reach the bottom edge), then the neck, the hair and the face.
        ellipse(px, w, h, cx, headY + 0.30f * u, 0.15f * u, 0.20f * u, p.top, 0.30f)
        ellipse(px, w, h, cx, headY + 0.115f * u, 0.032f * u, 0.058f * u, shade(p.skin, 0.80f), 0.20f)
        ellipse(px, w, h, cx, headY - 0.008f * u, 0.071f * u, 0.088f * u, p.hair, 0.35f)
        ellipse(px, w, h, cx, headY + 0.008f * u, 0.063f * u, 0.079f * u, p.skin, 0.38f)
        // Two soft cheeks and a quiet mouth keep the face from looking like an egg.
        ellipse(px, w, h, cx - 0.030f * u, headY + 0.028f * u, 0.014f * u, 0.011f * u, shade(p.skin, 1.06f), 0f, 0.55f)
        ellipse(px, w, h, cx + 0.030f * u, headY + 0.028f * u, 0.014f * u, 0.011f * u, shade(p.skin, 1.06f), 0f, 0.55f)
        ellipse(px, w, h, cx, headY + 0.048f * u, 0.016f * u, 0.0055f * u, shade(p.skin, 0.62f), 0f, 0.8f)
    }

    /**
     * An ellipse with a soft one pixel edge. [relief] is how much a light from the upper left models it into a ball
     * (0 gives a flat colour); [opacity] lets a patch sit lightly on what is below it.
     */
    private fun ellipse(
        px: IntArray, w: Int, h: Int, cx: Float, cy: Float, rx: Float, ry: Float,
        color: Int, relief: Float, opacity: Float = 1f,
    ) {
        val x0 = max(0, (cx - rx - 1f).toInt())
        val x1 = min(w - 1, (cx + rx + 1f).toInt())
        val y0 = max(0, (cy - ry - 1f).toInt())
        val y1 = min(h - 1, (cy + ry + 1f).toInt())
        val r = ((color shr 16) and 0xFF).toFloat()
        val g = ((color shr 8) and 0xFF).toFloat()
        val b = (color and 0xFF).toFloat()
        val edge = min(rx, ry)
        for (y in y0..y1) for (x in x0..x1) {
            val nx = (x + 0.5f - cx) / rx
            val ny = (y + 0.5f - cy) / ry
            val d2 = nx * nx + ny * ny
            if (d2 >= 1.2f) continue
            val d = sqrt(d2)
            val cover = ((1f - d) * edge).coerceIn(0f, 1f) * opacity
            if (cover <= 0f) continue
            val nz = sqrt(max(0f, 1f - d2))
            val light = -0.45f * nx - 0.55f * ny + 0.70f * nz
            val k = 1f + relief * (light - 0.55f)
            mix(px, y * w + x, r * k, g * k, b * k, cover)
        }
    }

    private fun ramp(px: IntArray, w: Int, h: Int) {
        val steps = 11
        val x0 = (0.20f * w).toInt()
        val x1 = (0.80f * w).toInt()
        val y0 = (0.955f * h).toInt()
        val y1 = (0.985f * h).toInt()
        for (i in 0 until steps) {
            val level = 255f * i / (steps - 1)
            val sx0 = x0 + (x1 - x0) * i / steps
            val sx1 = x0 + (x1 - x0) * (i + 1) / steps
            for (y in y0 until y1) for (x in sx0 until sx1) mix(px, y * w + x, level, level, level, 0.85f)
        }
    }

    private fun shade(color: Int, k: Float): Int =
        pack(((color shr 16) and 0xFF) * k, ((color shr 8) and 0xFF) * k, (color and 0xFF) * k)

    private fun mix(px: IntArray, index: Int, r: Float, g: Float, b: Float, a: Float) {
        val d = px[index]
        val nr = ((d shr 16) and 0xFF) + (r - ((d shr 16) and 0xFF)) * a
        val ng = ((d shr 8) and 0xFF) + (g - ((d shr 8) and 0xFF)) * a
        val nb = (d and 0xFF) + (b - (d and 0xFF)) * a
        px[index] = pack(nr, ng, nb)
    }

    private fun pack(r: Float, g: Float, b: Float): Int =
        (0xFF shl 24) or (r.toInt().coerceIn(0, 255) shl 16) or (g.toInt().coerceIn(0, 255) shl 8) or b.toInt().coerceIn(0, 255)
}
