package com.eventmanager.app.photobooth

import kotlin.math.roundToInt

/** A tone curve through control points in 0..1 (x = input, y = output), interpolated monotonically and clamped. */
data class ToneCurve(val points: List<Pair<Float, Float>>) {

    /** 256 entries, each 0..255. Monotone cubic (Fritsch-Carlson) between the points, flat outside them. */
    fun lut(): IntArray {
        val pts = points.sortedBy { it.first }
        val out = IntArray(256)
        if (pts.isEmpty()) {
            for (i in 0..255) out[i] = i
            return out
        }
        val n = pts.size
        val xs = DoubleArray(n) { pts[it].first.toDouble() }
        val ys = DoubleArray(n) { pts[it].second.toDouble() }
        val tangent = DoubleArray(n)
        if (n > 1) {
            val delta = DoubleArray(n - 1) { k ->
                val dx = xs[k + 1] - xs[k]
                if (dx > 0.0) (ys[k + 1] - ys[k]) / dx else 0.0
            }
            tangent[0] = delta[0]
            tangent[n - 1] = delta[n - 2]
            for (k in 1 until n - 1) {
                tangent[k] = if (delta[k - 1] * delta[k] <= 0.0) 0.0 else (delta[k - 1] + delta[k]) / 2.0
            }
            for (k in 0 until n - 1) {
                if (delta[k] == 0.0) {
                    tangent[k] = 0.0
                    tangent[k + 1] = 0.0
                } else {
                    val a = tangent[k] / delta[k]
                    val b = tangent[k + 1] / delta[k]
                    val s = a * a + b * b
                    if (s > 9.0) {
                        val t = 3.0 / kotlin.math.sqrt(s)
                        tangent[k] = t * a * delta[k]
                        tangent[k + 1] = t * b * delta[k]
                    }
                }
            }
        }
        var seg = 0
        for (i in 0..255) {
            val x = i / 255.0
            val y = when {
                x <= xs[0] -> ys[0]
                x >= xs[n - 1] -> ys[n - 1]
                else -> {
                    while (seg < n - 2 && x > xs[seg + 1]) seg++
                    val h = xs[seg + 1] - xs[seg]
                    val t = (x - xs[seg]) / h
                    val t2 = t * t
                    val t3 = t2 * t
                    (2 * t3 - 3 * t2 + 1) * ys[seg] + (t3 - 2 * t2 + t) * h * tangent[seg] +
                        (-2 * t3 + 3 * t2) * ys[seg + 1] + (t3 - t2) * h * tangent[seg + 1]
                }
            }
            out[i] = (y * 255.0 + 0.5).toInt().coerceIn(0, 255)
        }
        return out
    }

    companion object {
        val LINEAR = ToneCurve(listOf(0f to 0f, 1f to 1f))
    }
}

/**
 * The look of a film stock. [channelMix] is 9 values, row-major RGB to RGB. [fade] is 0..0.25 and lifts the blacks.
 * Tints are 0xRRGGBB. Two looks are equal only when all their values are.
 */
data class FilmLook(
    val monochrome: Boolean = false,
    val channelMix: List<Float>? = null,
    val curve: ToneCurve = ToneCurve.LINEAR,
    val curveR: ToneCurve = ToneCurve.LINEAR,
    val curveG: ToneCurve = ToneCurve.LINEAR,
    val curveB: ToneCurve = ToneCurve.LINEAR,
    val saturation: Float = 1f,
    val fade: Float = 0f,
    val shadowTint: Int = 0,
    val highlightTint: Int = 0,
    val tintStrength: Float = 0f,
    val grain: Float = 0f,
    val grainSize: Int = 1,
    val vignette: Float = 0f,
    val halation: Float = 0f,
) {
    companion object {
        val NONE = FilmLook()
    }
}

enum class RenderQuality { PREVIEW, FINAL }

internal fun Float.toFixed(scale: Int): Int = (this * scale).roundToInt()
