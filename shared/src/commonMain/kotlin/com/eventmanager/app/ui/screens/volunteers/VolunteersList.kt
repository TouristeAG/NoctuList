package com.eventmanager.app.ui.screens.volunteers

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.animateColorAsState
import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInVertically
import androidx.compose.animation.slideOutVertically
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.Button
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.filter_active
import com.eventmanager.app.resources.filter_all
import com.eventmanager.app.resources.filter_inactive
import com.eventmanager.app.resources.portal_add_choice_fill
import com.eventmanager.app.resources.portal_add_choice_link
import com.eventmanager.app.resources.volunteers_access_card
import com.eventmanager.app.resources.volunteers_access_portal
import com.eventmanager.app.resources.volunteers_add
import com.eventmanager.app.resources.volunteers_add_more
import com.eventmanager.app.resources.volunteers_col_access
import com.eventmanager.app.resources.volunteers_col_credits
import com.eventmanager.app.resources.volunteers_col_last_shift
import com.eventmanager.app.resources.volunteers_col_rank
import com.eventmanager.app.resources.volunteers_col_recent
import com.eventmanager.app.resources.volunteers_col_volunteer
import com.eventmanager.app.resources.volunteers_filter_no_card
import com.eventmanager.app.resources.volunteers_filter_no_portal
import com.eventmanager.app.resources.volunteers_filter_no_rank
import com.eventmanager.app.resources.volunteers_never
import com.eventmanager.app.resources.volunteers_none_match
import com.eventmanager.app.resources.volunteers_search_hint
import com.eventmanager.app.resources.volunteers_title
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import com.eventmanager.app.ui.screens.shifts.GlassCard
import com.eventmanager.app.ui.screens.shifts.LocalShiftsMotion
import com.eventmanager.app.ui.screens.shifts.PillSearchField
import com.eventmanager.app.ui.screens.shifts.RankChip
import com.eventmanager.app.ui.screens.shifts.nightShort
import com.eventmanager.app.ui.screens.shifts.rankLabel
import com.eventmanager.app.ui.screens.shifts.rowHighlight
import com.eventmanager.app.ui.screens.shifts.shiftsTween
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.stringResource

/** Narrower than this, the list becomes a phone list; between this and [TableMinWidth], two columns of cards. */
private val PhoneMaxWidth = 700.dp
private val TableMinWidth = 1000.dp

/** Everything the list page needs, already computed by [VolunteersModel]. */
@Composable
internal fun VolunteersList(
    model: VolunteersModel,
    currencyCode: String,
    pending: @Composable (isPhone: Boolean) -> Unit,
    onOpen: (Volunteer) -> Unit,
    onAdd: () -> Unit,
    onSendForm: (() -> Unit)?,
) {
    var query by rememberSaveable { mutableStateOf("") }
    var filter by rememberSaveable { mutableStateOf(VolunteerFilter.All) }
    val shown = remember(model, query, filter) { model.rows.filter { it.matches(query) && filter.accepts(it) } }
    val filters = remember(model) { VolunteerFilter.entries.filter { it.alwaysShown || model.count(it) > 0 } }
    // Rows that appear when the page opens slide in one after the other; later ones just appear.
    val openedAt = remember { System.currentTimeMillis() }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val phone = maxWidth < PhoneMaxWidth
            val table = maxWidth >= TableMinWidth
            if (phone) {
                PhoneList(model, shown, filters, filter, { filter = it }, query, { query = it }, currencyCode, openedAt, pending, onOpen, onAdd, onSendForm)
            } else {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TopBar(model.rows.size, query, { query = it }, onAdd, onSendForm, searchWidth = if (table) 340.dp else 260.dp)
                    pending(false)
                    FilterChips(filters, filter, model, onPick = { filter = it })
                    GlassCard(Modifier.fillMaxWidth().weight(1f)) {
                        if (shown.isEmpty()) {
                            EmptyResult()
                        } else if (table) {
                            VolunteerTable(shown, model, currencyCode, openedAt, onOpen)
                        } else {
                            VolunteerCards(shown, model, currencyCode, openedAt, onOpen)
                        }
                    }
                }
            }
        }
    }
}

// ---------- Top of the page ----------

@Composable
private fun TopBar(
    total: Int,
    query: String,
    onQuery: (String) -> Unit,
    onAdd: () -> Unit,
    onSendForm: (() -> Unit)?,
    searchWidth: Dp,
) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.volunteers_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
        CountBadge(total)
        Spacer(Modifier.weight(1f))
        PillSearchField(
            value = query,
            onValueChange = onQuery,
            placeholder = stringResource(Res.string.volunteers_search_hint),
            modifier = Modifier.width(searchWidth),
        )
        AddButton(onAdd, onSendForm)
    }
}

