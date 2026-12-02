package com.eventmanager.app.utils.guestlistpdf

import com.eventmanager.app.resources.Res
import java.io.File
import org.jetbrains.compose.resources.ExperimentalResourceApi

class GuestListPdfFonts(
    val regular: ByteArray,
    val semibold: ByteArray,
    val bold: ByteArray,
    val extrabold: ByteArray,
)

/** Reads nunito_regular / semibold / bold / extrabold from the compose resources. */
@OptIn(ExperimentalResourceApi::class)
suspend fun loadGuestListPdfFonts(): GuestListPdfFonts = GuestListPdfFonts(
    regular = Res.readBytes("font/nunito_regular.ttf"),
    semibold = Res.readBytes("font/nunito_semibold.ttf"),
    bold = Res.readBytes("font/nunito_bold.ttf"),
    extrabold = Res.readBytes("font/nunito_extrabold.ttf"),
)

expect class GuestListPdfEngine(fonts: GuestListPdfFonts) : PdfTextMeasurer {
    override fun width(text: String, weight: PdfWeight, size: Float): Float

    /** True when the font has a glyph for every character. */
    fun canDisplay(text: String): Boolean

    fun render(pages: List<PdfPage>, outputDirectory: File, fileName: String): File

    /** Null when the image is unreadable. */
    fun imageSize(png: ByteArray): PdfImageSize?
}

/** Pixel size read from the image header, or null when it is not a readable image. Needs no fonts. */
expect fun readPdfImageSize(png: ByteArray): PdfImageSize?
