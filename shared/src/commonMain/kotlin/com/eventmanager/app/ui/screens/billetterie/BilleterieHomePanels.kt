package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueAccess
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminUiOpacity
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.components.admin.isDarkScheme
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.utils.rememberGuestListEffectiveToday
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.ZoneId
import java.time.ZonedDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

/*
 * The panels of the wide Billetterie home: a clock card that reads from across the room, the
 * temporary lists of the evening with their arrivals, and who has a special access tonight.
 * Their cards stay nearly solid whatever the UI opacity, so the text keeps its contrast over
 * the animated background.
 */

/** Card fill of the home, following the Billetterie opacity setting. */
@Composable
fun billeterieHomeCardColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val base = if (isDarkScheme()) scheme.surfaceContainerHigh else scheme.surfaceContainerLowest
    return base.copy(alpha = adminUiOpacity())
}

/** Inner tiles of the home cards, a step above the card, also nearly solid. */
@Composable
fun billeterieHomeTileColor(): Color {
    val scheme = MaterialTheme.colorScheme
    val base = if (isDarkScheme()) scheme.surfaceContainerHighest else scheme.surfaceContainerLow
    return base.copy(alpha = adminUiOpacity())
}

@Composable
fun Modifier.billeterieHomeCard(radius: Int = 24): Modifier {
    val shape = RoundedCornerShape(radius.dp)
    return this.clip(shape).background(billeterieHomeCardColor()).border(1.dp, adminBorderColor(), shape)
}

/** The big clock in its own card: the time, then the date and the end of the evening. */
@Composable
fun BilleterieClockCard(settingsManager: SettingsManager, modifier: Modifier = Modifier) {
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
    Row(
        modifier.billeterieHomeCard().padding(horizontal = 28.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(22.dp),
    ) {
        Text(time, style = com.eventmanager.app.ui.theme.scaledDisplay(84.sp), letterSpacing = (-2).sp, color = scheme.onSurface, maxLines = 1)
        Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(date, style = MaterialTheme.typography.titleLarge, color = scheme.onSurface, maxLines = 1)
            if (offsetHours > 0) {
                Text(stringResource(Res.string.billetterie_until_hour, offsetHours), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface.copy(alpha = 0.75f), maxLines = 1)
            }
        }
    }
}

/** A temporary list of the evening: its name and how many of its guests are in. */
data class BilleterieTonightList(val name: String, val entered: Int, val total: Int)

/** In tonight: their own validation, or an entry of the record ([enteredIds], empty on Sheets). */
private fun Guest.inTonight(enteredIds: Set<String>): Boolean =
    temporaryEntryValidated || (enteredIds.isNotEmpty() && nanoId.isNotBlank() && nanoId in enteredIds)

fun billeterieTonightLists(guests: List<Guest>, zone: ZoneId, today: LocalDate, enteredIds: Set<String> = emptySet()): List<BilleterieTonightList> =
    guests.asSequence()
        .filter { it.isTemporaryGuest && it.isTonightTemporary(zone, today) }
        .groupBy { it.firebaseOrgId to it.temporaryArtistName.trim() }
        .map { (key, list) -> BilleterieTonightList(key.second, list.count { it.inTonight(enteredIds) }, list.size) }
        // Lists still waiting for people first, then by name.
        .sortedWith(compareBy<BilleterieTonightList> { it.entered >= it.total }.thenBy { it.name.lowercase() })

/** A special access of the evening and how many people of the list have it. */
data class BilleterieTonightAccess(val access: VenueAccess, val people: Int, val entered: Int)

fun billeterieTonightAccesses(
    guests: List<Guest>,
    accesses: List<VenueAccess>,
    zone: ZoneId,
    today: LocalDate,
    enteredIds: Set<String> = emptySet(),
): List<BilleterieTonightAccess> {
    val byId = accesses.associateBy { it.id }
    val people = mutableMapOf<String, Int>()
    val entered = mutableMapOf<String, Int>()
    guests.filter { it.isTemporaryGuest && it.isTonightTemporary(zone, today) }.forEach { g ->
        g.temporaryAccessIdSet().forEach { id ->
            if (byId.containsKey(id)) {
                people[id] = (people[id] ?: 0) + 1
                if (g.inTonight(enteredIds)) entered[id] = (entered[id] ?: 0) + 1
            }
        }
    }
    return people.map { (id, n) -> BilleterieTonightAccess(byId.getValue(id), n, entered[id] ?: 0) }
        .sortedWith(compareByDescending<BilleterieTonightAccess> { it.people }.thenBy { it.access.name.lowercase() })
}