/** A number in a soft pill that rolls to its new value. */
@Composable
private fun CountBadge(count: Int) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = RoundedCornerShape(50), color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer) {
        RollingNumber(count, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), MaterialTheme.typography.labelLarge)
    }
}

@Composable
internal fun RollingNumber(value: Int, modifier: Modifier = Modifier, style: androidx.compose.ui.text.TextStyle = MaterialTheme.typography.labelMedium) {
    val motion = LocalShiftsMotion.current
    AnimatedContent(
        targetState = value,
        modifier = modifier,
        transitionSpec = {
            if (!motion) fadeIn(tween(0)) togetherWith fadeOut(tween(0))
            else {
                val up = targetState > initialState
                (slideInVertically(tween(220)) { if (up) it else -it } + fadeIn(tween(220))) togetherWith
                    (slideOutVertically(tween(180)) { if (up) -it else it } + fadeOut(tween(160)))
            }
        },
        label = "rollingNumber",
    ) { shown ->
        Text(shown.toString(), style = style, fontWeight = FontWeight.Bold, maxLines = 1)
    }
}

/** "Ajouter" fills in the form; the arrow next to it offers the sign-up form when the portal is on. */
@Composable
private fun AddButton(onAdd: () -> Unit, onSendForm: (() -> Unit)?) {
    if (onSendForm == null) {
        Button(onClick = onAdd, modifier = Modifier.height(44.dp)) {
            Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.volunteers_add))
        }
        return
    }
    var open by remember { mutableStateOf(false) }
    Box {
        Row {
            Button(
                onClick = onAdd,
                modifier = Modifier.height(44.dp),
                shape = RoundedCornerShape(topStartPercent = 50, bottomStartPercent = 50, topEndPercent = 8, bottomEndPercent = 8),
            ) {
                Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.volunteers_add))
            }
            Spacer(Modifier.width(2.dp))
            val more = stringResource(Res.string.volunteers_add_more)
            Button(
                onClick = { open = true },
                modifier = Modifier.height(44.dp).semantics { this.contentDescription = more },
                contentPadding = PaddingValues(horizontal = 10.dp),
                shape = RoundedCornerShape(topStartPercent = 8, bottomStartPercent = 8, topEndPercent = 50, bottomEndPercent = 50),
            ) {
                Icon(Icons.Default.ArrowDropDown, contentDescription = null)
            }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            DropdownMenuItem(text = { Text(stringResource(Res.string.portal_add_choice_fill)) }, onClick = { open = false; onAdd() })
            DropdownMenuItem(text = { Text(stringResource(Res.string.portal_add_choice_link)) }, onClick = { open = false; onSendForm() })
        }
    }
}

@Composable
private fun FilterChips(
    filters: List<VolunteerFilter>,
    selected: VolunteerFilter,
    model: VolunteersModel,
    onPick: (VolunteerFilter) -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().horizontalScroll(rememberScrollState()),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        filters.forEachIndexed { index, f ->
            if (index > 0 && f.group != filters[index - 1].group) Spacer(Modifier.width(6.dp))
            FilterChip(f.label(), model.count(f), f == selected) { onPick(f) }
        }
    }
}

@Composable
private fun FilterChip(label: String, count: Int, selected: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val bg by animateColorAsState(if (selected) scheme.primary else scheme.surface, shiftsTween(200), label = "chipBg")
    val fg by animateColorAsState(if (selected) scheme.onPrimary else scheme.onSurface, shiftsTween(200), label = "chipFg")
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(50),
        color = bg,
        contentColor = fg,
        border = BorderStroke(1.dp, if (selected) scheme.primary else scheme.outlineVariant),
        modifier = Modifier.height(36.dp).semantics { this.selected = selected; role = Role.Tab },
    ) {
        Row(Modifier.padding(start = 14.dp, end = 12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = if (selected) FontWeight.SemiBold else FontWeight.Medium, maxLines = 1)
            RollingNumber(count, Modifier.graphicsLayer { alpha = 0.75f }, MaterialTheme.typography.labelMedium)
        }
    }
}

@Composable
private fun VolunteerFilter.label(): String = when (this) {
    VolunteerFilter.All -> stringResource(Res.string.filter_all)
    VolunteerFilter.Active -> stringResource(Res.string.filter_active)
    VolunteerFilter.Inactive -> stringResource(Res.string.filter_inactive)
    VolunteerFilter.NoRank -> stringResource(Res.string.volunteers_filter_no_rank)
    VolunteerFilter.NoCard -> stringResource(Res.string.volunteers_filter_no_card)
    VolunteerFilter.NoPortal -> stringResource(Res.string.volunteers_filter_no_portal)
    else -> rankLabel(rank!!)
}

