package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.eventmanager.app.photobooth.PhotoBoothConfig
import com.eventmanager.app.photobooth.PhotoBoothMode
import java.awt.image.BufferedImage
import java.io.ByteArrayOutputStream
import java.util.Base64
import javax.imageio.ImageIO
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class PhotoBoothOverlayFactoryTest {
    private val measurer = TextMeasurer(createFontFamilyResolver(), Density(1f), LayoutDirection.Ltr)

    private fun png(w: Int, h: Int, pixel: (Int, Int) -> Int): String {
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until h) for (x in 0 until w) image.setRGB(x, y, pixel(x, y))
        val out = ByteArrayOutputStream()
        ImageIO.write(image, "png", out)
        return Base64.getEncoder().encodeToString(out.toByteArray())
    }

    private val red = 0xFFFF0000.toInt()

    @Test fun aTransparentLogoStaysTransparent() {
        val frame = assertNotNull(PhotoBoothOverlayFactory.logoFrame(png(2, 1) { x, _ -> if (x == 0) 0 else red }))
        assertEquals(2, frame.width); assertEquals(1, frame.height)
        assertEquals(0, frame.argb[0] ushr 24)
        assertEquals(255, frame.argb[1] ushr 24)
        assertEquals(red, frame.argb[1])
    }

    @Test fun aBigLogoIsReducedAndASmallOneIsKept() {
        val big = assertNotNull(PhotoBoothOverlayFactory.logoFrame(png(1200, 300) { _, _ -> red }, maxEdge = 600))
        assertEquals(600, big.width); assertEquals(150, big.height)
        assertTrue(big.argb.all { it == red })
        val small = assertNotNull(PhotoBoothOverlayFactory.logoFrame(png(40, 30) { _, _ -> red }, maxEdge = 600))
        assertEquals(40, small.width); assertEquals(30, small.height)
    }

    @Test fun aLogoThatCannotBeReadGivesNothing() {
        assertNull(PhotoBoothOverlayFactory.logoFrame(""))
        assertNull(PhotoBoothOverlayFactory.logoFrame("not an image"))
    }

    @Test fun aBlankCaptionGivesNothing() {
        assertNull(PhotoBoothOverlayFactory.captionFrame("", measurer, onDark = false))
        assertNull(PhotoBoothOverlayFactory.captionFrame("   ", measurer, onDark = false))
    }

    @Test fun theCaptionIsInkOnATransparentGround() {
        val dark = assertNotNull(PhotoBoothOverlayFactory.captionFrame("Nuit des musées 2026", measurer, onDark = false))
        assertTrue(dark.width > dark.height)
        assertTrue(dark.argb.any { it ushr 24 == 0 })
        assertTrue(dark.argb.any { it == 0xFF1A1A1A.toInt() })
        val light = assertNotNull(PhotoBoothOverlayFactory.captionFrame("Nuit des musées 2026", measurer, onDark = true))
        assertTrue(light.argb.any { it == 0xFFF2F2F2.toInt() })
        // Soft edges keep the ink colour (the faintest pixels only lose precision to 8-bit rounding).
        val odd = dark.argb.filter { it ushr 24 >= 64 && (it and 0xFFFFFF) != 0x1A1A1A }
        assertTrue(odd.all { p -> listOf(16, 8, 0).all { ((p ushr it) and 0xFF) in 0x16..0x1E } }, "odd ${odd.take(5).map { it.toUInt().toString(16) }}")
    }

    private val logo = png(40, 20) { _, _ -> red }
    private val withLogoAndCaption = PhotoBoothConfig(logo = true, caption = "Nuit des musées 2026")

    private fun overlays(config: PhotoBoothConfig, mode: PhotoBoothMode, logoBase64: String = logo, dark: Boolean = false) =
        photoOverlaysFor(config, logoBase64, mode, dark, measurer)

    @Test fun noCaptionOnASinglePhoto() {
        val single = overlays(withLogoAndCaption, PhotoBoothMode.SINGLE)
        assertNotNull(single.logo); assertNull(single.caption)
        listOf(PhotoBoothMode.STRIP, PhotoBoothMode.GRID, PhotoBoothMode.POLAROID).forEach {
            assertNotNull(overlays(withLogoAndCaption, it).caption, "$it")
        }
    }

    @Test fun noLogoWhenTheOptionIsOff() {
        assertNull(overlays(withLogoAndCaption.copy(logo = false), PhotoBoothMode.STRIP).logo)
        assertNull(overlays(withLogoAndCaption, PhotoBoothMode.STRIP, logoBase64 = "").logo)
    }

    @Test fun aBlankCaptionInTheConfigGivesNoCaption() {
        assertNull(overlays(withLogoAndCaption.copy(caption = " "), PhotoBoothMode.STRIP).caption)
    }

    @Test fun theCaptionInkFollowsTheStrip() {
        val onBlack = assertNotNull(overlays(withLogoAndCaption, PhotoBoothMode.STRIP, dark = true).caption)
        assertTrue(onBlack.argb.any { it == 0xFFF2F2F2.toInt() })
        // The Polaroid card is white whatever the camera.
        val polaroid = assertNotNull(overlays(withLogoAndCaption, PhotoBoothMode.POLAROID, dark = true).caption)
        assertTrue(polaroid.argb.any { it == 0xFF1A1A1A.toInt() })
    }


    @Test fun theCaptionIsTheSameSizeOnAnyScreenDensity() {
        val dense = TextMeasurer(createFontFamilyResolver(), Density(2f, 1.3f), LayoutDirection.Ltr)
        val plain = assertNotNull(PhotoBoothOverlayFactory.captionFrame("Nuit des musées 2026", measurer, onDark = false, heightPx = 160))
        val onDense = assertNotNull(PhotoBoothOverlayFactory.captionFrame("Nuit des musées 2026", dense, onDark = false, heightPx = 160))
        assertEquals(plain.width, onDense.width)
        assertEquals(160, onDense.height)
        fun rowHasInk(f: com.eventmanager.app.photobooth.PhotoFrame, y: Int) = (0 until f.width).any { f.argb[y * f.width + it] ushr 24 != 0 }
        assertTrue(!rowHasInk(onDense, 0) && !rowHasInk(onDense, onDense.height - 1))
    }

    @Test fun aHugeLogoIsRefusedWithoutBeingDecoded() {
        assertNull(PhotoBoothOverlayFactory.logoFrame(png(4097, 2) { _, _ -> red }))
        assertNull(PhotoBoothOverlayFactory.logoFrame("A".repeat(PhotoBoothOverlayFactory.MAX_LOGO_BASE64 + 1)))
        assertNotNull(PhotoBoothOverlayFactory.logoFrame(png(4096, 2) { _, _ -> red }))
    }

    @Test fun aLineWrappedLogoPrintsToo() {
        // Base64 cut into 76-character lines. With LF breaks, a count of breaks of 3 modulo 4 used to leave a last
        // unit of one character in the sniffed prefix; the sizes below make sure that case is among them.
        var brokenCaseSeen = false
        for (side in 20..40) {
            val plain = png(side, side) { x, y -> (0xFF shl 24) or (x * 1234567 + y * 7654321) }
            val lines = plain.chunked(76)
            if ((lines.size - 1) % 4 == 3) brokenCaseSeen = true
            for (separator in listOf("\n", "\r\n")) {
                val frame = assertNotNull(PhotoBoothOverlayFactory.logoFrame(lines.joinToString(separator)), "side $side")
                assertEquals(side, frame.width); assertEquals(side, frame.height)
            }
        }
        assertTrue(brokenCaseSeen)
    }

    @Test fun aTruncatedLogoIsNoLogoAndNeverAnException() {
        val full = Base64.getDecoder().decode(png(200, 200) { x, y -> (0xFF shl 24) or (x * 1234567 + y * 7654321) })
        val cut = Base64.getEncoder().encodeToString(full.copyOf(full.size / 2))
        // Whatever the decoder makes of half a PNG, the booth's build never throws and the other modes are intact.
        val config = withLogoAndCaption
        val all = photoOverlaysForAllModes(config, cut, false, measurer)
        assertEquals(PhotoBoothMode.entries.toSet(), all.keys)
        assertNotNull(all.getValue(PhotoBoothMode.STRIP).caption)
        assertNull(PhotoBoothOverlayFactory.logoFrameOrNull("AAAA"))
        assertNull(PhotoBoothOverlayFactory.logoFrameOrNull(Base64.getEncoder().encodeToString(full.copyOf(30))))
    }

    @Test fun theAllModesBuildSharesOneLogoAndKeepsTheRules() {
        val all = photoOverlaysForAllModes(withLogoAndCaption, logo, false, measurer)
        val logos = all.values.mapNotNull { it.logo }
        assertEquals(4, logos.size)
        assertTrue(logos.all { it === logos.first() })
        assertNull(all.getValue(PhotoBoothMode.SINGLE).caption)
        assertNotNull(all.getValue(PhotoBoothMode.POLAROID).caption)
        val dark = photoOverlaysForAllModes(withLogoAndCaption, logo, true, measurer)
        assertTrue(dark.getValue(PhotoBoothMode.STRIP).caption!!.argb.any { it == 0xFFF2F2F2.toInt() })
        assertTrue(dark.getValue(PhotoBoothMode.POLAROID).caption!!.argb.any { it == 0xFF1A1A1A.toInt() })
        assertNull(photoOverlaysForAllModes(withLogoAndCaption.copy(logo = false), logo, false, measurer).getValue(PhotoBoothMode.STRIP).logo)
    }

    private fun jpegBytes(w: Int, h: Int): ByteArray {
        val image = BufferedImage(w, h, BufferedImage.TYPE_INT_RGB)
        for (y in 0 until h) for (x in 0 until w) image.setRGB(x, y, 0xC02020)
        val out = ByteArrayOutputStream(); ImageIO.write(image, "jpg", out); return out.toByteArray()
    }
    private fun b64(bytes: ByteArray) = Base64.getEncoder().encodeToString(bytes)

    @Test fun aJpegLogoPrintsToo() {
        val frame = assertNotNull(PhotoBoothOverlayFactory.logoFrame(b64(jpegBytes(64, 32))))
        assertEquals(64, frame.width); assertEquals(32, frame.height)
        assertTrue(frame.argb.all { it ushr 24 == 255 })
    }

    @Test fun aJpegWhoseHeaderSaysItIsHugeIsRefused() {
        val bytes = jpegBytes(64, 32)
        val sof = (0 until bytes.size - 1).first { (bytes[it].toInt() and 0xFF) == 0xFF && (bytes[it + 1].toInt() and 0xFF) == 0xC0 }
        bytes[sof + 7] = (5000 shr 8).toByte(); bytes[sof + 8] = (5000 and 0xFF).toByte()
        assertNull(PhotoBoothOverlayFactory.logoFrame(b64(bytes)))
        assertNull(PhotoBoothOverlayFactory.logoFrame(b64(jpegBytes(64, 32).copyOf(10))))
    }

    @Test fun aGifLogoIsReadAndAHugeGifIsRefused() {
        val image = BufferedImage(20, 10, BufferedImage.TYPE_INT_ARGB)
        for (y in 0 until 10) for (x in 0 until 20) image.setRGB(x, y, red)
        val out = ByteArrayOutputStream(); ImageIO.write(image, "gif", out)
        val gif = out.toByteArray()
        val frame = assertNotNull(PhotoBoothOverlayFactory.logoFrame(b64(gif)))
        assertEquals(20, frame.width)
        val huge = gif.copyOf(); huge[6] = (5000 and 0xFF).toByte(); huge[7] = (5000 shr 8).toByte()
        assertNull(PhotoBoothOverlayFactory.logoFrame(b64(huge)))
    }

    @Test fun anUnknownFormatNeverThrows() {
        val webpLike = "RIFF".toByteArray() + byteArrayOf(40, 0, 0, 0) + "WEBPVP8 ".toByteArray() + ByteArray(40) { it.toByte() }
        assertNull(PhotoBoothOverlayFactory.logoFrame(b64(webpLike)))
        assertNull(PhotoBoothOverlayFactory.logoFrameOrNull(b64(webpLike)))
        // A string longer than the settings accept, in a format whose size cannot be read from the header.
        assertNull(PhotoBoothOverlayFactory.logoFrame(b64(webpLike + ByteArray(400_000))))
    }
}
