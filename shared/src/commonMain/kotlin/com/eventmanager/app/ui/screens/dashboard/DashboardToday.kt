package com.eventmanager.app.ui.screens.dashboard

import com.eventmanager.app.ui.theme.scaledDisplay
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.rememberGuestFormAttentionPalette
import com.eventmanager.app.ui.navigation.AdminTab
import com.eventmanager.app.ui.screens.shifts.GlassCard
import com.eventmanager.app.ui.screens.shifts.countText
import com.eventmanager.app.ui.screens.shifts.nightShort
import com.eventmanager.app.ui.screens.shifts.nightTitle
import com.eventmanager.app.ui.screens.shifts.rowHighlight
import com.eventmanager.app.ui.screens.shifts.venueLabel
import org.jetbrains.compose.resources.stringResource

/** One queue waiting for an admin; [count] is never zero. */
internal data class ReviewItem(val label: String, val count: Int, val open: () -> Unit)

/** True on a phone: cards stack their headers, and a few of them take their phone form. */
internal val LocalDashboardPhone = staticCompositionLocalOf { false }

internal class TodayActions(
    val openTab: (AdminTab) -> Unit = {},
    val addShift: () -> Unit = {},
)

@Composable
internal fun DashboardCard(modifier: Modifier = Modifier, content: @Composable ColumnScope.() -> Unit) {
    val phone = LocalDashboardPhone.current
    GlassCard(modifier.fillMaxWidth()) {
        Column(Modifier.padding(horizontal = if (phone) 16.dp else 22.dp, vertical = if (phone) 14.dp else 18.dp), content = content)
    }
}

@Composable
internal fun CardTitle(text: String, modifier: Modifier = Modifier) {
    // A phone card is narrow: a long title takes a second line rather than being cut.
    val lines = if (LocalDashboardPhone.current) 2 else 1
    Text(text, modifier.semantics { heading() }, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = lines, overflow = TextOverflow.Ellipsis)
}

/**
 * The "Aujourd'hui" page. Wide: two columns. Narrow: one column, the desktop order unless
 * [phoneColumn] (Android) asks for the phone order, the counter and the figures before the shifts.
 * [phone] gives the cards their phone form; [creditDays] feeds the small bars of the phone credits card.
 */
