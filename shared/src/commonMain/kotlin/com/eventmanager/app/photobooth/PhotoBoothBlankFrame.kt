package com.eventmanager.app.photobooth

/**
 * An unexposed picture for the places that show a print without a camera: plain grey, lighter at the top and darker
 * at the bottom, so a look still shows what it does to highlights and shadows. It shows nobody and nothing.
 */
object PhotoBoothBlankFrame {
    private const val TOP = 0xD2
    private const val BOTTOM = 0x4E

    fun frame(width: Int = 640, height: Int = 480): PhotoFrame {
        require(width > 0 && height > 0) { "size must be positive" }
        val pixels = IntArray(width * height)
        for (y in 0 until height) {
            val v = if (height == 1) TOP else TOP + (BOTTOM - TOP) * y / (height - 1)
            pixels.fill((0xFF shl 24) or (v shl 16) or (v shl 8) or v, y * width, (y + 1) * width)
        }
        return PhotoFrame(width, height, pixels)
    }
}
