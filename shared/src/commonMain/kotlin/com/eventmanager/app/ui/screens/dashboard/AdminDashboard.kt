package com.eventmanager.app.ui.screens.dashboard

import androidx.compose.animation.AnimatedContent
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.PictureAsPdf
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.automirrored.filled.ExitToApp
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.portal.reviewQueue
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.SignupReviewListDialog
import com.eventmanager.app.ui.components.settings.certificate.rememberCertificateReviewActive
import com.eventmanager.app.ui.navigation.AdminTab
import com.eventmanager.app.ui.platform.AppAppearanceState
import com.eventmanager.app.ui.platform.LocalAppLocale
import com.eventmanager.app.ui.screens.shifts.LocalShiftsMotion
import com.eventmanager.app.ui.screens.shifts.MainSwitch
import com.eventmanager.app.ui.screens.shifts.ShiftsAddDialog
import com.eventmanager.app.ui.screens.shifts.ShiftsData
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.fadeThrough
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.LocalTime
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem
import com.eventmanager.app.ui.components.admin.AdminHeaderAction
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.screens.billetterie.HomeSize
import androidx.compose.material.icons.outlined.Groups
import androidx.compose.material.icons.outlined.PointOfSale
import com.eventmanager.app.ui.screens.guestlist.GuestRequestsDialog

/**
 * Where the dashboard is shown. [Desktop] is the computer app; [Tablet] keeps the desktop layout
 * when the screen is wide enough and the phone column otherwise; [Phone] is one column, a phone
 * header and the statistics in their phone form.
 */
internal enum class DashboardForm { Desktop, Tablet, Phone }

/**
 * The admin dashboard of every app: what is happening today, and every statistic. It draws no
 * background, so the animated one of the admin area shows between the cards. [extraActions] are
 * header items of one platform only (the Android tablet org switcher and log out). On a phone the
 * header keeps only the bell and a "more" menu (PDF, [onLogout]); [phoneOrgSwitcher] gets its own
 * line under the title.
 */
