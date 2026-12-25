package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.LocalIndication
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Campaign
import androidx.compose.material.icons.filled.PointOfSale
import androidx.compose.material.icons.filled.QrCodeScanner
import androidx.compose.material.icons.filled.RestartAlt
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Switch
import androidx.compose.material3.SwitchDefaults
import androidx.compose.material3.Text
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
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.TextUnit
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.platform.vibrateShort
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ScannerMatch
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminPress
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.components.peopleCounterHintMessage
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * The pieces of the Billetterie homes, drawn as the Main (desktop), TabletHome and PhoneHome
 * boards: a plain date over a big time, the Scanner card, the name search, the Guest List and
 * Caisse cards, "Vue du soir" and the people counter.
 */

/** Size of the home being drawn. */
enum class HomeSize { Desktop, Tablet, Phone }

private val Card = RoundedCornerShape(22.dp)

@Composable
private fun Modifier.homeCard(shape: RoundedCornerShape = Card): Modifier =
    this.clip(shape).background(billeterieHomeCardColor()).border(1.dp, adminBorderColor(), shape)

/** A 44 (tablet 48) round button of the header. */
@Composable
fun BilleterieHeaderCircle(icon: ImageVector, description: String, onClick: () -> Unit, size: Dp = 44.dp) {
    val interaction = remember { MutableInteractionSource() }
    Box(
        Modifier
            .size(size)
            .adminPress(interaction, pressedScale = 0.92f, hoverScale = 1.06f)
            .homeCard(RoundedCornerShape(50))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Icon(icon, contentDescription = description, tint = MaterialTheme.colorScheme.onSurface, modifier = Modifier.size(22.dp))
    }
}

/** "Faire une annonce" as a header pill. */
@Composable
fun BilleterieAnnouncePill(onClick: () -> Unit, height: Dp = 44.dp, outlinedFull: Boolean = false, modifier: Modifier = Modifier) {
    val interaction = remember { MutableInteractionSource() }
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .height(height)
            .adminPress(interaction, pressedScale = 0.96f, hoverScale = 1.03f)
            .then(
                if (outlinedFull) Modifier.clip(RoundedCornerShape(50)).border(1.dp, adminBorderColor(), RoundedCornerShape(50))
                else Modifier.homeCard(RoundedCornerShape(50)),
            )
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
    ) {
        if (!outlinedFull) Icon(Icons.Default.Campaign, contentDescription = null, modifier = Modifier.size(18.dp), tint = scheme.onSurface)
        Text(
            stringResource(Res.string.announcement_button_label),
            fontSize = if (outlinedFull) 14.sp else 15.sp,
            fontWeight = FontWeight.SemiBold,
            color = if (outlinedFull) scheme.onSurfaceVariant else scheme.onSurface,
        )
    }
}

