package com.eventmanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.remember
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class TopographicDarkPaletteTest {

    private fun scheme(dark: Boolean): androidx.compose.material3.ColorScheme {
        var result: androidx.compose.material3.ColorScheme? = null
        val context = PlatformContext(Files.createTempDirectory("topo-scheme").toFile())
        ImageComposeScene(width = 8, height = 8) {
            CompositionLocalProvider(LocalPlatformContext provides context) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    result = MaterialTheme.colorScheme
                }
            }
        }.use { it.render() }
        return result!!
    }

    @Test
    fun darkUsesAppBluesWithOneSalmonBandPremultiplied() {
        val dark = scheme(dark = true)
        val colors = backgroundTopographicLineColors(isDesktop = true, colorScheme = dark)
        assertTrue(colors.premultiplyInShader)
        assertEquals(dark.secondary.copy(alpha = 0.34f), colors.primary)
        assertEquals(dark.outline.copy(alpha = 0.20f), colors.secondary)
        assertEquals(dark.onSurface.copy(alpha = 0.12f), colors.tertiary)
        assertEquals(dark.primary.copy(alpha = 0.21f), colors.surfaceVariant)
        val c = colors.primary.shaderComponents(colors.premultiplyInShader)
        // The colour stores alpha in 8 bits (0.34 becomes 87/255), so compare with what it holds.
        assertEquals(colors.primary.red * colors.primary.alpha, c[0], 1e-4f)
        assertEquals(colors.primary.alpha, c[3], 1e-4f)
    }

    @Test
    fun lightKeepsItsCurrentLook() {
        val light = scheme(dark = false)
        val colors = backgroundTopographicLineColors(isDesktop = true, colorScheme = light)
        assertFalse(colors.premultiplyInShader)
        assertEquals(light.primary.copy(alpha = 0.48f), colors.primary)
        val c = colors.primary.shaderComponents(colors.premultiplyInShader)
        assertEquals(colors.primary.red, c[0], 1e-4f)
    }

    /** Real shader render for eyeballing; runs only with TOPO_RENDER_DIR set. */
    @Test
    fun renders() {
        val dir = System.getenv("TOPO_RENDER_DIR")?.let { File(it).apply { mkdirs() } } ?: return
        listOf(false, true).forEach { dark ->
            runBlocking {
                val context = PlatformContext(Files.createTempDirectory("topo-render").toFile())
                val sameThread = coroutineContext[ContinuationInterceptor]!!
                val image = ImageComposeScene(width = 1440, height = 900, density = Density(1f), coroutineContext = sameThread) {
                    CompositionLocalProvider(LocalPlatformContext provides context) {
                        EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                            val settings = remember { SettingsManager(context) }
                            Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                                Box(Modifier.fillMaxSize().alpha(BackgroundAnimationStyle.defaultOpacity(BackgroundAnimationStyle.TOPOGRAPHIC))) {
                                    TopographicBackground(settings, isDesktop = true)
                                }
                            }
                        }
                    }
                }.use { scene ->
                    (0..10).forEach { scene.render(it * 100_000_000L); delay(20) }
                    scene.render(2_000_000_000L)
                }
                File(dir, if (dark) "topo-sombre.png" else "topo-clair.png")
                    .writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
            }
        }
    }
}
