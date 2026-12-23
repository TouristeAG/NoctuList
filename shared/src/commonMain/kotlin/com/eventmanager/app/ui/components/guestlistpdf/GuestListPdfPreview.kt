package com.eventmanager.app.ui.components.guestlistpdf

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowLeft
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.RectangleShape
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.guest_list_pdf_next_page
import com.eventmanager.app.resources.guest_list_pdf_preview_unavailable
import com.eventmanager.app.resources.guest_list_pdf_previous_page
import com.eventmanager.app.resources.nunito_bold
import com.eventmanager.app.resources.nunito_extrabold
import com.eventmanager.app.resources.nunito_regular
import com.eventmanager.app.resources.nunito_semibold
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfLayout
import com.eventmanager.app.utils.guestlistpdf.GuestListPdfSetup
import com.eventmanager.app.utils.guestlistpdf.PdfOp
import com.eventmanager.app.utils.guestlistpdf.PdfPage
import com.eventmanager.app.utils.guestlistpdf.PdfWeight
import kotlin.math.roundToInt
import org.jetbrains.compose.resources.ExperimentalResourceApi
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.decodeToImageBitmap
import org.jetbrains.compose.resources.stringResource

private const val PAGE_RATIO = GuestListPdfLayout.PAGE_WIDTH / GuestListPdfLayout.PAGE_HEIGHT

/** OpenPDF writes glyphs one after the other: no kerning, no ligatures, so widths match the file. */
private const val PDF_FONT_FEATURES = "'kern' 0, 'liga' 0"

/**
 * Draws the pages the PDF engine would write, one at a time, with page navigation.
 * While [isComputing], the pages already shown stay on screen with a small indicator.
 * When the last computation [failed], a short message replaces the pages until one succeeds.
 */
@Composable
fun GuestListPdfPreview(pages: List<PdfPage>, isComputing: Boolean, failed: Boolean, modifier: Modifier = Modifier) {
    var requestedIndex by remember { mutableStateOf(0) }
    val index = GuestListPdfSetup.previewPageIndex(requestedIndex, pages.size)
    val showFailure = failed && !isComputing

    Column(modifier = modifier, horizontalAlignment = Alignment.CenterHorizontally) {
        Box(
            modifier = Modifier.weight(1f).fillMaxWidth().padding(8.dp),
            contentAlignment = Alignment.Center,
        ) {
            val page = pages.getOrNull(index)
            if (showFailure) {
                Text(
                    stringResource(Res.string.guest_list_pdf_preview_unavailable),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            } else if (page == null) {
                CircularProgressIndicator(modifier = Modifier.size(32.dp), strokeWidth = 3.dp)
            } else {
                PreviewPage(
                    page = page,
                    modifier = Modifier
                        .aspectRatio(PAGE_RATIO)
                        .shadow(elevation = 3.dp, shape = RectangleShape)
                        .background(Color.White),
                )
                if (isComputing) {
                    CircularProgressIndicator(
                        modifier = Modifier.align(Alignment.TopEnd).padding(4.dp).size(18.dp),
                        strokeWidth = 2.dp,
                    )
                }
            }
        }
        if (pages.isNotEmpty() && !showFailure) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                IconButton(onClick = { requestedIndex = index - 1 }, enabled = index > 0) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowLeft,
                        contentDescription = stringResource(Res.string.guest_list_pdf_previous_page),
                    )
                }
                Text("${index + 1} / ${pages.size}", style = MaterialTheme.typography.bodyMedium)
                IconButton(onClick = { requestedIndex = index + 1 }, enabled = index < pages.size - 1) {
                    Icon(
                        Icons.AutoMirrored.Filled.KeyboardArrowRight,
                        contentDescription = stringResource(Res.string.guest_list_pdf_next_page),
                    )
                }
            }
        }
    }
}

/** One page drawn small, for the phone's summary card. */
@Composable
fun GuestListPdfPageThumbnail(page: PdfPage, modifier: Modifier = Modifier) {
    Box(modifier, contentAlignment = Alignment.Center) {
        PreviewPage(
            page = page,
            modifier = Modifier
                .aspectRatio(PAGE_RATIO)
                .shadow(elevation = 2.dp, shape = RectangleShape)
                .background(Color.White),
        )
    }
}

