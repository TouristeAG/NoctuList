package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.background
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
import androidx.compose.ui.unit.dp
import androidx.compose.ui.use
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.AccountTransferType
import com.eventmanager.app.data.models.EntryKind
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryRecord
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.AppTimeZone
import com.eventmanager.app.data.utils.ShiftNights
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.ui.components.AppBackgroundAnimation
import com.eventmanager.app.ui.components.admin.LocalAdminMotion
import com.eventmanager.app.ui.screens.billetterie.CounterBoard
import com.eventmanager.app.ui.screens.billetterie.CounterBoardActions
import com.eventmanager.app.ui.screens.billetterie.CounterBoardState
import com.eventmanager.app.ui.screens.billetterie.HomeSize
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.theme.EventManagerTheme
import com.eventmanager.app.ui.theme.ThemeMode
import org.jetbrains.skia.EncodedImageFormat
import java.io.File
import java.nio.file.Files
import java.time.LocalDate
import java.util.Locale
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Checks the figures of the desktop dashboard and paints it. Set DASHBOARD_RENDER_DIR to keep the pictures. */
@OptIn(ExperimentalComposeUiApi::class)
class DashboardRenderTest {
    private val offset = 6
    private val now = System.currentTimeMillis()
    private val today = ShiftNights.nightOf(now, offset)
    private fun evening(day: LocalDate) = day.atTime(21, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()

    private val configs = listOf("Bar", "Entrée", "Vestiaire").map { JobTypeConfig(name = it) }
    private val venues = listOf(VenueEntity(id = 1, name = "Groove", peopleCounterCount = 187), VenueEntity(id = 2, name = "Le Terreau"))
    private val names = listOf("Léa M.", "Tom R.", "Inès B.", "Noah P.", "Sara K.", "Jules D.", "Maya L.", "Yann F.", "Zoé A.", "Hugo V.", "Nina C.", "Paul G.")
    private val volunteers = names.mapIndexed { i, n ->
        Volunteer(id = "v$i", name = n, lastNameAbbreviation = "", email = "", phoneNumber = "", gender = Gender.entries[i % Gender.entries.size], dateOfBirth = "0${i % 9 + 1}/03/${1985 + i * 2}")
    }
    private val jobs = buildList {
        listOf(0L, 1, 7, 8, 14, 21, 28, 45, 60, 90, 200, -3, -4).forEachIndexed { n, back ->
            repeat(if (back < 0) 3 else 4 + n % 4) { k ->
                add(Job(id = size + 1L, volunteerId = "v${(k + n * 2) % 11}", jobType = JobType.OTHER, jobTypeName = configs[k % 3].name, venueName = venues[n % 2].name, date = evening(today.minusDays(back)), shiftTime = if (k % 2 == 0) ShiftTime.BEFORE_MIDNIGHT else ShiftTime.AFTER_MIDNIGHT))
            }
        }
    }
    private fun temporary(artist: String, days: Long, count: Int, invites: Int) = (1..count).map {
        Guest(name = "$artist $it", invitations = invites, venueName = "Groove", isTemporaryGuest = true, temporaryArtistName = artist, temporaryEventDate = evening(today.plusDays(days)), temporaryVenueName = "Groove")
    }
    private val guests = (1..14).map { Guest(name = "Permanent $it", invitations = it % 3, venueName = "Groove") } +
        temporary("Nova Kestrel", 0, 6, 1) + temporary("Lac Noir", 0, 3, 0) + temporary("Orage Doux", 4, 5, 1) + temporary("Mira & Sol", 11, 2, 0)
    private val transfers = (0..160).map { i ->
        AccountTransfer(
            holderType = AccountHolderType.VOLUNTEER, holderId = "v${i % 12}", holderName = names[i % 12], amount = -6.0,
            type = AccountTransferType.POS_SALE, sourceReference = "s$i", creditAmountPaid = 4.0 + i % 5, cashAmountPaid = 2.5 * (i % 4),
            posVenueName = venues[i % 2].name, createdAt = evening(today.minusDays((i % 40).toLong())) + (i % 5) * 1_800_000L,
        )
    }
    /** Door passes of the last weeks: volunteers, permanents, temporaries, friends, a few repeats, every way in. */
    private val entries = buildList {
        listOf(0L, 1, 2, 7, 8, 9, 14, 15, 16, 21).forEach { back ->
            val day = today.minusDays(back)
            (0 until 18 - back.toInt() % 5).forEach { k ->
                val kind = EntryKind.entries[k % EntryKind.entries.size]
                val at = day.atTime(20, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli() + k * 1_500_000L
                add(
                    EntryRecord(
                        id = "e$back-$k", orgId = "o", day = day.toString(), at = at, kind = kind,
                        personId = if (kind == EntryKind.PERMANENT_GUEST) guests[k % 14].nanoId else "v${k % 12}",
                        personName = if (kind == EntryKind.PERMANENT_GUEST) guests[k % 14].name else names[k % 12],
                        people = 1 + k % 3, reason = EntryReason.GUEST_LIST, via = EntryVia.entries[k % EntryVia.entries.size], repeat = k % 9 == 8,
                    ),
                )
            }
        }
    }
    private val data = todayData(today, now, guests, volunteers, jobs, configs, offset)
    private val reviews = listOf(ReviewItem("Comptes à valider", 2) {}, ReviewItem("Demandes Guest-List", 1) {})

    private fun paint(name: String, width: Int, height: Int, dark: Boolean = false, motion: Boolean = true, tenths: Int = 40, last: Long = tenths * 100_000_000L + 50_000_000L, stats: StatsSection? = null, form: DashboardForm = DashboardForm.Desktop, records: List<EntryRecord>? = null, act: (ImageComposeScene) -> Unit = {}) {
        val previous = Locale.getDefault()
        Locale.setDefault(Locale.FRENCH)
        ShiftsLocale.current = Locale.FRENCH
        val context = PlatformContext(Files.createTempDirectory("dashboard-render").toFile())
        val settings = SettingsManager(context)
        // Made once, outside the scene: a new loader at each frame would read the entries again.
        val loadEntries = records?.let { list ->
            val read: suspend (String, String) -> List<EntryRecord> = { _, _ -> list }
            read
        }
        try {
            val image = ImageComposeScene(width, height, Density(1f)) {
                CompositionLocalProvider(LocalPlatformContext provides context, LocalAdminMotion provides motion) {
                    EventManagerTheme(themeMode = if (dark) ThemeMode.DARK else ThemeMode.LIGHT) {
                        Box(Modifier.fillMaxSize().background(MaterialTheme.colorScheme.background)) {
                            Background(settings)
                            DashboardFrame(
                                showStats = true, showPos = true, onOpenPosReport = {}, onOpenGuestListPdf = {}, announcements = {}, startOnStats = stats != null, form = form,
                                today = {
                                    val phone = form == DashboardForm.Phone
                                    TodayPage(
                                        data, recentSales(transfers, today, offset), 412.5, "CHF", "23:42", "Prochain jour à 06:00", reviews, TodayActions(),
                                        creditDays = dailyCredits(transfers, today, offset), phoneColumn = form != DashboardForm.Desktop, phone = phone,
                                    ) {
                                        DashboardCard(it) { CounterBoard(CounterBoardState(venues, venues[0], priority = true, canEdit = true), CounterBoardActions(), if (phone) HomeSize.Phone else HomeSize.Desktop, framed = false) }
                                    }
                                },
                                statistics = {
                                    StatisticsPage(StatsInput(guests, volunteers, jobs, venues, configs, transfers, emptyList(), offset, "CHF"), true, settings, if (form == DashboardForm.Phone) 8.dp else 28.dp, stats ?: StatsSection.Volunteers, compact = form == DashboardForm.Phone, loadEntries = loadEntries)
                                },
                            )
                        }
                    }
                }
            }.use { scene ->
                // Real pauses let the background calculations finish; the clock given to the scene drives the animations.
                (0..tenths).forEach { scene.render(it * 100_000_000L); if (stats != null) Thread.sleep(60) }
                act(scene)
                scene.render(last)
            }
            val bytes = image.encodeToData(EncodedImageFormat.PNG)!!.bytes
            System.getenv("DASHBOARD_RENDER_DIR")?.let { File(it, "$name.png").writeBytes(bytes) }
            assertTrue(bytes.size > 20_000, "$name looks empty")
        } finally {
            Locale.setDefault(previous)
        }
    }

    @Composable
    private fun Background(settings: SettingsManager) = AppBackgroundAnimation(style = settings.getBackgroundAnimationStyle(), opacity = settings.getBackgroundAnimationOpacity(), settingsManager = settings, isDesktop = true)

    /** Clicks at a place of the window and lets the result settle until [until] seconds of animation. */
    private fun ImageComposeScene.click(x: Float, y: Float, from: Int = 41, until: Int = 80, button: PointerButton = PointerButton.Primary) {
        val at = Offset(x, y)
        val pressed = PointerButtons(isPrimaryPressed = button == PointerButton.Primary, isSecondaryPressed = button == PointerButton.Secondary)
        sendPointerEvent(PointerEventType.Move, at)
        render(from * 100_000_000L)
        sendPointerEvent(PointerEventType.Press, at, buttons = pressed, button = button)
        sendPointerEvent(PointerEventType.Release, at, buttons = PointerButtons(), button = button)
        (from + 1..until).forEach { render(it * 100_000_000L); Thread.sleep(30) }
    }

    @Test
    fun enlarged() {
        paint("zoom-line", 1440, 1000, last = 8_100_000_000L, stats = StatsSection.Volunteers) { it.click(300f, 400f) }
        paint("zoom-opening", 1440, 1000, last = 4_260_000_000L, stats = StatsSection.Volunteers) { it.click(300f, 400f, until = 42) }
        paint("zoom-period", 1440, 1000, last = 12_100_000_000L, stats = StatsSection.Volunteers) { it.click(300f, 400f); it.click(640f, 150f, from = 81, until = 120) }
        paint("zoom-closed", 1440, 1000, last = 12_100_000_000L, stats = StatsSection.Volunteers) { it.click(300f, 400f); it.click(20f, 500f, from = 81, until = 120) }
        paint("zoom-right-click", 1440, 1000, last = 8_100_000_000L, stats = StatsSection.Volunteers) { it.click(300f, 400f, button = PointerButton.Secondary) }
        paint("zoom-bars-dark", 1440, 1000, last = 8_100_000_000L, dark = true, stats = StatsSection.Volunteers) { it.click(760f, 400f) }
        paint("zoom-pos-small", 900, 700, last = 8_100_000_000L, stats = StatsSection.Pos) { it.click(300f, 450f) }
    }

    @Test
    fun figures() {
        assertEquals(9, data.occupancy.temporaryGuests)
        // Today's lists first, then those of the next 7 days; the list in 11 days is too far.
        assertEquals(listOf("Nova Kestrel", "Lac Noir", "Orage Doux"), data.lists.map { it.artist })
        assertEquals(12, data.volunteers)
        // Shifts of today and yesterday are in the last 7 days, those a week ago are not.
        assertEquals(listOf(0L, 1L), data.shiftDays.map { today.toEpochDay() - it.day.toEpochDay() })
        assertEquals(jobs.count { ShiftNights.nightOf(it.date, offset).let { d -> !d.isAfter(today) && d.isAfter(today.minusDays(7)) } }, data.shiftCount)
        assertEquals(listOf(3L, 4L), data.coming.map { it.day.toEpochDay() - today.toEpochDay() })
        assertEquals(listOf("Orage Doux"), data.coming[1].artists)
    }

    @Test
    fun creditsCountTheLastSevenEventDays() {
        fun sale(at: Long, type: AccountTransferType = AccountTransferType.POS_SALE) = transfers[0].copy(createdAt = at, type = type, cashAmountPaid = 10.0, creditAmountPaid = 5.0)
        val night = today.plusDays(1).atTime(2, 0).atZone(AppTimeZone.zoneId).toInstant().toEpochMilli()
        val nextEvening = evening(today.plusDays(1))
        val other = AccountTransferType.entries.first { it != AccountTransferType.POS_SALE }
        // A sale after midnight belongs to the evening before; six days back is in, seven is out.
        val sales = listOf(sale(evening(today)), sale(night), sale(nextEvening), sale(night, other), sale(evening(today.minusDays(6))), sale(evening(today.minusDays(7))))
        assertEquals(SalesSummary(30.0, 15.0, 3), recentSales(sales, today, offset))
        // Same days for the small bars: today last, the evening six days back first.
        val days = dailyCredits(sales, today, offset)
        assertEquals(7, days.size)
        assertEquals(listOf(5.0, 0.0, 0.0, 0.0, 0.0, 0.0, 10.0), days)
    }

    @Test
    fun phoneAndTablet() {
        paint("phone-today", 390, 2600, form = DashboardForm.Phone)
        paint("phone-stats", 390, 1600, stats = StatsSection.Volunteers, form = DashboardForm.Phone)
        paint("phone-zoom", 390, 844, last = 8_100_000_000L, stats = StatsSection.Volunteers, form = DashboardForm.Phone) { it.click(195f, 420f) }
        paint("tablet-portrait", 800, 2400, form = DashboardForm.Tablet)
        paint("tablet-landscape", 1280, 1100, form = DashboardForm.Tablet)
    }

    @Test
    fun todayPage() {
        paint("today", 1440, 1000)
        paint("today-entering", 1440, 1000, tenths = 3)
        paint("today-dark", 1440, 1000, dark = true)
        paint("today-narrow", 900, 1900, motion = false)
    }

    @Test
    fun statistics() {
        paint("stats-volunteers", 1440, 3600, stats = StatsSection.Volunteers)
        paint("stats-entering", 1440, 1000, tenths = 12, stats = StatsSection.Volunteers)
        paint("stats-guests", 1440, 1300, stats = StatsSection.GuestList)
        paint("stats-pos-dark", 1440, 3600, dark = true, stats = StatsSection.Pos)
        paint("stats-small", 1000, 900, stats = StatsSection.Volunteers)
    }

    @Test
    fun entriesSection() {
        paint("stats-entries", 1440, 2000, stats = StatsSection.Entries, records = entries)
        paint("stats-entries-dark", 1440, 2000, dark = true, stats = StatsSection.Entries, records = entries)
        paint("stats-entries-empty", 1440, 900, stats = StatsSection.Entries, records = emptyList())
        paint("phone-stats-entries", 390, 2600, stats = StatsSection.Entries, form = DashboardForm.Phone, records = entries)
        paint("tablet-stats-entries", 800, 2400, stats = StatsSection.Entries, form = DashboardForm.Tablet, records = entries)
        paint("zoom-entries-nights", 1440, 1000, last = 8_100_000_000L, stats = StatsSection.Entries, records = entries) { it.click(300f, 400f) }
    }

    @Test
    fun entriesSectionOnlyWithTheRecord() {
        assertEquals(listOf(StatsSection.Volunteers, StatsSection.GuestList, StatsSection.Pos), visibleSections(showPos = true))
        assertEquals(listOf(StatsSection.Volunteers, StatsSection.GuestList, StatsSection.Entries), visibleSections(showPos = false, showEntries = true))
    }
}
