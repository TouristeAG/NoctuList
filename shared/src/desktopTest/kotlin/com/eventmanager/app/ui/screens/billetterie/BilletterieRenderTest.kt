package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.QrCodeScanner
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

    /**
     * Each picture on its own thread with a deadline: a delay() resumed by the coroutines timer
     * thread can deadlock with ImageComposeScene's frame clock, and the run then hung for hours
     * without a word. Now it fails, naming the picture.
     */
    private fun render(name: String, width: Int, height: Int, dark: Boolean = true, content: @Composable () -> Unit) {
        var error: Throwable? = null
        val worker = Thread({
            try { renderNow(name, width, height, dark, content) } catch (t: Throwable) { error = t }
        }, "render-$name").apply { isDaemon = true; start() }
        worker.join(90_000)
        check(!worker.isAlive) { "$name: rendering hung (Compose frame clock deadlock)" }
        error?.let { throw it }
    }

    private fun renderNow(name: String, width: Int, height: Int, dark: Boolean, content: @Composable () -> Unit) {
        val context = PlatformContext(Files.createTempDirectory("billetterie-render").toFile())
        // Still pictures: the entrance and check animations raced Compose's frame clock and hung the run.
        com.eventmanager.app.data.sync.settingsManagerFor(context).setPageAnimationsEnabled(false)
        // The verdict reads the in-memory switch, not the stored setting: it only stayed still while an
        // earlier test had loaded "off" from the settings node.
        com.eventmanager.app.ui.platform.AppAppearanceState.animations = false
        val image = ImageComposeScene(width = width, height = height, density = Density(1f)) {
            CompositionLocalProvider(LocalPlatformContext provides context) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    androidx.compose.material3.Surface(Modifier.fillMaxSize()) { content() }
                }
            }
        }.use { scene ->
            (0..30).forEach { scene.render(it * 100_000_000L) }
            scene.render(3_500_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        // A shared Gradle daemon does not pass a new environment variable to the test JVM, so the
        // pictures always go to build/billetterie-renders (or BILLETTERIE_RENDER_DIR when it arrives).
        val dir = File(System.getenv("BILLETTERIE_RENDER_DIR") ?: "build/billetterie-renders").apply { mkdirs() }
        File(dir, "$name.png").writeBytes(bytes)
        assertTrue(bytes.size > 8_000, "$name looks empty")
    }

    private val volunteer = Volunteer(name = "Léa", lastNameAbbreviation = "Martin", email = "", phoneNumber = "", currentRank = VolunteerRank.GALAXIE)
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
        render("guest-phone", 400, 860) { Verdict(BilleterieScanResult.GuestFound(Guest(name = "Inès Rossi", invitations = 2, venueName = "BOTH", barDiscountPercent = 50))) }
        render("error-phone", 400, 860) { Verdict(BilleterieScanResult.ScanError("Aucun·e bénévole ou invité·e permanent·e ne correspond à cette carte.")) }
        render("granted-tablet", 1194, 834) { Verdict(BilleterieScanResult.FreeEntry(volunteer, status)) }
    }

    /** The green cover of a validation, and the fiche it leaves behind: the banner, no swipe. */
    @Test
    fun entryConfirmation() {
        val at = java.time.LocalDate.now().atTime(3, 14).atZone(com.eventmanager.app.ui.utils.GuestListDefaultZoneId).toInstant().toEpochMilli()
        render("cover-sheet-phone", 400, 620, dark = false) {
            EntrySuccessCover(EntrySuccess("Léa Martin", 1, at, 1), origin = null, onDark = false, onFinished = {}, modifier = Modifier.fillMaxSize(), durationMillis = 600_000)
        }
        render("cover-verdict-phone", 400, 860) {
            Box(Modifier.fillMaxSize().background(VerdictColors.Scanner)) {
                EntrySuccessCover(EntrySuccess("Léa Martin", 3, at, 1), origin = null, onDark = true, onFinished = {}, modifier = Modifier.fillMaxSize(), discSize = 140.dp, durationMillis = 600_000)
            }
        }
        val guest = Guest(name = "Inès", lastNameAbbreviation = "Rossi", invitations = 2, venueName = "Groove")
        fun fiche(subject: FicheSubject, entry: FicheEntry?, friends: List<Long> = emptyList()): @Composable () -> Unit = {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().padding(20.dp)) {
                BilleterieFiche(
                    subject = subject, jobs = emptyList(), jobTypeConfigs = emptyList(), offsetHours = 0,
                    accessesById = emptyMap(), allGuests = listOf(guest), justValidated = false, sheet = true,
                    onValidateTemporary = {}, onConfirmUnique = { _, _, _ -> },
                    entry = entry, friends = friends, onMarkEntered = {}, onFriendEntry = { _, _ -> },
                )
            }
        }
        render("fiche-granted-phone", 400, 860, content = fiche(FicheSubject(guest, null), entry = null))
        render("fiche-entered-phone", 400, 860, content = fiche(FicheSubject(guest, null), entry = FicheEntry(at, 3, unique = false)))
        render(
            "fiche-unique-entered-phone", 400, 860,
            content = fiche(FicheSubject(null, volunteer.copy(currentRank = VolunteerRank.NOVA)), entry = FicheEntry(at, 3, unique = true), friends = listOf(at + 6 * 60_000)),
        )
        render("verdict-repeat-phone", 400, 860) { Verdict(BilleterieScanResult.FreeEntry(volunteer, status, previousEntryAt = at)) }
        render("verdict-repeat-desktop", 1280, 800) { Verdict(BilleterieScanResult.GuestFound(guest, previousEntryAt = at)) }
    }

    @Test
    fun searchAndList() {
        val guests = listOf(
            Guest(name = "Inès Rossi", invitations = 2, venueName = "Groove"),
            Guest(name = "Iris Blanc", invitations = 0, venueName = "Le Terreau"),
            Guest(name = "Léa", lastNameAbbreviation = "Dubois", invitations = 1, venueName = "Groove"),
            temp.copy(temporaryEventDate = System.currentTimeMillis()),
        )
        val tonightTemp = guests.last()
        render("door-list-desktop", 1440, 900) {
            BilleteriePendingFiche.match = com.eventmanager.app.ui.components.ScannerMatch.GuestMatch(tonightTemp)
            BilleterieDoorGuestList(guests = guests, volunteers = listOf(volunteer), viewModel = null, onOpenScanner = {})
        }
        render("door-list-desktop-light", 1440, 900, dark = false) {
            BilleteriePendingFiche.match = com.eventmanager.app.ui.components.ScannerMatch.GuestMatch(guests.first())
            BilleterieDoorGuestList(guests = guests, volunteers = listOf(volunteer), viewModel = null, onOpenScanner = {})
        }
        render("door-list-desktop-none", 1440, 900) {
            BilleterieDoorGuestList(guests = guests, volunteers = listOf(volunteer), viewModel = null, onOpenScanner = {})
        }
        render("door-list-phone", 400, 860) {
            BilleterieDoorGuestList(guests = guests, volunteers = listOf(volunteer), viewModel = null, onOpenScanner = {})
        }
        render("home-phone-entries", 400, 1500) {
            val now = System.currentTimeMillis()
            val day = "2026-12-28"
            fun entry(id: String, kind: com.eventmanager.app.data.models.EntryKind, name: String, people: Int, minutesAgo: Int) =
                com.eventmanager.app.data.models.EntryRecord(
                    id = id, orgId = "o", day = day, at = now - minutesAgo * 60_000L, kind = kind, personId = id, personName = name,
                    people = people, reason = com.eventmanager.app.data.models.EntryReason.GUEST_LIST, via = com.eventmanager.app.data.models.EntryVia.QR,
                )
            val entries = listOf(
                entry("e1", com.eventmanager.app.data.models.EntryKind.VOLUNTEER, "Léa Martin", 2, 2),
                entry("e2", com.eventmanager.app.data.models.EntryKind.FRIEND, "Léa Martin", 1, 3),
                entry("e3", com.eventmanager.app.data.models.EntryKind.TEMPORARY_GUEST, "Noé Bernard", 1, 9),
                entry("e4", com.eventmanager.app.data.models.EntryKind.PERMANENT_GUEST, "Inès Favre", 3, 20),
            )
            val venues = listOf(com.eventmanager.app.data.models.VenueEntity(id = 1, name = "Groove", peopleCounterCount = 187), com.eventmanager.app.data.models.VenueEntity(id = 2, name = "Le Terreau"))
            androidx.compose.foundation.layout.Column(
                Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background).padding(16.dp),
                verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp),
            ) {
                BilleterieTonightEntriesCard(
                    BilleterieEntriesFigures(people = 41, onList = 117, volunteersIn = 20, volunteers = 61, permanentIn = 12, permanent = 34, temporaryIn = 9, temporary = 22),
                    HomeSize.Phone,
                    Modifier.fillMaxWidth(),
                )
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().height(150.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(12.dp)) {
                    BilleterieDestinationCard("Guest List", "", billeterieGuestListIcon(), true, {}, HomeSize.Phone, Modifier.weight(1f).fillMaxHeight(), corner = "117 sur la liste")
                    BilleterieDestinationCard("Caisse", "", billeteriePosIcon(), false, {}, HomeSize.Phone, Modifier.weight(1f).fillMaxHeight(), corner = "POS")
                }
                CounterBoard(CounterBoardState(venues, venues[0], priority = true, canEdit = true), CounterBoardActions(), HomeSize.Phone, Modifier.fillMaxWidth())
                BilleterieAccessChipsCard(
                    listOf(BilleterieTonightAccess(VenueAccess("a1", "Refuge", "Backstage"), 6, 2), BilleterieTonightAccess(VenueAccess("a2", "Refuge", "Loge"), 1, 0)),
                    Modifier.fillMaxWidth(),
                )
                BilleterieLastEntriesCard(entries, HomeSize.Phone, Modifier.fillMaxWidth())
            }
        }
        render("home-desktop", 1440, 900) {
            val ctx = LocalPlatformContext.current
            val settings = androidx.compose.runtime.remember { com.eventmanager.app.data.sync.settingsManagerFor(ctx) }
            val backstage = VenueAccess("a1", "Refuge", "Backstage")
            val loge = VenueAccess("a2", "Refuge", "Loge")
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(androidx.compose.material3.MaterialTheme.colorScheme.background).padding(start = 32.dp, end = 32.dp, top = 80.dp, bottom = 28.dp), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().height(androidx.compose.foundation.layout.IntrinsicSize.Min), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                    BilleterieClockCard(settings, Modifier.fillMaxHeight())
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(10.dp, androidx.compose.ui.Alignment.CenterVertically)) {
                        BilleterieSearchField("", {}, "Chercher un nom", height = 58.dp, modifier = Modifier.fillMaxWidth())
                        VenueSegments(listOf("Tous les lieux" to null, "Refuge" to "Refuge", "Le Romandie" to "Romandie"), null) {}
                    }
                }
                androidx.compose.foundation.layout.Row(Modifier.fillMaxWidth().height(96.dp), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                    BilleterieActionCard("Scanner", "QR code, carte ou nom", Icons.Default.QrCodeScanner, true, {}, Modifier.weight(1.25f).fillMaxSize())
                    BilleterieActionCard("Guest List", "117 personnes", billeterieGuestListIcon(), false, {}, Modifier.weight(1f).fillMaxSize(), accentTile = true)
                    BilleterieActionCard("POS", "Crédits internes", billeteriePosIcon(), false, {}, Modifier.weight(1f).fillMaxSize())
                }
                androidx.compose.foundation.layout.Row(Modifier.weight(1f).fillMaxWidth(), horizontalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                    androidx.compose.foundation.layout.Column(Modifier.weight(1.25f).fillMaxHeight(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                        BilleterieCompactStatsCard(BilleterieTonight(permanent = 34, temporaryTotal = 22, temporaryEntered = 9, volunteersOnList = 61, companions = 38), Modifier.fillMaxWidth())
                        BilleterieTonightListsCard(
                            listOf(BilleterieTonightList("Nova Lux", 3, 8), BilleterieTonightList("DJ Kalia", 1, 4), BilleterieTonightList("Presse", 5, 5)),
                            {}, Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                    androidx.compose.foundation.layout.Column(Modifier.weight(1f).fillMaxHeight(), verticalArrangement = androidx.compose.foundation.layout.Arrangement.spacedBy(16.dp)) {
                        Box(Modifier.fillMaxWidth().height(330.dp).billeterieHomeCard())
                        BilleterieTonightAccessesCard(
                            listOf(BilleterieTonightAccess(backstage, 6, 2), BilleterieTonightAccess(loge, 1, 0)),
                            Modifier.fillMaxWidth().weight(1f),
                        )
                    }
                }
            }
        }
        render("scanner-desktop", 1440, 900) {
            com.eventmanager.app.ui.screens.DesktopBilleterieScanningScreen(
                onBack = {}, cameraEnabled = false, onToggleCamera = {}, errorMessage = null,
                nfcConnected = true, nfcReaderLabel = "ACS ACR122U", nfcReaderBusy = false,
                cameraPreview = {}, guests = guests, volunteers = listOf(volunteer), includeTemporaryGuests = true,
            )
        }
        render("scanner-phone", 400, 860) {
            com.eventmanager.app.ui.screens.BilleterieScannerScanningScreen(
                onBack = {}, cameraEnabled = false, onToggleCamera = {}, hasCameraPermission = true, cameraAvailable = true,
                onRequestCameraPermission = {}, errorMessage = null, showNfcStrip = true, cameraPreview = {},
                guests = guests, volunteers = listOf(volunteer), includeTemporaryGuests = true,
            )
        }
        render("scanner-tablet", 1194, 834) {
            com.eventmanager.app.ui.screens.BilleterieScannerScanningScreen(
                onBack = {}, cameraEnabled = false, onToggleCamera = {}, hasCameraPermission = true, cameraAvailable = true,
                onRequestCameraPermission = {}, errorMessage = null, showNfcStrip = true, cameraPreview = {},
                guests = guests, volunteers = listOf(volunteer), includeTemporaryGuests = true,
            )
        }
        render("search-results", 600, 400, dark = true) {
            androidx.compose.foundation.layout.Column(Modifier.fillMaxSize().background(VerdictColors.Scanner)) {
                BilleterieSearchField("léa", {}, "Pas de code ? Chercher un nom", dark = true)
                BilleterieSearchResults(
                    billeterieSearchHits("léa", listOf(volunteer), guests, true, java.time.ZoneId.systemDefault(), java.time.LocalDate.now()),
                    "léa",
                    "Personne ne correspond.",
                    {},
                    dark = true,
                )
            }
        }
    }
}
