package com.eventmanager.app.ui.screens.guestlist

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.admin.LocalAdminBottomInset
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Paints the Guest-List page. Set GUESTLIST_RENDER_DIR to keep the pictures. */
class GuestListRenderTest {
    private val today = LocalDate.of(2026, 12, 21)
    private fun at(d: Int, h: Int = 22, m: Int = 0) = LocalDate.of(2026, 12, d).atTime(h, m).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()

    private val accesses = listOf(VenueAccess("a1", "Le Hangar", "Backstage"), VenueAccess("a2", "Le Hangar", "Salle"), VenueAccess("a3", "La Cave", "Loge"))
    private val volunteers = listOf(Volunteer(id = "v1", name = "Léa Martin", lastNameAbbreviation = "", email = "", phoneNumber = ""), Volunteer(id = "v2", name = "Noah Perret", lastNameAbbreviation = "", email = "", phoneNumber = ""))

    private fun temp(name: String, artist: String, day: Int, access: String, entered: Long = 0L, email: String = "x@mail.ch") = Guest(
        name = name, invitations = 0, venueName = "Le Hangar", isTemporaryGuest = true, temporaryArtistName = artist,
        temporaryEventDate = at(day, 20), temporaryVenueName = "Le Hangar", temporaryAccessIds = access,
        temporaryEntryValidatedAt = entered, email = email, barDiscountPercent = 20,
    )

    private val guests = listOf(
        Guest(name = "Sarah Lenoir", email = "sarah@mail.ch", invitations = 3, venueName = "BOTH", barDiscountPercent = 50, nfcCardUid = "04AB", portalEnabled = true, portalUid = "u1"),
        Guest(name = "Camille Roux", email = "camille@mail.ch", invitations = 2, venueName = "BOTH", barDiscountPercent = 20),
        Guest(name = "Tom Keller", email = "tom@mail.ch", invitations = 2, venueName = "Le Hangar"),
        Guest(name = "Léa Martin", invitations = 1, venueName = "BOTH", isVolunteerBenefit = true, volunteerId = "v1", barDiscountPercent = 50),
        Guest(name = "Noah Perret", invitations = 2, venueName = "BOTH", isVolunteerBenefit = true, volunteerId = "v2", barDiscountPercent = 50),
        temp("DJ Sela", "DJ Sela", 21, "a1,a2", entered = at(21, 22, 14)),
        temp("Marco V.", "DJ Sela", 21, "a1,a2", entered = at(21, 23, 40)),
        temp("Nina R.", "DJ Sela", 21, "a2", email = "").copy(invitations = 1),
        temp("Ana P.", "Kali", 19, "a2", entered = at(19, 23)),
        temp("Ben S.", "Kali", 19, "a2", entered = at(19, 23)),
        temp("Kali", "Kali", 19, "a1,a2", entered = at(19, 22)),
        temp("Léo G.", "Kali", 19, "a2"),
        temp("Mia T.", "Orbit", 12, "a2", entered = at(12, 23)),
        temp("Orbit", "Orbit", 12, "a1,a2"),
        temp("Nova Lux", "Nova Lux", 26, "a1,a2"),
        temp("Rita K.", "Nova Lux", 26, "a2"),
        temp("Rita K.", "Kollektiv", 26, "a2").copy(temporaryVenueName = "", venueName = "BOTH"),
    )

    private val data = GuestListData(guests, volunteers, emptyList(), emptyList(), accesses, today, offsetHours = 6)
    private val actions = GuestListActions({}, {}, {}, listOf(AddMenuEntry("Invité·e") {}), {}, readOnly = false, onHistory = {}, onOpenInvites = {}, onOpenPdf = {})
    private val invitesActions = GuestListActions(
        {}, {}, {}, listOf(AddMenuEntry("Ajouter un·e invité·e") {}), {}, readOnly = false, onHistory = {},
        mode = GuestListMode.Invites, onAddTemporary = {}, temporaryAddMenu = listOf(AddMenuEntry("Nouvelle liste") {}, AddMenuEntry("Créer un formulaire") {}),
    )
    private val extras = GuestListExtras(
        pending = listOf(
            PendingItem("1", "Liste Nova Lux", "Ven. 26 déc. · 5 personnes", {}),
            PendingItem("2", "Retrait pour Eva Schmid", "Sarah Lenoir", {}, QuickAnswer("Retirer", "Garder", {}, {})),
        ),
        venueOptions = listOf("Le Hangar", "La Cave"),
        matchesVenue = { g, venue ->
            val v = if (g.isTemporaryGuest) g.temporaryVenueName.ifBlank { "BOTH" } else g.venueName
            venue == null || v == "BOTH" || v == venue
        },
        balanceOf = { g -> when (g.name) { "Sarah Lenoir" -> 42.5; "Tom Keller" -> -8.0; "DJ Sela" -> 15.0; else -> 0.0 } },
        portalFeature = true,
        liveCounts = listOf("Le Hangar" to 148, "La Cave" to 0),
    )

    @Test
    fun dataGroupsByDay() {
        assertEquals(3, data.temporariesOn(today).size)
        assertEquals(setOf("rita k."), data.duplicateNamesOn(LocalDate.of(2026, 12, 26)))
        assertEquals(listOf("Nina R."), data.withoutEmailOn(today).map { it.name })
        assertEquals(1, data.listsOn(today).size)
        assertEquals(listOf("Backstage", "Salle"), data.accessNames(guests[5]))
    }

