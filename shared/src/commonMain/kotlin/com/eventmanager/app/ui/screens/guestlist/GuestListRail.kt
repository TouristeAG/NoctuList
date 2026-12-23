package com.eventmanager.app.ui.screens.guestlist

import com.eventmanager.app.ui.components.admin.AdminCardTitle
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.animatedProgress
import com.eventmanager.app.ui.screens.benefits.ShareBar
import androidx.compose.ui.graphics.Color
import kotlin.math.roundToInt
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminMutedColor
import androidx.compose.foundation.background
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.adminBottomPadding
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminSpring
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.positiveColor
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.countText
import org.jetbrains.compose.resources.stringResource

/**
 * The column next to the Guest-List table: the venues' live counters, the day's temporary lists
 * and how many temporary guests came on the last nights.
 */
@Composable
internal fun SideRail(data: GuestListData, state: GuestListState, actions: GuestListActions, extras: GuestListExtras, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        var index = 0
        val live = extras.liveCounts?.let { counts ->
            val chosen = state.venue
            if (chosen == null) counts else counts.filter { it.first.equals(chosen, ignoreCase = true) }.ifEmpty { counts }
        }
        if (!live.isNullOrEmpty()) LiveCard(live, Modifier.adminEntrance(index++))
        DayListsCard(data, state, extras, onManage = actions.onOpenInvites, modifier = Modifier.adminEntrance(index++, state.day))
        NightsCard(data, state, extras, Modifier.adminEntrance(index))
        // Room to scroll the last card above the shell's floating buttons.
        Spacer(Modifier.height(adminBottomPadding(0.dp)))
    }
}

@Composable
private fun RailCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val motion = adminMotionOn()
    GlassCard(modifier.fillMaxWidth(), shape = AdminShapes.row) {
        Column(
            Modifier.padding(horizontal = 16.dp, vertical = 14.dp).then(if (motion) Modifier.animateContentSize(adminSpring()) else Modifier),
            verticalArrangement = Arrangement.spacedBy(8.dp),
            content = content,
        )
    }
}

@Composable
private fun RailTitle(text: String) {
    AdminCardTitle(text, Modifier.semantics { heading() })
}

@Composable
private fun DayListsCard(data: GuestListData, state: GuestListState, extras: GuestListExtras, onManage: (() -> Unit)?, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val lists = data.listsOn(state.day).filter { list -> list.guests.firstOrNull()?.let { extras.matchesVenue(it, state.venue) } ?: false }
    val isToday = state.day == data.today
    RailCard(modifier) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Box(Modifier.weight(1f)) { RailTitle(stringResource(Res.string.gl_rail_lists)) }
            if (onManage != null) TextButton(onClick = onManage, contentPadding = PaddingValues(horizontal = 8.dp)) {
                Text(stringResource(Res.string.gl_manage), style = MaterialTheme.typography.labelLarge)
            }
        }
        if (lists.isEmpty()) Text(stringResource(Res.string.gl_rail_no_list), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        lists.forEach { list ->
            // A click shows only this list's people.
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp)).clickable { state.query = list.name }.padding(vertical = 4.dp),
            ) {
                Text(list.name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                val people = countText(list.guests.size, Res.string.gl_people_one, Res.string.gl_people_other)
                Text(
                    if (isToday) people + " · " + stringResource(Res.string.gl_rail_entered_value, list.entered, list.guests.size) else people,
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** How many people each venue's counter shows now. */
@Composable
private fun LiveCard(counts: List<Pair<String, Int>>, modifier: Modifier = Modifier) {
    RailCard(modifier) {
        RailTitle(stringResource(Res.string.gl_rail_live))
        counts.forEach { (venue, count) ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(venue, style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
                RollingNumber(
                    count,
                    style = MaterialTheme.typography.titleMedium,
                    color = if (count == 0) adminMutedColor() else MaterialTheme.colorScheme.onSurface,
                )
            }
        }
    }
}

/**
 * The last nights with temporary guests: how many were on the lists and how many came in. Only
 * temporaries are scanned at the door, so permanents and volunteers are not counted. A click
 * opens that night.
 */
@Composable
private fun NightsCard(data: GuestListData, state: GuestListState, extras: GuestListExtras, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    val nights = data.temporariesByDay
        .filterKeys { !it.isAfter(data.today) }
        .mapValues { (_, people) -> people.filter { extras.matchesVenue(it, state.venue) } }
        .filterValues { it.isNotEmpty() }
        .toSortedMap(compareByDescending { it })
    val past = nights.filterKeys { it.isBefore(data.today) }.values
    RailCard(modifier) {
        RailTitle(stringResource(Res.string.gl_rail_nights))
        if (nights.isEmpty()) {
            Text(stringResource(Res.string.gl_rail_nights_empty), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
            return@RailCard
        }
        if (past.isNotEmpty()) {
            val listed = (past.sumOf { it.size }.toDouble() / past.size).roundToInt()
            val came = (past.sumOf { night -> night.count { it.temporaryEntryValidated } }.toDouble() / past.size).roundToInt()
            Text(stringResource(Res.string.gl_rail_nights_average, listed, came), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
        }
        nights.entries.take(NightsShown).forEach { (day, people) ->
            val selected = day == state.day
            val came = people.count { it.temporaryEntryValidated }
            Column(
                Modifier.fillMaxWidth().clip(RoundedCornerShape(10.dp))
                    .background(if (selected) scheme.primary.copy(alpha = 0.12f) else Color.Transparent)
                    .clickable { state.day = day }
                    .padding(horizontal = 6.dp, vertical = 5.dp),
                verticalArrangement = Arrangement.spacedBy(5.dp),
            ) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        shortDate(day, data.today),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Normal,
                        color = if (selected) scheme.primary else scheme.onSurface,
                        modifier = Modifier.weight(1f),
                        maxLines = 1,
                    )
                    Text(
                        stringResource(Res.string.gl_rail_entered_value, came, people.size),
                        style = MaterialTheme.typography.labelMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = if (came == 0) adminMutedColor() else scheme.onSurface,
                    )
                }
                ShareBar(came, people.size, Modifier.fillMaxWidth())
            }
        }
    }
}

private const val NightsShown = 6
