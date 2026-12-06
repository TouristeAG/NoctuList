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
}