    @Test
    fun sortsEveryoneTogether() {
        val rows = listOf(guests[0], guests[1], guests[3], guests[5], Guest(name = "Émile Zay", invitations = 0, venueName = "BOTH"), Guest(name = "fanny B.", invitations = 0, venueName = "BOTH"))
        val az = data.sorted(rows, GuestSort.NameAsc, locale = java.util.Locale.FRENCH).map { it.name }
        assertEquals(listOf("Camille Roux", "DJ Sela", "Émile Zay", "fanny B.", "Léa Martin", "Sarah Lenoir"), az)
        assertEquals(az.reversed(), data.sorted(rows, GuestSort.NameDesc, locale = java.util.Locale.FRENCH).map { it.name })
        assertEquals("Sarah Lenoir", data.sorted(rows, GuestSort.Invitations).first().name)
        assertEquals(GuestSort.Type, GuestSort.of("unknown"))
    }

    private fun render(name: String, width: Int, height: Int, density: Float, dark: Boolean = false, inset: Int = 0, content: @androidx.compose.runtime.Composable () -> Unit) {
        val context = PlatformContext(Files.createTempDirectory("guestlist-render").toFile())
        val image = ImageComposeScene(width = width, height = height, density = Density(density)) {
            CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminBottomInset provides inset.dp) {
                EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                    // The plain surface the app's background paints under its animated lines. The lines
                    // themselves run on timers, which lock this window-less scene, so they are not drawn here.
                    Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.surface)) { content() }
                }
            }
        }.use { scene ->
            (0..20).forEach { scene.render(it * 100_000_000L) }
            scene.render(2_100_000_000L)
        }
        val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
        System.getenv("GUESTLIST_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
        assertTrue(bytes.size > 10_000, "$name looks empty")
    }

    @Test
    fun screens() {
        render("wide", 1440, 940, 1f) { GuestListPage(data, actions, extras, phone = false) }
        val byName = GuestListExtras(extras.pending, extras.venueOptions, extras.matchesVenue, GuestSort.NameAsc)
        render("wide-name", 1440, 940, 1f) { GuestListPage(data, actions, byName, phone = false) }
        val byVenue = GuestListExtras(extras.pending, extras.venueOptions, extras.matchesVenue, GuestSort.Venue)
        render("wide-venue", 1440, 940, 1f) { GuestListPage(data, actions, byVenue, phone = false) }
        render("phone-venue", 780, 1688, 2f, inset = 64) { GuestListPage(data, actions, byVenue, phone = true) }
        render("invites-permanent-venue", 1440, 940, 1f) { GuestListPage(data, invitesActions, byVenue, phone = false) }
        render("wide-dark", 1440, 940, 1f, dark = true) { GuestListPage(data, actions, extras, phone = false) }
        render("tablet", 1668, 2388, 2f) { GuestListPage(data, actions, extras, phone = false) }
        render("phone", 780, 1688, 2f, inset = 64) { GuestListPage(data, actions, extras, phone = true) }
        render("phone-dark", 780, 1688, 2f, dark = true, inset = 64) { GuestListPage(data, actions, extras, phone = true) }
        render("phone-small-dark", 720, 1280, 2f, dark = true, inset = 64) { GuestListPage(data, actions, byName, phone = true) }
        // An empty day under the Temporaires filter, and a selection with its docked bar.
        render("phone-temporary-empty", 780, 1688, 2f, inset = 64) {
            GuestListPhoneLayout(data, actions, extras, androidx.compose.runtime.remember { GuestListState(today.plusDays(1), GuestFilter.Temporary) })
        }
        // The Invité·e·s page, one picture per tab, wide and phone.
        render("invites-permanent", 1440, 940, 1f) { GuestListPage(data, invitesActions, extras, phone = false) }
        render("invites-temporary", 1440, 940, 1f) {
            InvitesWideLayout(data, invitesActions, extras, androidx.compose.runtime.remember { GuestListState(today, GuestFilter.Temporary).apply { tab = InvitesTab.Temporary } })
        }
        render("invites-temporary-dark", 1440, 940, 1f, dark = true) {
            InvitesWideLayout(data, invitesActions, extras, androidx.compose.runtime.remember { GuestListState(LocalDate.of(2026, 12, 26), GuestFilter.Temporary).apply { tab = InvitesTab.Temporary } })
        }
        render("invites-phone-permanent", 780, 1688, 2f, inset = 64) { GuestListPage(data, invitesActions, extras, phone = true) }
        render("invites-phone-temporary", 780, 1688, 2f, inset = 64) {
            InvitesPhoneLayout(data, invitesActions, extras, androidx.compose.runtime.remember { GuestListState(today, GuestFilter.Temporary).apply { tab = InvitesTab.Temporary } })
        }
        // One venue chosen: La Cave keeps the lists without venue and the guests of every venue.
        render("invites-temporary-cave", 1440, 940, 1f) {
            InvitesWideLayout(data, invitesActions, extras, androidx.compose.runtime.remember { GuestListState(LocalDate.of(2026, 12, 26), GuestFilter.Temporary).apply { tab = InvitesTab.Temporary; venue = "La Cave" } })
        }
        render("phone-selection", 780, 1688, 2f, inset = 64) {
            val state = androidx.compose.runtime.remember { GuestListState(today, GuestFilter.All).apply { checked = setOf(guestKey(guests[0]), guestKey(guests[5])) } }
            GuestListPhoneLayout(data, invitesActions, extras, state)
        }
    }
}
