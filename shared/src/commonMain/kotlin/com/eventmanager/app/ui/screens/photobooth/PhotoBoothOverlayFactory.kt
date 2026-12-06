package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Canvas
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.CanvasDrawScope
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.ui.components.settings.certificate.decodeBase64Image
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Builds the two pictures the composer prints on the footer: the association's logo and the caption. */
object PhotoBoothOverlayFactory {
    private val INK_ON_LIGHT = Color(0xFF1A1A1A)
    private val INK_ON_DARK = Color(0xFFF2F2F2)

    /**
     * The registered logo with its transparency, reduced to [maxEdge] on its long side and never enlarged; null when
     * there is no logo or it cannot be read.
     */
    fun logoFrame(base64Png: String, maxEdge: Int = 600): PhotoFrame? {
        val bitmap = decodeBase64Image(base64Png) ?: return null
        val frame = pixelsOf(bitmap) ?: return null
        val longEdge = maxOf(frame.width, frame.height)
        if (longEdge <= maxEdge) return frame
        val w = maxOf(1, (frame.width.toLong() * maxEdge / longEdge).toInt())
        val h = maxOf(1, (frame.height.toLong() * maxEdge / longEdge).toInt())
        return PhotoFrameOps.scaleWithAlpha(frame, w, h)
    }

    /**
     * [text] on one line, in ink on a transparent ground, with the typeface of [style]; null when it is blank.
     * Dark ink for a light footer, light ink when [onDark].
     */
    fun captionFrame(
        text: String,
        measurer: TextMeasurer,
        onDark: Boolean,
        heightPx: Int = 96,
        style: TextStyle = TextStyle.Default,
    ): PhotoFrame? {
        val line = text.trim()
        if (line.isEmpty()) return null
        val ink = if (onDark) INK_ON_DARK else INK_ON_LIGHT
        val layout = measurer.measure(
            text = line,
            style = style.copy(fontSize = TextUnit(heightPx * 0.55f, TextUnitType.Sp), color = ink),
            softWrap = false,
            maxLines = 1,
            constraints = Constraints(),
        )
        val width = maxOf(1, layout.size.width)
        val bitmap = ImageBitmap(width, heightPx)
        val density = Density(1f)
        CanvasDrawScope().draw(density, LayoutDirection.Ltr, Canvas(bitmap), Size(width.toFloat(), heightPx.toFloat())) {
            // Centred on the line's own height, so descenders and accents stay inside the frame.
            drawText(layout, color = ink, topLeft = Offset(0f, (heightPx - layout.size.height) / 2f))
        }
        return pixelsOf(bitmap)
    }

    private fun pixelsOf(bitmap: ImageBitmap): PhotoFrame? {
        val w = bitmap.width
        val h = bitmap.height
        if (w <= 0 || h <= 0) return null
        val map = bitmap.toPixelMap()
        val argb = IntArray(w * h)
        for (y in 0 until h) for (x in 0 until w) {
            val c = map[x, y]
            argb[y * w + x] = c.toArgbInt()
        }
        return PhotoFrame(w, h, argb)
    }

    private fun Color.toArgbInt(): Int {
        val a = (alpha * 255f + 0.5f).toInt().coerceIn(0, 255)
        val r = (red * 255f + 0.5f).toInt().coerceIn(0, 255)
        val g = (green * 255f + 0.5f).toInt().coerceIn(0, 255)
        val b = (blue * 255f + 0.5f).toInt().coerceIn(0, 255)
        return (a shl 24) or (r shl 16) or (g shl 8) or b
    }
}

/**
 * The pictures printed with a photo of [mode] under [config]: the logo when the option is on and one is registered,
 * the caption when there is one and the print has a footer for it (not a single photo). [darkStrip] is the camera's
 * black strip; the Polaroid card is white whatever the camera, so it never takes the light ink.
 */
fun photoOverlaysFor(
    config: PhotoBoothConfig,
    logoBase64: String,
    mode: PhotoBoothMode,
    darkStrip: Boolean,
    measurer: TextMeasurer,
    style: TextStyle = TextStyle.Default,
): PhotoOverlays {
    val logo = if (config.logo && logoBase64.isNotBlank()) PhotoBoothOverlayFactory.logoFrame(logoBase64) else null
    val caption = if (mode == PhotoBoothMode.SINGLE || config.caption.isBlank()) null else {
        val onDark = darkStrip && (mode == PhotoBoothMode.STRIP || mode == PhotoBoothMode.GRID)
        // Drawn at about the size it is printed at: the Polaroid footer is far taller than the strip's.
        val heightPx = if (mode == PhotoBoothMode.POLAROID) 320 else 160
        PhotoBoothOverlayFactory.captionFrame(config.caption, measurer, onDark, heightPx, style)
    }
    return PhotoOverlays(logo, caption)
}

/**
 * The overlays of every mode, rebuilt (off the main thread) when the logo option, the caption, the registered logo
 * or the strip colour change. The previous overlays stay in use until the new ones are ready, so a change made while
 * a group is in the booth only reaches the next photo composed.
 */
@Composable
fun rememberPhotoOverlays(config: PhotoBoothConfig, logoBase64: String, darkStrip: Boolean): State<Map<PhotoBoothMode, PhotoOverlays>> {
    val measurer = rememberTextMeasurer()
    val style = MaterialTheme.typography.titleMedium
    return produceState(emptyMap(), config.logo, config.caption, logoBase64, darkStrip) {
        value = withContext(Dispatchers.Default) {
            PhotoBoothMode.entries.associateWith { photoOverlaysFor(config, logoBase64, it, darkStrip, measurer, style) }
        }
    }
}
