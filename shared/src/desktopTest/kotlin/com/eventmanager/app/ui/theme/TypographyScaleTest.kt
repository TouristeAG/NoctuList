package com.eventmanager.app.ui.theme

import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.sp
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** The app's one type scale (spec 2026-12-25-typography-harmonization). */
class TypographyScaleTest {

    private data class Role(val name: String, val style: TextStyle, val size: TextUnit, val line: TextUnit, val weight: FontWeight, val tnum: Boolean)

    @Test
    fun scaleMatchesSpec() {
        val family = FontFamily.Serif
        val t = noctuTypography(family)
        val roles = listOf(
            Role("displayLarge", t.displayLarge, 64.sp, 72.sp, FontWeight.Bold, true),
            Role("displayMedium", t.displayMedium, 48.sp, 56.sp, FontWeight.Bold, true),
            Role("displaySmall", t.displaySmall, 34.sp, 40.sp, FontWeight.Bold, true),
            Role("headlineLarge", t.headlineLarge, 28.sp, 36.sp, FontWeight.Bold, true),
            Role("headlineMedium", t.headlineMedium, 28.sp, 36.sp, FontWeight.Bold, true),
            Role("headlineSmall", t.headlineSmall, 24.sp, 32.sp, FontWeight.Bold, true),
            Role("titleLarge", t.titleLarge, 22.sp, 28.sp, FontWeight.Bold, false),
            Role("titleMedium", t.titleMedium, 17.sp, 24.sp, FontWeight.SemiBold, false),
            Role("titleSmall", t.titleSmall, 15.sp, 20.sp, FontWeight.SemiBold, false),
            Role("bodyLarge", t.bodyLarge, 16.sp, 24.sp, FontWeight.Normal, false),
            Role("bodyMedium", t.bodyMedium, 14.sp, 20.sp, FontWeight.Normal, false),
            Role("bodySmall", t.bodySmall, 13.sp, 18.sp, FontWeight.Normal, false),
            Role("labelLarge", t.labelLarge, 14.sp, 20.sp, FontWeight.SemiBold, false),
            Role("labelMedium", t.labelMedium, 13.sp, 16.sp, FontWeight.SemiBold, false),
            Role("labelSmall", t.labelSmall, 12.sp, 16.sp, FontWeight.Medium, false),
        )
        roles.forEach { r ->
            assertEquals(r.size, r.style.fontSize, "${r.name} size")
            assertEquals(r.line, r.style.lineHeight, "${r.name} line height")
            assertEquals(r.weight, r.style.fontWeight, "${r.name} weight")
            assertEquals(family, r.style.fontFamily, "${r.name} family")
            assertTrue(r.style.fontSize.value >= 12f, "${r.name} below 12 sp")
            if (r.tnum) assertEquals("tnum", r.style.fontFeatureSettings, "${r.name} tabular figures")
        }
    }
}