@Composable
internal fun AdminDashboardScreen(
    guests: List<Guest>,
    volunteers: List<Volunteer>,
    jobs: List<Job>,
    venues: List<VenueEntity>,
    jobTypeConfigs: List<JobTypeConfig>,
    viewModel: EventManagerViewModel,
    settings: SettingsManager,
    adminTabs: List<AdminTab>,
    onOpenTab: (AdminTab) -> Unit,
    onOpenPosReport: () -> Unit,
    onOpenGuestListPdf: () -> Unit,
    form: DashboardForm = DashboardForm.Desktop,
    extraActions: @Composable RowScope.() -> Unit = {},
    onLogout: (() -> Unit)? = null,
    phoneOrgSwitcher: (@Composable () -> Unit)? = null,
) {
    val phone = form == DashboardForm.Phone
    val padding = pagePadding(form)
    val refresh = AppAppearanceState.refreshNonce
    val motion = AppAppearanceState.animations
    val showCounter = remember(settings, refresh) { settings.isPeopleCounterVisible() }
    val showStats = remember(settings, refresh) { settings.isStatisticsVisible() }
    val offsetHours = remember(settings, refresh) { settings.getDateChangeOffsetHours() }
    val currency = remember(settings, refresh) { settings.getCurrencyCode() }
    val spaces by viewModel.enabledSpaces.collectAsState()
    val transfers by viewModel.accountTransfers.collectAsState()
    val balances by viewModel.accountBalances.collectAsState()
    val salesItems by viewModel.salesSheetItems.collectAsState()
    val today = rememberGuestListEffectiveToday(zone = GuestListDefaultZoneId, offsetHours = offsetHours)

    val languageTag = LocalAppLocale.current
    ShiftsLocale.current = remember(languageTag) {
        languageTag.takeIf { it.isNotBlank() }?.let(Locale::forLanguageTag) ?: Locale.getDefault()
    }

    val timeFormat = remember(refresh, languageTag) { DateTimeFormatter.ofPattern(settings.getTimeFormat(), ShiftsLocale.current) }
    // Only the text and the minute are kept, so the page is drawn again when they change and not every second.
    var clock by remember(timeFormat) { mutableStateOf(ZonedDateTime.now(GuestListDefaultZoneId).format(timeFormat)) }
    var minute by remember { mutableStateOf(System.currentTimeMillis() / 60_000L) }
    LaunchedEffect(timeFormat) {
        while (true) {
            clock = ZonedDateTime.now(GuestListDefaultZoneId).format(timeFormat)
            minute = System.currentTimeMillis() / 60_000L
            delay(1_000L)
        }
    }

    // Benefits can end during the evening, so the figures are taken again every minute.
    val data by produceState<TodayData?>(null, today, guests, volunteers, jobs, jobTypeConfigs, offsetHours, minute) {
        value = withContext(Dispatchers.Default) {
            todayData(today, System.currentTimeMillis(), guests, volunteers, jobs, jobTypeConfigs, offsetHours)
        }
    }
    val sales = remember(transfers, today, offsetHours, spaces.pos) { if (spaces.pos) recentSales(transfers, today, offsetHours) else null }
    val creditDays = remember(transfers, today, offsetHours, spaces.pos, phone) { if (spaces.pos && phone) dailyCredits(transfers, today, offsetHours) else emptyList() }
    val credits = remember(balances) { volunteerCredits(balances) }

    var reviewingAccounts by remember { mutableStateOf(false) }
    var reviewingGuestLists by remember { mutableStateOf(false) }
    var addingShift by remember { mutableStateOf(false) }

    CompositionLocalProvider(LocalShiftsMotion provides motion) {
        key(languageTag) {
            val reviews = rememberReviews(viewModel, adminTabs, onOpenTab, onReviewGuestLists = { reviewingGuestLists = true }) { reviewingAccounts = true }
            DashboardFrame(
                showStats = showStats,
                showPos = spaces.pos,
                onOpenPosReport = onOpenPosReport,
                onOpenGuestListPdf = onOpenGuestListPdf,
                form = form,
                extraActions = extraActions,
                onLogout = onLogout,
                phoneOrgSwitcher = phoneOrgSwitcher,
                announcements = { com.eventmanager.app.ui.components.announcements.SpaceAnnouncementBell(viewModel, com.eventmanager.app.data.announcements.AnnouncementSpace.ADMIN, size = 44.dp) },
                today = {
                    data?.let { ready ->
                        TodayPage(
                            data = ready,
                            sales = sales,
                            credits = credits,
                            currency = currency,
                            clock = clock,
                            nextDayAt = if (offsetHours == 0) null else stringResource(
                                Res.string.dashboard_next_day_at,
                                LocalTime.of(Math.floorMod(offsetHours, 24), 0).format(timeFormat),
                            ),
                            reviews = reviews,
                            actions = TodayActions(openTab = onOpenTab, addShift = { addingShift = true }),
                            creditDays = creditDays,
                            phoneColumn = form != DashboardForm.Desktop,
                            phone = phone,
                            counter = if (showCounter) ({ DashboardCounter(viewModel, settings, it, size = if (phone) HomeSize.Phone else HomeSize.Desktop) }) else null,
                        )
                    }
                },
                statistics = {
                    val input = remember(guests, volunteers, jobs, venues, jobTypeConfigs, transfers, salesItems, offsetHours, currency) {
                        StatsInput(guests, volunteers, jobs, venues, jobTypeConfigs, transfers, salesItems, offsetHours, currency)
                    }
                    // The entries record exists for Firebase orgs only; Sheets orgs do not get the section.
                    val recordOn = viewModel.isEntriesRecordEnabled()
                    val loadEntries = remember(viewModel, recordOn) {
                        if (recordOn) {
                            val read: suspend (String, String) -> List<com.eventmanager.app.data.models.EntryRecord> = { from, to -> viewModel.loadEntries(from, to) }
                            read
                        } else {
                            null
                        }
                    }
                    StatisticsPage(input, showPos = spaces.pos, settings = settings, padding = padding, compact = phone, loadEntries = loadEntries)
                },
            )
        }
        if (reviewingAccounts) SignupReviewListDialog(viewModel, compact = phone) { reviewingAccounts = false }
        if (reviewingGuestLists) GuestRequestsDialog(viewModel) { reviewingGuestLists = false }
        if (addingShift && phone) {
            // On a phone, the same add window as the Shifts page there.
            val shiftsData = remember(jobs, volunteers, jobTypeConfigs, venues, offsetHours) { ShiftsData(jobs, volunteers, jobTypeConfigs, venues, offsetHours) }
            com.eventmanager.app.ui.screens.AddJobDialog(
                volunteers = volunteers,
                jobTypeConfigs = jobTypeConfigs,
                venues = venues,
                onDismiss = { addingShift = false },
                onConfirm = { job ->
                    viewModel.addJob(job)
                    addingShift = false
                },
                driveImportAvailable = viewModel.isDriveShiftImportAvailable(),
                onImportJobs = { list, onComplete -> viewModel.importJobs(list, onComplete) },
                jobs = jobs,
                initialDateTime = shiftsData.dateForNight(today),
            )
        } else if (addingShift) {
            ShiftsAddDialog(
                data = remember(jobs, volunteers, jobTypeConfigs, venues, offsetHours) { ShiftsData(jobs, volunteers, jobTypeConfigs, venues, offsetHours) },
                initialDay = today,
                initialVolunteer = null,
                driveImportAvailable = viewModel.isDriveShiftImportAvailable(),
                onAddOne = { viewModel.addJob(it) },
                onAddMany = { list, onComplete -> viewModel.importJobs(list, onComplete) },
                onDismiss = { addingShift = false },
            )
        }
    }
}

