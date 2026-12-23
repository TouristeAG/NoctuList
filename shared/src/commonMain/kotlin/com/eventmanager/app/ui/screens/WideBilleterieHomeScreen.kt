package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.KeepScreenAwakeToggle
import com.eventmanager.app.ui.components.KeepAwakeSpace
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material.icons.filled.Event
import androidx.compose.material.icons.filled.Group
import androidx.compose.material.icons.filled.List
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.VerticalDivider
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.shadow
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.resources.billeterie_desktop_back
import com.eventmanager.app.resources.billeterie_desktop_guest_list_hint
import com.eventmanager.app.resources.billeterie_desktop_overview_label
import com.eventmanager.app.resources.billeterie_desktop_scanner_hint
import com.eventmanager.app.resources.billeterie_button_guest_list
import com.eventmanager.app.resources.billeterie_button_scanner
import com.eventmanager.app.resources.billeterie_stat_permanent_guests
import com.eventmanager.app.resources.billeterie_stat_temporary_guests_today
import com.eventmanager.app.resources.billeterie_stat_total_without_invites
import com.eventmanager.app.resources.billeterie_stat_volunteers_on_list
import com.eventmanager.app.resources.dashboard_calculation_time_info
import com.eventmanager.app.resources.dashboard_date_offset_hours
import com.eventmanager.app.resources.dashboard_date_offset_zero
import com.eventmanager.app.resources.pos_welcome_button
import com.eventmanager.app.resources.settings_title
import com.eventmanager.app.resources.setup_back
import com.eventmanager.app.resources.ticket_check_mode
import com.eventmanager.app.resources.welcome_pos_hint
import com.eventmanager.app.resources.welcome_ticketing_hint
import com.eventmanager.app.ui.components.FirebaseOrgSwitcher
import com.eventmanager.app.ui.components.FirebaseOrgSwitcherPlacement
import com.eventmanager.app.ui.components.PeopleCounter
import com.eventmanager.app.ui.components.SendAnnouncementButton
import com.eventmanager.app.ui.components.SyncStatusPill
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.ProvideAdminMotion
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminPress
import androidx.compose.animation.core.animateFloat
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import androidx.compose.material.icons.filled.Campaign
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.Font
import org.jetbrains.compose.resources.stringResource

