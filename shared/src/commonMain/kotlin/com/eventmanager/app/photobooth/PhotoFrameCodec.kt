package com.eventmanager.app.photobooth

import androidx.compose.ui.graphics.ImageBitmap

/**
 * Conversion between the booth's in-memory [PhotoFrame] and JPEG bytes or Compose bitmaps.
 * Decoded frames are always opaque (alpha 0xFF).
 */
expect object PhotoFrameCodec {
    /** Encodes the frame as a JPEG; [quality] is 1..100. */
    fun encodeJpeg(frame: PhotoFrame, quality: Int = 90): ByteArray

    /**
     * Reads a JPEG or PNG, applies its EXIF orientation and shrinks it so the long edge is at most
     * [maxEdge] (never enlarges). Returns null for anything unreadable; never throws.
     */
    fun decode(bytes: ByteArray, maxEdge: Int): PhotoFrame?

    fun toImageBitmap(frame: PhotoFrame): ImageBitmap
}

/**
 * Applies one of the 8 standard EXIF orientation values so the returned frame is upright.
 * Any other value (including 1) returns [frame] unchanged.
 */
internal fun applyExifOrientation(frame: PhotoFrame, orientation: Int): PhotoFrame {
    if (orientation !in 2..8) return frame
    val w = frame.width
    val h = frame.height
    val swap = orientation >= 5
    val outW = if (swap) h else w
    val outH = if (swap) w else h
    val src = frame.argb
    val out = IntArray(outW * outH)
    for (y in 0 until outH) for (x in 0 until outW) {
        val sx: Int
        val sy: Int
        when (orientation) {
            2 -> { sx = w - 1 - x; sy = y }
            3 -> { sx = w - 1 - x; sy = h - 1 - y }
            4 -> { sx = x; sy = h - 1 - y }
            5 -> { sx = y; sy = x }
            6 -> { sx = y; sy = h - 1 - x }
            7 -> { sx = w - 1 - y; sy = h - 1 - x }
            else -> { sx = w - 1 - y; sy = x }
        }
        out[y * outW + x] = src[sy * w + sx]
    }
    return PhotoFrame(outW, outH, out)
}

/**
 * Size a [width] x [height] image has after shrinking to [maxEdge], by the same rule as
 * [PhotoFrameOps.scaleToMaxEdge]: long edge becomes [maxEdge], the other rounds to nearest (at least 1),
 * and a smaller image is left alone.
 */
internal fun decodedSize(width: Int, height: Int, maxEdge: Int): Pair<Int, Int> {
    val longEdge = maxOf(width, height)
    if (longEdge <= maxEdge) return width to height
    fun part(v: Int) = ((v.toLong() * maxEdge + longEdge / 2) / longEdge).toInt().coerceAtLeast(1)
    return part(width) to part(height)
}