private val PagePadding = 28.dp

/** Side margin of the page; on Android the admin shell already adds its own around it. */
private fun pagePadding(form: DashboardForm): Dp = when (form) {
    DashboardForm.Desktop -> PagePadding
    DashboardForm.Tablet -> 16.dp
    DashboardForm.Phone -> 8.dp
}

/** What waits for an admin, each leading to the place where it is handled. Empty queues are left out. */
@Composable
private fun rememberReviews(
    viewModel: EventManagerViewModel,
    adminTabs: List<AdminTab>,
    onOpenTab: (AdminTab) -> Unit,
    onReviewGuestLists: () -> Unit,
    onReviewAccounts: () -> Unit,
): List<ReviewItem> {
    val forms by viewModel.signupForms.collectAsState()
    val guestForms by viewModel.pendingGuestForms.collectAsState()
    val certificates by viewModel.certificateRequests.collectAsState()
    val onboarding by viewModel.onboardingUnseenCount.collectAsState()
    val certificatesOn = rememberCertificateReviewActive(viewModel)
    return listOf(
        ReviewItem(stringResource(Res.string.dashboard_review_accounts), reviewQueue(forms).size, onReviewAccounts),
        ReviewItem(stringResource(Res.string.dashboard_review_guest_lists), guestForms.size, onReviewGuestLists),
        ReviewItem(stringResource(Res.string.dashboard_review_certificates), if (certificatesOn) certificates.size else 0) { onOpenTab(AdminTab.Volunteers) },
        ReviewItem(stringResource(Res.string.dashboard_review_onboarding), if (AdminTab.Onboarding in adminTabs) onboarding else 0) { onOpenTab(AdminTab.Onboarding) },
    ).filter { it.count > 0 }
}