@Composable
fun WideBilleterieHomeScreen(
    guests: List<Guest>,
    viewModel: EventManagerViewModel,
    onBack: () -> Unit,
    onOpenGuestList: () -> Unit,
    onOpenScanner: () -> Unit,
    onOpenPos: () -> Unit,
    onOpenSettings: () -> Unit,
    modifier: Modifier = Modifier,
    hoverEnabled: Boolean = false,
    /**
     * Tablet portrait: stack the Guest list / POS buttons side by side above a full-width
     * people counter instead of the landscape two-column row (counter text needs width).
     */
    stackCounterBelowActions: Boolean = false,
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    val isPeopleCounterVisible = settingsManager.isPeopleCounterVisible()
    val isClockVisible = settingsManager.isBilleterieClockVisible()
    val dateChangeOffsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val guestListZone = GuestListDefaultZoneId
    val guestListEffectiveToday = rememberGuestListEffectiveToday(
        zone = guestListZone,
        offsetHours = dateChangeOffsetHours,
    )
    val announcementsSendEnabled by viewModel.announcementsBilleterieSendEnabled.collectAsState()
    val spaces by viewModel.enabledSpaces.collectAsState()

    LaunchedEffect(isPeopleCounterVisible) {
        if (isPeopleCounterVisible) {
            viewModel.refreshVenuesForPeopleCounterQuietly()
        }
    }

    val tonight = remember(guests, guestListEffectiveToday) {
        com.eventmanager.app.ui.screens.billetterie.billeterieTonight(guests, guestListZone, guestListEffectiveToday)
    }
    val volunteers by viewModel.volunteers.collectAsState()
    val temporaryFeatures = com.eventmanager.app.ui.components.rememberTemporaryGuestFeatures(viewModel)
    val entrance = rememberAdminEntrance(Unit)

    ProvideAdminMotion(settingsManager) {
        Column(modifier = modifier.fillMaxSize()) {
            WideBilleterieTopBar(
                viewModel = viewModel,
                onBack = onBack,
                onOpenSettings = onOpenSettings,
                onAnnounce = if (announcementsSendEnabled) ({ viewModel.openSendAnnouncementDialog() }) else null,
            )
            val clock: @Composable (Modifier) -> Unit = { m ->
                WideBilleterieHeaderBanner(settingsManager = settingsManager, showClock = isClockVisible, modifier = m)
            }
            val scanner: @Composable (Modifier) -> Unit = { m ->
                WideBilleterieScannerHero(
                    title = stringResource(Res.string.billeterie_button_scanner),
                    subtitle = stringResource(Res.string.billeterie_desktop_scanner_hint),
                    onClick = onOpenScanner,
                    hoverEnabled = hoverEnabled,
                    modifier = m,
                )
            }
            val search: @Composable (Modifier) -> Unit = { m ->
                WideBilleterieHomeSearch(
                    volunteers = volunteers,
                    guests = guests,
                    includeTemporary = temporaryFeatures.enabled,
                    onPick = { match ->
                        com.eventmanager.app.ui.screens.billetterie.BilleteriePendingMatch.match = match
                        onOpenScanner()
                    },
                    modifier = m,
                )
            }
            val actions: @Composable (Modifier) -> Unit = { m ->
                Row(m.height(IntrinsicSize.Max), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                    WideBilleterieSecondaryAction(
                        title = stringResource(Res.string.billeterie_button_guest_list),
                        subtitle = stringResource(Res.string.billeterie_desktop_guest_list_hint),
                        icon = Icons.Default.List,
                        onClick = onOpenGuestList,
                        hoverEnabled = hoverEnabled,
                        modifier = Modifier.weight(1f).fillMaxHeight(),
                    )
                    if (spaces.pos) {
                        WideBilleterieSecondaryAction(
                            title = stringResource(Res.string.pos_welcome_button),
                            subtitle = stringResource(Res.string.welcome_pos_hint),
                            icon = Icons.Default.PointOfSale,
                            onClick = onOpenPos,
                            hoverEnabled = hoverEnabled,
                            modifier = Modifier.weight(1f).fillMaxHeight(),
                        )
                    }
                }
            }
            val overview: @Composable (Modifier) -> Unit = { m ->
                WideBilleterieOverviewCard(tonight = tonight, modifier = m)
            }
            val counter: @Composable (Modifier) -> Unit = { m ->
                if (isPeopleCounterVisible) {
                    PeopleCounter(
                        isPhone = false,
                        useDesktopLayout = true,
                        viewModel = viewModel,
                        modifier = m.height(300.dp),
                    )
                }
            }

            if (stackCounterBelowActions) {
                // Tablet portrait: one column, the evening figures under the actions.
                Column(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .verticalScroll(rememberScrollState())
                        .padding(horizontal = 28.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    clock(Modifier.fillMaxWidth().adminEntrance(0, entrance = entrance))
                    scanner(Modifier.fillMaxWidth().adminEntrance(1, entrance = entrance))
                    search(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                    actions(Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
                    overview(Modifier.fillMaxWidth().adminEntrance(4, entrance = entrance))
                    counter(Modifier.fillMaxWidth().adminEntrance(5, entrance = entrance))
                }
            } else {
                Row(
                    Modifier
                        .weight(1f)
                        .fillMaxWidth()
                        .padding(horizontal = 40.dp, vertical = 28.dp),
                    horizontalArrangement = Arrangement.spacedBy(24.dp),
                ) {
                    Column(
                        Modifier.weight(1.25f).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        clock(Modifier.fillMaxWidth().adminEntrance(0, entrance = entrance))
                        scanner(Modifier.fillMaxWidth().adminEntrance(1, entrance = entrance))
                        search(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                        actions(Modifier.fillMaxWidth().adminEntrance(3, entrance = entrance))
                    }
                    Column(
                        Modifier.weight(1f).widthIn(max = 520.dp).fillMaxHeight().verticalScroll(rememberScrollState()),
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        overview(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance))
                        counter(Modifier.fillMaxWidth().adminEntrance(4, entrance = entrance))
                    }
                }
            }
        }
    }
}

/** The home search: names only, choosing one opens the scanner on that person. */
@Composable
private fun WideBilleterieHomeSearch(
    volunteers: List<com.eventmanager.app.data.models.Volunteer>,
    guests: List<Guest>,
    includeTemporary: Boolean,
    onPick: (com.eventmanager.app.ui.components.ScannerMatch) -> Unit,
    modifier: Modifier = Modifier,
) {
    val platformContext = LocalPlatformContext.current
    val offsetHours = remember(platformContext) { settingsManagerFor(platformContext).getDateChangeOffsetHours() }
    val today = rememberGuestListEffectiveToday(zone = GuestListDefaultZoneId, offsetHours = offsetHours)
    var query by remember { mutableStateOf("") }
    val hits = remember(query, volunteers, guests, includeTemporary, today) {
        com.eventmanager.app.ui.screens.billetterie.billeterieSearchHits(query, volunteers, guests, includeTemporary, GuestListDefaultZoneId, today)
    }
    val pick: (com.eventmanager.app.ui.components.ScannerMatch) -> Unit = { query = ""; onPick(it) }
    Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
        com.eventmanager.app.ui.screens.billetterie.BilleterieSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(Res.string.billetterie_search_placeholder),
            onDone = { hits.firstOrNull()?.let { pick(it.match) } },
            modifier = Modifier.fillMaxWidth(),
        )
        com.eventmanager.app.ui.screens.billetterie.BilleterieSearchResults(
            hits = hits,
            query = query,
            emptyText = stringResource(Res.string.billetterie_search_empty),
            onPick = pick,
        )
    }
}

/** "Vue du soir": a ring for temporary guests in, then who is on the list tonight. */
@Composable
private fun WideBilleterieOverviewCard(
    tonight: com.eventmanager.app.ui.screens.billetterie.BilleterieTonight,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    GlassCard(modifier) {
        Column(Modifier.padding(24.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            AdminSectionLabel(stringResource(Res.string.billeterie_desktop_overview_label))
            if (tonight.temporaryTotal > 0) {
                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
                    val progress = animatedProgress(tonight.temporaryEntered.toFloat() / tonight.temporaryTotal)
                    val track = scheme.outlineVariant.copy(alpha = 0.35f)
                    val fill = positiveColor()
                    Box(Modifier.size(112.dp), contentAlignment = Alignment.Center) {
                        androidx.compose.foundation.Canvas(Modifier.fillMaxSize()) {
                            val stroke = 12.dp.toPx()
                            val inset = stroke / 2
                            val arcSize = androidx.compose.ui.geometry.Size(size.width - stroke, size.height - stroke)
                            val topLeft = androidx.compose.ui.geometry.Offset(inset, inset)
                            drawArc(track, -90f, 360f, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke))
                            drawArc(fill, -90f, 360f * progress, false, topLeft, arcSize, style = androidx.compose.ui.graphics.drawscope.Stroke(stroke, cap = androidx.compose.ui.graphics.StrokeCap.Round))
                        }
                        Row(verticalAlignment = Alignment.Bottom) {
                            RollingNumber(tonight.temporaryEntered, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = scheme.onSurface)
                            Text("/${tonight.temporaryTotal}", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = scheme.onSurfaceVariant)
                        }
                    }
                    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                        Text(stringResource(Res.string.billetterie_stat_temp_entered), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurface)
                        Text(
                            stringResource(Res.string.billetterie_temp_entered_short, tonight.temporaryEntered, tonight.temporaryTotal),
                            style = MaterialTheme.typography.bodyMedium,
                            color = positiveColor(),
                            fontWeight = FontWeight.SemiBold,
                        )
                    }
                }
                HorizontalDivider(color = adminBorderColor())
            }
            WideBilleterieOverviewLine(stringResource(Res.string.billeterie_stat_permanent_guests), tonight.permanent)
            WideBilleterieOverviewLine(stringResource(Res.string.billeterie_stat_temporary_guests_today), tonight.temporaryTotal)
            WideBilleterieOverviewLine(stringResource(Res.string.billeterie_stat_volunteers_on_list), tonight.volunteersOnList)
            HorizontalDivider(color = adminBorderColor())
            WideBilleterieOverviewLine(stringResource(Res.string.billeterie_stat_total_without_invites), tonight.onList, strong = true)
        }
    }
}

