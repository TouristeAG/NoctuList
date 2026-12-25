package com.eventmanager.app.ui.components.guestform

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.withEntryVenues
import com.eventmanager.app.data.models.withListVenues
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.admin.LocalAdminSheetOverride
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the guest add and edit windows. Set GUEST_EDITOR_RENDER_DIR to keep the pictures. */
class GuestEditorRenderTest {
    private val venues = listOf(VenueEntity(name = "Grand Salon"), VenueEntity(name = "Cave"), VenueEntity(name = "Terrasse"))
    private val names = venues.map { it.name }
    private val accesses = listOf(
        VenueAccess("a1", "Grand Salon", "Backstage"),
        VenueAccess("a2", "Grand Salon", "Loge"),
        VenueAccess("a3", "Cave", "Backstage"),
    )
    private val permanent = Guest(
        name = "Camille Rochat",
        email = "camille@exemple.ch",
        phoneNumber = "+41 78 220 61 04",
        invitations = 2,
        venueName = "BOTH",
        notes = "Graphiste des affiches 2026.",
        barDiscountPercent = 15,
    ).withEntryVenues(listOf("Grand Salon", "Cave"), names)
    private val temporary = Guest(
        name = "Mia Dubois",
        invitations = 1,
        venueName = "BOTH",
        notes = "Batteuse du groupe.",
        isTemporaryGuest = true,
        temporaryArtistName = "Collectif Nébula",
        temporaryEventDate = 1_767_312_000_000L,
        temporaryContactPhone = "+41 79 431 08 52",
        temporaryContactEmail = "booking@nebula.ch",
        temporaryAccessIds = "a1,a3",
        barDiscountPercent = 20,
    ).withListVenues(listOf("Grand Salon", "Cave"), names)

    private fun render(name: String, width: Int = 1200, height: Int = 900, sheet: Boolean = false, dark: Boolean = false, content: @Composable () -> Unit) {
        val context = PlatformContext(Files.createTempDirectory("guest-editor-render").toFile())
        val image = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminSheetOverride provides sheet) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surfaceContainer)) { content() }
                }
            }
        }.use { scene ->
            (0..20).forEach { scene.render(it * 100_000_000L) }
            scene.render(2_100_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("GUEST_EDITOR_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 8_000, "$name looks empty")
    }

    @Test
    fun windows() {
        render("add-permanent") {
            GuestAddDialog(venues, {}, { _, _, _ -> }, {}, profilePhotosEnabled = true, barDiscountEnabled = true, temporaryFeaturesEnabled = true, venueAccesses = accesses, onSendSignupForm = {}, portalAccessToggle = true)
        }
        render("add-temporary") {
            GuestAddDialog(venues, {}, { _, _, _ -> }, {}, profilePhotosEnabled = true, barDiscountEnabled = true, temporaryFeaturesEnabled = true, venueAccesses = accesses, guestFormsEnabled = true, initialTab = 1)
        }
        render("edit-permanent") {
            GuestEditDialog(permanent, venues, {}, {}, profilePhotosEnabled = true, barDiscountEnabled = true, temporaryFeaturesEnabled = true, venueAccesses = accesses)
        }
        render("edit-temporary") {
            GuestEditDialog(temporary, venues, {}, {}, barDiscountEnabled = true, temporaryFeaturesEnabled = true, venueAccesses = accesses)
        }
        render("edit-temporary-dark", dark = true) {
            GuestEditDialog(temporary, venues, {}, {}, barDiscountEnabled = true, temporaryFeaturesEnabled = true, venueAccesses = accesses)
        }
        render("phone-add-temporary", width = 400, height = 860, sheet = true) {
            GuestAddDialog(venues, {}, { _, _, _ -> }, {}, barDiscountEnabled = true, temporaryFeaturesEnabled = true, venueAccesses = accesses, initialTab = 1)
        }
        render("phone-edit-permanent", width = 400, height = 860, sheet = true) {
            GuestEditDialog(permanent, venues, {}, {}, profilePhotosEnabled = true, barDiscountEnabled = true, temporaryFeaturesEnabled = true)
        }
        render("sheets-backend-add", height = 900) {
            GuestAddDialog(venues, {}, { _, _, _ -> }, {}, barDiscountEnabled = false, temporaryFeaturesEnabled = false)
        }
    }
}
