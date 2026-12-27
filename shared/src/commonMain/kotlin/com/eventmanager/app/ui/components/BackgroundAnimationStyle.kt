package com.eventmanager.app.ui.components

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance

object BackgroundAnimationStyle {
    const val NONE = "none"
    const val ARCHES = "arches"
    const val TOPOGRAPHIC = "topographic"

    fun fromStored(value: String?): String = when (value) {
        NONE, ARCHES, TOPOGRAPHIC -> value
        else -> ARCHES
    }

    fun isEnabled(style: String): Boolean = style != NONE

    fun defaultOpacity(style: String): Float = when (style) {
        TOPOGRAPHIC -> 0.45f
        ARCHES -> 1.0f
        else -> 1.0f
    }
}

enum class BackgroundAnimationSettingsTarget {
    Admin,
    Billeterie,
    Pos,
    Cloakroom,
    PhotoBooth,
}

internal data class BackgroundLineColors(
    val primary: Color,
    val secondary: Color,
    val tertiary: Color,
    val surfaceVariant: Color,
    /**
     * Skia and AGSL runtime shaders must return premultiplied colors. The light topographic
     * look was tuned on straight colors (which lighten the white surface), so only the dark
     * palette asks for premultiplication. CPU fallbacks always use these colors as they are.
     */
    val premultiplyInShader: Boolean = false,
)

internal fun backgroundTopographicLineColors(
    isDesktop: Boolean,
    colorScheme: androidx.compose.material3.ColorScheme,
): BackgroundLineColors {
    if (colorScheme.surface.luminance() < 0.5f) {
        return backgroundTopographicDarkLineColors(colorScheme)
    }
    return if (isDesktop) {
        BackgroundLineColors(
            primary = colorScheme.primary.copy(alpha = 0.48f),
            secondary = colorScheme.secondary.copy(alpha = 0.42f),
            tertiary = colorScheme.tertiary.copy(alpha = 0.38f),
            surfaceVariant = colorScheme.primary.copy(alpha = 0.34f),
        )
    } else {
        BackgroundLineColors(
            primary = colorScheme.primary.copy(alpha = 0.52f),
            secondary = colorScheme.secondary.copy(alpha = 0.46f),
            tertiary = colorScheme.tertiary.copy(alpha = 0.40f),
            surfaceVariant = colorScheme.primary.copy(alpha = 0.36f),
        )
    }
}

/**
 * Dark topographic palette: the app's blues with salmon on one band out of four.
 * Alphas reproduce, at the default 45 % layer opacity, the same line-to-surface color
 * difference per band as the light mode (CIE76 dE about 14, 6, 5 and 9).
 */
internal fun backgroundTopographicDarkLineColors(
    colorScheme: androidx.compose.material3.ColorScheme,
): BackgroundLineColors = BackgroundLineColors(
    primary = colorScheme.secondary.copy(alpha = 0.34f),
    secondary = colorScheme.outline.copy(alpha = 0.20f),
    tertiary = colorScheme.onSurface.copy(alpha = 0.12f),
    surfaceVariant = colorScheme.primary.copy(alpha = 0.21f),
    premultiplyInShader = true,
)

internal fun backgroundLineColors(isDesktop: Boolean, colorScheme: androidx.compose.material3.ColorScheme): BackgroundLineColors {
    return if (isDesktop) {
        BackgroundLineColors(
            primary = colorScheme.primary.copy(alpha = 0.11f),
            secondary = colorScheme.secondary.copy(alpha = 0.09f),
            tertiary = colorScheme.tertiary.copy(alpha = 0.07f),
            surfaceVariant = colorScheme.surfaceVariant.copy(alpha = 0.05f),
        )
    } else {
        BackgroundLineColors(
            primary = colorScheme.primary.copy(alpha = 0.15f),
            secondary = colorScheme.secondary.copy(alpha = 0.12f),
            tertiary = colorScheme.tertiary.copy(alpha = 0.10f),
            surfaceVariant = colorScheme.surfaceVariant.copy(alpha = 0.08f),
        )
    }
}

internal fun BackgroundLineColors.forIndex(index: Int): Color = when (index % 4) {
    0 -> primary
    1 -> secondary
    2 -> tertiary
    else -> surfaceVariant
}