@Composable
private fun EmptyResult() {
    Box(Modifier.fillMaxSize().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(stringResource(Res.string.volunteers_none_match), color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}

// ---------- Entrance motion ----------

/**
 * Rows present when the page opens rise and fade in one after the other, so the page feels alive
 * without slowing anyone down. Rows that scroll in later, or any row when animations are off, show at once.
 */
@Composable
private fun Modifier.entrance(index: Int, openedAt: Long): Modifier {
    val motion = LocalShiftsMotion.current
    val animate = motion && index < 14 && System.currentTimeMillis() - openedAt < 500
    val progress = remember { Animatable(if (animate) 0f else 1f) }
    LaunchedEffect(Unit) {
        if (progress.value < 1f) {
            delay(30L * index)
            progress.animateTo(1f, spring(dampingRatio = 0.85f, stiffness = Spring.StiffnessMediumLow))
        }
    }
    return graphicsLayer {
        alpha = progress.value
        translationY = (1f - progress.value) * 18.dp.toPx()
    }
}

// ---------- Computer: table ----------

private object Col {
    const val Name = 3.2f
    const val Rank = 1.2f
    const val Last = 1.4f
    const val Recent = 0.9f
    const val Credits = 1.2f
    const val Access = 1.7f
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VolunteerTable(rows: List<VolunteerRow>, model: VolunteersModel, currencyCode: String, openedAt: Long, onOpen: (Volunteer) -> Unit) {
    val motion = LocalShiftsMotion.current
    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 12.dp)) {
            HeaderCell(stringResource(Res.string.volunteers_col_volunteer), Col.Name)
            HeaderCell(stringResource(Res.string.volunteers_col_rank), Col.Rank)
            HeaderCell(stringResource(Res.string.volunteers_col_last_shift), Col.Last)
            HeaderCell(stringResource(Res.string.volunteers_col_recent), Col.Recent, TextAlign.End)
            HeaderCell(stringResource(Res.string.volunteers_col_credits), Col.Credits, TextAlign.End)
            Spacer(Modifier.width(16.dp))
            HeaderCell(stringResource(Res.string.volunteers_col_access), Col.Access)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 8.dp, end = 8.dp, bottom = 8.dp)) {
            items(rows, key = { it.volunteer.id }) { row ->
                val index = rows.indexOf(row)
                Row(
                    Modifier
                        .then(if (motion) Modifier.animateItem() else Modifier)
                        .entrance(index, openedAt)
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .rowHighlight(selected = false, shape = RoundedCornerShape(14.dp)) { onOpen(row.volunteer) }
                        .padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(Col.Name), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(row.volunteer, 38.dp)
                        Column(Modifier.weight(1f)) {
                            Text(row.volunteer.name, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            if (row.volunteer.email.isNotBlank()) {
                                Text(row.volunteer.email, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                        }
                    }
                    Box(Modifier.weight(Col.Rank)) { RankChip(row.rank) }
                    Text(lastShift(row, model), Modifier.weight(Col.Last), style = MaterialTheme.typography.bodyMedium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(row.recentShifts.toString(), Modifier.weight(Col.Recent), style = MaterialTheme.typography.bodyMedium, textAlign = TextAlign.End)
                    Credits(row.balance, currencyCode, Modifier.weight(Col.Credits), TextAlign.End)
                    Spacer(Modifier.width(16.dp))
                    Row(Modifier.weight(Col.Access), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        AccessPill(Icons.Default.CreditCard, stringResource(Res.string.volunteers_access_card), row.hasCard)
                        if (model.portalFeature) AccessPill(Icons.Default.Person, stringResource(Res.string.volunteers_access_portal), row.portal == PortalState.Active)
                    }
                }
            }
        }
    }
}

@Composable
private fun RowScope.HeaderCell(text: String, weight: Float, align: TextAlign = TextAlign.Start) {
    Text(
        text,
        modifier = Modifier.weight(weight),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
    )
}

@Composable
private fun AccessPill(icon: ImageVector, label: String, on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier.clip(RoundedCornerShape(8.dp)).background(if (on) scheme.secondaryContainer else scheme.surfaceVariant.copy(alpha = 0.6f)).padding(horizontal = 7.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(
            icon,
            contentDescription = null,
            modifier = Modifier.size(14.dp),
            tint = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
        )
        Text(
            label,
            style = MaterialTheme.typography.labelSmall,
            fontWeight = FontWeight.Medium,
            color = if (on) scheme.onSecondaryContainer else scheme.onSurfaceVariant,
            textDecoration = if (on) TextDecoration.None else TextDecoration.LineThrough,
        )
    }
}

@Composable
private fun Credits(balance: Double, currencyCode: String, modifier: Modifier = Modifier, align: TextAlign = TextAlign.Start) {
    val scheme = MaterialTheme.colorScheme
    Text(
        formatMoney(balance, currencyCode),
        modifier = modifier,
        style = MaterialTheme.typography.bodyMedium,
        fontWeight = FontWeight.Medium,
        textAlign = align,
        maxLines = 1,
        color = when {
            balance < 0 -> scheme.error
            balance == 0.0 -> scheme.onSurfaceVariant
            else -> scheme.onSurface
        },
    )
}

@Composable
private fun Avatar(volunteer: Volunteer, size: Dp) {
    ProfilePhotoAvatar(name = volunteer.name, photoUrl = volunteer.profilePhotoUrl, photoPath = volunteer.profilePhotoPath, size = size)
}

@Composable
private fun lastShift(row: VolunteerRow, model: VolunteersModel): String =
    row.lastNight?.let { nightShort(it, model.today) } ?: stringResource(Res.string.volunteers_never)

// ---------- Tablet: two columns of cards ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VolunteerCards(rows: List<VolunteerRow>, model: VolunteersModel, currencyCode: String, openedAt: Long, onOpen: (Volunteer) -> Unit) {
    val motion = LocalShiftsMotion.current
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(12.dp),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        items(rows, key = { it.volunteer.id }) { row ->
            Surface(
                shape = RoundedCornerShape(16.dp),
                color = MaterialTheme.colorScheme.surface,
                border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                modifier = Modifier.then(if (motion) Modifier.animateItem() else Modifier).entrance(rows.indexOf(row), openedAt),
            ) {
                CompactRow(row, model, currencyCode, Modifier.rowHighlight(false) { onOpen(row.volunteer) }.padding(12.dp), avatar = 44.dp)
            }
        }
    }
}

