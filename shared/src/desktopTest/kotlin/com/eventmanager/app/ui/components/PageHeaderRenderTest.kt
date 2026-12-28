package com.eventmanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.layout.boundsInRoot
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the shared page header. Pictures go to build/page-header-renders. */
class PageHeaderRenderTest {

    private fun render(name: String, width: Int, height: Int, content: @Composable () -> Unit) {
        var error: Throwable? = null
        val worker = Thread({
            try {
                val context = PlatformContext(Files.createTempDirectory("page-header-render").toFile())
                com.eventmanager.app.data.sync.settingsManagerFor(context).setPageAnimationsEnabled(false)
                val image = ImageComposeScene(width = width, height = height, density = Density(1f)) {
                    CompositionLocalProvider(LocalPlatformContext provides context) {
                        EventManagerTheme(themeMode = ThemeMode.DARK) {
                            androidx.compose.material3.Surface(Modifier.fillMaxSize()) { content() }
                        }
                    }
                }.use { scene ->
                    (0..10).forEach { scene.render(it * 100_000_000L) }
                    scene.render(2_000_000_000L)
                }
                val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
                File(File("build/page-header-renders").apply { mkdirs() }, "$name.png").writeBytes(bytes)
                assertTrue(bytes.size > 2_000, "$name looks empty")
            } catch (t: Throwable) { error = t }
        }, "render-$name").apply { isDaemon = true; start() }
        worker.join(90_000)
        check(!worker.isAlive) { "$name: rendering hung" }
        error?.let { throw it }
    }

    @Test
    fun phoneLongTitleKeepsTheGearOnScreen() {
        var gearRight = Float.MAX_VALUE
        render("phone_back_long_title", 360, 120) {
            PageHeader(
                title = "Vestiaire · Salle principale du sous-sol",
                onBack = {},
                compact = true,
                actions = {
                    IconButton(onClick = {}, modifier = Modifier.onGloballyPositioned { gearRight = it.boundsInRoot().right }) {
                        Icon(Icons.Default.Settings, contentDescription = "Réglages")
                    }
                },
            )
        }
        assertTrue(gearRight <= 360f, "gear pushed off screen: right edge at $gearRight")
    }

    @Test
    fun wideWithoutBack() = render("wide_no_back", 1200, 120) {
        PageHeader(title = "Bénévoles", subtitle = "42 personnes")
    }

    @Test
    fun darkSceneInWhite() = render("dark_white", 360, 120) {
        Box(Modifier.fillMaxSize().background(Color.Black)) {
            PageHeader(title = "Vestiaire · Salle 1", onBack = {}, compact = true, contentColor = Color.White)
        }
    }

    @Test
    fun largeBooth() = render("large_booth", 800, 140) {
        PageHeader(title = "PhotoBooth", onBack = {}, large = true, actions = {
            IconButton(onClick = {}) { Icon(Icons.Default.Settings, contentDescription = null) }
        })
    }
}
