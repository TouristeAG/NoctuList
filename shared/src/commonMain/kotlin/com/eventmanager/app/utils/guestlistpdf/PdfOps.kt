package com.eventmanager.app.utils.guestlistpdf

enum class PdfWeight { REGULAR, SEMIBOLD, BOLD, EXTRABOLD }

/** Platform-neutral drawing operation. Coordinates are PDF points, origin top left, y down. */
sealed interface PdfOp {
    /** [x] is the left edge, or the right edge when [alignRight] is true. */
    data class Text(
        val x: Float,
        val baseline: Float,
        val text: String,
        val weight: PdfWeight,
        val size: Float,
        val argb: Int,
        val alignRight: Boolean = false,
    ) : PdfOp

    data class Line(
        val x1: Float,
        val y1: Float,
        val x2: Float,
        val y2: Float,
        val width: Float,
        val argb: Int,
    ) : PdfOp

    /** Stroked rectangle. */
    data class Rect(
        val x: Float,
        val y: Float,
        val w: Float,
        val h: Float,
        val radius: Float,
        val strokeWidth: Float,
        val argb: Int,
    ) : PdfOp

    /** Points are x0,y0,x1,y1,... */
    data class Polyline(val points: FloatArray, val width: Float, val argb: Int) : PdfOp

    /** Filled closed shape; points are x0,y0,x1,y1,... Used for the type symbols, which the font cannot draw. */
    data class Polygon(val points: FloatArray, val argb: Int) : PdfOp {
        override fun equals(other: Any?): Boolean = other is Polygon && argb == other.argb && points.contentEquals(other.points)

        override fun hashCode(): Int = points.contentHashCode() * 31 + argb
    }

    /** A PNG drawn into the box; engines skip an image they cannot decode. */
    data class Image(val x: Float, val y: Float, val w: Float, val h: Float, val png: ByteArray) : PdfOp {
        override fun equals(other: Any?): Boolean =
            other is Image && x == other.x && y == other.y && w == other.w && h == other.h && png.contentEquals(other.png)

        override fun hashCode(): Int = listOf(x, y, w, h).hashCode() * 31 + png.contentHashCode()
    }
}

/** Pixel size of an image. */
data class PdfImageSize(val width: Int, val height: Int)

data class PdfPage(val background: Int, val ops: List<PdfOp>)

fun interface PdfTextMeasurer {
    fun width(text: String, weight: PdfWeight, size: Float): Float
}