/** Title line of a home panel, with an optional figure at the right. */
@Composable
private fun PanelTitle(title: String, trailing: String? = null) {
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(title, style = MaterialTheme.typography.titleMedium, color = MaterialTheme.colorScheme.onSurface, modifier = Modifier.weight(1f), maxLines = 1, overflow = TextOverflow.Ellipsis)
        if (trailing != null) Text(trailing, style = MaterialTheme.typography.titleSmall, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.75f))
    }
}

@Composable
private fun ColumnScope.PanelEmpty(text: String, bounded: Boolean = true) {
    Box(Modifier.fillMaxWidth().then(if (bounded) Modifier.weight(1f, fill = false) else Modifier).padding(vertical = 18.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.7f))
    }
}

/**
 * The temporary lists of tonight, each with its arrivals and a bar. A click opens the Guest List.
 * [bounded] false is for a page that scrolls already (the phone): the card takes its full height.
 */
@Composable
fun BilleterieTonightListsCard(lists: List<BilleterieTonightList>, onOpen: () -> Unit, modifier: Modifier = Modifier, bounded: Boolean = true) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    Column(modifier.billeterieHomeCard().padding(horizontal = 22.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelTitle(stringResource(Res.string.billetterie_lists_tonight), lists.takeIf { it.isNotEmpty() }?.size?.toString())
        if (lists.isEmpty()) {
            PanelEmpty(stringResource(Res.string.billetterie_no_lists_tonight), bounded)
        } else {
            Column(
                if (bounded) Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()) else Modifier,
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                lists.forEach { l ->
                    val done = l.entered >= l.total
                    Column(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(billeterieHomeTileColor()).clickable(onClick = onOpen).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                            Box(Modifier.size(9.dp).clip(CircleShape).background(BilleterieDotColors.Temporary))
                            Text(
                                l.name.ifBlank { stringResource(Res.string.billetterie_chip_temporary) },
                                style = MaterialTheme.typography.titleMedium,
                                color = scheme.onSurface,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                                modifier = Modifier.weight(1f),
                            )
                            Text("${l.entered}", style = MaterialTheme.typography.titleMedium, color = if (l.entered > 0) ok else scheme.onSurface)
                            Text("/ ${l.total}", style = MaterialTheme.typography.titleSmall, color = scheme.onSurface.copy(alpha = 0.7f))
                        }
                        val p = animatedProgress(if (l.total == 0) 0f else l.entered.toFloat() / l.total)
                        Box(Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(6.dp)).background(scheme.outlineVariant.copy(alpha = 0.4f))) {
                            Box(Modifier.fillMaxWidth(p).fillMaxHeight().clip(RoundedCornerShape(6.dp)).background(if (done) ok else ok.copy(alpha = 0.85f)))
                        }
                    }
                }
            }
        }
    }
}

/** Who has a special access tonight (backstage, loge...): one line per access with its count. */
@Composable
fun BilleterieTonightAccessesCard(accesses: List<BilleterieTonightAccess>, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.billeterieHomeCard().padding(horizontal = 22.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        PanelTitle(stringResource(Res.string.billetterie_accesses_tonight))
        if (accesses.isEmpty()) {
            PanelEmpty(stringResource(Res.string.billetterie_no_accesses_tonight))
        } else {
            Column(Modifier.weight(1f, fill = false).verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                accesses.forEach { a ->
                    Row(
                        Modifier.fillMaxWidth().clip(RoundedCornerShape(16.dp)).background(billeterieHomeTileColor()).padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Box(Modifier.height(30.dp).clip(RoundedCornerShape(50)).background(scheme.primaryContainer).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
                            Text(a.access.name, style = MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer, maxLines = 1)
                        }
                        Spacer(Modifier.weight(1f))
                        Text(if (a.people == 1) stringResource(Res.string.billetterie_person_one) else stringResource(Res.string.billetterie_people_count, a.people), style = MaterialTheme.typography.titleSmall, color = scheme.onSurface)
                        if (a.entered > 0) {
                            Text("· ${billeterieEnteredText(a.entered)}", style = MaterialTheme.typography.titleSmall, color = positiveColor())
                        }
                    }
                }
            }
        }
    }
}