@Composable
internal fun TodayPage(
    data: TodayData,
    sales: SalesSummary?,
    credits: Double,
    currency: String,
    clock: String,
    nextDayAt: String?,
    reviews: List<ReviewItem>,
    actions: TodayActions,
    creditDays: List<Double> = emptyList(),
    phoneColumn: Boolean = false,
    phone: Boolean = false,
    counter: (@Composable (Modifier) -> Unit)?,
) {
    // The clock heads the left column, which is shorter than the right one without it.
    BoxWithConstraints {
        val wide = !phone && maxWidth >= 920.dp
        if (!wide && phoneColumn) {
            CompositionLocalProvider(LocalDashboardPhone provides phone) {
                Column(verticalArrangement = Arrangement.spacedBy(if (phone) 12.dp else 18.dp)) {
                    DayHeader(data, clock, nextDayAt, reviews, Modifier.riseIn(0))
                    counter?.invoke(Modifier.riseIn(1))
                    GuestListCard(data, actions, Modifier.riseIn(2))
                    sales?.let { SalesCard(it, currency, Modifier.riseIn(3), creditDays) }
                    VolunteersCard(data, credits, currency, actions, Modifier.riseIn(4))
                    ShiftsCard(data, actions, Modifier.riseIn(5))
                    ComingCard(data, actions, Modifier.riseIn(6))
                }
            }
            return@BoxWithConstraints
        }
        val main: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                DayHeader(data, clock, nextDayAt, reviews, Modifier.riseIn(0))
                GuestListCard(data, actions, Modifier.riseIn(1))
                ShiftsCard(data, actions, Modifier.riseIn(3))
                ComingCard(data, actions, Modifier.riseIn(5))
            }
        }
        val side: @Composable (Modifier) -> Unit = { modifier ->
            Column(modifier, verticalArrangement = Arrangement.spacedBy(18.dp)) {
                counter?.invoke(Modifier.riseIn(2))
                sales?.let { SalesCard(it, currency, Modifier.riseIn(4)) }
                VolunteersCard(data, credits, currency, actions, Modifier.riseIn(6))
            }
        }
        if (wide) {
            Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
                main(Modifier.weight(1f))
                side(Modifier.width(if (this@BoxWithConstraints.maxWidth > 1300.dp) 380.dp else 340.dp))
            }
        } else {
            Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
                main(Modifier)
                side(Modifier)
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun DayHeader(data: TodayData, clock: String, nextDayAt: String?, reviews: List<ReviewItem>, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    if (LocalDashboardPhone.current) {
        // Phone: the clock on top, the day under it, then what waits for an admin.
        GlassCard(modifier.fillMaxWidth()) {
            Column(Modifier.padding(horizontal = 18.dp, vertical = 14.dp)) {
                RollingText(clock, scaledDisplay(52.sp))
                Text(nightTitle(data.today, data.today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                nextDayAt?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
                if (reviews.isNotEmpty()) {
                    FlowRow(
                        Modifier.padding(top = 12.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        reviews.forEach { ReviewChip(it, Modifier) }
                    }
                }
            }
        }
        return
    }
    // As wide as the cards below it; what waits for an admin fills the right end.
    GlassCard(modifier.fillMaxWidth()) {
        Row(Modifier.padding(horizontal = 26.dp, vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            RollingText(clock, scaledDisplay(64.sp))
            Column(Modifier.padding(start = 22.dp)) {
                Text(nightTitle(data.today, data.today), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.SemiBold)
                nextDayAt?.let { Text(it, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant) }
            }
            if (reviews.isNotEmpty()) {
                FlowRow(
                    Modifier.padding(start = 16.dp).weight(1f),
                    horizontalArrangement = Arrangement.spacedBy(10.dp, Alignment.End),
                    verticalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    reviews.forEach { ReviewChip(it, Modifier) }
                }
            }
        }
    }
}

@Composable
private fun ReviewChip(item: ReviewItem, modifier: Modifier) {
    val palette = rememberGuestFormAttentionPalette()
    val interaction = androidx.compose.runtime.remember { MutableInteractionSource() }
    Row(
        modifier
            .springy(interaction, hoverScale = 1.03f)
            .height(46.dp)
            .clip(RoundedCornerShape(16.dp))
            .background(palette.container)
            .clickable(interaction, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = item.open)
            .padding(start = 10.dp, end = 16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Box(Modifier.height(26.dp).widthIn(min = 26.dp).clip(CircleShape).background(palette.onContainer).padding(horizontal = 7.dp), contentAlignment = Alignment.Center) {
            RollingText(item.count.toString(), MaterialTheme.typography.labelLarge.copy(fontWeight = FontWeight.Bold), color = palette.container)
        }
        Text(item.label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = palette.onContainer, maxLines = 1)
    }
}

@Composable
private fun CardLink(text: String, onClick: () -> Unit) {
    Box(Modifier.height(36.dp).rowHighlight(false, RoundedCornerShape(50), onClick).padding(horizontal = 12.dp), contentAlignment = Alignment.Center) {
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.primary, maxLines = 1)
    }
}

@Composable
private fun CardHeader(title: String, stackOnPhone: Boolean = false, trailing: @Composable () -> Unit = {}) {
    if (stackOnPhone && LocalDashboardPhone.current) {
        // Too long for one phone line: the actions go under the title.
        Column(Modifier.fillMaxWidth()) {
            CardTitle(title, Modifier.padding(vertical = 6.dp))
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) { trailing() }
        }
        return
    }
    Row(Modifier.fillMaxWidth().height(40.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        CardTitle(title, Modifier.weight(1f))
        trailing()
    }
}

@Composable
private fun GuestListCard(data: TodayData, actions: TodayActions, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val o = data.occupancy
    val parts = listOf(
        Triple(stringResource(Res.string.permanent_guests), o.permanentGuests to o.permanentGuestInvites, scheme.primary),
        Triple(stringResource(Res.string.volunteers), o.volunteersOnList to o.volunteerFriendInvites, scheme.tertiary),
        Triple(stringResource(Res.string.filter_temporary_guests), o.temporaryGuests to o.temporaryGuestInvites, scheme.secondary),
    )
    val open = { actions.openTab(AdminTab.Guests) }
    DashboardCard(modifier) {
        CardHeader(stringResource(Res.string.dashboard_guest_list_today), stackOnPhone = true) { CardLink(stringResource(Res.string.dashboard_open_guest_list), open) }
        BoxWithConstraints(Modifier.padding(top = 6.dp)) {
            val figures: @Composable (Modifier) -> Unit = { m ->
                Column(m) {
                    Row(verticalAlignment = Alignment.Bottom) {
                        CountUp(o.totalList.toDouble(), scaledDisplay(56.sp), Modifier.alignByBaseline())
                        Text(stringResource(Res.string.dashboard_people), Modifier.padding(start = 10.dp).alignByBaseline(), style = MaterialTheme.typography.bodyLarge, color = scheme.onSurfaceVariant)
                    }
                    SegmentBar(parts.map { (_, n, color) -> (n.first + n.second) to color }, Modifier.padding(vertical = 12.dp))
                    parts.forEach { (label, n, color) ->
                        Row(Modifier.fillMaxWidth().rowHighlight(false, RoundedCornerShape(12.dp), open).padding(horizontal = 8.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(10.dp).clip(RoundedCornerShape(3.dp)).background(color))
                            Text(label, Modifier.padding(horizontal = 10.dp).weight(1f), style = MaterialTheme.typography.bodyMedium)
                            Places(n.first, n.second)
                        }
                    }
                }
            }
            val lists: @Composable (Modifier) -> Unit = { m ->
                Column(m) {
                    Text(stringResource(Res.string.dashboard_temporary_lists), Modifier.padding(horizontal = 8.dp, vertical = 6.dp), style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                    if (data.lists.isEmpty()) Quiet(stringResource(Res.string.dashboard_no_temporary_list_week))
                    data.lists.take(ListsShown).forEach { list ->
                        Row(Modifier.fillMaxWidth().rowHighlight(false, RoundedCornerShape(12.dp), open).padding(horizontal = 8.dp, vertical = 9.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            Column(Modifier.weight(1f)) {
                                Text(list.artist.ifBlank { stringResource(Res.string.dashboard_list_without_name) }, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text(
                                    listOf(dayLabel(list.day, data.today), venueLabel(list.venue)).filter { it.isNotBlank() }.joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = scheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                            Places(list.people, list.invites)
                        }
                    }
                    if (data.lists.size > ListsShown) CardLink("+${data.lists.size - ListsShown}", open)
                }
            }
            if (maxWidth >= 560.dp) {
                Row(horizontalArrangement = Arrangement.spacedBy(32.dp)) { figures(Modifier.weight(1f)); lists(Modifier.weight(1f)) }
            } else {
                Column(verticalArrangement = Arrangement.spacedBy(12.dp)) { figures(Modifier); lists(Modifier) }
            }
        }
    }
}

/** "24 +11": people on the list, then the companions they may bring. */
@Composable
private fun Places(people: Int, invites: Int) {
    Row {
        Text(people.toString(), style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Bold)
        if (invites > 0) Text(" +$invites", style = MaterialTheme.typography.bodyMedium)
    }
}

@Composable
private fun SegmentBar(parts: List<Pair<Int, Color>>, modifier: Modifier) {
    val track = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.07f)
    val fill = rememberFill(1f)
    val total = parts.sumOf { it.first }
    Box(
        modifier.fillMaxWidth().height(14.dp).drawBehind {
            val radius = CornerRadius(5.dp.toPx())
            if (total == 0) {
                drawRoundRect(track, cornerRadius = radius)
                return@drawBehind
            }
            val gap = 2.dp.toPx()
            val shown = parts.filter { it.first > 0 }
            val room = size.width - gap * (shown.size - 1)
            var x = 0f
            shown.forEach { (n, color) ->
                val w = room * n / total * fill()
                drawRoundRect(color, Offset(x, 0f), Size(w, size.height), radius)
                x += w + gap
            }
        },
    )
}

@Composable
private fun Quiet(text: String) {
    Text(text, Modifier.padding(horizontal = 8.dp, vertical = 10.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ShiftsCard(data: TodayData, actions: TodayActions, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    DashboardCard(modifier) {
        CardHeader(stringResource(Res.string.dashboard_shifts_week), stackOnPhone = true) {
            CardLink(stringResource(Res.string.dashboard_open_shifts)) { actions.openTab(AdminTab.Shifts) }
            PillButton(stringResource(Res.string.shifts_add), Icons.Default.Add, primary = false, onClick = actions.addShift)
        }
        if (data.shiftDays.isEmpty()) Quiet(stringResource(Res.string.dashboard_no_shift_week))
        // One tile per evening, the most recent first, side by side as far as the width allows.
        // Inside a tile the teams sit next to each other and wrap, so a lone evening fills the card.
        BoxWithConstraints(Modifier.padding(top = 4.dp)) {
            val perRow = (maxWidth / 340.dp).toInt().coerceIn(1, 3).coerceAtMost(data.shiftDays.size.coerceAtLeast(1))
            Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
                data.shiftDays.chunked(perRow).forEach { days ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        days.forEach { day ->
                            Column(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(scheme.onSurface.copy(alpha = 0.045f))
                                    .rowHighlight(false, null) { actions.openTab(AdminTab.Shifts) }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(10.dp),
                            ) {
                                Row(verticalAlignment = Alignment.CenterVertically) {
                                    Text(dayLabel(day.day, data.today), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                    Text("  ${day.count}", style = MaterialTheme.typography.titleSmall, color = scheme.onSurfaceVariant)
                                }
                                FlowRow(horizontalArrangement = Arrangement.spacedBy(20.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                                    day.teams.forEach { team ->
                                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                                            Row(verticalAlignment = Alignment.CenterVertically) {
                                                Text(team.type, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                                Text("  ${team.names.size}", style = MaterialTheme.typography.labelLarge, color = scheme.onSurfaceVariant)
                                            }
                                            FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                                                team.names.forEach { PersonChip(it) }
                                            }
                                        }
                                    }
                                }
                            }
                        }
                        repeat(perRow - days.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

/** "Aujourd'hui", otherwise the short day ("Sam. 19 déc."). */
@Composable
private fun dayLabel(day: java.time.LocalDate, today: java.time.LocalDate): String =
    if (day == today) stringResource(Res.string.gl_today) else nightShort(day, today)

/** Temporary lists shown in the Guest-List card before a "+n" link. */
private const val ListsShown = 6

@Composable
private fun PersonChip(name: String) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.height(36.dp).clip(CircleShape).background(scheme.onSurface.copy(alpha = 0.06f)).padding(start = 4.dp, end = 13.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Box(Modifier.size(28.dp).clip(CircleShape).background(scheme.primaryContainer), contentAlignment = Alignment.Center) {
            Text(
                name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() },
                style = MaterialTheme.typography.labelSmall,
                fontWeight = FontWeight.SemiBold,
                color = scheme.onPrimaryContainer,
            )
        }
        Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.Medium, maxLines = 1)
    }
}

@Composable
private fun ComingCard(data: TodayData, actions: TodayActions, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    DashboardCard(modifier) {
        CardHeader(stringResource(Res.string.dashboard_next_days))
        if (data.coming.isEmpty()) Quiet(stringResource(Res.string.dashboard_nothing_planned))
        BoxWithConstraints {
            val perRow = (maxWidth / 170.dp).toInt().coerceIn(1, 4)
            Column(Modifier.padding(top = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                data.coming.chunked(perRow).forEach { days ->
                    Row(Modifier.height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        days.forEach { day ->
                            Column(
                                Modifier
                                    .weight(1f)
                                    .fillMaxHeight()
                                    .clip(RoundedCornerShape(16.dp))
                                    .background(scheme.onSurface.copy(alpha = 0.045f))
                                    .rowHighlight(false, null) { actions.openTab(if (day.temporaryGuests > 0) AdminTab.Guests else AdminTab.Shifts) }
                                    .padding(14.dp),
                                verticalArrangement = Arrangement.spacedBy(6.dp),
                            ) {
                                Text(nightShort(day.day, data.today), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.Bold)
                                if (day.artists.isNotEmpty()) {
                                    Text(day.artists.joinToString(", "), style = MaterialTheme.typography.bodyMedium, maxLines = 2, overflow = TextOverflow.Ellipsis)
                                }
                                Spacer(Modifier.weight(1f))
                                val facts = listOfNotNull(
                                    day.temporaryGuests.takeIf { it > 0 }?.let { countText(it, Res.string.dashboard_temporary_one, Res.string.dashboard_temporary_other) },
                                    day.shifts.takeIf { it > 0 }?.let { countText(it, Res.string.shifts_count_shifts_one, Res.string.shifts_count_shifts_other) },
                                )
                                facts.forEach { Text(it, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant) }
                            }
                        }
                        repeat(perRow - days.size) { Spacer(Modifier.weight(1f)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun Fact(label: String, value: String) {
    Row(Modifier.fillMaxWidth().padding(vertical = 7.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        Text(label, Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
        Text(value, style = MaterialTheme.typography.bodyMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.SemiBold)
    }
}

@Composable
private fun SalesCard(sales: SalesSummary, currency: String, modifier: Modifier, days: List<Double> = emptyList()) {
    DashboardCard(modifier) {
        CardHeader(stringResource(Res.string.dashboard_credits_week))
        CountUp(sales.credit, MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), Modifier.padding(bottom = 8.dp)) { formatMoney(it, currency) }
        if (LocalDashboardPhone.current && days.isNotEmpty()) DayBars(days, Modifier.padding(bottom = 8.dp))
        Fact(stringResource(Res.string.dashboard_cash_card), formatMoney(sales.cash, currency))
        Fact(stringResource(Res.string.dashboard_purchases), sales.count.toString())
    }
}

@Composable
private fun VolunteersCard(data: TodayData, credits: Double, currency: String, actions: TodayActions, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val fill = rememberFill(if (data.volunteers == 0) 0f else data.activeVolunteers.toFloat() / data.volunteers)
    DashboardCard(modifier) {
        CardHeader(stringResource(Res.string.volunteers)) { CardLink(stringResource(Res.string.dashboard_open_volunteers)) { actions.openTab(AdminTab.Volunteers) } }
        if (LocalDashboardPhone.current) {
            // Phone: a ring for the share of active volunteers, then three tiles.
            Row(Modifier.padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(
                    Modifier.size(64.dp).drawBehind {
                        val stroke = 8.dp.toPx()
                        val inset = stroke / 2
                        val arc = Size(size.width - stroke, size.height - stroke)
                        drawArc(scheme.onSurface.copy(alpha = 0.08f), 0f, 360f, false, Offset(inset, inset), arc, style = Stroke(stroke))
                        val sweep = 360f * fill()
                        if (sweep > 0f) drawArc(scheme.primary, -90f, sweep, false, Offset(inset, inset), arc, style = Stroke(stroke, cap = StrokeCap.Round))
                    },
                )
                Column(Modifier.padding(start = 16.dp)) {
                    CountUp(data.activeVolunteers.toDouble(), MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold))
                    Text(stringResource(Res.string.dashboard_active_of, data.volunteers), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
                }
            }
            Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                Tile(stringResource(Res.string.dashboard_inactive), (data.volunteers - data.activeVolunteers).toString(), Modifier.weight(1f))
                Tile(stringResource(Res.string.dashboard_credits_available), formatMoney(credits, currency), Modifier.weight(1f))
                Tile(stringResource(Res.string.free_drinks_today), data.freeDrinks.toString(), Modifier.weight(1f))
            }
            return@DashboardCard
        }
        Row {
            CountUp(data.activeVolunteers.toDouble(), MaterialTheme.typography.headlineLarge.copy(fontWeight = FontWeight.Bold), Modifier.alignByBaseline())
            Text(stringResource(Res.string.dashboard_active_of, data.volunteers), Modifier.padding(start = 8.dp).alignByBaseline(), style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant)
        }
        Box(
            Modifier.padding(vertical = 10.dp).fillMaxWidth().height(8.dp).drawBehind {
                val radius = CornerRadius(size.height / 2)
                drawRoundRect(scheme.onSurface.copy(alpha = 0.08f), cornerRadius = radius)
                val w = size.width * fill()
                if (w > 0f) drawRoundRect(scheme.primary, size = Size(w, size.height), cornerRadius = radius)
            },
        )
        Fact(stringResource(Res.string.dashboard_inactive), (data.volunteers - data.activeVolunteers).toString())
        Fact(stringResource(Res.string.dashboard_credits_available), formatMoney(credits, currency))
        Fact(stringResource(Res.string.free_drinks_today), data.freeDrinks.toString())
    }
}

/** A figure over its label on a light tile, three side by side in the phone volunteers card. */
@Composable
private fun Tile(label: String, value: String, modifier: Modifier) {
    Column(
        modifier.fillMaxHeight().clip(RoundedCornerShape(14.dp)).background(MaterialTheme.colorScheme.onSurface.copy(alpha = 0.045f)).padding(horizontal = 10.dp, vertical = 10.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(value, style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"), fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(label, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
    }
}

/** One small bar per day, today last and in the accent colour: the credits of the phone card. */
@Composable
private fun DayBars(days: List<Double>, modifier: Modifier) {
    val scheme = MaterialTheme.colorScheme
    val fill = rememberFill(1f)
    val top = days.maxOrNull()?.takeIf { it > 0.0 } ?: 1.0
    Box(
        modifier.fillMaxWidth().height(44.dp).drawBehind {
            val gap = 6.dp.toPx()
            val w = (size.width - gap * (days.size - 1)) / days.size
            val radius = CornerRadius(4.dp.toPx())
            val floor = 3.dp.toPx()
            days.forEachIndexed { i, value ->
                val h = maxOf(floor, (size.height * (value / top).toFloat()) * fill())
                val color = if (i == days.lastIndex) scheme.primary else scheme.primary.copy(alpha = 0.4f)
                drawRoundRect(color, Offset(i * (w + gap), size.height - h), Size(w, h), radius)
            }
        },
    )
}

@Composable
internal fun PillButton(text: String, icon: androidx.compose.ui.graphics.vector.ImageVector, primary: Boolean, modifier: Modifier = Modifier, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val interaction = androidx.compose.runtime.remember { MutableInteractionSource() }
    val ink = if (primary) scheme.onPrimary else scheme.onSecondaryContainer
    Row(
        modifier
            .springy(interaction, hoverScale = 1.03f)
            .height(if (primary) 44.dp else 38.dp)
            .clip(CircleShape)
            .background(if (primary) scheme.primary else scheme.secondaryContainer)
            .hoverable(interaction)
            .clickable(interaction, androidx.compose.foundation.LocalIndication.current, role = Role.Button, onClick = onClick)
            .padding(start = 13.dp, end = 17.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(7.dp),
    ) {
        Icon(icon, null, Modifier.size(18.dp), ink)
        Text(text, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = ink, maxLines = 1)
    }
}
