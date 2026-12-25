package com.eventmanager.app.ui.theme

import androidx.compose.material3.Typography
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp

/**
 * The app's one type scale, all in [family] (Nunito at runtime). Weights are part of each role,
 * so screens pick a role and add nothing; numbers in display and headline roles are tabular.
 * Spec: docs/superpowers/specs/2026-12-25-typography-harmonization-design.md
 */
fun noctuTypography(family: FontFamily): Typography {
    fun role(size: TextUnit, line: TextUnit, weight: FontWeight, tabular: Boolean = false, spacing: TextUnit = 0.sp) = TextStyle(
        fontFamily = family,
        fontWeight = weight,
        fontSize = size,
        lineHeight = line,
        letterSpacing = spacing,
        fontFeatureSettings = if (tabular) "tnum" else null,
    )
    val pageTitle = role(28.sp, 36.sp, FontWeight.Bold, tabular = true)
    return Typography(
        displayLarge = role(64.sp, 72.sp, FontWeight.Bold, tabular = true),
        displayMedium = role(48.sp, 56.sp, FontWeight.Bold, tabular = true),
        displaySmall = role(34.sp, 40.sp, FontWeight.Bold, tabular = true),
        headlineLarge = pageTitle,
        headlineMedium = pageTitle,
        headlineSmall = role(24.sp, 32.sp, FontWeight.Bold, tabular = true),
        titleLarge = role(22.sp, 28.sp, FontWeight.Bold),
        titleMedium = role(17.sp, 24.sp, FontWeight.SemiBold),
        titleSmall = role(15.sp, 20.sp, FontWeight.SemiBold),
        bodyLarge = role(16.sp, 24.sp, FontWeight.Normal),
        bodyMedium = role(14.sp, 20.sp, FontWeight.Normal),
        bodySmall = role(13.sp, 18.sp, FontWeight.Normal),
        labelLarge = role(14.sp, 20.sp, FontWeight.SemiBold, spacing = 0.1.sp),
        labelMedium = role(13.sp, 16.sp, FontWeight.SemiBold, spacing = 0.2.sp),
        labelSmall = role(12.sp, 16.sp, FontWeight.Medium, spacing = 0.3.sp),
    )
}

/**
 * A display role at a size picked for the device (door verdict word, board clock, counters):
 * same Nunito, Bold and tabular figures as the display roles, only the size changes. The one
 * allowed way to set a size outside this file.
 */
@androidx.compose.runtime.Composable
fun scaledDisplay(size: TextUnit): TextStyle =
    androidx.compose.material3.MaterialTheme.typography.displayLarge.copy(fontSize = size, lineHeight = size * 1.1f)
