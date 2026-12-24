package com.eventmanager.app.ui.components.richdoc

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.portal.info.InfoAlign
import com.eventmanager.app.portal.info.InfoBlock
import com.eventmanager.app.portal.info.InfoCell
import com.eventmanager.app.portal.info.InfoDoc
import com.eventmanager.app.portal.info.InfoList
import com.eventmanager.app.portal.info.InfoRun
import com.eventmanager.app.ui.components.settings.benefits.BenefitsInfoEditorContent
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the benefits editor. Set RICHDOC_RENDER_DIR to keep the pictures. */
@OptIn(ExperimentalComposeUiApi::class)
class RichDocEditorRenderTest {
    private fun p(vararg runs: InfoRun, list: InfoList = InfoList.NONE, align: InfoAlign = InfoAlign.L) =
        InfoBlock(align = align, list = list, runs = runs.toList())

    private fun cell(text: String, b: Boolean = false) = InfoCell(listOf(p(InfoRun(text, b = b))))

    private val sample = InfoDoc(
        blocks = listOf(
            p(InfoRun("Avantages bénévoles", b = true, size = 28), align = InfoAlign.C),
            p(
                InfoRun("Chaque shift donne droit à une "),
                InfoRun("entrée gratuite", b = true),
                InfoRun(" pour la soirée de ton choix et à un rabais au bar. "),
                InfoRun("Valable toute la saison.", color = "#d33d1b"),
            ),
            p(InfoRun("Ce qui compte", b = true, size = 20)),
            p(InfoRun("Arriver à l'heure au début du shift"), list = InfoList.BULLET),
            p(InfoRun("Prévenir si tu ne peux pas venir"), list = InfoList.BULLET),
            p(InfoRun("Plus d'infos sur "), InfoRun("noctuliste.ch", link = "https://noctuliste.ch")),
            InfoBlock(
                t = InfoBlock.TABLE,
                header = true,
                widths = listOf(0.3f, 0.3f, 0.4f),
                rows = listOf(
                    listOf(cell("Rang", true), cell("Entrée", true), cell("Rabais", true)),
                    listOf(cell("Nova"), cell("+1"), cell("50 %")),
                    listOf(cell("Orion"), cell("+2"), cell("50 %")),
                ),
            ),
            p(InfoRun("Merci pour ton engagement !", i = true)),
        ),
    )

    private fun paint(name: String, width: Int, height: Int, dark: Boolean) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        val context = PlatformContext(Files.createTempDirectory("richdoc-render").toFile())
        try {
            val image = ImageComposeScene(width, height, Density(1f)) {
                CompositionLocalProvider(LocalPlatformContext provides context) {
                    EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        Surface(Modifier.fillMaxSize(), color = MaterialTheme.colorScheme.background) {
                            BenefitsInfoEditorContent(initial = sample, onSave = {}, onDismiss = {})
                        }
                    }
                }
            }.use { scene ->
                (0..10).forEach { scene.render(it * 100_000_000L) }
                scene.render(1_050_000_000L)
            }
            val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            System.getenv("RICHDOC_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
            assertTrue(bytes.size > 10_000, "$name looks empty")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun rendersEditorDesktopAndPhone() {
        paint("benefits-editor-desktop", 1280, 800, dark = false)
        paint("benefits-editor-desktop-dark", 1280, 800, dark = true)
        paint("benefits-editor-phone", 390, 844, dark = false)
    }
}