/** Back circle and the big "Billetterie" title of the wide boards. */
@Composable
fun BilleterieHomeTitle(onBack: () -> Unit, size: HomeSize, title: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        BilleterieHeaderCircle(Icons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.setup_back), onBack, if (size == HomeSize.Tablet) 48.dp else 44.dp)
        Text(title ?: stringResource(Res.string.ticket_check_title), fontSize = if (size == HomeSize.Phone) 22.sp else 28.sp, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** Settings as a header circle. */
@Composable
fun BilleterieSettingsCircle(onClick: () -> Unit, size: HomeSize) {
    BilleterieHeaderCircle(Icons.Default.Settings, stringResource(Res.string.settings_title), onClick, if (size == HomeSize.Tablet) 48.dp else 44.dp)
}

/**
 * The clock of the boards: the date, plain and muted, above a big tabular time; on wide screens
 * "Soirée du 23, jusqu'à 6 h" sits at the right. The evening is the business day (date change).
 */
@Composable
fun BilleterieClock(settingsManager: SettingsManager, size: HomeSize, modifier: Modifier = Modifier) {
    val zone = GuestListDefaultZoneId
    val offsetHours = remember(settingsManager) { settingsManager.getDateChangeOffsetHours() }
    val timePattern = settingsManager.getTimeFormat()
    val today = rememberGuestListEffectiveToday(zone = zone, offsetHours = offsetHours)
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now(zone)
            delay(1_000L)
        }
    }
    val locale = Locale.getDefault()
    val time = remember(now.hour, now.minute, timePattern, locale) {
        runCatching { now.format(DateTimeFormatter.ofPattern(timePattern, locale)) }.getOrElse { now.format(DateTimeFormatter.ofPattern("HH:mm")) }
    }
    val scheme = MaterialTheme.colorScheme
    val timeStyle = androidx.compose.material3.LocalTextStyle.current + TextStyle(
        fontSize = when (size) { HomeSize.Desktop -> 56.sp; HomeSize.Tablet -> 64.sp; HomeSize.Phone -> 44.sp },
        fontWeight = FontWeight.Bold,
        letterSpacing = if (size == HomeSize.Phone) (-1).sp else (-1.5).sp,
        lineHeight = when (size) { HomeSize.Desktop -> 58.sp; HomeSize.Tablet -> 66.sp; HomeSize.Phone -> 44.sp },
        fontFeatureSettings = "tnum",
        color = scheme.onSurface,
    )
    if (size == HomeSize.Phone) {
        val date = remember(today, locale) { today.format(DateTimeFormatter.ofPattern("EEE d MMMM", locale)).replaceFirstChar { it.uppercase() } }
        Row(modifier.fillMaxWidth().padding(horizontal = 4.dp), verticalAlignment = Alignment.Bottom) {
            Text(time, style = timeStyle, modifier = Modifier.weight(1f))
            Text(date, fontSize = 14.sp, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 4.dp))
        }
        return
    }
    val date = remember(today, locale) { today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)).replaceFirstChar { it.uppercase() } }
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.Bottom) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(date, fontSize = 15.sp, color = scheme.onSurfaceVariant)
            Text(time, style = timeStyle)
        }
        if (offsetHours > 0) {
            Text(
                stringResource(Res.string.billetterie_until_hour, offsetHours),
                fontSize = 14.sp,
                color = scheme.onSurfaceVariant,
                modifier = Modifier.padding(bottom = 10.dp),
            )
        }
    }
}

/** The Scanner card: primary, a big icon tile, title and line, two small chips, a chevron. */
@Composable
fun BilleterieScannerCard(onClick: () -> Unit, size: HomeSize, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val tile = if (size == HomeSize.Desktop) 96.dp else 80.dp
    Row(
        modifier
            .fillMaxWidth()
            .adminPress(interaction, pressedScale = 0.985f, hoverScale = 1.01f)
            .clip(Card)
            .background(scheme.primary)
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = if (size == HomeSize.Desktop) 32.dp else 26.dp, vertical = if (size == HomeSize.Desktop) 30.dp else 24.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(24.dp),
    ) {
        Box(Modifier.size(tile).clip(RoundedCornerShape(28.dp)).background(Color.White.copy(alpha = 0.16f)), contentAlignment = Alignment.Center) {
            Icon(Icons.Default.QrCodeScanner, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(tile * 0.5f))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
            Text(stringResource(Res.string.billeterie_button_scanner), fontSize = if (size == HomeSize.Desktop) 34.sp else 30.sp, fontWeight = FontWeight.ExtraBold, color = scheme.onPrimary)
            Text(stringResource(Res.string.billetterie_scanner_subtitle), fontSize = 16.sp, color = scheme.onPrimary.copy(alpha = 0.85f))
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp), modifier = Modifier.padding(top = 6.dp)) {
                ScannerChip(stringResource(Res.string.billetterie_camera))
                ScannerChip("NFC")
            }
        }
        Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onPrimary, modifier = Modifier.size(32.dp))
    }
}

