package com.eventmanager.app.ui.screens

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.AccountTransferType
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.SalesSheetItem
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.admin.LocalAdminBottomInset
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the Guestlist PDF and Décompte POS pages. Set REPORT_RENDER_DIR to keep the pictures. */
class ReportPagesRenderTest {
    private val now = System.currentTimeMillis()
    private val venues = listOf(VenueEntity(name = "Groove"), VenueEntity(name = "Le Terreau"))
    private val configs = listOf(JobTypeConfig(name = "Bar"), JobTypeConfig(name = "Entrée"))
    private val names = listOf("Léa Martin", "Tom Rochat", "Inès Bovet", "Noah Perret", "Sara Keller", "Jules Dubois", "Maya Lambert", "Yann Favre")
    private val volunteers = names.mapIndexed { i, n -> Volunteer(id = "v$i", name = n, lastNameAbbreviation = "", email = "v$i@mail.ch", phoneNumber = "", dateOfBirth = "1995-01-01") }
    private val jobs = volunteers.mapIndexed { i, v ->
        Job(id = i + 1L, volunteerId = v.id, jobType = JobType.OTHER, jobTypeName = configs[i % 2].name, venueName = "Groove", date = now, shiftTime = ShiftTime.BEFORE_MIDNIGHT)
    }
    private val guests = listOf("Camille Roth", "Bastien Morel", "Nina Clerc", "Paul Imhof").mapIndexed { i, n ->
        Guest(id = i + 1L, name = n, invitations = i % 3, venueName = "Groove", notes = if (i == 0) "DJ" else "")
    } + Guest(id = 10, name = "Collectif Aube", invitations = 3, venueName = "Groove", isTemporaryGuest = true, temporaryArtistName = "Aube", temporaryEventDate = now)

    private val items = listOf(
        SalesSheetItem(id = 1, name = "Bière pression", price = 5.0, categories = "BAR"),
        SalesSheetItem(id = 2, name = "Entrée soirée", price = 15.0, categories = "ENTRY"),
        SalesSheetItem(id = 3, name = "Vestiaire", price = 2.0, categories = "VESTIAIRE"),
        SalesSheetItem(id = 4, name = "T-shirt", price = 25.0, categories = "MERCH"),
        SalesSheetItem(id = 5, name = "Club-Mate", price = 4.5, categories = "BAR"),
    )
    private val transfers = buildList {
        val baskets = listOf("1:Bière pression:5.0:2", "2:Entrée soirée:15.0:1", "3:Vestiaire:2.0:1", "5:Club-Mate:4.5:3", "4:T-shirt:25.0:1", "1:Bière pression:5.0:4")
        baskets.forEachIndexed { i, basket ->
            val total = basket.split(':').let { it[2].toDouble() * it[3].toInt() }
            add(
                AccountTransfer(
                    holderType = AccountHolderType.VOLUNTEER, holderId = "v$i", holderName = names[i], amount = -total,
                    type = AccountTransferType.POS_SALE, sourceReference = "sale$i", posItemsJson = basket, posVenueName = "Groove",
                    creditAmountPaid = if (i % 2 == 0) total else 0.0, cashAmountPaid = if (i % 2 == 0) 0.0 else total,
                    createdAt = now - (i + 1) * 300_000L,
                ),
            )
        }
        (0 until 3).forEach { i ->
            add(
                AccountTransfer(
                    holderType = AccountHolderType.VOLUNTEER, holderId = "v$i", holderName = names[i], amount = 10.0,
                    type = AccountTransferType.SHIFT_CREDIT, sourceReference = "shift$i", jobTypeName = "Bar", createdAt = now - 60_000L * (i + 1),
                ),
            )
        }
    }

    private fun render(name: String, width: Int, height: Int, density: Float, dark: Boolean = false, content: @Composable (SettingsManager) -> Unit) = runBlocking {
        val inset = if (width / density < 700f) 64.dp else 0.dp
        val context = PlatformContext(Files.createTempDirectory("report-render").toFile())
        val settings = SettingsManager(context)
        val sameThread = coroutineContext[ContinuationInterceptor]!!
        val image = ImageComposeScene(width = width, height = height, density = Density(density), coroutineContext = sameThread) {
            CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminBottomInset provides inset) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Box(
                        Modifier.fillMaxSize().background(
                            Brush.linearGradient(listOf(MaterialTheme.colorScheme.surface, MaterialTheme.colorScheme.primaryContainer, MaterialTheme.colorScheme.surface)),
                        ),
                    ) { content(settings) }
                }
            }
        }.use { scene ->
            (0..30).forEach {
                scene.render(it * 100_000_000L)
                delay(40)
            }
            scene.render(3_200_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("REPORT_RENDER_DIR")?.let { File(it).mkdirs(); File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 10_000, "$name looks empty")
    }

    @Composable
    private fun guestListPdf(settings: SettingsManager, phone: Boolean) = GuestListPdfScreen(
        guests = guests, volunteers = volunteers, jobs = jobs, jobTypeConfigs = configs, venues = venues,
        venueAccesses = emptyList(), settingsManager = settings, onBack = {}, isPhone = phone,
    )

    @Composable
    private fun posReport(settings: SettingsManager, phone: Boolean) = PosAccountingReportScreen(
        transfers = transfers, salesItems = items, venues = venues, settingsManager = settings, onBack = {}, isPhone = phone,
    )

    @Test
    fun guestListPdfPage() {
        render("gl-desktop", 1440, 900, 1f) { guestListPdf(it, false) }
        render("gl-medium", 1100, 800, 1f) { guestListPdf(it, false) }
        render("gl-tablet", 2048, 1536, 2f) { guestListPdf(it, false) }
        render("gl-phone", 1080, 2340, 2.625f) { guestListPdf(it, true) }
        render("gl-desktop-dark", 1440, 900, 1f, dark = true) { guestListPdf(it, false) }
        render("gl-phone-dark", 1080, 2340, 2.625f, dark = true) { guestListPdf(it, true) }
    }

    @Test
    fun posReportPage() {
        render("pos-desktop", 1440, 900, 1f) { posReport(it, false) }
        render("pos-medium", 1100, 800, 1f) { posReport(it, false) }
        render("pos-tablet", 2048, 1536, 2f) { posReport(it, false) }
        render("pos-phone", 1080, 2340, 2.625f) { posReport(it, true) }
        render("pos-desktop-dark", 1440, 900, 1f, dark = true) { posReport(it, false) }
        render("pos-phone-dark", 1080, 2340, 2.625f, dark = true) { posReport(it, true) }
    }
}
