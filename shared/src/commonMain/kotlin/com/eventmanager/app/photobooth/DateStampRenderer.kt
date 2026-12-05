package com.eventmanager.app.photobooth

import java.time.Instant
import java.time.ZoneId
import java.time.format.DateTimeFormatter

/** The date printed in the corner of pictures from compact cameras: seven-segment digits drawn with solid rectangles. */
object DateStampRenderer {

    private const val ORANGE = 0xFFFF8A1E.toInt()
    private const val YELLOW = 0xFFFFE23A.toInt()

    private val ORANGE_FORMAT = DateTimeFormatter.ofPattern("''yy MM dd")
    private val YELLOW_FORMAT = DateTimeFormatter.ofPattern("yyyy/MM/dd HH:mm")

    // Segment bits: a top, b upper right, c lower right, d bottom, e lower left, f upper left, g middle.
    private const val A = 1
    private const val B = 2
    private const val C = 4
    private const val D = 8
    private const val E = 16
    private const val F = 32
    private const val G = 64
    private val DIGITS = intArrayOf(
        A or B or C or D or E or F,
        B or C,
        A or B or G or E or D,
        A or B or G or C or D,
        F or G or B or C,
        A or F or G or C or D,
        A or F or G or E or C or D,
        A or B or C,
        A or B or C or D or E or F or G,
        A or B or C or D or F or G,
    )

    fun text(takenAtMillis: Long, zone: ZoneId, style: DateStampStyle): String {
        val moment = Instant.ofEpochMilli(takenAtMillis).atZone(zone)
        return when (style) {
            DateStampStyle.ORANGE_SEGMENTS -> ORANGE_FORMAT.format(moment)
            DateStampStyle.YELLOW_DIGITAL -> YELLOW_FORMAT.format(moment)
            DateStampStyle.NONE -> ""
        }
    }

    private fun digitWidth(digitHeight: Int) = maxOf(1, Math.round(digitHeight * 0.55f))
    private fun thickness(digitHeight: Int) = maxOf(1, Math.round(digitHeight * 0.12f))
    private fun spacing(digitHeight: Int) = maxOf(1, Math.round(digitHeight * 0.18f))

    private fun glyphWidth(ch: Char, digitHeight: Int): Int = when (ch) {
        in '0'..'9', '/' -> digitWidth(digitHeight)
        else -> maxOf(thickness(digitHeight), digitWidth(digitHeight) / 2)
    }

    /** Width in pixels that [draw] covers for this text. */
    fun width(text: String, digitHeight: Int): Int =
        if (text.isEmpty()) 0 else text.sumOf { glyphWidth(it, digitHeight) } + (text.length - 1) * spacing(digitHeight)

    /**
     * Draws [text] so that its last column is [rightX] and its last row is [bottomY] (both inclusive).
     * Segments are solid, so every lit pixel has exactly the stamp colour.
     */
    fun draw(dst: PhotoFrame, text: String, style: DateStampStyle, rightX: Int, bottomY: Int, digitHeight: Int) {
        if (text.isEmpty() || style == DateStampStyle.NONE || digitHeight <= 0) return
        val color = if (style == DateStampStyle.ORANGE_SEGMENTS) ORANGE else YELLOW
        var x = rightX - width(text, digitHeight) + 1
        val y = bottomY - digitHeight + 1
        for (ch in text) {
            val w = glyphWidth(ch, digitHeight)
            drawGlyph(dst, ch, x, y, w, digitHeight, color)
            x += w + spacing(digitHeight)
        }
    }

    private fun drawGlyph(dst: PhotoFrame, ch: Char, x: Int, y: Int, w: Int, h: Int, color: Int) {
        val t = thickness(h)
        val mid = (h - t) / 2
        when (ch) {
            in '0'..'9' -> {
                val s = DIGITS[ch - '0']
                if (s and A != 0) PhotoFrameOps.fillRect(dst, x, y, w, t, color)
                if (s and G != 0) PhotoFrameOps.fillRect(dst, x, y + mid, w, t, color)
                if (s and D != 0) PhotoFrameOps.fillRect(dst, x, y + h - t, w, t, color)
                if (s and F != 0) PhotoFrameOps.fillRect(dst, x, y, t, mid + t, color)
                if (s and B != 0) PhotoFrameOps.fillRect(dst, x + w - t, y, t, mid + t, color)
                if (s and E != 0) PhotoFrameOps.fillRect(dst, x, y + mid, t, h - mid, color)
                if (s and C != 0) PhotoFrameOps.fillRect(dst, x + w - t, y + mid, t, h - mid, color)
            }
            '\'' -> PhotoFrameOps.fillRect(dst, x + (w - t) / 2, y, t, maxOf(t, h / 3), color)
            ':' -> {
                PhotoFrameOps.fillRect(dst, x + (w - t) / 2, y + h / 3 - t / 2, t, t, color)
                PhotoFrameOps.fillRect(dst, x + (w - t) / 2, y + 2 * h / 3 - t / 2, t, t, color)
            }
            '/' -> for (row in 0 until h) {
                val offset = ((h - 1 - row).toLong() * (w - t) / maxOf(1, h - 1)).toInt()
                PhotoFrameOps.fillRect(dst, x + offset, y + row, t, 1, color)
            }
            else -> Unit
        }
    }
}
