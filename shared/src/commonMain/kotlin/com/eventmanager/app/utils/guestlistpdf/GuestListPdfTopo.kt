package com.eventmanager.app.utils.guestlistpdf

import com.eventmanager.app.ui.components.SimplexNoise3D
import kotlin.math.ceil
import kotlin.math.min

/** Vector topographic contour lines (marching squares over simplex noise), drawn behind the page content. */
object GuestListPdfTopo {
    private const val STEP = 6f
    private const val FREQUENCY = 0.0056f
    private const val SECOND_OCTAVE = 2.1f
    private const val LEVELS = 11
    private const val LINE_WIDTH = 0.6f

    fun contours(seed: Int, width: Float, height: Float, palette: GuestListPdfPalette): List<PdfOp.Polyline> {
        val cols = ceil(width / STEP).toInt() + 1
        val rows = ceil(height / STEP).toInt() + 1
        val xs = FloatArray(cols) { min(it * STEP, width) }
        val ys = FloatArray(rows) { min(it * STEP, height) }
        val z = seed * 10f
        val field = FloatArray(cols * rows)
        for (j in 0 until rows) for (i in 0 until cols) {
            val x = xs[i] * FREQUENCY
            val y = ys[j] * FREQUENCY
            val n = 0.72f * SimplexNoise3D.noise(x, y, z) + 0.28f * SimplexNoise3D.noise(x * SECOND_OCTAVE, y * SECOND_OCTAVE, z)
            field[j * cols + i] = ((n + 1f) / 2f).coerceIn(0f, 1f) * LEVELS
        }
        val out = ArrayList<PdfOp.Polyline>()
        for (level in 1 until LEVELS) {
            val color = palette.topo[level % palette.topo.size]
            for (points in level(field, cols, rows, xs, ys, level.toFloat())) {
                out += PdfOp.Polyline(points, LINE_WIDTH, color)
            }
        }
        return out
    }

    /**
     * Crossings are identified by the grid edge they sit on: id = 2 * (row * cols + col) + (0 horizontal edge to
     * the right of the node, 1 vertical edge below it). Every crossing has at most two neighbours.
     */
    private fun level(field: FloatArray, cols: Int, rows: Int, xs: FloatArray, ys: FloatArray, level: Float): List<FloatArray> {
        val edgeCount = cols * rows * 2
        val n1 = IntArray(edgeCount) { -1 }
        val n2 = IntArray(edgeCount) { -1 }
        fun link(a: Int, b: Int) {
            if (n1[a] < 0) n1[a] = b else n2[a] = b
            if (n1[b] < 0) n1[b] = a else n2[b] = a
        }
        for (j in 0 until rows - 1) for (i in 0 until cols - 1) {
            val a = field[j * cols + i]
            val b = field[j * cols + i + 1]
            val c = field[(j + 1) * cols + i + 1]
            val d = field[(j + 1) * cols + i]
            val idx = (if (a >= level) 1 else 0) or (if (b >= level) 2 else 0) or
                (if (c >= level) 4 else 0) or (if (d >= level) 8 else 0)
            if (idx == 0 || idx == 15) continue
            val top = 2 * (j * cols + i)
            val bottom = 2 * ((j + 1) * cols + i)
            val left = 2 * (j * cols + i) + 1
            val right = 2 * (j * cols + i + 1) + 1
            when (idx) {
                1, 14 -> link(left, top)
                2, 13 -> link(top, right)
                3, 12 -> link(left, right)
                4, 11 -> link(right, bottom)
                6, 9 -> link(top, bottom)
                7, 8 -> link(left, bottom)
                5, 10 -> {
                    val centerHigh = (a + b + c + d) / 4f >= level
                    if ((idx == 5) == centerHigh) { link(top, right); link(bottom, left) }
                    else { link(left, top); link(right, bottom) }
                }
            }
        }

        fun px(e: Int): Float {
            val node = e / 2
            val i = node % cols
            val j = node / cols
            return if (e % 2 == 0) {
                val t = crossing(field[node], field[node + 1], level)
                xs[i] + (xs[i + 1] - xs[i]) * t
            } else xs[i]
        }
        fun py(e: Int): Float {
            val node = e / 2
            val j = node / cols
            return if (e % 2 == 0) ys[j] else {
                val t = crossing(field[node], field[node + cols], level)
                ys[j] + (ys[j + 1] - ys[j]) * t
            }
        }

        val visited = BooleanArray(edgeCount)
        val result = ArrayList<FloatArray>()
        fun walk(start: Int, closed: Boolean) {
            val chain = ArrayList<Int>()
            var prev = -1
            var cur = start
            while (cur >= 0 && !visited[cur]) {
                visited[cur] = true
                chain += cur
                val next = if (n1[cur] != prev && n1[cur] >= 0) n1[cur] else n2[cur]
                prev = cur
                cur = if (next >= 0 && !visited[next]) next else -1
            }
            if (closed) chain += start
            if (chain.size < 2) return
            val pts = FloatArray(chain.size * 2)
            chain.forEachIndexed { k, e -> pts[2 * k] = px(e); pts[2 * k + 1] = py(e) }
            result += pts
        }
        // Open curves first (they start at a crossing with one neighbour), then closed loops.
        for (e in 0 until edgeCount) if (!visited[e] && n1[e] >= 0 && n2[e] < 0) walk(e, closed = false)
        for (e in 0 until edgeCount) if (!visited[e] && n1[e] >= 0) walk(e, closed = true)
        return result
    }

    private fun crossing(v0: Float, v1: Float, level: Float): Float {
        val d = v1 - v0
        return if (d == 0f) 0.5f else ((level - v0) / d).coerceIn(0f, 1f)
    }
}
