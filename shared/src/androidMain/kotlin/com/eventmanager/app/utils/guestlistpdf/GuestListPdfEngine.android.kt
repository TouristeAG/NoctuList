package com.eventmanager.app.utils.guestlistpdf

import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.graphics.Canvas
import android.graphics.Paint
import android.graphics.Path
import android.graphics.RectF
import android.graphics.Typeface
import android.graphics.pdf.PdfDocument
import java.io.File
import java.io.FileOutputStream

actual class GuestListPdfEngine actual constructor(fonts: GuestListPdfFonts) : PdfTextMeasurer {
    private val typefaces: Map<PdfWeight, Typeface> = mapOf(
        PdfWeight.REGULAR to createTypeface("regular", fonts.regular),
        PdfWeight.SEMIBOLD to createTypeface("semibold", fonts.semibold),
        PdfWeight.BOLD to createTypeface("bold", fonts.bold),
        PdfWeight.EXTRABOLD to createTypeface("extrabold", fonts.extrabold),
    )

    private val measurePaint = Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG)

    private fun createTypeface(weight: String, bytes: ByteArray): Typeface {
        val temp = File.createTempFile("nunito-$weight", ".ttf")
        try {
            temp.writeBytes(bytes)
            return Typeface.createFromFile(temp)
        } finally {
            temp.delete()
        }
    }

    private fun textPaint(weight: PdfWeight, size: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG or Paint.SUBPIXEL_TEXT_FLAG).apply {
            typeface = typefaces.getValue(weight)
            textSize = size
        }

    actual override fun width(text: String, weight: PdfWeight, size: Float): Float =
        measurePaint.apply {
            typeface = typefaces.getValue(weight)
            textSize = size
        }.measureText(text)

    actual fun canDisplay(text: String): Boolean {
        val paint = measurePaint.apply {
            typeface = typefaces.getValue(PdfWeight.REGULAR)
            textSize = 10f
        }
        var i = 0
        while (i < text.length) {
            val cp = text.codePointAt(i)
            if (!paint.hasGlyph(String(Character.toChars(cp)))) return false
            i += Character.charCount(cp)
        }
        return true
    }

    actual fun imageSize(png: ByteArray): PdfImageSize? = readPdfImageSize(png)

    actual fun render(pages: List<PdfPage>, outputDirectory: File, fileName: String): File {
        outputDirectory.mkdirs()
        val file = File(outputDirectory, fileName)
        val document = PdfDocument()
        try {
            val width = GuestListPdfLayout.PAGE_WIDTH.toInt()
            val height = GuestListPdfLayout.PAGE_HEIGHT.toInt()
            if (pages.isEmpty()) {
                // A PDF needs at least one page.
                val info = PdfDocument.PageInfo.Builder(width, height, 1).create()
                document.finishPage(document.startPage(info))
            }
            pages.forEachIndexed { index, page ->
                val info = PdfDocument.PageInfo.Builder(width, height, index + 1).create()
                val pdfPage = document.startPage(info)
                drawPage(pdfPage.canvas, page)
                document.finishPage(pdfPage)
            }
            FileOutputStream(file).use { document.writeTo(it) }
        } catch (t: Throwable) {
            file.delete()
            throw t
        } finally {
            document.close()
        }
        return file
    }

    private fun drawPage(canvas: Canvas, page: PdfPage) {
        val background = Paint().apply {
            style = Paint.Style.FILL
            color = page.background
        }
        canvas.drawRect(0f, 0f, GuestListPdfLayout.PAGE_WIDTH, GuestListPdfLayout.PAGE_HEIGHT, background)

        for (op in page.ops) {
            // Used as an expression so a new PdfOp type fails compilation.
            val drawn: Unit = when (op) {
                is PdfOp.Text -> {
                    val paint = textPaint(op.weight, op.size).apply { color = op.argb }
                    val x = if (op.alignRight) op.x - paint.measureText(op.text) else op.x
                    canvas.drawText(op.text, x, op.baseline, paint)
                }
                is PdfOp.Line -> canvas.drawLine(op.x1, op.y1, op.x2, op.y2, strokePaint(op.argb, op.width))
                is PdfOp.Rect -> {
                    val paint = strokePaint(op.argb, op.strokeWidth)
                    if (op.radius > 0f) {
                        canvas.drawRoundRect(RectF(op.x, op.y, op.x + op.w, op.y + op.h), op.radius, op.radius, paint)
                    } else {
                        canvas.drawRect(op.x, op.y, op.x + op.w, op.y + op.h, paint)
                    }
                }
                is PdfOp.Polyline -> drawPolyline(canvas, op)
                is PdfOp.Image -> drawImage(canvas, op)
                is PdfOp.Polygon -> drawPolygon(canvas, op)
            }
        }
    }

    private fun drawPolyline(canvas: Canvas, op: PdfOp.Polyline) {
        val p = op.points
        if (p.size < 4) return
        val path = Path().apply {
            moveTo(p[0], p[1])
            var i = 2
            while (i + 1 < p.size) {
                lineTo(p[i], p[i + 1])
                i += 2
            }
        }
        canvas.drawPath(path, strokePaint(op.argb, op.width))
    }

    private fun drawPolygon(canvas: Canvas, op: PdfOp.Polygon) {
        val p = op.points
        if (p.size < 6) return
        val path = Path().apply {
            moveTo(p[0], p[1])
            var i = 2
            while (i + 1 < p.size) {
                lineTo(p[i], p[i + 1])
                i += 2
            }
            close()
        }
        fillPaint.color = op.argb
        canvas.drawPath(path, fillPaint)
    }

    /** Shared by every polygon; the engine draws one job at a time. */
    private val fillPaint = Paint(Paint.ANTI_ALIAS_FLAG).apply { style = Paint.Style.FILL }

    private fun drawImage(canvas: Canvas, op: PdfOp.Image) {
        val bitmap = decodeLogoBitmap(op.png) ?: return
        try {
            canvas.drawBitmap(bitmap, null, RectF(op.x, op.y, op.x + op.w, op.y + op.h), Paint(Paint.FILTER_BITMAP_FLAG))
        } finally {
            bitmap.recycle()
        }
    }

    private fun strokePaint(argb: Int, width: Float): Paint =
        Paint(Paint.ANTI_ALIAS_FLAG).apply {
            style = Paint.Style.STROKE
            strokeWidth = width
            color = argb
        }
}

actual fun readPdfImageSize(png: ByteArray): PdfImageSize? {
    if (png.isEmpty()) return null
    val bounds = BitmapFactory.Options().apply { inJustDecodeBounds = true }
    runCatching { BitmapFactory.decodeByteArray(png, 0, png.size, bounds) }
    return if (bounds.outWidth > 0 && bounds.outHeight > 0) PdfImageSize(bounds.outWidth, bounds.outHeight) else null
}

/** Largest side kept when decoding a logo: enough for print, small enough for memory. */
private const val LOGO_DECODE_MAX_SIDE = 1024

/**
 * Decodes an image, sampled down so its longest side is at most twice [maxSide] and a huge photo
 * does not exhaust memory. Null when unreadable or when memory still runs out.
 */
internal fun decodeLogoBitmap(png: ByteArray, maxSide: Int = LOGO_DECODE_MAX_SIDE): Bitmap? {
    val size = readPdfImageSize(png) ?: return null
    val options = BitmapFactory.Options().apply { inSampleSize = decodeSampleSize(size.width, size.height, maxSide) }
    return try {
        BitmapFactory.decodeByteArray(png, 0, png.size, options)
    } catch (_: Exception) {
        null
    } catch (_: OutOfMemoryError) {
        null
    }
}
