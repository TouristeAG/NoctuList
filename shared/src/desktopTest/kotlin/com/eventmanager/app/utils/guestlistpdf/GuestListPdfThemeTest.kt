package com.eventmanager.app.utils.guestlistpdf

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class GuestListPdfThemeTest {
    /** The light and dark palettes as they were before themes existed, copied as literals. */
    private val lightBefore = GuestListPdfPalette(
        background = 0xFFFFFFFF.toInt(),
        title = 0xFF151B23.toInt(),
        text = 0xFF151B23.toInt(),
        muted = 0xFF3D4A57.toInt(),
        subtle = 0xFF667788.toInt(),
        line = 0x3D667788,
        lineStrong = 0xFFBECBD8.toInt(),
        primary = 0xFFE84A2A.toInt(),
        topo = listOf(0x39E84A2A, 0x414F7FA8, 0x2AB35D4A, 0x5078AAD6),
    )
    private val darkBefore = GuestListPdfPalette(
        background = 0xFF0A1018.toInt(),
        title = 0xFFDCE7F3.toInt(),
        text = 0xFFDCE7F3.toInt(),
        muted = 0xFFB9C9D9.toInt(),
        subtle = 0xFF8799AB.toInt(),
        line = 0x388799AB,
        lineStrong = 0xFF334353.toInt(),
        primary = 0xFFFFB59F.toInt(),
        topo = listOf(0x54FFB59F, 0x4DA8D2F3, 0x3DE1B1A7, 0x6B1E658F),
    )

    private fun custom(
        id: String = "c1",
        background: String = "#FFFFFF",
        title: String = "#102030",
        text: String = "#000000",
        accent: String = "#FF0000",
        lines: String = "#0000FF",
        topo: String = "#00FF00",
    ) = GuestListPdfTheme(id, "Test", background, title, text, accent, lines, topo)

    private fun alpha(argb: Int) = (argb ushr 24) and 0xFF
    private fun rgb(argb: Int) = argb and 0xFFFFFF

    @Test fun builtInThemesEqualCurrentPalettes() {
        assertEquals(lightBefore, GuestListPdfPalette.Light)
        assertEquals(darkBefore, GuestListPdfPalette.Dark)
        assertEquals(lightBefore, GuestListPdfThemes.palette(GuestListPdfThemes.LIGHT_ID, emptyList()))
        assertEquals(darkBefore, GuestListPdfThemes.palette(GuestListPdfThemes.DARK_ID, emptyList()))
        // A custom theme can never take over a built-in id.
        assertEquals(darkBefore, GuestListPdfThemes.palette("dark", listOf(custom(id = "dark"))))
    }

    @Test fun unknownThemeIdFallsBackToLight() {
        assertSame(GuestListPdfPalette.Light, GuestListPdfThemes.palette("gone", listOf(custom(id = "c1"))))
        assertSame(GuestListPdfPalette.Light, GuestListPdfThemes.palette("", emptyList()))
        assertEquals(0xFF102030.toInt(), GuestListPdfThemes.palette("c1", listOf(custom(id = "c1"))).title)
    }

    @Test fun parseHexAcceptsWithAndWithoutHashAndRejectsGarbage() {
        assertEquals(0xFFE84A2A.toInt(), GuestListPdfThemes.parseHex("#E84A2A"))
        assertEquals(0xFFE84A2A.toInt(), GuestListPdfThemes.parseHex("e84a2a"))
        assertEquals(0xFFE84A2A.toInt(), GuestListPdfThemes.parseHex("#e84A2a"))
        for (raw in listOf("#12", "rouge", "", "#GGGGGG", "#E84A2A0", "##E84A2A", "#FFF")) {
            assertNull(GuestListPdfThemes.parseHex(raw), "raw=$raw")
        }
        assertEquals("#E84A2A", GuestListPdfThemes.toHex(0xFFE84A2A.toInt()))
        assertEquals("#0A1018", GuestListPdfThemes.toHex(0x0A1018))
    }

    @Test fun deriveFollowsSpecFormulas() {
        val p = GuestListPdfThemes.derive(custom())
        assertEquals(0xFFFFFFFF.toInt(), p.background)
        assertEquals(0xFF102030.toInt(), p.title)
        assertEquals(0xFF000000.toInt(), p.text)
        // Text mixed towards the background: 18 % (0.18 * 255 = 45.9) then 38 % (96.9).
        assertEquals(0xFF2E2E2E.toInt(), p.muted)
        assertEquals(0xFF616161.toInt(), p.subtle)
        assertEquals(0xFF0000FF.toInt(), p.lineStrong)
        // Thin line: the line colour at 45 % opacity (0.45 * 255 = 114.75).
        assertEquals(0x730000FF, p.line)
        assertEquals(0xFFFF0000.toInt(), p.primary)
        // Light background: 30 %, 34 %, 22 %, 42 % times 0.75.
        assertEquals(listOf(0x39FF0000, 0x4100FF00, 0x2AFF0000, 0x5000FF00), p.topo)
    }

    @Test fun deriveUsesLightOrDarkTopoFactorFromBackground() {
        assertFalse(GuestListPdfThemes.isDark(0xFFFFFFFF.toInt()))
        assertTrue(GuestListPdfThemes.isDark(0xFF0A1018.toInt()))
        assertTrue(GuestListPdfThemes.isDark(0xFF000000.toInt()))
        // Mid grey #808080 has a relative luminance of about 0.22: dark.
        assertTrue(GuestListPdfThemes.isDark(0xFF808080.toInt()))
        assertFalse(GuestListPdfThemes.isDark(0xFFBECBD8.toInt()))

        val dark = GuestListPdfThemes.derive(custom(background = "#0A1018"))
        // Dark background: times 0.6 (45.9, 52.02, 33.66, 64.26).
        assertEquals(listOf(46, 52, 34, 64), dark.topo.map(::alpha))
        assertEquals(listOf(0xFF0000, 0x00FF00, 0xFF0000, 0x00FF00), dark.topo.map(::rgb))
        val light = GuestListPdfThemes.derive(custom(background = "#FFFFFF"))
        assertEquals(listOf(57, 65, 42, 80), light.topo.map(::alpha))
    }

    @Test fun deriveNeverThrowsOnIdenticalTextAndBackground() {
        val p = GuestListPdfThemes.derive(custom(background = "#336699", text = "#336699", lines = "#336699"))
        assertEquals(0xFF336699.toInt(), p.muted)
        assertEquals(0xFF336699.toInt(), p.subtle)
        assertEquals(0xFF336699.toInt(), p.background)
    }

    @Test fun invalidThemeColoursAreRepairedFieldByField() {
        val broken = custom(background = "rouge", title = "", text = "#12", accent = "#00AA00", lines = "#GGGGGG", topo = "abcdef")
        val p = GuestListPdfThemes.derive(broken)
        val base = GuestListPdfThemes.lightBase
        assertEquals(GuestListPdfThemes.parseHex(base.background), p.background)
        assertEquals(GuestListPdfThemes.parseHex(base.title), p.title)
        assertEquals(GuestListPdfThemes.parseHex(base.text), p.text)
        assertEquals(0xFF00AA00.toInt(), p.primary)
        assertEquals(GuestListPdfThemes.parseHex(base.lines), p.lineStrong)
        assertEquals(0xABCDEF, rgb(p.topo[1]))

        val repaired = GuestListPdfThemes.repaired(broken)
        assertEquals(
            broken.copy(background = "#FFFFFF", title = "#151B23", text = "#151B23", accent = "#00AA00", lines = "#BECBD8", topo = "#ABCDEF"),
            repaired,
        )
    }

    @Test fun copyKeepsColoursWithNewIdAndName() {
        val copy = GuestListPdfThemes.copyOf(GuestListPdfThemes.darkBase, "c9", "  Mon thème  ")
        assertEquals("c9", copy.id)
        assertEquals("Mon thème", copy.name)
        assertEquals(GuestListPdfThemes.darkBase.background, copy.background)
        assertEquals(GuestListPdfThemes.darkBase.topo, copy.topo)
        assertEquals(30, GuestListPdfThemes.copyOf(custom(), "c2", "x".repeat(50)).name.length)
    }

    @Test fun untouchedCopyOfClairRendersExactlyLikeClair() {
        val copy = GuestListPdfThemes.copyOf(GuestListPdfThemes.lightBase, "c1", "Mon thème")
        assertSame(GuestListPdfPalette.Light, GuestListPdfThemes.derive(copy))
        assertSame(GuestListPdfPalette.Light, GuestListPdfThemes.palette("c1", listOf(copy)))
        // Same colours written in lower case or without "#" are still the same colours.
        assertSame(GuestListPdfPalette.Light, GuestListPdfThemes.derive(copy.copy(accent = "e84a2a")))
    }

    @Test fun untouchedCopyOfSombreRendersExactlyLikeSombre() {
        val copy = GuestListPdfThemes.copyOf(GuestListPdfThemes.darkBase, "c2", "Mon thème")
        assertSame(GuestListPdfPalette.Dark, GuestListPdfThemes.derive(copy))
        assertSame(GuestListPdfPalette.Dark, GuestListPdfThemes.palette("c2", listOf(copy)))
    }

    @Test fun editedCopyUsesDerivation() {
        val edited = GuestListPdfThemes.copyOf(GuestListPdfThemes.lightBase, "c1", "Mon thème").copy(title = "#1E658F")
        val p = GuestListPdfThemes.derive(edited)
        assertEquals(0xFF1E658F.toInt(), p.title)
        // #151B23 moved 18 % and 38 % towards white.
        assertEquals(0xFF3F444B.toInt(), p.muted)
        assertEquals(0xFF6E7277.toInt(), p.subtle)
        assertEquals(0x73BECBD8, p.line)
    }

    @Test fun baseThemesMatchBuiltInPalettes() {
        for ((base, palette) in listOf(
            GuestListPdfThemes.lightBase to GuestListPdfPalette.Light,
            GuestListPdfThemes.darkBase to GuestListPdfPalette.Dark,
        )) {
            assertEquals(palette.background, GuestListPdfThemes.parseHex(base.background), base.id)
            assertEquals(palette.title, GuestListPdfThemes.parseHex(base.title), base.id)
            assertEquals(palette.text, GuestListPdfThemes.parseHex(base.text), base.id)
            assertEquals(palette.primary, GuestListPdfThemes.parseHex(base.accent), base.id)
            assertEquals(palette.lineStrong, GuestListPdfThemes.parseHex(base.lines), base.id)
        }
    }
}
