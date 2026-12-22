package com.eventmanager.app.ui.components.admin

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.Email
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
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

/** Paints the admin dialog pieces. Set ADMIN_DIALOGS_RENDER_DIR to keep the pictures. */
class AdminDialogsRenderTest {

    private fun render(
        name: String,
        width: Int = 900,
        height: Int = 640,
        density: Float = 1f,
        dark: Boolean = false,
        sheet: Boolean = false,
        content: @Composable () -> Unit,
    ) {
        val context = PlatformContext(Files.createTempDirectory("dialogs-render").toFile())
        val image = ImageComposeScene(width = width, height = height, density = Density(density)) {
            CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminSheetOverride provides sheet) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(
                                listOf(
                                    MaterialTheme.colorScheme.surface,
                                    MaterialTheme.colorScheme.primaryContainer,
                                    MaterialTheme.colorScheme.surface,
                                ),
                            ),
                        ),
                    ) { content() }
                }
            }
        }.use { scene ->
            (0..20).forEach { scene.render(it * 100_000_000L) }
            scene.render(2_100_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("ADMIN_DIALOGS_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 8_000, "$name looks empty")
    }

    @Composable
    private fun ConfirmSample() {
        AdminConfirmDialog(
            title = "Supprimer 3 shifts ?",
            confirmLabel = "Supprimer",
            onConfirm = {},
            onDismiss = {},
            items = listOf("Léa Martin, Bar", "Noah Keller, Accueil", "Inès Rossi, Vestiaire"),
            danger = true,
        )
    }

    @Composable
    private fun FormSample() {
        AdminDialog(
            onDismissRequest = {},
            title = "Léa Martin",
            subtitle = "Solde 18.50 CHF",
            actions = {
                CancelAction()
                Action("Continuer", onClick = {})
            },
        ) {
            MainSwitch(listOf(true to "Ajouter de l'argent", false to "Retirer de l'argent"), true, {}, Modifier.fillMaxWidth(), segmentWidth = null)
            OutlinedTextField(
                value = "10.00",
                onValueChange = {},
                label = { Text("Montant (CHF)") },
                singleLine = true,
                shape = AdminFieldShape,
                colors = adminTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
            AdminQuickChips(listOf(5, 10, 20, 50), 10, { "$it CHF" }, {})
            OutlinedTextField(
                value = "",
                onValueChange = {},
                label = { Text("Notes (optionnel)") },
                shape = AdminFieldShape,
                colors = adminTextFieldColors(),
                modifier = Modifier.fillMaxWidth(),
            )
        }
    }

    @Test
    fun centred() {
        render("confirm") { ConfirmSample() }
        render("confirm-dark", dark = true) { ConfirmSample() }
        render("form", height = 720) { FormSample() }
        render("form-dark", height = 720, dark = true) { FormSample() }
        render("choice") {
            AdminDialog(onDismissRequest = {}, title = "Ajouter un bénévole", maxWidth = 460.dp) {
                AdminChoiceTile(Icons.Outlined.Edit, "Remplir le profil moi-même", {}, description = "Saisissez les informations maintenant.")
                AdminChoiceTile(Icons.Outlined.Email, "Envoyer un formulaire d'inscription", {}, description = "Le bénévole remplit lui-même ses informations.", tone = AdminTone.Neutral)
            }
        }
        render("buttons") {
            AdminDialog(
                onDismissRequest = {},
                title = "QR code",
                actions = {
                    Action("Envoyé", onClick = {}, state = AdminButtonState.Done)
                    Action("Envoyer", onClick = {}, state = AdminButtonState.Loading)
                    Action("Désactivé", onClick = {}, enabled = false)
                },
            ) {
                Text("Boutons dans leurs trois états.")
            }
        }
        render("success") {
            AdminDialog(onDismissRequest = {}, showClose = false) {
                AdminSuccess(title = "28.50 CHF", detail = "Nouveau solde de Léa Martin", onFinished = {}, holdMillis = 60_000)
            }
        }
    }

    /** Real windows of the app, not samples: they must look like the kit. */
    @Test
    fun realWindows() {
        render("real-account", height = 720) {
            com.eventmanager.app.ui.components.ManualAccountAdjustDialog(
                isCredit = true,
                balance = 18.5,
                currencyCode = "CHF",
                defaultNote = "",
                onDismiss = {},
                onContinue = { _, _ -> },
            )
        }
        render("real-account-debit-dark", height = 720, dark = true) {
            com.eventmanager.app.ui.components.ManualAccountAdjustDialog(
                isCredit = false,
                balance = 18.5,
                currencyCode = "CHF",
                defaultNote = "",
                onDismiss = {},
                onContinue = { _, _ -> },
            )
        }
        render("real-add-volunteer-choice") {
            com.eventmanager.app.ui.components.AddVolunteerChoiceDialog(onFillIn = {}, onSendForm = {}, onDismiss = {})
        }
        render("real-send-choice") {
            com.eventmanager.app.ui.components.TemporaryGuestSendChoiceDialog(
                artistName = "Nora Vale",
                batchSize = 4,
                onChoose = {},
                onDismiss = {},
            )
        }
        render("real-benefits-help", height = 820) {
            com.eventmanager.app.ui.components.BenefitsSystemHelpDialog(onDismiss = {})
        }
        render("real-benefits-help-phone", width = 390, height = 844, density = 1f, sheet = true) {
            com.eventmanager.app.ui.components.BenefitsSystemHelpDialog(onDismiss = {})
        }
    }

    @Test
    fun phoneSheets() {
        render("sheet-form", width = 390, height = 844, density = 1f, sheet = true) { FormSample() }
        render("sheet-confirm-dark", width = 390, height = 844, density = 1f, dark = true, sheet = true) { ConfirmSample() }
    }

    @Test
    fun menu() {
        render("menu", width = 500, height = 360) {
            Box(Modifier.padding(start = 220.dp, top = 30.dp)) {
                AdminMenu(expanded = true, onDismissRequest = {}) {
                    AdminMenuItem("Générer une attestation", {}, icon = Icons.Outlined.Edit)
                    AdminMenuItem("Demander une photo", {}, selected = true)
                    AdminMenuDivider()
                    AdminMenuItem("Supprimer le bénévole", {}, danger = true)
                }
            }
        }
    }
}
