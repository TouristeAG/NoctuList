package com.eventmanager.app.ui.screens.volunteers

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Button
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.AccountTransferType
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.admin.LocalAdminBottomInset
import com.eventmanager.app.ui.components.profile.EntryCard
import com.eventmanager.app.ui.components.profile.GuestProfile
import com.eventmanager.app.ui.components.profile.ProfileLayout
import com.eventmanager.app.ui.components.profile.ProfileMenuItem
import com.eventmanager.app.ui.components.profile.ProfileTab
import com.eventmanager.app.ui.components.profile.VolunteerProfile
import com.eventmanager.app.ui.screens.shifts.ShiftsData
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import kotlinx.coroutines.delay
import kotlinx.coroutines.runBlocking
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.coroutines.ContinuationInterceptor
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the volunteers page and the profiles. Set VOLUNTEERS_RENDER_DIR to keep the pictures. */
class VolunteersRenderTest {
    private val now = LocalDate.of(2026, 12, 20).atTime(12, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()
    private val configs = listOf(JobTypeConfig(name = "Bar"), JobTypeConfig(name = "Entrée"), JobTypeConfig(name = "Vestiaire"))
    private val venues = listOf(VenueEntity(name = "Groove"), VenueEntity(name = "Le Terreau"))
    private val names = listOf("Léa Martin", "Tom Rochat", "Inès Bovet", "Noah Perret", "Sara Keller", "Jules Dubois", "Maya Lambert", "Yann Favre", "Zoé Aubert", "Hugo Vuille")
    private val volunteers = names.mapIndexed { i, n ->
        Volunteer(
            id = "v$i", name = n, lastNameAbbreviation = "",
            email = n.lowercase().replace(' ', '.').replace("é", "e").replace("è", "e") + "@mail.ch",
            phoneNumber = "+41 79 123 45 ${10 + i}",
            dateOfBirth = "199${i % 10}-0${1 + i % 9}-1${i % 9}",
            gender = if (i % 2 == 0) Gender.FEMALE else Gender.MALE,
            nfcCardUid = if (i % 3 == 0) "" else "04A2${i}C9B1",
        )
    }
    private fun at(m: Int, d: Int) = LocalDate.of(2026, m, d).atTime(20, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()
    private val jobs: List<Job> = buildList {
        var id = 1L
        val nights = listOf(12 to 19, 12 to 12, 12 to 5, 11 to 28, 11 to 14, 10 to 17, 9 to 12, 6 to 20)
        nights.forEachIndexed { n, (m, d) ->
            (0 until 6).map { (it + n) % (volunteers.size - 1) }.forEach { v ->
                add(Job(id = id++, volunteerId = "v$v", jobType = JobType.OTHER, jobTypeName = configs[(v + n) % 3].name, venueName = if (n % 2 == 0) "Groove" else "Le Terreau", date = at(m, d), shiftTime = ShiftTime.BEFORE_MIDNIGHT))
            }
        }
    }
    private val data = ShiftsData(jobs, volunteers, configs, venues, offsetHours = 6, now = now)
    private val model = VolunteersModel(data, volunteers.associate { it.id to listOf(12.5, 0.0, -4.0, 30.0)[it.id.drop(1).toInt() % 4] }, portalFeature = true)

    private fun render(name: String, width: Int, height: Int, density: Float, dark: Boolean = false, content: @Composable () -> Unit) = runBlocking {
        // Phones keep room for the floating scanner button and sync pill, as in the Android shell.
        val inset = if (width / density < 700f) 64.dp else 0.dp
        val context = PlatformContext(Files.createTempDirectory("volunteers-render").toFile())
        // Effects and their delays stay on this thread: resumed from another one, they can deadlock with render().
        val sameThread = coroutineContext[ContinuationInterceptor]!!
        val image = ImageComposeScene(width = width, height = height, density = Density(density), coroutineContext = sameThread) {
            CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminBottomInset provides inset) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    Box(
                        Modifier.fillMaxSize().background(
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
            (0..20).forEach {
                scene.render(it * 100_000_000L)
                delay(20)
            }
            scene.render(2_100_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("VOLUNTEERS_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 10_000, "$name looks empty")
    }

    @Composable
    private fun list() = VolunteersList(model, "CHF", pending = {}, onOpen = {}, onAdd = {}, onSendForm = {})

    @Test
    fun listPage() {
        render("list-desktop", 1440, 900, 1f) { list() }
        render("list-tablet", 1700, 1200, 2f) { list() }
        render("list-phone", 800, 1640, 2f) { list() }
        render("list-desktop-dark", 1440, 900, 1f, dark = true) { list() }
        render("list-phone-dark", 800, 1640, 2f, dark = true) { list() }
        render("list-tablet-dark", 1700, 1200, 2f, dark = true) { list() }
    }

    private val transfers = listOf(
        Triple(at(12, 19), -6.5, AccountTransferType.POS_SALE),
        Triple(at(12, 13), 10.0, AccountTransferType.SHIFT_CREDIT),
        Triple(at(12, 6), -4.0, AccountTransferType.POS_SALE),
        Triple(at(11, 28), 15.0, AccountTransferType.MANUAL_ADJUSTMENT),
        Triple(at(11, 14), -8.0, AccountTransferType.POS_SALE),
        Triple(at(11, 2), 10.0, AccountTransferType.SHIFT_CREDIT),
    ).mapIndexed { i, (time, amount, type) ->
        AccountTransfer(
            holderType = AccountHolderType.VOLUNTEER, holderId = "v1", holderName = "Volunteer", amount = amount, type = type,
            sourceReference = "ref$i", jobTypeName = if (type == AccountTransferType.SHIFT_CREDIT) "Bar" else "", posVenueName = if (type == AccountTransferType.POS_SALE) "Groove" else "",
            createdAt = time + 23 * 3_600_000L,
        )
    }

    @Composable
    private fun volunteerProfile(tab: String = "overview") {
        val v = volunteers[1]
        VolunteerProfile(
            volunteer = v, volunteerJobs = jobs.filter { it.volunteerId == v.id }, venues = venues, jobTypeConfigs = configs,
            onEdit = {}, onAssignNfcUid = { _, _ -> }, onDelete = {}, onClose = {}, onConfirmFutureEntry = { _, _ -> },
            accountBalance = 18.5, currencyCode = "CHF", recentTransfers = transfers, onManualAccountAdjust = null,
            viewModel = null, onShowQr = {}, onSendQr = {}, initialTab = tab,
        )
    }


    /**
     * The background blur and UI opacity settings on the profile, desktop and phone, light and
     * dark. Writes to BLUR_RENDER_DIR; does nothing without it.
     */
    @Test
    fun profileBlurAndOpacity() {
        val dir = System.getenv("BLUR_RENDER_DIR")?.let { File(it).apply { mkdirs() } } ?: return
        val looks = listOf(0f to 1f, 0.2f to 1f, 0.2f to 0.8f, 0.5f to 0.7f, 0.5f to 0.5f, 1f to 0.6f)
        val scenes = listOf(
            listOf("bureau-clair", false, 1440, 900, 1f),
            listOf("bureau-sombre", true, 1440, 900, 1f),
            listOf("tel-clair", false, 1080, 2340, 2.625f),
            listOf("tel-sombre", true, 1080, 2340, 2.625f),
        )
        val only = System.getenv("BLUR_RENDER_ONLY")?.split(',')
        try {
            scenes.filter { only == null || it[0] in only }.forEach { (name, dark, width, height, density) ->
                looks.forEach { (blur, opacity) ->
                    com.eventmanager.app.ui.platform.AppAppearanceState.backgroundBlur = blur
                    com.eventmanager.app.ui.platform.AppAppearanceState.uiOpacity = opacity
                    runBlocking {
                        val context = PlatformContext(Files.createTempDirectory("profile-blur").toFile())
                        com.eventmanager.app.data.sync.SettingsManager(context).apply {
                            setBackgroundAnimationStyle(com.eventmanager.app.ui.components.BackgroundAnimationStyle.TOPOGRAPHIC)
                            setBackgroundAnimationOpacity(1f)
                        }
                        val sameThread = coroutineContext[ContinuationInterceptor]!!
                        val image = ImageComposeScene(width = width as Int, height = height as Int, density = Density(density as Float), coroutineContext = sameThread) {
                            CompositionLocalProvider(LocalPlatformContext provides context) {
                                EventManagerTheme(themeMode = if (dark as Boolean) ThemeMode.DARK else ThemeMode.LIGHT) { volunteerProfile() }
                            }
                        }.use { scene ->
                            (0..25).forEach {
                                scene.render(it * 100_000_000L)
                                delay(20)
                            }
                            scene.render(3_000_000_000L)
                        }
                        File(dir, "$name-flou${(blur * 100).toInt()}-ui${(opacity * 100).toInt()}.png").writeBytes(image.encodeToData(EncodedImageFormat.PNG)!!.bytes)
                    }
                }
            }
        } finally {
            com.eventmanager.app.ui.platform.AppAppearanceState.backgroundBlur = com.eventmanager.app.data.sync.SettingsManager.DEFAULT_BACKGROUND_BLUR
            com.eventmanager.app.ui.platform.AppAppearanceState.uiOpacity = com.eventmanager.app.data.sync.SettingsManager.DEFAULT_UI_OPACITY
        }
    }

    @Test
    fun volunteerProfiles() {
        render("profile-desktop", 1440, 900, 1f) { Box(Modifier.padding(24.dp)) { volunteerProfile() } }
        render("profile-tablet", 1600, 2000, 2f) { Box(Modifier.padding(12.dp)) { volunteerProfile() } }
        render("profile-phone", 800, 1640, 2f) { volunteerProfile() }
        render("profile-phone-dark", 800, 1640, 2f, dark = true) { volunteerProfile() }
        render("profile-desktop-dark", 1440, 900, 1f, dark = true) { Box(Modifier.padding(24.dp)) { volunteerProfile() } }
        listOf("shifts", "account", "access").forEach { tab ->
            render("profile-desktop-$tab", 1440, 900, 1f) { Box(Modifier.padding(24.dp)) { volunteerProfile(tab) } }
            render("profile-phone-$tab", 800, 1640, 2f) { volunteerProfile(tab) }
        }
    }

    /** With a real view model a volunteer has two buttons next to four tabs: the close cross must still be there. */
    @Composable
    private fun fullTopBar() = ProfileLayout(
        name = "Tom Rochat", avatar = {}, badges = {}, facts = emptyList(),
        tabs = listOf("Aperçu", "Shifts", "Compte", "Accès").map { label -> ProfileTab(label, label) {} },
        selectedTab = "Aperçu", onSelectTab = {}, onClose = {},
        actions = {
            OutlinedButton(onClick = {}) { Text("Modifier") }
            Button(onClick = {}) { Text("Ajouter un shift") }
        },
        menu = listOf(ProfileMenuItem("Supprimer", destructive = true) {}),
    )

    @Test
    fun topBarKeepsItsCloseButton() {
        listOf(1440, 1200, 1100, 1000, 800).forEach { w -> render("topbar-$w", w, 500, 1f) { fullTopBar() } }
    }

    private val guest = Guest(name = "Camille Rey", invitations = 2, venueName = "Groove", email = "camille@mail.ch", phoneNumber = "+41 78 555 12 34", notes = "Amie du label, passe souvent le vendredi.")
    private val tempGuest = Guest(
        name = "Alex Moreau", invitations = 0, venueName = "", isTemporaryGuest = true, temporaryArtistName = "DJ Nuit Blanche",
        temporaryEventDate = at(12, 19), temporaryVenueName = "Groove", temporaryContactEmail = "booking@nuitblanche.ch", temporaryContactPhone = "+41 76 222 33 44",
    )

    @Composable
    private fun guestProfile(g: Guest, tab: String = "overview") = GuestProfile(
        guest = g, venues = venues, onEdit = {}, onAssignNfcUid = { _, _ -> }, onDelete = {}, onClose = {}, readOnly = false,
        accountBalance = 40.0, currencyCode = "CHF", recentTransfers = emptyList(), onManualAccountAdjust = null, viewModel = null,
        onShowQr = {}, onSendQr = {}, onOpenGroupPortal = {}, initialTab = tab,
    )

    @Test
    fun guestProfiles() {
        render("guest-desktop", 1440, 900, 1f) { Box(Modifier.padding(24.dp)) { guestProfile(guest) } }
        render("guest-phone", 800, 1640, 2f) { guestProfile(guest) }
        render("temp-phone-dark", 800, 1640, 2f, dark = true) { guestProfile(tempGuest) }
        render("guest-desktop-access", 1440, 900, 1f) { Box(Modifier.padding(24.dp)) { guestProfile(guest, "access") } }
        render("temp-desktop", 1440, 900, 1f) { Box(Modifier.padding(24.dp)) { guestProfile(tempGuest) } }
        render("entry-cards", 900, 700, 2f) {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                EntryCard(tempGuest) {}
                EntryCard(tempGuest.copy(temporaryEntryValidatedAt = now)) {}
            }
        }
        render("entry-cards-dark", 900, 700, 2f, dark = true) {
            androidx.compose.foundation.layout.Column(Modifier.padding(16.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                EntryCard(tempGuest) {}
                EntryCard(tempGuest.copy(temporaryEntryValidatedAt = now)) {}
            }
        }
    }
}