@Composable
private fun ScannerChip(label: String) {
    val on = MaterialTheme.colorScheme.onPrimary
    Row(
        Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(Color.White.copy(alpha = 0.18f)).padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Text(label, fontSize = 13.sp, fontWeight = FontWeight.SemiBold, color = on)
    }
}

/**
 * The name search of a home: a field, then matching names (first and last name). Picking a
 * name opens its fiche in the Guest List.
 */
@Composable
fun BilleterieHomeSearch(
    volunteers: List<Volunteer>,
    guests: List<Guest>,
    includeTemporary: Boolean,
    onPick: (ScannerMatch) -> Unit,
    size: HomeSize,
    modifier: Modifier = Modifier,
    /** Wide homes: the names open in a panel over the screen, the layout below does not move. */
    overlay: Boolean = false,
) {
    val platformContext = LocalPlatformContext.current
    val offsetHours = remember(platformContext) { settingsManagerFor(platformContext).getDateChangeOffsetHours() }
    val today = rememberGuestListEffectiveToday(zone = GuestListDefaultZoneId, offsetHours = offsetHours)
    var query by remember { mutableStateOf("") }
    val hits = remember(query, volunteers, guests, includeTemporary, today) {
        billeterieSearchHits(query, volunteers, guests, includeTemporary, GuestListDefaultZoneId, today)
    }
    val pick: (ScannerMatch) -> Unit = { query = ""; onPick(it) }
    val field: @Composable () -> Unit = {
        BilleterieSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = stringResource(Res.string.billetterie_search_name),
            onDone = { hits.firstOrNull()?.let { pick(it.match) } },
            height = when (size) { HomeSize.Phone -> 52.dp; else -> 58.dp },
            modifier = Modifier.fillMaxWidth(),
        )
    }
    if (!overlay) {
        Column(modifier, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            field()
            BilleterieSearchResults(hits, query, stringResource(Res.string.billetterie_search_empty), pick)
        }
        return
    }
    var widthPx by remember { mutableStateOf(0) }
    val density = androidx.compose.ui.platform.LocalDensity.current
    Box(modifier.onSizeChanged { widthPx = it.width }) {
        field()
        if (query.isNotBlank()) {
            androidx.compose.ui.window.Popup(
                alignment = Alignment.TopStart,
                offset = androidx.compose.ui.unit.IntOffset(0, with(density) { 66.dp.roundToPx() }),
                onDismissRequest = { query = "" },
                properties = androidx.compose.ui.window.PopupProperties(focusable = false),
            ) {
                Column(
                    Modifier
                        .width(with(density) { widthPx.toDp() })
                        .shadow(18.dp, RoundedCornerShape(20.dp))
                        .homeCard(RoundedCornerShape(20.dp))
                        .padding(8.dp),
                ) {
                    BilleterieSearchResults(hits, query, stringResource(Res.string.billetterie_search_empty), pick)
                }
            }
        }
    }
}

/**
 * Guest List and Caisse. Desktop: two cards side by side (icon tile, figure at the right, title,
 * line). Tablet: full-width rows with a chevron. Phone: two small tiles.
 */