/** The list figures in a short card: the total and its bar, the three categories on one line, the temporary arrivals. */
@Composable
fun BilleterieCompactStatsCard(tonight: BilleterieTonight, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val ok = positiveColor()
    val total = tonight.onList
    Column(modifier.billeterieHomeCard().padding(horizontal = 22.dp, vertical = 18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            RollingNumber(total, style = MaterialTheme.typography.displayMedium, color = scheme.onSurface)
            Text(stringResource(Res.string.billetterie_on_list_tonight), style = MaterialTheme.typography.titleMedium, color = scheme.onSurface, maxLines = 1, modifier = Modifier.padding(bottom = 6.dp))
            Spacer(Modifier.weight(1f))
            if (tonight.companions > 0) {
                Text(stringResource(Res.string.billetterie_companions_possible, tonight.companions), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurface.copy(alpha = 0.8f), maxLines = 1, modifier = Modifier.padding(bottom = 8.dp))
            }
        }
        val parts = listOf(tonight.volunteersOnList to BilleterieDotColors.Volunteer, tonight.permanent to BilleterieDotColors.Permanent, tonight.temporaryTotal to BilleterieDotColors.Temporary)
        Row(Modifier.fillMaxWidth().height(12.dp).clip(RoundedCornerShape(8.dp)), horizontalArrangement = Arrangement.spacedBy(3.dp)) {
            if (total == 0) {
                Box(Modifier.fillMaxSize().background(scheme.outlineVariant.copy(alpha = 0.4f)))
            } else {
                parts.filter { it.first > 0 }.forEach { (n, c) ->
                    val w by androidx.compose.animation.core.animateFloatAsState(n.toFloat(), androidx.compose.animation.core.tween(600), label = "statSeg")
                    Box(Modifier.weight(w.coerceAtLeast(0.01f)).fillMaxSize().background(c))
                }
            }
        }
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            CompactFigure(tonight.volunteersOnList.toString(), stringResource(Res.string.billetterie_stat_volunteers), BilleterieDotColors.Volunteer, null, Modifier.weight(1f))
            CompactFigure(tonight.permanent.toString(), stringResource(Res.string.billetterie_stat_permanent), BilleterieDotColors.Permanent, null, Modifier.weight(1f))
            CompactFigure(
                tonight.temporaryTotal.toString(),
                stringResource(Res.string.billetterie_filter_temporary),
                BilleterieDotColors.Temporary,
                tonight.temporaryTotal.takeIf { it > 0 }?.let { billeterieEnteredText(tonight.temporaryEntered) },
                Modifier.weight(1f),
                extraColor = if (tonight.temporaryEntered > 0) ok else null,
            )
        }
    }
}

@Composable
private fun CompactFigure(value: String, label: String, dot: Color, extra: String?, modifier: Modifier = Modifier, extraColor: Color? = null) {
    val scheme = MaterialTheme.colorScheme
    Column(modifier.clip(RoundedCornerShape(16.dp)).background(billeterieHomeTileColor()).padding(horizontal = 16.dp, vertical = 12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Row(verticalAlignment = Alignment.Bottom, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(value, style = MaterialTheme.typography.displaySmall, color = scheme.onSurface)
            if (extra != null) Text(extra, style = MaterialTheme.typography.labelLarge, color = extraColor ?: scheme.onSurface.copy(alpha = 0.7f), maxLines = 1, modifier = Modifier.padding(bottom = 3.dp))
        }
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(dot))
            Text(label, style = MaterialTheme.typography.titleSmall, color = scheme.onSurface, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

@Composable
fun billeterieEnteredText(n: Int): String =
    if (n == 1) stringResource(Res.string.billetterie_entered_one) else stringResource(Res.string.billetterie_entered_n, n)