@Composable
private fun CompactRow(row: VolunteerRow, model: VolunteersModel, currencyCode: String, modifier: Modifier, avatar: Dp) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        Avatar(row.volunteer, avatar)
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
            Text(row.volunteer.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                RankChip(row.rank)
                Text(lastShift(row, model), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
        Credits(row.balance, currencyCode)
    }
}

// ---------- Phone ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneList(
    model: VolunteersModel,
    rows: List<VolunteerRow>,
    filters: List<VolunteerFilter>,
    filter: VolunteerFilter,
    onFilter: (VolunteerFilter) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
    currencyCode: String,
    openedAt: Long,
    pending: @Composable (isPhone: Boolean) -> Unit,
    onOpen: (Volunteer) -> Unit,
    onAdd: () -> Unit,
    onSendForm: (() -> Unit)?,
) {
    val motion = LocalShiftsMotion.current
    val listState = rememberLazyListState()
    val expanded by remember { derivedStateOf { listState.firstVisibleItemIndex == 0 } }
    var addMenu by remember { mutableStateOf(false) }
    Box(Modifier.fillMaxSize()) {
        LazyColumn(
            state = listState,
            modifier = Modifier.fillMaxSize(),
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 16.dp, bottom = 96.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            item(key = "header") {
                Column(Modifier.padding(horizontal = 4.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Text(stringResource(Res.string.volunteers_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                        CountBadge(model.rows.size)
                    }
                    PillSearchField(value = query, onValueChange = onQuery, placeholder = stringResource(Res.string.volunteers_search_hint), modifier = Modifier.fillMaxWidth())
                    pending(true)
                    FilterChips(filters, filter, model, onFilter)
                    Spacer(Modifier.height(2.dp))
                }
            }
            if (rows.isEmpty()) {
                item(key = "empty") { GlassCard(Modifier.fillMaxWidth().height(160.dp)) { EmptyResult() } }
            }
            items(rows, key = { it.volunteer.id }) { row ->
                GlassCard(
                    Modifier.then(if (motion) Modifier.animateItem() else Modifier).entrance(rows.indexOf(row), openedAt).fillMaxWidth(),
                    shape = RoundedCornerShape(16.dp),
                    alpha = 0.94f,
                ) {
                    CompactRow(row, model, currencyCode, Modifier.rowHighlight(false) { onOpen(row.volunteer) }.heightIn(min = 60.dp).padding(horizontal = 12.dp, vertical = 8.dp), avatar = 40.dp)
                }
            }
        }
        Box(Modifier.align(Alignment.BottomEnd).padding(16.dp)) {
            ExtendedFloatingActionButton(
                onClick = { if (onSendForm != null) addMenu = true else onAdd() },
                expanded = expanded,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(Res.string.volunteers_add)) },
            )
            if (onSendForm != null) {
                DropdownMenu(expanded = addMenu, onDismissRequest = { addMenu = false }) {
                    DropdownMenuItem(text = { Text(stringResource(Res.string.portal_add_choice_fill)) }, onClick = { addMenu = false; onAdd() })
                    DropdownMenuItem(text = { Text(stringResource(Res.string.portal_add_choice_link)) }, onClick = { addMenu = false; onSendForm() })
                }
            }
        }
    }
}
