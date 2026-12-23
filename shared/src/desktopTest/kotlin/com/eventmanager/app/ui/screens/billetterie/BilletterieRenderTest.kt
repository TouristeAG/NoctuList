package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.data.models.Benefit
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerBenefitStatus
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.screens.BilleterieScanResult
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the billetterie verdicts and scanner. Set BILLETTERIE_RENDER_DIR to keep the pictures. */
class BilletterieRenderTest {

    private fun render(name: String, width: Int, height: Int, dark: Boolean = true, content: @Composable () -> Unit) {
        val context = PlatformContext(Files.createTempDirectory("billetterie-render").toFile())
        val image = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CompositionLocalProvider(LocalPlatformContext provides context) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Box(Modifier.fillMaxSize()) { content() }
                }
            }
        }.use { scene ->
            (0..30).forEach { scene.render(it * 100_000_000L) }
            scene.render(3_500_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("BILLETTERIE_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 8_000, "$name looks empty")
    }

    private val volunteer = Volunteer(name = "Léa Martin", lastNameAbbreviation = "M", email = "", phoneNumber = "", currentRank = VolunteerRank.GALAXIE)
    private val status = VolunteerBenefitStatus(
        volunteerId = volunteer.id,
        rank = VolunteerRank.GALAXIE,
        benefits = Benefit(rank = VolunteerRank.GALAXIE, description = "", freeEntry = true, drinkTokens = 2, barDiscount = 20),
    )
    private val temp = Guest(
        name = "Noah Keller",
        invitations = 0,
        venueName = "Groove",
        isTemporaryGuest = true,
        temporaryArtistName = "Moonlight Trio",
        temporaryVenueName = "Groove",
    )
    private val accesses = listOf(VenueAccess("a", "Groove", "Backstage"), VenueAccess("b", "Groove", "Scène"))

    @Composable
    private fun Verdict(result: BilleterieScanResult, validated: Boolean = false) {
        BilleterieVerdictScreen(
            result = result,
            ticketConfirmed = false,
            jobTypeConfigs = emptyList(),
            offsetHours = 0,
            onConfirmEntry = { _, _ -> },
            onValidateTemporaryGuest = {},
            onScanNext = {},
            onClose = {},
            autoReturnSeconds = 4,
            temporaryValidated = validated,
        )
    }

    @Test
    fun verdicts() {
        render("granted-phone", 400, 860) { Verdict(BilleterieScanResult.FreeEntry(volunteer, status, listOf("Entrée gratuite", "2 boissons", "20 % au bar"))) }
        render("granted-desktop", 1280, 800) { Verdict(BilleterieScanResult.FreeEntry(volunteer, status, listOf("2 boissons", "20 % au bar"))) }
        render("temp-pending-phone", 400, 860) { Verdict(BilleterieScanResult.TemporaryGuestFound(temp, accesses, alreadyValidated = false)) }
        render("temp-pending-desktop", 1280, 800) { Verdict(BilleterieScanResult.TemporaryGuestFound(temp, accesses, alreadyValidated = false)) }
        render("temp-validated-phone", 400, 860) { Verdict(BilleterieScanResult.TemporaryGuestFound(temp, accesses, alreadyValidated = false), validated = true) }
        render("temp-used-phone", 400, 860) { Verdict(BilleterieScanResult.TemporaryGuestFound(temp, accesses, alreadyValidated = true)) }
        render("refused-phone", 400, 860) { Verdict(BilleterieScanResult.NoEntry(volunteer, status.copy(rank = null))) }
        render("guest-phone", 400, 860) { Verdict(BilleterieScanResult.GuestFound(Guest(name = "Inès Rossi", invitations = 2, venueName = "Groove"))) }
    }

    @Test
    fun searchAndList() {
        val guests = listOf(
            Guest(name = "Inès Rossi", invitations = 2, venueName = "Groove"),
            Guest(name = "Iris Blanc", invitations = 0, venueName = "Le Terreau"),
            temp.copy(temporaryEventDate = System.currentTimeMillis()),
        )
        render("door-list", 900, 700, dark = false) {
            BilleterieDoorGuestList(guests = guests, volunteers = listOf(volunteer), viewModel = null, onOpenPerson = {})
        }
        render("search-results", 600, 400, dark = true) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(VerdictColors.Scanner)) {
                BilleterieSearchField("i", {}, "Pas de code ? Chercher un nom", dark = true)
                BilleterieSearchResults(
                    billeterieSearchHits("i", listOf(volunteer), guests, true, java.time.ZoneId.systemDefault(), java.time.LocalDate.now()),
                    "i",
                    "Personne ne correspond.",
                    {},
                    dark = true,
                )
            }
        }
    }
}