@Composable
private fun WideBilleterieOverviewLine(label: String, value: Int, strong: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Text(
            label,
            style = if (strong) MaterialTheme.typography.titleMedium else MaterialTheme.typography.bodyLarge,
            fontWeight = if (strong) FontWeight.SemiBold else FontWeight.Normal,
            color = if (strong) scheme.onSurface else scheme.onSurfaceVariant,
            modifier = Modifier.weight(1f),
        )
        RollingNumber(
            value,
            style = if (strong) MaterialTheme.typography.headlineSmall else MaterialTheme.typography.titleLarge,
            fontWeight = FontWeight.Bold,
            color = scheme.onSurface,
        )
    }
}

@Composable
private fun WideBilleterieTopBar(
    viewModel: EventManagerViewModel,
    onBack: () -> Unit,
    onOpenSettings: () -> Unit,
    onAnnounce: (() -> Unit)? = null,
) {
    val colorScheme = MaterialTheme.colorScheme

    Surface(
        modifier = Modifier.fillMaxWidth(),
        color = colorScheme.surface.copy(alpha = 0.98f),
        tonalElevation = 1.dp,
        shadowElevation = 2.dp,
        border = androidx.compose.foundation.BorderStroke(
            width = 1.dp,
            color = colorScheme.outlineVariant.copy(alpha = 0.35f),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 20.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                TextButton(onClick = onBack) {
                    Icon(
                        Icons.AutoMirrored.Filled.ArrowBack,
                        contentDescription = stringResource(Res.string.setup_back),
                        modifier = Modifier.size(18.dp),
                    )
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.billeterie_desktop_back))
                }
                Spacer(Modifier.weight(1f))
                FirebaseOrgSwitcher(
                    viewModel = viewModel,
                    placement = FirebaseOrgSwitcherPlacement.TopBarBeforeSync,
                )
                KeepScreenAwakeToggle(KeepAwakeSpace.Billeterie)
                SyncStatusPill(viewModel = viewModel)
                if (onAnnounce != null) {
                    Spacer(Modifier.width(8.dp))
                    AdminFilterPill(
                        label = stringResource(Res.string.announcement_button_label),
                        selected = false,
                        onClick = onAnnounce,
                        leading = { Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp)) },
                    )
                }
                IconButton(onClick = onOpenSettings) {
                    Icon(
                        Icons.Default.Settings,
                        contentDescription = stringResource(Res.string.settings_title),
                        // Match the phone TopAppBar action colour; the translucent surface copy
                        // above does not resolve a content colour, which left this icon black.
                        tint = colorScheme.onSurface,
                    )
                }
            }
            HorizontalDivider(color = colorScheme.outlineVariant.copy(alpha = 0.28f))
        }
    }
}

