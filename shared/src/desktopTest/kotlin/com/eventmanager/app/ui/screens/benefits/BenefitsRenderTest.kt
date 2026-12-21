package com.eventmanager.app.ui.screens.benefits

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
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Paints the benefits page in its main states and checks the sums behind it. Set
 * BENEFITS_RENDER_DIR to keep the pictures.
 */
class BenefitsRenderTest {
    private val names = listOf(
        "Léa Martin", "Tom Richard", "Inès Bovet", "Noah Perrin", "Sara Keller", "Jules Dubois", "Maya Laurent",
        "Yann Favre", "Zoé Aubert", "Hugo Vidal", "Nina Chappuis", "Paul Gay", "Emma Roth", "Luca Meier",
    )

    private fun row(i: Int, rank: VolunteerRank?, entry: Boolean = rank != null, plus: Int = 0, discount: Int = 0, extra: Boolean = false, credit: Double = 0.0, future: Int = 0, futurePlus: Int = 0) =
        VolunteerBenefitsRow(
            volunteer = Volunteer(id = "v$i", name = names[i], lastNameAbbreviation = "", email = "", phoneNumber = ""),
            rank = rank, freeEntry = entry, companions = plus, discount = discount, extraordinary = extra,
            credit = credit, futureEntries = future, futureCompanions = futurePlus,
        )

    private val overview = BenefitsOverview(
        listOf(
            row(0, VolunteerRank.ORION, plus = 1, discount = 50, credit = 270.0),
            row(1, VolunteerRank.ORION, plus = 1, discount = 50, credit = 212.5, future = 2, futurePlus = 2),
            row(2, VolunteerRank.VETERAN, discount = 50, credit = 40.0),
            row(3, VolunteerRank.GALAXIE, plus = 1, discount = 50, credit = 18.0, future = 3, futurePlus = 1),
            row(4, VolunteerRank.NOVA, credit = 12.0, future = 1),
            row(5, VolunteerRank.NOVA, credit = 8.0),
            row(6, VolunteerRank.SPECIAL, entry = false, extra = true),
            row(7, null, credit = 25.0, future = 2, futurePlus = 2),
            row(8, null),
            row(9, null, credit = 4.0),
            row(10, null),
            row(11, VolunteerRank.NOVA, entry = false, credit = 6.0),
            row(12, null),
            row(13, null, future = 1),
        ),
    )

    private val env = PageEnv(currency = "CHF", dateText = "Dimanche 21 décembre", onOpenVolunteer = {}, onOpenHelp = {})

    @Test
    fun sums() {
        assertEquals(8, overview.activeCount)
        assertEquals(6, overview.withoutCount)
        assertEquals(5, overview.withFutureCount)
        assertEquals(6, overview.active.entries) // the Nova without entry tonight still counts as active, not as an entry
        assertEquals(3, overview.active.companions)
        assertEquals(4, overview.active.discounted)
        assertEquals(595.5, overview.all.credit)
        assertEquals(9, overview.all.futureEntries)
        assertEquals(5, overview.all.futureCompanions)
        val ranks = overview.groups.map { it.rank }
        assertEquals(listOf(VolunteerRank.ORION, VolunteerRank.VETERAN, VolunteerRank.GALAXIE, VolunteerRank.NOVA, VolunteerRank.SPECIAL, null), ranks)
        assertEquals(overview.rows.size, overview.groups.sumOf { it.totals.volunteers })
    }

    private fun render(name: String, width: Int, height: Int, density: Float, dark: Boolean = false, content: @Composable () -> Unit) {
        val context = PlatformContext(Files.createTempDirectory("benefits-render").toFile())
        val image = ImageComposeScene(width = width, height = height, density = Density(density)) {
            CompositionLocalProvider(LocalPlatformContext provides context) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    // Stands in for the admin area's background, which the page lets show through.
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
            (0..25).forEach { scene.render(it * 100_000_000L) }
            scene.render(3_000_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("BENEFITS_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 10_000, "$name looks empty")
    }

    @Test
    fun wideScreens() {
        render("wide", 1440, 1500, 1f) { WideLayout(overview, env, 1440.dp, SettingsManager.FULL_SCROLL) }
        render("wide-dark", 1440, 1500, 1f, dark = true) { WideLayout(overview, env, 1440.dp, SettingsManager.STICKY_FILTERS) }
        render("tablet", 1600, 2400, 2f) { WideLayout(overview, env, 800.dp, SettingsManager.FULL_SCROLL) }
    }

    @Test
    fun phoneScreens() {
        render("phone-overview", 780, 1688, 2f) { PhoneLayout(overview, env) }
        render("phone-list", 780, 1688, 2f) { PhoneLayout(overview, env, PhoneScreen.LIST) }
    }
}
