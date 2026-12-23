package com.eventmanager.app.ui.screens.guestlist

import com.eventmanager.app.ui.components.admin.animatedProgress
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

/** The quiet column next to the Guest-List table: the day's temporary lists. */
@Composable
internal fun SideRail(data: GuestListData, state: GuestListState, actions: GuestListActions, extras: GuestListExtras, modifier: Modifier = Modifier) {
    Column(modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        DayListsCard(data, state, extras, onManage = actions.onOpenInvites)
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
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.semantics { heading() },
    )
}

@Composable
private fun DayListsCard(data: GuestListData, state: GuestListState, extras: GuestListExtras, onManage: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    val lists = data.listsOn(state.day).filter { list -> list.guests.firstOrNull()?.let { extras.matchesVenue(it, state.venue) } ?: false }
    val isToday = state.day == data.today
    RailCard {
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