@Composable
private fun WideBilleterieHeaderBanner(
    settingsManager: SettingsManager,
    showClock: Boolean,
    modifier: Modifier = Modifier,
    permanentGuestCount: Int? = null,
    temporaryGuestCount: Int? = null,
    volunteersOnList: Int? = null,
    totalWithoutInvites: Int? = null,
) {
    val colorScheme = MaterialTheme.colorScheme
    val fontFamily = rememberWideBilleterieFontFamily()
    val shape = RoundedCornerShape(24.dp)
    val showInlineStats = permanentGuestCount != null &&
        temporaryGuestCount != null &&
        volunteersOnList != null &&
        totalWithoutInvites != null

    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = shape,
        color = colorScheme.surface.copy(alpha = 0.92f),
        border = androidx.compose.foundation.BorderStroke(
            1.dp,
            colorScheme.outlineVariant.copy(alpha = 0.36f),
        ),
    ) {
        Column(Modifier.fillMaxWidth()) {
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 28.dp, vertical = 24.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(
                    modifier = Modifier
                        .width(4.dp)
                        .height(54.dp)
                        .clip(RoundedCornerShape(999.dp))
                        .background(colorScheme.primary.copy(alpha = 0.72f)),
                )
                Spacer(Modifier.width(18.dp))
                Column(
                    modifier = Modifier.weight(1f),
                    verticalArrangement = Arrangement.spacedBy(6.dp),
                ) {
                    Text(
                        text = stringResource(Res.string.ticket_check_mode),
                        style = MaterialTheme.typography.headlineLarge.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.ExtraBold,
                            letterSpacing = 0.2.sp,
                        ),
                        color = colorScheme.onSurface,
                    )
                    Text(
                        text = stringResource(Res.string.welcome_ticketing_hint),
                        style = MaterialTheme.typography.bodyLarge.copy(
                            fontFamily = fontFamily,
                            fontWeight = FontWeight.Medium,
                        ),
                        color = colorScheme.onSurfaceVariant,
                        modifier = Modifier.widthIn(max = 500.dp),
                    )
                }

                if (showClock) {
                    VerticalDivider(
                        modifier = Modifier
                            .padding(horizontal = 28.dp)
                            .height(58.dp),
                        color = colorScheme.outlineVariant.copy(alpha = 0.32f),
                    )
                    WideBilleterieClockReadout(settingsManager = settingsManager)
                }
            }

        }
    }
}

