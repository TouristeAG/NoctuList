package com.eventmanager.app.utils.guestlistpdf

import kotlin.math.pow
import kotlin.math.roundToInt
import kotlinx.serialization.Serializable

/** A colour theme of the guest list PDF. Colours are "#RRGGBB". Custom themes are stored on the device. */
@Serializable
data class GuestListPdfTheme(
    val id: String,
    val name: String,
    val background: String,
    val title: String,
    val text: String,
    val accent: String,
    val lines: String,
    val topo: String,
)

object GuestListPdfThemes {
    const val LIGHT_ID = "light"
    const val DARK_ID = "dark"
    const val MAX_CUSTOM_THEMES = 20
    const val MAX_NAME_LENGTH = 30

    /** The light theme colours, also the repair values for invalid colours. Renders as [GuestListPdfPalette.Light]. */
    val lightBase = GuestListPdfTheme(
        id = LIGHT_ID, name = "Clair",
        background = "#FFFFFF", title = "#151B23", text = "#151B23",
        accent = "#E84A2A", lines = "#BECBD8", topo = "#4F7FA8",
    )

    /** Renders as [GuestListPdfPalette.Dark]. */
    val darkBase = GuestListPdfTheme(
        id = DARK_ID, name = "Sombre",
        background = "#0A1018", title = "#DCE7F3", text = "#DCE7F3",
        accent = "#FFB59F", lines = "#334353", topo = "#A8D2F3",
    )

    private val HEX = Regex("#?[0-9A-Fa-f]{6}")

    fun isBuiltIn(themeId: String): Boolean = themeId == LIGHT_ID || themeId == DARK_ID

    /** "#RRGGBB" or "RRGGBB", any case, as an opaque ARGB colour; null otherwise. */
    fun parseHex(raw: String): Int? {
        val value = raw.trim()
        if (!HEX.matches(value)) return null
        return (0xFF000000.toInt()) or value.removePrefix("#").toInt(16)
    }

    /** "#RRGGBB", upper case; the alpha channel is ignored. */
    fun toHex(argb: Int): String = "#" + (argb and 0xFFFFFF).toString(16).uppercase().padStart(6, '0')

    /** Relative luminance (WCAG) below 0.4. */
    fun isDark(backgroundArgb: Int): Boolean {
        fun channel(shift: Int): Double {
            val c = ((backgroundArgb shr shift) and 0xFF) / 255.0
            return if (c <= 0.04045) c / 12.92 else ((c + 0.055) / 1.055).pow(2.4)
        }
        val luminance = 0.2126 * channel(16) + 0.7152 * channel(8) + 0.0722 * channel(0)
        return luminance < 0.4
    }

    /** Built-in themes keep their exact palettes; a custom theme is derived; an unknown id gives the light palette. */
    fun palette(themeId: String, custom: List<GuestListPdfTheme>): GuestListPdfPalette = when (themeId) {
        LIGHT_ID -> GuestListPdfPalette.Light
        DARK_ID -> GuestListPdfPalette.Dark
        else -> custom.firstOrNull { it.id == themeId }?.let(::derive) ?: GuestListPdfPalette.Light
    }

    /**
     * Spec § 11. A theme with exactly the six colours of Light or Dark (an untouched copy) renders
     * with that built-in palette. Otherwise: secondary text 18 % and subtle text 38 % towards the
     * background, thin lines at 45 %, four topography colours.
     */
    fun derive(theme: GuestListPdfTheme): GuestListPdfPalette {
        if (sameColours(theme, lightBase)) return GuestListPdfPalette.Light
        if (sameColours(theme, darkBase)) return GuestListPdfPalette.Dark
        val background = colour(theme.background, lightBase.background)
        val text = colour(theme.text, lightBase.text)
        val accent = colour(theme.accent, lightBase.accent)
        val lines = colour(theme.lines, lightBase.lines)
        val topo = colour(theme.topo, lightBase.topo)
        val topoFactor = if (isDark(background)) 0.6f else 0.75f
        return GuestListPdfPalette(
            background = background,
            title = colour(theme.title, lightBase.title),
            text = text,
            muted = mix(text, background, 0.18f),
            subtle = mix(text, background, 0.38f),
            line = withAlpha(lines, 0.45f),
            lineStrong = lines,
            primary = accent,
            topo = listOf(
                withAlpha(accent, 0.30f * topoFactor),
                withAlpha(topo, 0.34f * topoFactor),
                withAlpha(accent, 0.22f * topoFactor),
                withAlpha(topo, 0.42f * topoFactor),
            ),
        )
    }

    /** Same colours under a new id and name (trimmed, at most 30 characters). */
    fun copyOf(source: GuestListPdfTheme, newId: String, name: String): GuestListPdfTheme =
        source.copy(id = newId, name = cleanName(name))

    fun cleanName(raw: String): String = raw.trim().take(MAX_NAME_LENGTH).trim()

    /** Each invalid colour replaced by the light theme one; valid colours written "#RRGGBB". */
    fun repaired(theme: GuestListPdfTheme): GuestListPdfTheme = theme.copy(
        background = toHex(colour(theme.background, lightBase.background)),
        title = toHex(colour(theme.title, lightBase.title)),
        text = toHex(colour(theme.text, lightBase.text)),
        accent = toHex(colour(theme.accent, lightBase.accent)),
        lines = toHex(colour(theme.lines, lightBase.lines)),
        topo = toHex(colour(theme.topo, lightBase.topo)),
    )

    private fun sameColours(a: GuestListPdfTheme, b: GuestListPdfTheme): Boolean {
        fun colours(t: GuestListPdfTheme) = listOf(t.background, t.title, t.text, t.accent, t.lines, t.topo).map(::parseHex)
        val ca = colours(a)
        return null !in ca && ca == colours(b)
    }

    private fun colour(raw: String, fallback: String): Int = parseHex(raw) ?: parseHex(fallback)!!

    /** [from] moved [amount] of the way towards [to], opaque. */
    private fun mix(from: Int, to: Int, amount: Float): Int {
        fun channel(shift: Int): Int {
            val a = (from shr shift) and 0xFF
            val b = (to shr shift) and 0xFF
            return (a + (b - a) * amount).roundToInt().coerceIn(0, 255)
        }
        return (0xFF shl 24) or (channel(16) shl 16) or (channel(8) shl 8) or channel(0)
    }

    private fun withAlpha(argb: Int, alpha: Float): Int =
        ((alpha * 255f).roundToInt().coerceIn(0, 255) shl 24) or (argb and 0xFFFFFF)
}
