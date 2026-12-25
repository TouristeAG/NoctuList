package com.eventmanager.app.ui.components.announcements

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.Alignment
import androidx.compose.ui.ImageComposeScene
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.announcements.Announcement
import com.eventmanager.app.data.announcements.AnnouncementItem
import com.eventmanager.app.data.announcements.AnnouncementSendState
import com.eventmanager.app.data.announcements.AnnouncementSpace
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.AnnouncementsSettingsContent
import com.eventmanager.app.ui.components.AnnouncementsSettingsMode
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.components.admin.LocalAdminSheetOverride
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertTrue

/** Paints the announcement bell, panel, send window, cards and settings. Set ANNOUNCEMENTS_RENDER_DIR to keep the pictures. */
class AnnouncementsRenderTest {
    private val base = 1_766_700_000_000L
    private val minute = 60_000L
    private val venues = listOf(
        VenueEntity(id = 1, name = "Grande salle"),
        VenueEntity(id = 2, name = "Club"),
        VenueEntity(id = 3, name = "Terrasse"),
    )
    private val quick = listOf("Besoin de renfort", "Salle pleine", "On rouvre", "On ferme", "Dernière commande", "Besoin de monnaie", "Merci")

    private fun item(
        id: String,
        space: AnnouncementSpace?,
        venuesTo: List<String>,
        minutesAgo: Long,
        title: String,
        message: String = "",
        unread: Boolean = false,
        mine: Boolean = false,
        all: Boolean = false,
    ) = AnnouncementItem(
        Announcement(id, "org", title, message, base - minutesAgo * minute, if (mine) "me" else "other", space, venuesTo, all),
        mine = mine,
        unread = unread,
    )

    private val items = listOf(
        item("a1", AnnouncementSpace.ADMIN, emptyList(), 3, "Le Club ouvre à 23 h 30", "Prévenez la file : l'entrée du Club se fait par la cour.", mine = true, all = true),
        item("a2", AnnouncementSpace.CLOAKROOM, listOf("Club"), 7, "Vestiaire presque plein", "Plus que 20 cintres. Prévenez à l'entrée que les gros sacs ne sont plus pris.", unread = true),
        item("a3", AnnouncementSpace.POS, listOf("Grande salle"), 18, "Besoin de monnaie", "Il nous faut des pièces de 2 francs. Quelqu'un peut en apporter au bar ?", unread = true),
        item("a4", AnnouncementSpace.TICKETING, listOf("Grande salle"), 34, "On rouvre"),
        item("a5", null, listOf("Grande salle", "Club"), 55, "Salle pleine"),
    )

    private fun paint(name: String, width: Int, height: Int, dark: Boolean, sheet: Boolean? = null, minBytes: Int = 8_000, content: @Composable BoxScope.() -> Unit) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        val context = PlatformContext(Files.createTempDirectory("announcements-render").toFile())
        try {
            val image = ImageComposeScene(width, height, Density(1f)) {
                CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminMotion provides true, LocalAdminSheetOverride provides sheet) {
                    EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) { content() }
                    }
                }
            }.use { scene ->
                (0..24).forEach { scene.render(it * 100_000_000L) }
                scene.render(2_450_000_000L)
            }
            val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            System.getenv("ANNOUNCEMENTS_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
            assertTrue(bytes.size > minBytes, "$name looks empty")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Test
    fun bells() = listOf(false, true).forEach { dark ->
        paint("bells-${if (dark) "dk" else "lt"}", 420, 120, dark, minBytes = 3_000) {
            Row(Modifier.padding(32.dp), horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                AnnouncementBell(unread = 0, onClick = {})
                AnnouncementBell(unread = 2, onClick = {})
                AnnouncementBell(unread = 12, onClick = {}, size = 48.dp)
                AnnouncementBell(unread = 1, onClick = {}, active = true)
            }
        }
    }

    @Test
    fun panelOnComputer() = paint("panel-desktop", 1440, 900, dark = false) {
        Surface(Modifier.align(Alignment.CenterEnd).width(480.dp).fillMaxHeight(), color = MaterialTheme.colorScheme.surface) {
            AnnouncementsPanelContent(items = items, unreadCount = 2, canSend = true, timePattern = "HH:mm", onSend = {}, onRead = {}, onClose = {}, asPage = false)
        }
    }

    @Test
    fun panelOnPhone() = paint("panel-phone", 390, 844, dark = true) {
        AnnouncementsPanelContent(items = items, unreadCount = 2, canSend = true, timePattern = "HH:mm", onSend = {}, onRead = {}, onClose = {}, asPage = true)
    }

    @Test
    fun emptyPanelWithoutSending() = paint("panel-empty", 480, 600, dark = false) {
        AnnouncementsPanelContent(items = emptyList(), unreadCount = 0, canSend = false, timePattern = "HH:mm", onSend = {}, onRead = {}, onClose = {}, asPage = false)
    }

    @Test
    fun sendWindow() = paint("send-desktop", 1440, 900, dark = false, sheet = false) {
        AnnouncementSendWindow(venues, quick, AnnouncementSendState.Idle, onDismiss = {}, onSend = { _, _, _, _ -> }, onFinished = {})
    }

    @Test
    fun sendWindowOnPhone() = paint("send-phone", 390, 844, dark = true, sheet = true) {
        AnnouncementSendWindow(venues, quick, AnnouncementSendState.Idle, onDismiss = {}, onSend = { _, _, _, _ -> }, onFinished = {})
    }

    @Test
    fun sendWindowSent() = paint("send-done", 1440, 900, dark = false, sheet = false) {
        AnnouncementSendWindow(venues, quick, AnnouncementSendState.Sent(listOf("Grande salle", "Club"), allVenues = false), onDismiss = {}, onSend = { _, _, _, _ -> }, onFinished = {})
    }

    @Test
    fun sendWindowFailed() = paint("send-failed", 1440, 900, dark = true, sheet = false) {
        AnnouncementSendWindow(venues, quick, AnnouncementSendState.Failed, onDismiss = {}, onSend = { _, _, _, _ -> }, onFinished = {})
    }

    @Test
    fun cardsOnTablet() = paint("cards-tablet", 1194, 834, dark = true) {
        AnnouncementCards(cards = listOf(items[2], items[1]), timePattern = "HH:mm", compact = false, onAcknowledge = {})
    }

    @Test
    fun cardOnPhone() = paint("card-phone", 390, 844, dark = false) {
        AnnouncementCards(cards = listOf(items[1]), timePattern = "HH:mm", compact = true, onAcknowledge = {})
    }

    @Test
    fun settingsPage() = paint("settings", 1000, 1100, dark = true) {
        val settings = SettingsManager(LocalPlatformContext.current)
        Box(Modifier.padding(32.dp)) {
            AnnouncementsSettingsContent(
                settingsManager = settings,
                activeVenues = venues,
                mode = AnnouncementsSettingsMode.Admin,
                billeterieSendEnabled = true,
                canEditBilleterieSend = true,
                onBilleterieSendEnabledChange = {},
                quickMessages = quick,
                onQuickMessagesChange = {},
            )
        }
    }
}
