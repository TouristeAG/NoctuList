package com.eventmanager.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.LocationOn
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.Work
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.settings.SettingsBlock
import com.eventmanager.app.ui.components.settings.SettingsDivider
import com.eventmanager.app.ui.components.settings.SettingsPage
import com.eventmanager.app.ui.components.settings.SettingsRow
import com.eventmanager.app.ui.components.settings.SettingsSwitchRow
import com.eventmanager.app.ui.components.settings.nav.SettingsHome
import com.eventmanager.app.ui.components.settings.nav.SettingsNavInput
import com.eventmanager.app.ui.components.settings.nav.SettingsNavTarget
import com.eventmanager.app.ui.components.settings.nav.SettingsPageId
import com.eventmanager.app.ui.components.settings.nav.buildSettingsNav
import com.eventmanager.app.ui.screens.catalog.CatalogHub
import com.eventmanager.app.ui.screens.catalog.CatalogHubEntry
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the restyled settings pieces. Set CATALOG_RENDER_DIR to keep the pictures. */
@OptIn(ExperimentalComposeUiApi::class)
class SettingsRedesignRenderTest {
    private val groups = buildSettingsNav(
        SettingsNavInput(
            variant = SettingsScreenVariant.Full, isFirebase = true, isDesktop = true,
            photoBoothEnabled = true, onboardingEnabled = true, posEnabled = true,
            cloakroomEnabled = true, guestFormsEnabled = true,
        )
    )

    private fun paint(name: String, width: Int, height: Int, dark: Boolean = false, content: @Composable () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        val context = PlatformContext(Files.createTempDirectory("settings-render").toFile())
        val settings = SettingsManager(context)
        try {
            val image = ImageComposeScene(width, height, Density(1f)) {
                CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminMotion provides false) {
                    EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) {
                            AppBackgroundAnimation(
                                style = settings.getBackgroundAnimationStyle(),
                                opacity = settings.getBackgroundAnimationOpacity(),
                                settingsManager = settings,
                                isDesktop = true,
                            )
                            content()
                        }
                    }
                }
            }.use { scene ->
                (0..10).forEach { scene.render(it * 100_000_000L); Thread.sleep(10) }
                scene.render(1_100_000_000L)
            }
            val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            System.getenv("CATALOG_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
            assertTrue(bytes.size > 10_000, "$name looks empty")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Composable
    private fun DesktopShell() {
        Row(Modifier.fillMaxSize().padding(16.dp), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            DesktopSettingsSidebar(
                groups = groups,
                selected = SettingsNavTarget(SettingsPageId.Catalog),
                expanded = setOf(SettingsPageId.Catalog),
                onToggleExpanded = {}, onSelect = {}, animated = false,
            )
            Column(Modifier.padding(top = 8.dp), verticalArrangement = Arrangement.spacedBy(20.dp)) {
                CatalogHub(
                    listOf(
                        CatalogHubEntry("Types de shifts", "Les postes que les bénévoles peuvent prendre", Icons.Default.Work, 12) {},
                        CatalogHubEntry("Articles de vente", "Ce que le POS propose", Icons.Default.PointOfSale, 48) {},
                        CatalogHubEntry("Lieux", "Les salles de l'association", Icons.Default.LocationOn, 3) {},
                    )
                )
                SettingsPage(title = "Apparence", subtitle = "", showTitle = false) {
                    SettingsBlock(title = "Affichage") {
                        SettingsSwitchRow("Compteur de personnes", null, checked = true, enabled = true, onCheckedChange = {})
                        SettingsDivider()
                        SettingsRow("Langue", "Français", onClick = {})
                    }
                }
            }
        }
    }

    @Test
    fun desktopShell() = paint("settings-desktop", 1400, 900) { DesktopShell() }

    @Test
    fun desktopShellDark() = paint("settings-desktop-dark", 1400, 900, dark = true) { DesktopShell() }

    @Composable
    private fun FieldsPage() {
        Column(Modifier.padding(24.dp).width(640.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
            com.eventmanager.app.ui.components.settings.SettingsPageCard(spacing = 14.dp) {
                androidx.compose.material3.Text("E-mails", style = MaterialTheme.typography.titleMedium)
                com.eventmanager.app.ui.components.settings.SettingsTextField(
                    value = "contact@association.ch", onValueChange = {}, singleLine = true,
                    label = { androidx.compose.material3.Text("Adresse d'envoi") }, modifier = Modifier.fillMaxWidth(),
                )
                SettingsSwitchRow("Compteur de personnes", "Affiché en haut de la billetterie", checked = true, enabled = true, onCheckedChange = {})
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    com.eventmanager.app.ui.components.settings.SettingsButton(onClick = {}) { androidx.compose.material3.Text("Enregistrer") }
                    com.eventmanager.app.ui.components.settings.SettingsOutlinedButton(onClick = {}) { androidx.compose.material3.Text("Tester l'envoi") }
                }
            }
            SettingsBlock(title = "Synchronisation") {
                SettingsRow("Dernière synchronisation", "Il y a 2 minutes", onClick = {})
            }
        }
    }

    @Test
    fun fieldsPage() = paint("settings-fields", 720, 560) { FieldsPage() }

    @Test
    fun fieldsPageDark() = paint("settings-fields-dark", 720, 560, dark = true) { FieldsPage() }

    @Test
    fun phoneHome() = paint("settings-phone-home", 400, 860) {
        SettingsHome(groups = groups, localizationSummary = "Français", onOpen = {}, query = "", onQueryChange = {})
    }
}