@Composable
private fun rememberWideBilleterieFontFamily(): FontFamily {
    val light = Font(Res.font.nunito_light, weight = FontWeight.Light)
    val regular = Font(Res.font.nunito_regular, weight = FontWeight.Normal)
    val medium = Font(Res.font.nunito_medium, weight = FontWeight.Medium)
    val semiBold = Font(Res.font.nunito_semibold, weight = FontWeight.SemiBold)
    val bold = Font(Res.font.nunito_bold, weight = FontWeight.Bold)
    val extraBold = Font(Res.font.nunito_extrabold, weight = FontWeight.ExtraBold)
    val black = Font(Res.font.nunito_black, weight = FontWeight.Black)
    val lightItalic = Font(Res.font.nunito_light_italic, weight = FontWeight.Light, style = FontStyle.Italic)
    val regularItalic = Font(Res.font.nunito_regular_italic, weight = FontWeight.Normal, style = FontStyle.Italic)
    val extraLight = Font(Res.font.nunito_light, weight = FontWeight.ExtraLight)
    val extraLightItalic = Font(Res.font.nunito_light_italic, weight = FontWeight.ExtraLight, style = FontStyle.Italic)
    return remember(
        light, regular, medium, semiBold, bold, extraBold, black,
        lightItalic, regularItalic, extraLight, extraLightItalic,
    ) {
        FontFamily(
            light, regular, medium, semiBold, bold, extraBold, black,
            lightItalic, regularItalic, extraLight, extraLightItalic,
        )
    }
}

