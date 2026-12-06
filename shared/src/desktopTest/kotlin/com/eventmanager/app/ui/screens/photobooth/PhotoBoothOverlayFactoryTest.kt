package com.eventmanager.app.ui.screens.photobooth

import androidx.compose.ui.text.TextMeasurer
import androidx.compose.ui.text.font.createFontFamilyResolver
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.LayoutDirection
import com.eventmanager.app.photobooth.PhotoBoothAppearance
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

    @Suppress("unused") private val keepImport = PhotoBoothAppearance.DEFAULT
}