/** The bar with the two pages and the actions, and the page below it. */
@Composable
internal fun DashboardFrame(
    showStats: Boolean,
    showPos: Boolean,
    onOpenPosReport: () -> Unit,
    onOpenGuestListPdf: () -> Unit,
    announcements: @Composable () -> Unit,
    startOnStats: Boolean = false,
    form: DashboardForm = DashboardForm.Desktop,
    extraActions: @Composable RowScope.() -> Unit = {},
    onLogout: (() -> Unit)? = null,
    phoneOrgSwitcher: (@Composable () -> Unit)? = null,
    today: @Composable () -> Unit,
    statistics: @Composable () -> Unit,
) {
    val motion = com.eventmanager.app.ui.components.admin.adminMotionOn()
    var stats by remember { mutableStateOf(startOnStats) }
    val onStats = stats && showStats
    val padding = pagePadding(form)
    val pages = listOf(false to stringResource(Res.string.dashboard_tab_today), true to stringResource(Res.string.dashboard_tab_stats))
    Column(Modifier.fillMaxSize()) {
        if (form == DashboardForm.Phone) {
            // Phone: the title keeps the first row with only the bell and a "more" menu; the org
            // switcher gets its own line, then the two pages on a full width switch.
            val below: (@Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit)? =
                if (showStats || phoneOrgSwitcher != null) ({
                    phoneOrgSwitcher?.invoke()
                    if (showStats) MainSwitch(pages, onStats, { stats = it }, modifier = Modifier.fillMaxWidth(), segmentWidth = null)
                }) else null
            AdminPhoneHeader(
                title = stringResource(Res.string.dashboard_title),
                actions = {
                    announcements()
                    PhoneMoreButton(showPos, onOpenGuestListPdf, onOpenPosReport, onLogout)
                },
                below = below,
            )
            Spacer(Modifier.height(8.dp))
        } else {
            Row(
                Modifier.fillMaxWidth().padding(horizontal = padding, vertical = 18.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(10.dp),
            ) {
                if (showStats) MainSwitch(pages, onStats, { stats = it }, segmentWidth = 148.dp)
                Spacer(Modifier.weight(1f))
                extraActions()
                PdfButton(showPos, onOpenGuestListPdf, onOpenPosReport)
                announcements()
            }
        }
        AnimatedContent(onStats, transitionSpec = { fadeThrough(motion) }, modifier = Modifier.weight(1f), label = "dashboardPage") { shown ->
            if (shown) {
                statistics()
            } else {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = padding)) {
                    today()
                    // Ends above the QR button at the bottom left.
                    Spacer(Modifier.height(com.eventmanager.app.ui.components.admin.adminBottomPadding(12.dp)))
                }
            }
        }
    }
}

/**
 * The "more" button of the phone header: "Créer un PDF" (straight to the Guest-List PDF, or to the
 * Guest-List / POS choice when the POS is on) and "Se déconnecter".
 */
@Composable
private fun PhoneMoreButton(showPos: Boolean, onGuestList: () -> Unit, onPos: () -> Unit, onLogout: (() -> Unit)?) {
    var open by remember { mutableStateOf(false) }
    var pdfChoice by remember { mutableStateOf(false) }
    val close: () -> Unit = { open = false; pdfChoice = false }
    Box {
        AdminHeaderAction(Icons.Default.MoreVert, stringResource(Res.string.settings_more_options_cd), onClick = { open = true })
        AdminMenu(expanded = open, onDismissRequest = close) {
            if (pdfChoice) {
                AdminMenuItem(text = stringResource(Res.string.dashboard_guest_list), onClick = { close(); onGuestList() }, icon = Icons.Outlined.Groups)
                AdminMenuItem(text = stringResource(Res.string.pos_report_title), onClick = { close(); onPos() }, icon = Icons.Outlined.PointOfSale)
            } else {
                AdminMenuItem(
                    text = stringResource(Res.string.dashboard_create_pdf),
                    onClick = { if (showPos) pdfChoice = true else { close(); onGuestList() } },
                    icon = Icons.Default.PictureAsPdf,
                )
                if (onLogout != null) {
                    AdminMenuItem(text = stringResource(Res.string.settings_logout), onClick = { close(); onLogout() }, icon = Icons.AutoMirrored.Filled.ExitToApp, danger = true)
                }
            }
        }
    }
}

/** "Créer un PDF": the Guest-List PDF, or a menu with the POS report too when the POS is on. [round] is the phone header form. */
@Composable
private fun PdfButton(showPos: Boolean, onGuestList: () -> Unit, onPos: () -> Unit, round: Boolean = false) {
    var open by remember { mutableStateOf(false) }
    val click: () -> Unit = { if (showPos) open = true else onGuestList() }
    Box {
        if (round) {
            AdminHeaderAction(Icons.Default.PictureAsPdf, stringResource(Res.string.dashboard_create_pdf), onClick = click)
        } else {
            PillButton(stringResource(Res.string.dashboard_create_pdf), Icons.Default.PictureAsPdf, primary = false, modifier = Modifier.height(44.dp), onClick = click)
        }
        AdminMenu(expanded = open, onDismissRequest = { open = false }) {
            AdminMenuItem(text = stringResource(Res.string.dashboard_guest_list), onClick = { open = false; onGuestList() }, icon = Icons.Outlined.Groups)
            AdminMenuItem(text = stringResource(Res.string.pos_report_title), onClick = { open = false; onPos() }, icon = Icons.Outlined.PointOfSale)
        }
    }
}