@Composable
fun BilleterieDestinationCard(
    title: String,
    subtitle: String,
    icon: ImageVector,
    accent: Boolean,
    onClick: () -> Unit,
    size: HomeSize,
    modifier: Modifier = Modifier,
    corner: String? = null,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val tileSize = when (size) { HomeSize.Desktop -> 48.dp; HomeSize.Tablet -> 56.dp; HomeSize.Phone -> 40.dp }
    val tile: @Composable () -> Unit = {
        Box(
            Modifier
                .size(tileSize)
                .clip(RoundedCornerShape(if (size == HomeSize.Phone) 12.dp else 16.dp))
                .background(if (accent) scheme.primaryContainer else adminFieldColor())
                .then(if (accent) Modifier else Modifier.border(1.dp, adminBorderColor(), RoundedCornerShape(if (size == HomeSize.Phone) 12.dp else 16.dp))),
            contentAlignment = Alignment.Center,
        ) {
            Icon(icon, contentDescription = null, tint = if (accent) scheme.onPrimaryContainer else scheme.onSurface, modifier = Modifier.size(tileSize * 0.5f))
        }
    }
    val base = modifier
        .adminPress(interaction, pressedScale = 0.98f, hoverScale = 1.015f)
        .homeCard(RoundedCornerShape(if (size == HomeSize.Phone) 20.dp else 22.dp))
        .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
    when (size) {
        HomeSize.Desktop -> Column(base.padding(22.dp), verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Row(verticalAlignment = Alignment.Top) {
                tile()
                Spacer(Modifier.weight(1f))
                if (corner != null) Text(corner, fontSize = 14.sp, color = scheme.onSurfaceVariant)
            }
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(subtitle, fontSize = 15.sp, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        HomeSize.Tablet -> Row(
            base.padding(horizontal = 20.dp, vertical = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(16.dp),
        ) {
            tile()
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(title, fontSize = 22.sp, fontWeight = FontWeight.Bold)
                Text(corner ?: subtitle, fontSize = 15.sp, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
            Icon(Icons.AutoMirrored.Filled.KeyboardArrowRight, contentDescription = null, tint = scheme.onSurfaceVariant)
        }
        HomeSize.Phone -> Column(base.padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            tile()
            Column {
                Text(title, fontSize = 17.sp, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                Text(corner ?: subtitle, fontSize = 13.sp, color = scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
fun billeterieGuestListIcon(): ImageVector = Icons.AutoMirrored.Filled.List

@Composable
fun billeteriePosIcon(): ImageVector = Icons.Default.PointOfSale

/**
 * The list figures of the home: the total with a bar split by category (volunteers, permanent,
 * temporary guests, the row dot colours of the Guest List), one tile per category, then the
 * temporary guests already in with their progress. [fill] lets the tiles take the free height.
 */
@Composable
fun BilleterieListStatsCard(tonight: BilleterieTonight, modifier: Modifier = Modifier, fill: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    val total = tonight.onList
    Column(modifier.homeCard(RoundedCornerShape(24.dp)).padding(horizontal = 26.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RollingNumber(total, style = androidx.compose.material3.LocalTextStyle.current + TextStyle(fontSize = 60.sp, lineHeight = 60.sp, letterSpacing = (-1.5).sp, fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, color = scheme.onSurface)
            Text(stringResource(Res.string.billetterie_on_list_tonight), fontSize = 17.sp, fontWeight = FontWeight.SemiBold, maxLines = 1, modifier = Modifier.padding(bottom = 8.dp))
            Spacer(Modifier.weight(1f))
            if (tonight.companions > 0) {
                Text(stringResource(Res.string.billetterie_companions_possible, tonight.companions), fontSize = 13.sp, color = scheme.onSurfaceVariant, maxLines = 1, modifier = Modifier.padding(bottom = 10.dp))
            }
        }
        val parts = listOf(tonight.volunteersOnList to BilleterieDotColors.Volunteer, tonight.permanent to BilleterieDotColors.Permanent, tonight.temporaryTotal to BilleterieDotColors.Temporary)
        Row(Modifier.fillMaxWidth().height(14.dp).clip(RoundedCornerShape(8.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (total == 0) {
                Box(Modifier.fillMaxSize().background(scheme.outlineVariant.copy(alpha = 0.35f)))
            } else {
                parts.filter { it.first > 0 }.forEach { (n, c) ->
                    val w by androidx.compose.animation.core.animateFloatAsState(n.toFloat(), androidx.compose.animation.core.tween(600), label = "statSeg")
                    Box(Modifier.weight(w.coerceAtLeast(0.01f)).fillMaxSize().background(c))
                }
            }
        }
        Row(
            Modifier.fillMaxWidth().then(if (fill) Modifier.weight(1f) else Modifier.height(116.dp)),
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            StatTile(tonight.volunteersOnList, stringResource(Res.string.billetterie_stat_volunteers), BilleterieDotColors.Volunteer, Modifier.weight(1f))
            StatTile(tonight.permanent, stringResource(Res.string.billetterie_stat_permanent), BilleterieDotColors.Permanent, Modifier.weight(1f))
            StatTile(tonight.temporaryTotal, stringResource(Res.string.billetterie_filter_temporary), BilleterieDotColors.Temporary, Modifier.weight(1f))
        }
        Column(
            Modifier.fillMaxWidth().clip(RoundedCornerShape(18.dp)).background(adminFieldColor()).padding(horizontal = 16.dp, vertical = 14.dp),
            verticalArrangement = Arrangement.spacedBy(10.dp),
        ) {
            Row(verticalAlignment = Alignment.Bottom) {
                Text(stringResource(Res.string.billetterie_stat_temp_entered), fontSize = 15.sp, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).padding(bottom = 3.dp))
                RollingNumber(tonight.temporaryEntered, style = androidx.compose.material3.LocalTextStyle.current + TextStyle(fontSize = 26.sp, fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, color = ok)
                Text(" / ${tonight.temporaryTotal}", fontSize = 18.sp, fontWeight = FontWeight.Bold, color = scheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 3.dp))
            }
            val progress = animatedProgress(if (tonight.temporaryTotal == 0) 0f else tonight.temporaryEntered.toFloat() / tonight.temporaryTotal)
            Box(Modifier.fillMaxWidth().height(8.dp).clip(RoundedCornerShape(8.dp)).background(scheme.outlineVariant.copy(alpha = 0.35f))) {
                Box(Modifier.fillMaxWidth(progress).fillMaxHeight().clip(RoundedCornerShape(8.dp)).background(ok))
            }
        }
    }
}

@Composable
private fun StatTile(value: Int, label: String, dot: Color, modifier: Modifier = Modifier) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(18.dp)).background(adminFieldColor()).padding(horizontal = 18.dp, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterVertically),
    ) {
        RollingNumber(value, style = androidx.compose.material3.LocalTextStyle.current + TextStyle(fontSize = 48.sp, lineHeight = 48.sp, fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, color = MaterialTheme.colorScheme.onSurface)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(dot))
            Text(label, fontSize = 15.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The dot colours of the Guest List rows, reused by the home figures. */
object BilleterieDotColors {
    val Volunteer = Color(0xFF7FA8FF)
    val Permanent = Color(0xFFB79CFF)
    val Temporary = Color(0xFFF2A65A)
}

/** The clock on one line: a big time, then the date and the evening's end beside it. */
@Composable
fun BilleterieInlineClock(settingsManager: SettingsManager, modifier: Modifier = Modifier) {
    val zone = GuestListDefaultZoneId
    val offsetHours = remember(settingsManager) { settingsManager.getDateChangeOffsetHours() }
    val timePattern = settingsManager.getTimeFormat()
    val today = rememberGuestListEffectiveToday(zone = zone, offsetHours = offsetHours)
    var now by remember { mutableStateOf(ZonedDateTime.now(zone)) }
    LaunchedEffect(Unit) {
        while (true) {
            now = ZonedDateTime.now(zone)
            delay(1_000L)
        }
    }
    val locale = Locale.getDefault()
    val time = remember(now.hour, now.minute, timePattern, locale) {
        runCatching { now.format(DateTimeFormatter.ofPattern(timePattern, locale)) }.getOrElse { now.format(DateTimeFormatter.ofPattern("HH:mm")) }
    }
    val date = remember(today, locale) { today.format(DateTimeFormatter.ofPattern("EEEE d MMMM", locale)).replaceFirstChar { it.uppercase() } }
    val scheme = MaterialTheme.colorScheme
    Row(modifier, verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        Text(time, style = androidx.compose.material3.LocalTextStyle.current + TextStyle(fontSize = 58.sp, lineHeight = 58.sp, fontWeight = FontWeight.Bold, letterSpacing = (-1.5).sp, fontFeatureSettings = "tnum", color = scheme.onSurface))
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(date, fontSize = 16.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
            if (offsetHours > 0) {
                Text(stringResource(Res.string.billetterie_until_hour, offsetHours), fontSize = 13.sp, color = scheme.onSurfaceVariant, maxLines = 1)
            }
        }
    }
}

/** One of the three action cards of the wide homes: Scanner (in colour), Guest List, Caisse. */
@Composable
fun BilleterieActionCard(title: String, subtitle: String?, icon: ImageVector, primary: Boolean, onClick: () -> Unit, modifier: Modifier = Modifier, accentTile: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(24.dp)
    Row(
        modifier
            .adminPress(interaction, pressedScale = 0.98f, hoverScale = 1.015f)
            .then(if (primary) Modifier.clip(shape).background(scheme.primary) else Modifier.homeCard(shape))
            .clickable(interactionSource = interaction, indication = LocalIndication.current, onClick = onClick)
            .padding(horizontal = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        val tileBg = when {
            primary -> Color.White.copy(alpha = 0.3f)
            accentTile -> scheme.primaryContainer
            else -> adminFieldColor()
        }
        val tint = when {
            primary -> scheme.onPrimary
            accentTile -> scheme.onPrimaryContainer
            else -> scheme.onSurface
        }
        Box(Modifier.size(60.dp).clip(RoundedCornerShape(18.dp)).background(tileBg), contentAlignment = Alignment.Center) {
            Icon(icon, contentDescription = null, tint = tint, modifier = Modifier.size(28.dp))
        }
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(title, fontSize = 24.sp, fontWeight = FontWeight.ExtraBold, color = if (primary) scheme.onPrimary else scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
            if (subtitle != null) Text(subtitle, fontSize = 14.sp, color = if (primary) scheme.onPrimary.copy(alpha = 0.8f) else scheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

/** The phone's strip of four figures under the counter. */
@Composable
fun BilleteriePhoneFigures(tonight: BilleterieTonight, modifier: Modifier = Modifier) {
    Row(modifier.fillMaxWidth().homeCard(RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        PhoneFigure(tonight.onList.toString(), stringResource(Res.string.billetterie_on_list_lower))
        PhoneFigure(tonight.volunteersOnList.toString(), stringResource(Res.string.billetterie_volunteers_lower))
        PhoneFigure(tonight.permanent.toString(), stringResource(Res.string.billetterie_permanent_lower))
        PhoneFigure("${tonight.temporaryEntered} / ${tonight.temporaryTotal}", stringResource(Res.string.billetterie_temp_entered_lower), positiveColor())
    }
}

@Composable
private fun PhoneFigure(value: String, label: String, color: Color? = null) {
    Column {
        Text(value, fontSize = 18.sp, fontWeight = FontWeight.Bold, color = color ?: MaterialTheme.colorScheme.onSurface)
        Text(label, fontSize = 12.sp, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/**
 * The people counter, drawn as the boards: venue picker, a big −, the count, a big +, then
 * "Appui long ±10 personnes" and the Priorité switch. Same rules as before: one device writes
 * per venue (holding Priorité 3 s takes it over), a long press moves by 10, holding ↺ resets.
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
fun BilleterieCounterCard(viewModel: EventManagerViewModel, size: HomeSize, modifier: Modifier = Modifier, fill: Boolean = false) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { settingsManagerFor(platformContext) }
    val deviceId = remember(settings) { settings.getOrCreatePersistentDeviceId() }
    val venues by viewModel.venues.collectAsState()
    val selectedVenueId by viewModel.peopleCounterSelectedVenueId.collectAsState()
    val priority by viewModel.peopleCounterPriority.collectAsState()
    val hint by viewModel.peopleCounterUiHint.collectAsState()
    val scheme = MaterialTheme.colorScheme

    LaunchedEffect(venues) { viewModel.reconcilePeopleCounterAfterVenuesChanged() }
    LaunchedEffect(Unit) {
        while (true) {
            delay(15_000L)
            viewModel.refreshVenuesForPeopleCounterQuietly()
        }
    }
    LaunchedEffect(hint) {
        if (hint == null) return@LaunchedEffect
        delay(10_000L)
        viewModel.clearPeopleCounterUiHint()
    }

    val activeVenues = remember(venues) { venues.filter { it.isActive }.sortedBy { it.name } }
    val venue = remember(venues, selectedVenueId) { venues.find { it.id == selectedVenueId } }
    val writerId = venue?.peopleCounterWriterDeviceId?.trim().orEmpty()
    val canEdit = venue != null && priority && (writerId.isEmpty() || writerId == deviceId)
    val count = venue?.peopleCounterCount ?: 0
    val adjust: (Int) -> Unit = { delta -> if (canEdit && venue != null) viewModel.adjustPeopleCounterCount(venue.id, delta) }

    val venuePicker: @Composable () -> Unit = {
        var open by remember { mutableStateOf(false) }
        Box {
            Row(
                Modifier
                    .height(36.dp)
                    .clip(RoundedCornerShape(50))
                    .background(adminFieldColor())
                    .border(1.dp, adminBorderColor(), RoundedCornerShape(50))
                    .clickable(enabled = activeVenues.size > 1) { open = true }
                    .padding(start = 14.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(venue?.name ?: stringResource(Res.string.people_counter_no_venues), fontSize = 14.sp, fontWeight = FontWeight.SemiBold, maxLines = 1)
                if (activeVenues.size > 1) Icon(Icons.Default.ArrowDropDown, contentDescription = null, modifier = Modifier.size(20.dp))
            }
            DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
                activeVenues.forEach { v ->
                    DropdownMenuItem(text = { Text(v.name) }, onClick = { viewModel.setPeopleCounterSelectedVenueId(v.id); open = false })
                }
            }
        }
    }
    val priorityToggle: @Composable () -> Unit = {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(Res.string.people_counter_priority),
                fontSize = 13.sp,
                fontWeight = FontWeight.SemiBold,
                modifier = Modifier.combinedClickable(onClick = {}, onLongClick = { viewModel.forceTakePeopleCounterPriority() }),
            )
            Switch(
                checked = priority,
                onCheckedChange = { viewModel.setPeopleCounterPriority(it) },
                colors = SwitchDefaults.colors(checkedTrackColor = scheme.primary),
                modifier = Modifier.height(24.dp),
            )
        }
    }
    val resetButton: @Composable () -> Unit = {
        Box(
            Modifier
                .size(36.dp)
                .clip(CircleShape)
                .combinedClickable(enabled = canEdit, onClick = {}, onLongClick = {
                    vibrateShort(platformContext)
                    venue?.let { viewModel.resetPeopleCounterForVenue(it.id) }
                }),
            contentAlignment = Alignment.Center,
        ) {
            Icon(Icons.Default.RestartAlt, contentDescription = stringResource(Res.string.people_counter_reset), tint = scheme.onSurfaceVariant.copy(alpha = if (canEdit) 1f else 0.4f), modifier = Modifier.size(20.dp))
        }
    }
    val number: @Composable (TextUnit) -> Unit = { fs ->
        RollingNumber(count, style = androidx.compose.material3.LocalTextStyle.current + TextStyle(fontSize = fs, letterSpacing = (-1.5).sp, fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, color = scheme.onSurface, modifier = Modifier.popOn(count))
    }

    when (size) {
        HomeSize.Phone -> Column(modifier.homeCard(RoundedCornerShape(20.dp)).padding(horizontal = 16.dp, vertical = 14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    stringResource(Res.string.billetterie_counter_short, venue?.name.orEmpty()),
                    fontSize = 13.sp,
                    fontWeight = FontWeight.SemiBold,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.weight(1f).clickable(enabled = activeVenues.size > 1) {
                        val i = activeVenues.indexOfFirst { it.id == venue?.id }
                        activeVenues.getOrNull((i + 1) % activeVenues.size)?.let { viewModel.setPeopleCounterSelectedVenueId(it.id) }
                    },
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
                priorityToggle()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                CounterButton("−", primary = false, enabled = canEdit, width = 64.dp, height = 64.dp, onTap = { adjust(-1) }, onHold = { adjust(-10) })
                Box(Modifier.weight(1f), contentAlignment = Alignment.Center) { number(56.sp) }
                CounterButton("+", primary = true, enabled = canEdit, width = 64.dp, height = 64.dp, onTap = { adjust(1) }, onHold = { adjust(10) })
            }
            hint?.let { Text(peopleCounterHintMessage(it), fontSize = 12.sp, color = scheme.onSurfaceVariant) }
        }
        HomeSize.Tablet, HomeSize.Desktop -> Column(modifier.homeCard(RoundedCornerShape(24.dp)).padding(horizontal = 24.dp, vertical = 22.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(stringResource(Res.string.billetterie_counter), fontSize = 17.sp, fontWeight = FontWeight.Bold, modifier = Modifier.weight(1f))
                venuePicker()
                resetButton()
            }
            Column(
                (if (fill) Modifier.weight(1f) else Modifier.padding(vertical = 18.dp)).fillMaxWidth(),
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                number(if (size == HomeSize.Desktop) 96.sp else 88.sp)
                Text(stringResource(Res.string.billetterie_people_in_room), fontSize = 15.sp, color = scheme.onSurfaceVariant)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                CounterButton("−", primary = false, enabled = canEdit, width = null, height = 76.dp, onTap = { adjust(-1) }, onHold = { adjust(-10) }, modifier = Modifier.weight(1f))
                CounterButton("+", primary = true, enabled = canEdit, width = null, height = 76.dp, onTap = { adjust(1) }, onHold = { adjust(10) }, modifier = Modifier.weight(2f))
            }
            CounterFooter(stringResource(Res.string.billetterie_long_press_ten), priorityToggle)
            hint?.let { Text(peopleCounterHintMessage(it), fontSize = 12.sp, color = scheme.onSurfaceVariant) }
        }
    }
}

@Composable
private fun CounterFooter(text: String, priorityToggle: @Composable () -> Unit) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(text, fontSize = 13.sp, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.weight(1f))
        priorityToggle()
    }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun CounterButton(
    label: String,
    primary: Boolean,
    enabled: Boolean,
    width: Dp?,
    height: Dp,
    onTap: () -> Unit,
    onHold: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val interaction = remember { MutableInteractionSource() }
    val shape = RoundedCornerShape(if (height > 70.dp) 24.dp else 20.dp)
    Box(
        modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .height(height)
            .adminPress(interaction, pressedScale = 0.92f, hoverScale = 1.04f)
            .clip(shape)
            .background(if (primary) scheme.primary.copy(alpha = if (enabled) 1f else 0.4f) else adminFieldColor())
            .then(if (primary) Modifier else Modifier.border(1.dp, adminBorderColor(), shape))
            .combinedClickable(interactionSource = interaction, indication = LocalIndication.current, enabled = enabled, onClick = onTap, onLongClick = onHold),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            label,
            fontSize = if (height > 70.dp) 40.sp else 32.sp,
            fontWeight = FontWeight.Medium,
            color = (if (primary) scheme.onPrimary else scheme.onSurface).copy(alpha = if (enabled) 1f else 0.45f),
            textAlign = TextAlign.Center,
        )
    }
}
