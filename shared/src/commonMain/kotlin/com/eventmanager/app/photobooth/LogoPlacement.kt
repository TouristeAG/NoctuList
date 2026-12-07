package com.eventmanager.app.photobooth

/** Where the logo is printed. Top positions are over the picture; bottom ones are in the footer when the print has one. */
enum class LogoPosition(val code: String, val top: Boolean, val side: LogoSide) {
    TOP_LEFT("TL", true, LogoSide.LEFT),
    TOP_CENTER("TC", true, LogoSide.CENTER),
    TOP_RIGHT("TR", true, LogoSide.RIGHT),
    BOTTOM_LEFT("BL", false, LogoSide.LEFT),
    BOTTOM_CENTER("BC", false, LogoSide.CENTER),
    BOTTOM_RIGHT("BR", false, LogoSide.RIGHT),
}

enum class LogoSide { LEFT, CENTER, RIGHT }

/** The logo's place and size on one format. [sizePercent] is against the size the app gives it by itself. */
data class LogoPlacement(val position: LogoPosition = LogoPosition.BOTTOM_LEFT, val sizePercent: Int = 100) {
    fun encode(): String = "${position.code}:$sizePercent"

    companion object {
        val DEFAULT = LogoPlacement()
        const val SIZE_MIN = 40
        const val SIZE_MAX = 200
        const val SIZE_STEP = 10

        /** A size inside the limits, on a step. */
        fun cleanSize(percent: Int): Int =
            ((percent.coerceIn(SIZE_MIN, SIZE_MAX) + SIZE_STEP / 2) / SIZE_STEP) * SIZE_STEP

        /** Null when unreadable. */
        fun decode(raw: String): LogoPlacement? {
            val parts = raw.split(":")
            if (parts.size != 2) return null
            val position = LogoPosition.entries.firstOrNull { it.code == parts[0] } ?: return null
            val digits = parts[1]
            if (digits.isEmpty() || digits.length > 3 || !digits.all { it in '0'..'9' }) return null
            return LogoPlacement(position, cleanSize(digits.toInt()))
        }
    }
}
