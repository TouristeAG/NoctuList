package com.eventmanager.app.utils.guestlistpdf

import com.lowagie.text.Document
import com.lowagie.text.Rectangle
import com.lowagie.text.pdf.BaseFont
import com.lowagie.text.pdf.PdfContentByte
import com.lowagie.text.pdf.PdfGState
import com.lowagie.text.pdf.PdfWriter
import java.awt.Color
import java.io.ByteArrayInputStream
import java.io.File
import java.io.FileOutputStream
import javax.imageio.ImageIO

actual class GuestListPdfEngine actual constructor(fonts: GuestListPdfFonts) : PdfTextMeasurer {
    private val baseFonts: Map<PdfWeight, BaseFont> = mapOf(
        PdfWeight.REGULAR to createFont("regular", fonts.regular),
        PdfWeight.SEMIBOLD to createFont("semibold", fonts.semibold),
        PdfWeight.BOLD to createFont("bold", fonts.bold),
        PdfWeight.EXTRABOLD to createFont("extrabold", fonts.extrabold),
    )

    private fun createFont(weight: String, bytes: ByteArray): BaseFont =
        BaseFont.createFont("nunito-$weight.ttf", BaseFont.IDENTITY_H, BaseFont.EMBEDDED, true, bytes, null)

    actual override fun width(text: String, weight: PdfWeight, size: Float): Float =
        baseFonts.getValue(weight).getWidthPoint(text, size)

    actual fun canDisplay(text: String): Boolean {
        val font = baseFonts.getValue(PdfWeight.REGULAR)
        return text.codePoints().allMatch { font.charExists(it) }
    }

    actual fun imageSize(png: ByteArray): PdfImageSize? = readPdfImageSize(png)

    actual fun render(pages: List<PdfPage>, outputDirectory: File, fileName: String): File {
        outputDirectory.mkdirs()
        val file = File(outputDirectory, fileName)
        val pageSize = Rectangle(GuestListPdfLayout.PAGE_WIDTH, GuestListPdfLayout.PAGE_HEIGHT)
        val document = Document(pageSize, 0f, 0f, 0f, 0f)
        try {
            FileOutputStream(file).use { out ->
                val writer = PdfWriter.getInstance(document, out)
                document.open()
                pages.forEachIndexed { index, page ->
                    if (index > 0) document.newPage()
                    drawPage(writer.directContent, page)
                }
                if (pages.isEmpty()) {
                    // A PDF needs at least one page.
                    writer.directContent.rectangle(0f, 0f, 1f, 1f)
                    writer.directContent.newPath()
                }
                document.close()
            }
        } catch (e: Throwable) {
            runCatching { if (document.isOpen) document.close() }
            file.delete()
            throw e
        }
        return file
    }

    private fun drawPage(cb: PdfContentByte, page: PdfPage) {
        val height = GuestListPdfLayout.PAGE_HEIGHT
        cb.saveState()
        applyFill(cb, page.background)
        cb.rectangle(0f, 0f, GuestListPdfLayout.PAGE_WIDTH, height)
        cb.fill()
        cb.restoreState()

        for (op in page.ops) {
            cb.saveState()
            when (op) {
                is PdfOp.Text -> {
                    val font = baseFonts.getValue(op.weight)
                    val x = if (op.alignRight) op.x - font.getWidthPoint(op.text, op.size) else op.x
                    applyFill(cb, op.argb)
                    cb.beginText()
                    cb.setFontAndSize(font, op.size)
                    cb.setTextMatrix(x, height - op.baseline)
                    cb.showText(op.text)
                    cb.endText()
                }
                is PdfOp.Line -> {
                    applyStroke(cb, op.argb)
                    cb.setLineWidth(op.width)
                    cb.moveTo(op.x1, height - op.y1)
                    cb.lineTo(op.x2, height - op.y2)
                    cb.stroke()
                }
                is PdfOp.Rect -> {
                    applyStroke(cb, op.argb)
                    cb.setLineWidth(op.strokeWidth)
                    val bottom = height - (op.y + op.h)
                    if (op.radius > 0f) cb.roundRectangle(op.x, bottom, op.w, op.h, op.radius)
                    else cb.rectangle(op.x, bottom, op.w, op.h)
                    cb.stroke()
                }
                is PdfOp.Polyline -> {
                    val p = op.points
                    if (p.size >= 4) {
                        applyStroke(cb, op.argb)
                        cb.setLineWidth(op.width)
                        cb.moveTo(p[0], height - p[1])
                        var i = 2
                        while (i + 1 < p.size) {
                            cb.lineTo(p[i], height - p[i + 1])
                            i += 2
                        }
                        cb.stroke()
                    }
                }
                is PdfOp.Image -> drawImage(cb, op, height)
                is PdfOp.Polygon -> {
                    val p = op.points
                    if (p.size >= 6) {
                        applyFill(cb, op.argb)
                        cb.moveTo(p[0], height - p[1])
                        var i = 2
                        while (i + 1 < p.size) {
                            cb.lineTo(p[i], height - p[i + 1])
                            i += 2
                        }
                        cb.closePath()
                        cb.fill()
                    }
                }
            }
            cb.restoreState()
        }
    }

    private fun drawImage(cb: PdfContentByte, op: PdfOp.Image, pageHeight: Float) {
        if (readPdfImageSize(op.png) == null) return
        val image = runCatching { com.lowagie.text.Image.getInstance(op.png) }.getOrNull() ?: return
        cb.addImage(image, op.w, 0f, 0f, op.h, op.x, pageHeight - op.y - op.h)
    }

    private fun color(argb: Int) = Color((argb shr 16) and 0xFF, (argb shr 8) and 0xFF, argb and 0xFF)

    private fun alpha(argb: Int) = ((argb ushr 24) and 0xFF) / 255f

    private fun applyFill(cb: PdfContentByte, argb: Int) {
        cb.setColorFill(color(argb))
        cb.setGState(PdfGState().apply { setFillOpacity(alpha(argb)) })
    }

    private fun applyStroke(cb: PdfContentByte, argb: Int) {
        cb.setColorStroke(color(argb))
        cb.setGState(PdfGState().apply { setStrokeOpacity(alpha(argb)) })
    }
}

actual fun readPdfImageSize(png: ByteArray): PdfImageSize? {
    if (png.isEmpty()) return null
    return runCatching {
        ImageIO.createImageInputStream(ByteArrayInputStream(png)).use { input ->
            val reader = ImageIO.getImageReaders(input).asSequence().firstOrNull() ?: return null
            try {
                reader.input = input
                PdfImageSize(reader.getWidth(0), reader.getHeight(0))
            } finally {
                reader.dispose()
            }
        }
    }.getOrNull()?.takeIf { it.width > 0 && it.height > 0 }
}
