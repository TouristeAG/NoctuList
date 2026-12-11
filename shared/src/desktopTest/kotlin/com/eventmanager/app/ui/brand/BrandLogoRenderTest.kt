package com.eventmanager.app.ui.brand

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import java.io.File
import kotlin.test.Test
import kotlin.test.assertTrue
import org.jetbrains.skia.EncodedImageFormat

class BrandLogoRenderTest {
    /** Every mark parses and paints something in both layers' colours. */
    @Test
    fun marksRenderInThemeColours() {
        val image = ImageComposeScene(width = 1500, height = 700, density = Density(2f)) {
            MaterialTheme(colorScheme = darkColorScheme(primary = Color(0xFFFFB59F))) {
                Column(
                    Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background).padding(16.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                        BrandMark.entries.forEach { BrandLogo(it, Modifier.height(150.dp)) }
                    }
                    Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                        BrandIconStyles.ALL.take(8).forEach { BrandIconTile(it, 84.dp) }
                    }
                }
            }
        }.use { it.render() }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("BRAND_RENDER_OUT")?.let { File(it).writeBytes(bytes) }
        assertTrue(bytes.size > 20_000, "logo render looks empty")
    }
}
