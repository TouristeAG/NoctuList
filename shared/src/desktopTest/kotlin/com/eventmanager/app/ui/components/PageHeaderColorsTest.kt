package com.eventmanager.app.ui.components

import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import com.eventmanager.app.ui.utils.getPhonePortraitTypography
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals

class PageHeaderColorsTest {

    private fun <T> inDarkTheme(read: @androidx.compose.runtime.Composable () -> Pair<T, T>): Pair<T, T> {
        var result: Pair<T, T>? = null
        val context = PlatformContext(Files.createTempDirectory("page-header-colors").toFile())
        ImageComposeScene(width = 10, height = 10, density = Density(1f)) {
            CompositionLocalProvider(LocalPlatformContext provides context) {
                EventManagerTheme(themeMode = ThemeMode.DARK) { result = read() }
            }
        }.use { it.render() }
        return result!!
    }

    /** Android's root has no Surface: the content colour there is black, which vanished on dark screens. */
    @Test
    fun backArrowIsLightOnDarkThemeOutsideASurface() {
        val (tint, expected) = inDarkTheme<Color> {
            var tint = Color.Unspecified
            CompositionLocalProvider(LocalContentColor provides Color.Black) { tint = pageBackTint(Color.Unspecified) }
            tint to MaterialTheme.colorScheme.onSurface
        }
        assertEquals(expected, tint)
    }

    @Test
    fun phonePortraitTitleStaysCloseToTheOld18sp() {
        val (style, expected) = inDarkTheme<TextStyle> { getPhonePortraitTypography() to MaterialTheme.typography.titleMedium }
        assertEquals(expected, style)
    }
}