@Composable
private fun WideBilleterieClockReadout(settingsManager: SettingsManager) {
    val zone = GuestListDefaultZoneId
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val timeFormatPattern = settingsManager.getTimeFormat()
    val dateFormatPattern = settingsManager.getDateFormat()
    val effectiveToday = rememberGuestListEffectiveToday(zone = zone, offsetHours = offsetHours)
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }

    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now(zone)
            delay(1_000L)
        }
    }

    val locale = Locale.getDefault()
    val timeFormatter = remember(timeFormatPattern, locale) {
        DateTimeFormatter.ofPattern(timeFormatPattern, locale)
    }
    val dateFormatter = remember(dateFormatPattern, locale) {
        DateTimeFormatter.ofPattern(dateFormatPattern, locale)
    }
    val effectiveNow = remember(now, offsetHours) {
        now.toLocalDateTime().minusHours(offsetHours.toLong())
    }
    val effectiveTimeText = effectiveNow.format(timeFormatter)
    val offsetValueText = when (offsetHours) {
        0 -> stringResource(Res.string.dashboard_date_offset_zero)
        else -> {
            val signedHours = if (offsetHours > 0) "+$offsetHours" else offsetHours.toString()
            stringResource(Res.string.dashboard_date_offset_hours, signedHours)
        }
    }
    val calculationTimeInfo = stringResource(
        Res.string.dashboard_calculation_time_info,
        effectiveTimeText,
        offsetValueText,
    )

    val colorScheme = MaterialTheme.colorScheme
    val fontFamily = rememberWideBilleterieFontFamily()

    Column(
        horizontalAlignment = Alignment.End,
        verticalArrangement = Arrangement.spacedBy(2.dp),
        modifier = Modifier.widthIn(min = 168.dp, max = 260.dp),
    ) {
        Text(
            text = now.format(timeFormatter),
            style = MaterialTheme.typography.displaySmall.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Bold,
                letterSpacing = 1.2.sp,
                lineHeight = 40.sp,
            ),
            color = colorScheme.onSurface,
        )
        Text(
            text = effectiveToday.format(dateFormatter),
            style = MaterialTheme.typography.titleMedium.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.SemiBold,
            ),
            color = colorScheme.primary,
        )
        Text(
            text = calculationTimeInfo,
            style = MaterialTheme.typography.labelSmall.copy(
                fontFamily = fontFamily,
                fontWeight = FontWeight.Medium,
                lineHeight = 14.sp,
            ),
            color = colorScheme.onSurfaceVariant.copy(alpha = 0.72f),
            textAlign = TextAlign.End,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

private val WideBilleterieActionCardHeight = 116.dp
private val WideBilleterieActionCardCorner = 24.dp
private val WideBilleterieActionIconWell = 56.dp
private val WideBilleterieActionIconSize = 28.dp
private val WideBilleterieActionHorizontalPadding = 28.dp
private val WideBilleterieActionItemSpacing = 20.dp

@Composable
private fun WideBilleterieActionCardContent(
    title: String,
    subtitle: String,
    icon: ImageVector,
    titleColor: Color,
    subtitleColor: Color,
    iconTint: Color,
    iconWellBackground: Color,
    trailingContent: (@Composable () -> Unit)? = null,
) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(WideBilleterieActionItemSpacing),
    ) {
        Box(
            modifier = Modifier
                .size(WideBilleterieActionIconWell)
                .clip(CircleShape)
                .background(iconWellBackground),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                icon,
                contentDescription = null,
                tint = iconTint,
                modifier = Modifier.size(WideBilleterieActionIconSize),
            )
        }
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Text(
                text = title,
                style = MaterialTheme.typography.headlineSmall,
                fontWeight = FontWeight.Bold,
                color = titleColor,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                text = subtitle,
                style = MaterialTheme.typography.bodyMedium,
                color = subtitleColor,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        trailingContent?.invoke()
    }
}

