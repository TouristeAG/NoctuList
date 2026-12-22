package com.eventmanager.app.ui.screens.shifts

import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
import androidx.compose.ui.use
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertTrue

/**
 * Paints the shifts page in its main states. Set SHIFTS_RENDER_DIR to keep the pictures.
 */
class ShiftsRenderTest {
    private val now = LocalDate.of(2026, 12, 20).atTime(12, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()

    private val configs = listOf(
        JobTypeConfig(name = "Bar"),
        JobTypeConfig(name = "Entrée"),
        JobTypeConfig(name = "Vestiaire"),
        JobTypeConfig(name = "Montage", requiresShiftTime = false),
        JobTypeConfig(name = "Réunion", novaJobType = NovaJobType.MEETING),
        JobTypeConfig(name = "Comité", isShiftJob = false, isOrionJob = true),
    )
    private val venues = listOf(VenueEntity(name = "Groove"), VenueEntity(name = "Le Terreau"))
    private val names = listOf("Léa M.", "Tom R.", "Inès B.", "Noah P.", "Sara K.", "Jules D.", "Maya L.", "Yann F.", "Zoé A.", "Hugo V.", "Nina C.", "Paul G.")
    private val volunteers = names.mapIndexed { i, n -> Volunteer(id = "v$i", name = n, lastNameAbbreviation = "", email = "", phoneNumber = "") }

    private fun at(m: Int, d: Int) = LocalDate.of(2026, m, d).atTime(20, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()

    private val jobs: List<Job> = buildList {
        var id = 1L
        val nights = listOf(12 to 19, 12 to 18, 12 to 12, 12 to 11, 12 to 5, 12 to 4, 11 to 28, 11 to 21, 11 to 14, 10 to 31, 10 to 17)
        val types = listOf("Bar", "Bar", "Bar", "Entrée", "Entrée", "Vestiaire", "Vestiaire", "Montage", "Bar")
        nights.forEachIndexed { n, (m, d) ->
            val team = (0 until 9).map { (it + n * 2) % volunteers.size }.distinct()
            team.forEachIndexed { k, v ->
                add(
                    Job(
                        id = id++,
                        volunteerId = "v$v",
                        jobType = JobType.OTHER,
                        jobTypeName = types[k % types.size],
                        venueName = if (n % 3 == 1) "Le Terreau" else "Groove",
                        date = at(m, d),
                        shiftTime = if ((k + n) % 4 == 2) ShiftTime.AFTER_MIDNIGHT else ShiftTime.BEFORE_MIDNIGHT,
                        notes = if (k == 0) "Responsable bar" else "",
                    ),
                )
            }
        }
        add(Job(id = id++, volunteerId = "v3", jobType = JobType.OTHER, jobTypeName = "Comité", venueName = "Groove", date = at(9, 1), shiftTime = ShiftTime.BEFORE_MIDNIGHT))
    }

    private val data = ShiftsData(jobs, volunteers, configs, venues, offsetHours = 6, now = now)
    private val actions = ShiftsActions({}, { _, _ -> }, {}, {}, { _, _ -> })
    private val firstJob = jobs.first { it.date == at(12, 19) }.id

    private fun render(name: String, width: Int, height: Int, density: Float, dark: Boolean = false, inset: androidx.compose.ui.unit.Dp = 0.dp, content: @androidx.compose.runtime.Composable () -> Unit) {
        val context = PlatformContext(Files.createTempDirectory("shifts-render").toFile())
        val image = ImageComposeScene(width = width, height = height, density = Density(density)) {
            CompositionLocalProvider(LocalPlatformContext provides context, com.eventmanager.app.ui.components.admin.LocalAdminBottomInset provides inset) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    // Stands in for the admin area's background, which the page lets show through.
                    androidx.compose.foundation.layout.Box(
                        androidx.compose.ui.Modifier.fillMaxSize().background(
                            androidx.compose.ui.graphics.Brush.linearGradient(
                                listOf(
                                    androidx.compose.material3.MaterialTheme.colorScheme.surface,
                                    androidx.compose.material3.MaterialTheme.colorScheme.primaryContainer,
                                    androidx.compose.material3.MaterialTheme.colorScheme.surface,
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
        System.getenv("SHIFTS_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 10_000, "$name looks empty")
    }

    @Test
    fun wideScreens() {
        render("wide-night", 1440, 900, 1f, inset = DesktopInset) { ShiftsWideLayout(data, actions, 1440.dp, initialJobId = firstJob) }
        render("wide-volunteer", 1440, 900, 1f, inset = DesktopInset) { ShiftsWideLayout(data, actions, 1440.dp, ShiftsView.Volunteers, firstJob) }
        render("wide-all", 1280, 800, 1f, inset = DesktopInset) { ShiftsWideLayout(data, actions, 1280.dp, ShiftsView.All) }
        render("wide-night-dark", 1440, 900, 1f, dark = true, inset = DesktopInset) { ShiftsWideLayout(data, actions, 1440.dp) }
    }

    @Test
    fun suggestions() {
        render("suggestions", 900, 500, 1f) {
            androidx.compose.foundation.layout.Box(androidx.compose.ui.Modifier.padding(start = 16.dp, top = 400.dp)) {
                VolunteerSearchField(volunteers, setOf("v0"), "Add", {}, androidx.compose.ui.Modifier.width(400.dp), initialQuery = "a")
            }
        }
    }

    @Test
    fun narrowPieces() {
        render("pieces-narrow", 1000, 420, 1f) {
            androidx.compose.material3.Surface {
                androidx.compose.foundation.layout.Column(
                    androidx.compose.ui.Modifier.padding(16.dp),
                    verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp),
                ) {
                    ViewTabs(ShiftsView.Nights) {}
                    BulkBar(1, {}, {}, {}, {}, {})
                    VolunteerSearchField(volunteers, emptySet(), "Add", {}, selected = volunteers[0])
                    androidx.compose.foundation.layout.Column { NightQuickAdd(data, LocalDate.of(2026, 12, 19), data.nightsByDay[LocalDate.of(2026, 12, 19)], actions) }
                }
            }
        }
    }

    @Test
    fun phoneScreens() {
        val day = LocalDate.of(2026, 12, 19)
        render("phone-home", 780, 1688, 2f, inset = PhoneInset) { ShiftsPhoneLayout(data, actions) }
        render("phone-volunteers", 780, 1688, 2f, inset = PhoneInset) { ShiftsPhoneLayout(data, actions, initialVolunteersTab = true) }
        render("phone-night", 780, 1688, 2f, inset = PhoneInset) { ShiftsPhoneLayout(data, actions, PhoneScreen.Night(day)) }
        render("phone-person", 780, 1688, 2f, inset = PhoneInset) { ShiftsPhoneLayout(data, actions, PhoneScreen.Person("v0")) }
        render("phone-home-dark", 780, 1688, 2f, dark = true, inset = PhoneInset) { ShiftsPhoneLayout(data, actions) }
        render("phone-night-dark", 780, 1688, 2f, dark = true, inset = PhoneInset) { ShiftsPhoneLayout(data, actions, PhoneScreen.Night(day)) }
        render("phone-sheet", 780, 1688, 2f, inset = PhoneInset) { ShiftsPhoneLayout(data, actions, PhoneScreen.Night(day), initialSheetJobId = firstJob) }
    }
}

/** Room the admin shell keeps for its floating buttons, as on a phone and on desktop. */
private val PhoneInset = 64.dp
private val DesktopInset = 80.dp
