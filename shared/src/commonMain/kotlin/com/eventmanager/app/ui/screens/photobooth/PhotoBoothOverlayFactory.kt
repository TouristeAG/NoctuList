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
import androidx.compose.ui.graphics.toArgb
import androidx.compose.ui.graphics.toPixelMap
import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.drawText
import androidx.compose.ui.platform.LocalFontFamilyResolver
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.TextUnitType
import com.eventmanager.app.data.sync.AppLogger
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.photobooth.PhotoBoothMode
import com.eventmanager.app.photobooth.PhotoFrame
import com.eventmanager.app.photobooth.PhotoFrameOps
import com.eventmanager.app.photobooth.PhotoOverlays
import com.eventmanager.app.ui.components.settings.certificate.decodeBase64Image
import kotlinx.coroutines.CancellationException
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
        val bitmap = decodeLogo(base64Png) ?: return null
        val frame = pixelsOf(bitmap) ?: return null
        val longEdge = maxOf(frame.width, frame.height)
        if (longEdge <= maxEdge) return frame
        val w = maxOf(1, (frame.width.toLong() * maxEdge / longEdge).toInt())
        val h = maxOf(1, (frame.height.toLong() * maxEdge / longEdge).toInt())
        return PhotoFrameOps.scaleWithAlpha(frame, w, h)
    }

    /** A logo longer than this (base64 characters) is refused before anything is decoded. */
    const val MAX_LOGO_BASE64 = 8_000_000

    /** A logo wider or taller than this (pixels) is refused before its pixels are decoded. */
    const val MAX_LOGO_SIDE = 4096

    private val PNG_SIGNATURE = byteArrayOf(0x89.toByte(), 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A)

    /**
     * Decodes a registered PNG once the size is known to be reasonable. The dimensions come from the PNG header, so a
     * huge picture is never decoded. Anything that is not a readable PNG gives null (decodeBase64Image itself
     * returns null for undecodable bytes, it never throws).
     */
    private fun decodeLogo(base64Png: String): ImageBitmap? {
        if (base64Png.length > MAX_LOGO_BASE64) return null
        val raw = base64Png.trim().substringAfter("base64,")
        if (raw.isEmpty()) return null
        val head = try {
            java.util.Base64.getMimeDecoder().decode(raw.take(64))
        } catch (_: IllegalArgumentException) {
            // A cut in the middle of a 4-character group: decode a prefix that ends on one.
            runCatching { java.util.Base64.getMimeDecoder().decode(raw.take(48)) }.getOrNull() ?: return null
        }
        if (head.size < 24 || !head.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE)) return null
        fun int(at: Int) = ((head[at].toInt() and 0xFF) shl 24) or ((head[at + 1].toInt() and 0xFF) shl 16) or
            ((head[at + 2].toInt() and 0xFF) shl 8) or (head[at + 3].toInt() and 0xFF)
        val w = int(16)
        val h = int(20)
        if (w !in 1..MAX_LOGO_SIDE || h !in 1..MAX_LOGO_SIDE) return null
        return decodeBase64Image(base64Png)
    }

    /** The logo as [logoFrame] gives it, for the booth: a refusal or any failure is "no logo" and never an exception. */
    internal fun logoFrameOrNull(base64Png: String): PhotoFrame? {
        if (base64Png.isBlank()) return null
        return try {
            logoFrame(base64Png)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            AppLogger.w(LOG_TAG, "The logo could not be prepared (${e::class.simpleName})")
            null
        } catch (e: OutOfMemoryError) {
            AppLogger.w(LOG_TAG, "The logo could not be prepared (${e::class.simpleName})")
            null
        }
    }

    internal const val LOG_TAG = "PhotoBooth"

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
            // Pixels, whatever the screen: the bitmap is drawn at density 1.
            density = Density(1f, 1f),
            layoutDirection = LayoutDirection.Ltr,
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
            argb[y * w + x] = c.toArgb()
        }
        return PhotoFrame(w, h, argb)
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
 * The overlays of every mode at once, for the booth: the logo is decoded once, the caption drawn once per ink colour
 * and size. A mode whose build fails gets no overlays (one log line with the number of failures); a logo that is
 * refused or broken is no logo.
 */
fun photoOverlaysForAllModes(
    config: PhotoBoothConfig,
    logoBase64: String,
    darkStrip: Boolean,
    measurer: TextMeasurer,
    style: TextStyle = TextStyle.Default,
): Map<PhotoBoothMode, PhotoOverlays> {
    val logo = if (config.logo) PhotoBoothOverlayFactory.logoFrameOrNull(logoBase64) else null
    val captions = HashMap<Pair<Boolean, Int>, PhotoFrame?>()
    var failed = 0
    val result = PhotoBoothMode.entries.associateWith { mode ->
        try {
            val caption = if (mode == PhotoBoothMode.SINGLE || config.caption.isBlank()) null else {
                val key = captionKey(mode, darkStrip)
                captions.getOrPut(key) { PhotoBoothOverlayFactory.captionFrame(config.caption, measurer, key.first, key.second, style) }
            }
            PhotoOverlays(logo, caption)
        } catch (e: CancellationException) {
            throw e
        } catch (e: Exception) {
            failed++
            PhotoOverlays()
        }
    }
    if (failed > 0) AppLogger.w(PhotoBoothOverlayFactory.LOG_TAG, "Overlays could not be built for $failed modes")
    return result
}

// Drawn at about the size it is printed at: the Polaroid footer is far taller than the strip's.
private fun captionKey(mode: PhotoBoothMode, darkStrip: Boolean): Pair<Boolean, Int> =
    (darkStrip && (mode == PhotoBoothMode.STRIP || mode == PhotoBoothMode.GRID)) to (if (mode == PhotoBoothMode.POLAROID) 320 else 160)

/**
 * The overlays of every mode, rebuilt (off the main thread) when the logo option, the caption, the registered logo
 * or the strip colour change. The previous overlays stay in use until the new ones are ready, and when a build fails
 * outright, so a change made while a group is in the booth only reaches the next photo composed.
 */
@Composable
fun rememberPhotoOverlays(config: PhotoBoothConfig, logoBase64: String, darkStrip: Boolean): State<Map<PhotoBoothMode, PhotoOverlays>> {
    val fontResolver = LocalFontFamilyResolver.current
    val style = MaterialTheme.typography.titleMedium
    return produceState(emptyMap(), config.logo, config.caption, logoBase64, darkStrip) {
        try {
            value = withContext(Dispatchers.Default) {
                // Its own measurer, in pixels: two builds never share one.
                val measurer = TextMeasurer(fontResolver, Density(1f, 1f), LayoutDirection.Ltr)
                photoOverlaysForAllModes(config, logoBase64, darkStrip, measurer, style)
            }
        } catch (e: CancellationException) {
            throw e
        } catch (e: Throwable) {
            AppLogger.w(PhotoBoothOverlayFactory.LOG_TAG, "Overlays could not be built (${e::class.simpleName})")
        }
    }
}