/** The big Scanner button: the one thing the door does most, always in the primary colour. */
@Composable
private fun WideBilleterieScannerHero(
    title: String,
    subtitle: String,
    onClick: () -> Unit,
    hoverEnabled: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered = hoverEnabled && interactionSource.collectIsHoveredAsState().value
    val shape = RoundedCornerShape(WideBilleterieActionCardCorner)
    val motion = com.eventmanager.app.ui.components.admin.adminMotionOn()
    val pulse = androidx.compose.animation.core.rememberInfiniteTransition(label = "scannerPulse")
    val ring by pulse.animateFloat(
        initialValue = 0f,
        targetValue = 1f,
        animationSpec = androidx.compose.animation.core.infiniteRepeatable(tween(2400, easing = androidx.compose.animation.core.LinearEasing)),
        label = "scannerRing",
    )
    Box(
        modifier = modifier
            .fillMaxWidth()
            .height(132.dp)
            .adminPress(interactionSource, pressedScale = 0.985f, hoverScale = 1.01f)
            .then(
                if (isHovered) Modifier.shadow(14.dp, shape, clip = false, ambientColor = colorScheme.primary.copy(alpha = 0.2f), spotColor = colorScheme.primary.copy(alpha = 0.3f))
                else Modifier,
            )
            .clip(shape)
            .background(colorScheme.primary)
            .then(if (hoverEnabled) Modifier.hoverable(interactionSource) else Modifier)
            .clickable(interactionSource = interactionSource, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .padding(horizontal = WideBilleterieActionHorizontalPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.size(72.dp), contentAlignment = Alignment.Center) {
                if (motion) {
                    Box(
                        Modifier
                            .size(72.dp)
                            .graphicsLayer {
                                val k = 0.8f + ring * 0.45f
                                scaleX = k; scaleY = k; alpha = (1f - ring) * 0.5f
                            }
                            .clip(CircleShape)
                            .background(colorScheme.onPrimary.copy(alpha = 0.35f)),
                    )
                }
                Box(
                    Modifier.size(64.dp).clip(CircleShape).background(colorScheme.onPrimary.copy(alpha = 0.16f)),
                    contentAlignment = Alignment.Center,
                ) {
                    Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = colorScheme.onPrimary, modifier = Modifier.size(34.dp))
                }
            }
            Spacer(Modifier.width(WideBilleterieActionItemSpacing))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.ExtraBold, color = colorScheme.onPrimary)
                Text(subtitle, style = MaterialTheme.typography.bodyLarge, color = colorScheme.onPrimary.copy(alpha = 0.82f), maxLines = 2, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.ArrowForward, contentDescription = null, tint = colorScheme.onPrimary, modifier = Modifier.size(26.dp))
        }
    }
}

/** Guest List and Caisse: admin cards, an icon well, title and one line. */
@Composable
private fun WideBilleterieSecondaryAction(
    title: String,
    subtitle: String,
    icon: ImageVector,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    hoverEnabled: Boolean = false,
) {
    val colorScheme = MaterialTheme.colorScheme
    val interactionSource = remember { MutableInteractionSource() }
    val isHovered = hoverEnabled && interactionSource.collectIsHoveredAsState().value
    val shape = RoundedCornerShape(22.dp)
    Row(
        modifier = modifier
            .fillMaxWidth()
            .defaultMinSize(minHeight = 92.dp)
            .adminPress(interactionSource, pressedScale = 0.98f, hoverScale = 1.015f)
            .clip(shape)
            .background(if (isHovered) colorScheme.surfaceContainerHigh else com.eventmanager.app.ui.components.admin.adminCardColor())
            .border(1.dp, if (isHovered) colorScheme.primary.copy(alpha = 0.35f) else adminBorderColor(), shape)
            .then(if (hoverEnabled) Modifier.hoverable(interactionSource) else Modifier)
            .clickable(interactionSource = interactionSource, indication = androidx.compose.foundation.LocalIndication.current, onClick = onClick)
            .padding(horizontal = 20.dp, vertical = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(14.dp),
    ) {
        Box(
            Modifier.size(46.dp).clip(RoundedCornerShape(14.dp)).background(colorScheme.primary.copy(alpha = 0.14f)),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = colorScheme.primary, modifier = Modifier.size(24.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(title, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, color = colorScheme.onSurface)
            Text(subtitle, style = MaterialTheme.typography.bodySmall, color = colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
        }
    }
}