@Composable
private fun PreviewPage(page: PdfPage, modifier: Modifier) {
    val fontFamily = rememberPdfFontFamily()
    // A page holds a few hundred texts; keep their layouts between redraws.
    val textMeasurer = rememberTextMeasurer(cacheSize = 512)
    val imageCache = remember { PngBitmapCache() }
    val images = remember(page) {
        page.ops.filterIsInstance<PdfOp.Image>().associate { it.png to imageCache.get(it.png) }
    }
    Canvas(modifier = modifier) {
        val scale = size.width / GuestListPdfLayout.PAGE_WIDTH
        clipRect {
            drawRect(Color(page.background))
            for (op in page.ops) {
                when (op) {
                    is PdfOp.Text -> drawPdfText(op, scale, textMeasurer, fontFamily)
                    is PdfOp.Line -> drawLine(
                        color = Color(op.argb),
                        start = Offset(op.x1 * scale, op.y1 * scale),
                        end = Offset(op.x2 * scale, op.y2 * scale),
                        strokeWidth = op.width * scale,
                        cap = StrokeCap.Butt,
                    )
                    is PdfOp.Rect -> drawRoundRect(
                        color = Color(op.argb),
                        topLeft = Offset(op.x * scale, op.y * scale),
                        size = Size(op.w * scale, op.h * scale),
                        cornerRadius = CornerRadius(op.radius * scale),
                        style = Stroke(width = op.strokeWidth * scale, join = StrokeJoin.Miter),
                    )
                    is PdfOp.Polyline -> drawPdfPolyline(op, scale)
                    is PdfOp.Polygon -> drawPdfPolygon(op, scale)
                    is PdfOp.Image -> images[op.png]?.let { bitmap ->
                        drawImage(
                            image = bitmap,
                            dstOffset = IntOffset((op.x * scale).roundToInt(), (op.y * scale).roundToInt()),
                            dstSize = IntSize((op.w * scale).roundToInt(), (op.h * scale).roundToInt()),
                        )
                    }
                }
            }
        }
    }
}

private fun DrawScope.drawPdfText(op: PdfOp.Text, scale: Float, measurer: TextMeasurer, fontFamily: FontFamily) {
    val style = TextStyle(
        color = Color(op.argb),
        fontFamily = fontFamily,
        fontWeight = op.weight.toFontWeight(),
        fontSize = (op.size * scale).toSp(),
        fontFeatureSettings = PDF_FONT_FEATURES,
    )
    val layout = measurer.measure(op.text, style, softWrap = false, maxLines = 1)
    val left = if (op.alignRight) op.x * scale - layout.getLineRight(0) else op.x * scale
    // Compose places text by its top; the op gives the baseline.
    drawText(layout, topLeft = Offset(left, op.baseline * scale - layout.firstBaseline))
}

private fun DrawScope.drawPdfPolygon(op: PdfOp.Polygon, scale: Float) {
    val p = op.points
    if (p.size < 6) return
    val path = Path().apply {
        moveTo(p[0] * scale, p[1] * scale)
        var i = 2
        while (i + 1 < p.size) {
            lineTo(p[i] * scale, p[i + 1] * scale)
            i += 2
        }
        close()
    }
    drawPath(path, Color(op.argb))
}

private fun DrawScope.drawPdfPolyline(op: PdfOp.Polyline, scale: Float) {
    val p = op.points
    if (p.size < 4) return
    val path = Path().apply {
        moveTo(p[0] * scale, p[1] * scale)
        var i = 2
        while (i + 1 < p.size) {
            lineTo(p[i] * scale, p[i + 1] * scale)
            i += 2
        }
    }
    drawPath(path, Color(op.argb), style = Stroke(width = op.width * scale, join = StrokeJoin.Miter))
}

private fun PdfWeight.toFontWeight(): FontWeight = when (this) {
    PdfWeight.REGULAR -> FontWeight.Normal
    PdfWeight.SEMIBOLD -> FontWeight.SemiBold
    PdfWeight.BOLD -> FontWeight.Bold
    PdfWeight.EXTRABOLD -> FontWeight.ExtraBold
}

/** The four Nunito weights the PDF embeds. */
@Composable
private fun rememberPdfFontFamily(): FontFamily {
    val regular = Font(Res.font.nunito_regular, weight = FontWeight.Normal)
    val semiBold = Font(Res.font.nunito_semibold, weight = FontWeight.SemiBold)
    val bold = Font(Res.font.nunito_bold, weight = FontWeight.Bold)
    val extraBold = Font(Res.font.nunito_extrabold, weight = FontWeight.ExtraBold)
    return remember(regular, semiBold, bold, extraBold) { FontFamily(regular, semiBold, bold, extraBold) }
}

/** Decodes each distinct PNG once; null for bytes that are not a readable image (the engines skip those too). */
private class PngBitmapCache {
    private val entries = mutableListOf<Pair<ByteArray, ImageBitmap?>>()

    @OptIn(ExperimentalResourceApi::class)
    fun get(png: ByteArray): ImageBitmap? {
        entries.firstOrNull { it.first.contentEquals(png) }?.let { return it.second }
        val bitmap = try {
            png.decodeToImageBitmap()
        } catch (_: Throwable) {
            null
        }
        entries += png to bitmap
        return bitmap
    }
}
