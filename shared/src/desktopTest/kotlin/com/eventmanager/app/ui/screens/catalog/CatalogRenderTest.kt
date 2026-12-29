package com.eventmanager.app.ui.screens.catalog

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ExperimentalComposeUiApi
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.input.pointer.PointerButton
import androidx.compose.ui.input.pointer.PointerButtons
import androidx.compose.ui.input.pointer.PointerEventType
import androidx.compose.ui.unit.Density
import androidx.compose.ui.use
import com.eventmanager.app.data.models.BenefitSystemType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ManualRewards
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.screens.JobTypeManagementScreen
import com.eventmanager.app.ui.screens.VenueManagementScreen
import com.eventmanager.app.ui.screens.SalesSheetItemManagementScreen
import com.eventmanager.app.ui.screens.CloakroomManagementContent
import com.eventmanager.app.data.cloakroom.CloakroomVenueRef
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the catalogue screens. Set CATALOG_RENDER_DIR to keep the pictures. */
@OptIn(ExperimentalComposeUiApi::class)
class CatalogRenderTest {
    private val jobTypes = listOf(
        JobTypeConfig(id = 1, name = "Bar", description = "Service au bar principal"),
        JobTypeConfig(id = 2, name = "Entrée", description = "Caisse et contrôle des billets"),
        JobTypeConfig(id = 3, name = "Vestiaire", requiresShiftTime = false, guestListAccessDays = 1),
        JobTypeConfig(id = 4, name = "Réunion", novaJobType = NovaJobType.MEETING, requiresShiftTime = false),
        JobTypeConfig(id = 5, name = "Comité", isShiftJob = false, isOrionJob = true, requiresShiftTime = false, description = "Travail associatif"),
        JobTypeConfig(
            id = 6, name = "Montage scène", benefitSystemType = BenefitSystemType.MANUAL,
            manualRewards = ManualRewards(durationDays = 1, invites = 2), guestListAccessDays = 3,
        ),
        JobTypeConfig(id = 7, name = "Ancien poste", isActive = false),
    )

    private fun paint(name: String, width: Int, height: Int, dark: Boolean = false, clicks: List<Offset> = emptyList(), content: @Composable () -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        val context = PlatformContext(Files.createTempDirectory("catalog-render").toFile())
        val settings = SettingsManager(context)
        try {
            val image = ImageComposeScene(width, height, Density(1f)) {
                CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminMotion provides true) {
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
                var t = 0
                fun settle(until: Int) { while (t <= until) { scene.render(t * 100_000_000L); Thread.sleep(15); t++ } }
                settle(20)
                clicks.forEach { at ->
                    scene.sendPointerEvent(PointerEventType.Move, at)
                    scene.sendPointerEvent(PointerEventType.Press, at, buttons = PointerButtons(isPrimaryPressed = true), button = PointerButton.Primary)
                    scene.sendPointerEvent(PointerEventType.Release, at, buttons = PointerButtons(), button = PointerButton.Primary)
                    settle(t + 20)
                }
                scene.render(t * 100_000_000L)
            }
            val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            System.getenv("CATALOG_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
            assertTrue(bytes.size > 10_000, "$name looks empty")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Composable
    private fun JobTypes() = JobTypeManagementScreen(jobTypes, {}, {}, {}, { _, _ -> }, {})

    @Test
    fun shiftTypesWide() = paint("shift-types-wide", 1400, 900, clicks = listOf(Offset(400f, 380f))) { JobTypes() }

    @Test
    fun shiftTypesWideDark() = paint("shift-types-wide-dark", 1400, 900, dark = true) { JobTypes() }

    @Test
    fun shiftTypesPhone() = paint("shift-types-phone", 400, 860) { JobTypes() }

    @Test
    fun shiftTypesPhoneSheet() = paint("shift-types-phone-sheet", 400, 860, clicks = listOf(Offset(160f, 300f))) { JobTypes() }

    private val venues = listOf(
        VenueEntity(id = 1, name = "Salle principale", description = "Concerts et soirées"),
        VenueEntity(id = 2, name = "Club"),
        VenueEntity(id = 3, name = "Terrasse", isActive = false),
    )

    private val salesItems = listOf(
        SalesSheetItem(id = 1, name = "Bière pression", price = 5.0, categories = "BAR", subcategory = "Alcool", emoji = "🍺", availableVenues = "Salle principale,Club"),
        SalesSheetItem(id = 2, name = "Gobelet", price = 2.0, categories = "BAR", isDeposit = true, emoji = "🥤", availableVenues = "Global"),
        SalesSheetItem(id = 6, name = "Maté", price = 5.0, categories = "BAR", emoji = "nl:mate", availableVenues = "Global"),
        SalesSheetItem(id = 7, name = "Maté gourde", price = 5.0, categories = "BAR", emoji = "🧉", availableVenues = "Global"),
        SalesSheetItem(id = 3, name = "T-shirt", price = 25.0, categories = "MERCH", hasDiscount = true, emoji = "👕", availableVenues = "Global"),
        SalesSheetItem(id = 4, name = "Entrée soirée", price = 15.0, categories = "ENTRY", requiredRank = VolunteerRank.ORION, emoji = "🎟️", availableVenues = "Club"),
        SalesSheetItem(id = 5, name = "Vestiaire", price = 2.0, categories = "VESTIAIRE", emoji = "🧥", availableVenues = "Salle principale", isActive = false),
    )

    @Composable
    private fun Venues() = VenueManagementScreen(venues, {}, {}, {}, { _, _ -> }, {})

    @Composable
    private fun Sales() = SalesSheetItemManagementScreen(salesItems, venues, {}, {}, {}, { _, _ -> }, {})

    @Composable
    private fun Cloakroom() {
        val venue = CloakroomVenueRef("", "Salle principale")
        val cards = (1..40).map { n ->
            CloakroomCard(id = n.toLong(), venueName = venue.venueName, number = n, activeUid = if (n % 7 == 0) "" else "uid$n", lostAt = if (n == 12) 1L else 0L)
        }
        CloakroomManagementContent(
            options = listOf(venue, CloakroomVenueRef("", "Club")),
            selected = venue,
            venueCards = cards,
            venuesWithLostCards = setOf(venue),
            stateFilter = null,
            addEnabled = true,
            onSelectVenue = {}, onStateFilter = {}, onAdd = {}, onChain = {}, onReportLost = {}, onOpenNumber = {}, onBack = {},
        )
    }

    @Test
    fun venuesWide() = paint("venues-wide", 1400, 900, clicks = listOf(Offset(400f, 230f))) { Venues() }

    @Test
    fun salesWide() = paint("sales-wide", 1400, 900, clicks = listOf(Offset(400f, 330f))) { Sales() }

    @Test
    fun salesPhone() = paint("sales-phone", 400, 860) { Sales() }

    @Test
    fun cloakroomWide() = paint("cloakroom-wide", 1400, 900) { Cloakroom() }

    @Test
    fun cloakroomPhone() = paint("cloakroom-phone", 400, 860, dark = true) { Cloakroom() }
}
