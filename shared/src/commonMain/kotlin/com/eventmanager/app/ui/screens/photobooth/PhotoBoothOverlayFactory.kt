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
import com.eventmanager.app.data.sync.InstitutionLogoStore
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
    fun logoFrame(base64Png: String, maxEdge: Int = 1000): PhotoFrame? {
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

    // Enough of the file for a JPEG's frame header; 87384 base64 characters are 64 KiB.
    private const val SNIFF_BYTES = 65_536
    private const val SNIFF_CHARS = 87_384

    /** What the first bytes of a picture say about its size. */
    private sealed interface Sniffed {
        data class Size(val width: Int, val height: Int) : Sniffed
        data object Unknown : Sniffed
        data object Malformed : Sniffed
    }

    /**
     * Decodes a registered logo once its size is known to be reasonable. PNG, JPEG and GIF say their size in their
     * header, so a huge picture is refused before it is decoded; any other format is decoded only when its base64
     * string is within the size the settings accept, and its decoded size is checked. A refusal logs one reason word.
     */
    private fun decodeLogo(base64Image: String): ImageBitmap? {
        if (base64Image.length > MAX_LOGO_BASE64) return refused("too large")
        val raw = base64Image.trim().substringAfter("base64,")
        if (raw.isEmpty()) return null
        // Line breaks of a wrapped (MIME) string are not base64: counted in the cut, they can leave a last unit of
        // one character, which the decoder refuses.
        val compact = StringBuilder(minOf(raw.length, SNIFF_CHARS))
        for (c in raw) {
            if (compact.length >= SNIFF_CHARS) break
            if (!c.isWhitespace()) compact.append(c)
        }
        val prefix = compact.substring(0, compact.length - compact.length % 4)
        val head = try {
            java.util.Base64.getMimeDecoder().decode(prefix)
        } catch (_: IllegalArgumentException) {
            return refused("unreadable")
        }
        when (val sniffed = sniff(head)) {
            is Sniffed.Size -> if (sniffed.width !in 1..MAX_LOGO_SIDE || sniffed.height !in 1..MAX_LOGO_SIDE) return refused("too large")
            Sniffed.Malformed -> return refused("unreadable")
            Sniffed.Unknown -> if (raw.length > InstitutionLogoStore.MAX_BASE64_LENGTH) return refused("too large")
        }
        val bitmap = decodeBase64Image(base64Image) ?: return refused("unreadable")
        if (bitmap.width > MAX_LOGO_SIDE || bitmap.height > MAX_LOGO_SIDE) return refused("too large")
        return bitmap
    }

    private fun refused(reason: String): ImageBitmap? {
        AppLogger.w(LOG_TAG, "A logo was refused ($reason)")
        return null
    }

    private fun sniff(b: ByteArray): Sniffed {
        fun u8(at: Int) = b[at].toInt() and 0xFF
        fun be16(at: Int) = (u8(at) shl 8) or u8(at + 1)
        fun le16(at: Int) = u8(at) or (u8(at + 1) shl 8)
        fun be32(at: Int) = (u8(at) shl 24) or (u8(at + 1) shl 16) or (u8(at + 2) shl 8) or u8(at + 3)
        if (b.size >= 8 && b.copyOfRange(0, 8).contentEquals(PNG_SIGNATURE)) {
            if (b.size < 24) return Sniffed.Malformed
            return Sniffed.Size(be32(16), be32(20))
        }
        if (b.size >= 10 && b[0] == 'G'.code.toByte() && b[1] == 'I'.code.toByte() && b[2] == 'F'.code.toByte() &&
            b[3] == '8'.code.toByte() && (b[4] == '7'.code.toByte() || b[4] == '9'.code.toByte()) && b[5] == 'a'.code.toByte()
        ) {
            return Sniffed.Size(le16(6), le16(8))
        }
        if (b.size >= 3 && u8(0) == 0xFF && u8(1) == 0xD8 && u8(2) == 0xFF) {
            var pos = 2
            while (true) {
                if (pos + 1 >= b.size) return Sniffed.Unknown
                if (u8(pos) != 0xFF) return Sniffed.Malformed
                val marker = u8(pos + 1)
                if (marker == 0xFF) { pos++; continue }
                pos += 2
                // Markers without a length.
                if (marker == 0xD8 || marker == 0x01 || marker in 0xD0..0xD7) continue
                // The picture's data starts or ends before any frame header: size unknown.
                if (marker == 0xD9 || marker == 0xDA) return Sniffed.Unknown
                if (pos + 1 >= b.size) return Sniffed.Unknown
                val length = be16(pos)
                if (length < 2) return Sniffed.Malformed
                if (marker in 0xC0..0xCF && marker != 0xC4 && marker != 0xC8 && marker != 0xCC) {
                    if (length < 8) return Sniffed.Malformed
                    if (pos + 6 >= b.size) return Sniffed.Unknown
                    return Sniffed.Size(width = be16(pos + 5), height = be16(pos + 3))
                }
                pos += length
            }
        }
        return Sniffed.Unknown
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
    return PhotoOverlays(logo, caption, config.logoPlacement(mode))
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
            PhotoOverlays(logo, caption, config.logoPlacement(mode))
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
    return produceState(emptyMap(), config.logo, config.logoPlacements, config.caption, logoBase64, darkStrip) {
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
