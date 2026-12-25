package com.eventmanager.app.ui.screens.volunteers

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.adminScrollRow

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import com.eventmanager.app.ui.components.admin.positiveColor
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.CreditCard
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.platform.PlatformBackHandler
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
import com.eventmanager.app.ui.components.admin.AdminAddButton
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminHeaderAction
import com.eventmanager.app.ui.components.admin.AdminPageTitle
import com.eventmanager.app.ui.components.admin.AdminPhoneControlHeight
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminRowCard
import com.eventmanager.app.ui.components.admin.AdminRowSpacing
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.RollingNumber
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.admin.rowHighlight
import com.eventmanager.app.ui.screens.shifts.RankChip
import com.eventmanager.app.ui.screens.shifts.nightShort
import com.eventmanager.app.ui.screens.shifts.rankLabel
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem
import androidx.compose.material.icons.filled.EditNote
import androidx.compose.material.icons.filled.QrCode2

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

    // Back clears the search first, then the filter; after that the shell handles it.
    PlatformBackHandler(enabled = query.isNotEmpty() || filter != VolunteerFilter.All) {
        if (query.isNotEmpty()) query = "" else filter = VolunteerFilter.All
    }

    CompositionLocalProvider(LocalContentColor provides MaterialTheme.colorScheme.onSurface) {
        BoxWithConstraints(Modifier.fillMaxSize()) {
            val phone = maxWidth < PhoneMaxWidth
            val table = maxWidth >= TableMinWidth
            val filterBar: @Composable () -> Unit = { FilterPills(filters, filter, model, onPick = { filter = it }) }
            if (phone) {
                PhoneList(model, shown, filter, query, { query = it }, filterBar, currencyCode, pending, onOpen, onAdd, onSendForm)
            } else {
                Column(
                    Modifier.fillMaxSize().padding(start = 20.dp, end = 20.dp, top = 18.dp),
                    verticalArrangement = Arrangement.spacedBy(14.dp),
                ) {
                    TopBar(model.rows.size, query, { query = it }, onAdd, onSendForm, searchWidth = if (table) 340.dp else 260.dp)
                    pending(false)
                    filterBar()
                    when {
                        shown.isEmpty() -> AdminEmptyState(stringResource(Res.string.volunteers_none_match), Modifier.adminEntrance(0))
                        table -> GlassCard(Modifier.fillMaxWidth().weight(1f).padding(bottom = 18.dp)) { VolunteerTable(shown, model, currencyCode, filter, onOpen) }
                        else -> VolunteerCards(shown, model, currencyCode, filter, onOpen, Modifier.weight(1f))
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
    val addMenu: (@Composable (close: () -> Unit) -> Unit)? =
        if (onSendForm == null) null else { close -> AddChoices(onAdd, onSendForm, close) }
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        AdminPageTitle(stringResource(Res.string.volunteers_title))
        CountBadge(total)
        Spacer(Modifier.weight(1f))
        PillSearchField(
            value = query,
            onValueChange = onQuery,
            placeholder = stringResource(Res.string.volunteers_search_hint),
            modifier = Modifier.width(searchWidth),
        )
        AdminAddButton(
            label = stringResource(Res.string.volunteers_add),
            onAdd = onAdd,
            moreDescription = stringResource(Res.string.volunteers_add_more),
            menu = addMenu,
        )
    }
}

/** The two ways to add a volunteer when the sign-up form is available. */
@Composable
private fun AddChoices(onAdd: () -> Unit, onSendForm: () -> Unit, close: () -> Unit) {
    AdminMenuItem(text = stringResource(Res.string.portal_add_choice_fill), onClick = { close(); onAdd() }, icon = Icons.Default.EditNote)
    AdminMenuItem(text = stringResource(Res.string.portal_add_choice_link), onClick = { close(); onSendForm() }, icon = Icons.Default.QrCode2)
}

/** The number of volunteers in a soft pill that rolls to its new value. */
@Composable
private fun CountBadge(count: Int) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = AdminShapes.pill, color = scheme.primaryContainer, contentColor = scheme.onPrimaryContainer) {
        RollingNumber(count, Modifier.padding(horizontal = 10.dp, vertical = 3.dp), MaterialTheme.typography.labelLarge, color = scheme.onPrimaryContainer)
    }
}

@Composable
private fun FilterPills(
    filters: List<VolunteerFilter>,
    selected: VolunteerFilter,
    model: VolunteersModel,
    onPick: (VolunteerFilter) -> Unit,
) {
    Row(
        Modifier.fillMaxWidth().adminScrollRow(),
        horizontalArrangement = Arrangement.spacedBy(8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        filters.forEachIndexed { index, f ->
            if (index > 0 && f.group != filters[index - 1].group) Spacer(Modifier.width(6.dp))
            AdminFilterPill(label = f.label(), selected = f == selected, onClick = { onPick(f) }, count = model.count(f))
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
private fun VolunteerTable(rows: List<VolunteerRow>, model: VolunteersModel, currencyCode: String, replay: Any, onOpen: (Volunteer) -> Unit) {
    val motion = adminMotionOn()
    val entrance = rememberAdminEntrance(replay)
    Column(Modifier.fillMaxSize()) {
        Row(
            Modifier
                .fillMaxWidth()
                .background(MaterialTheme.colorScheme.surfaceContainerLow.copy(alpha = 0.6f))
                .padding(start = 24.dp, end = 24.dp, top = 10.dp, bottom = 8.dp),
        ) {
            HeaderCell(stringResource(Res.string.volunteers_col_volunteer), Col.Name)
            HeaderCell(stringResource(Res.string.volunteers_col_rank), Col.Rank)
            HeaderCell(stringResource(Res.string.volunteers_col_last_shift), Col.Last)
            HeaderCell(stringResource(Res.string.volunteers_col_recent), Col.Recent, TextAlign.End)
            HeaderCell(stringResource(Res.string.volunteers_col_credits), Col.Credits, TextAlign.End)
            Spacer(Modifier.width(16.dp))
            HeaderCell(stringResource(Res.string.volunteers_col_access), Col.Access)
        }
        LazyColumn(Modifier.fillMaxSize(), contentPadding = adminListPadding(horizontal = 8.dp, top = 4.dp, bottomExtra = 8.dp)) {
            itemsIndexed(rows, key = { _, row -> row.volunteer.id }) { index, row ->
                Row(
                    Modifier
                        .then(if (motion) Modifier.animateItem() else Modifier)
                        .adminEntrance(index, replay, entrance)
                        .fillMaxWidth()
                        .heightIn(min = 60.dp)
                        .rowHighlight(selected = false, shape = AdminShapes.row) { onOpen(row.volunteer) }
                        .padding(horizontal = 16.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Row(Modifier.weight(Col.Name), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                        Avatar(row.volunteer, 38.dp, row.active)
                        Column(Modifier.weight(1f)) {
                            Text(row.volunteer.fullName, style = MaterialTheme.typography.bodyLarge, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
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

/** Card or portal: a filled pill when the volunteer has it, an outlined one when not. */
@Composable
private fun AccessPill(icon: ImageVector, label: String, on: Boolean) {
    val scheme = MaterialTheme.colorScheme
    val fg = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant
    Row(
        Modifier
            .then(
                if (on) Modifier.background(scheme.primaryContainer, AdminShapes.pill)
                else Modifier.border(BorderStroke(1.dp, scheme.outline.copy(alpha = 0.6f)), AdminShapes.pill),
            )
            .padding(horizontal = 9.dp, vertical = 3.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        Icon(icon, contentDescription = null, modifier = Modifier.size(14.dp), tint = fg)
        Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium, color = fg, maxLines = 1)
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

/** The photo with a small dot at its corner: green when the volunteer is active, grey when not. */
@Composable
private fun Avatar(volunteer: Volunteer, size: Dp, active: Boolean) {
    val state = stringResource(if (active) Res.string.filter_active else Res.string.filter_inactive)
    Box(Modifier.semantics(mergeDescendants = true) { contentDescription = state }) {
        ProfilePhotoAvatar(name = volunteer.name, photoUrl = volunteer.profilePhotoUrl, photoPath = volunteer.profilePhotoPath, size = size)
        Box(
            Modifier
                .align(Alignment.BottomEnd)
                .size(size * 0.3f)
                .background(MaterialTheme.colorScheme.surface, CircleShape)
                .padding(2.dp)
                .background(if (active) positiveColor() else MaterialTheme.colorScheme.outline, CircleShape),
        )
    }
}

@Composable
private fun lastShift(row: VolunteerRow, model: VolunteersModel): String =
    row.lastNight?.let { nightShort(it, model.today) } ?: stringResource(Res.string.volunteers_never)

// ---------- Tablet: two columns of cards ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun VolunteerCards(rows: List<VolunteerRow>, model: VolunteersModel, currencyCode: String, replay: Any, onOpen: (Volunteer) -> Unit, modifier: Modifier) {
    val motion = adminMotionOn()
    val entrance = rememberAdminEntrance(replay)
    LazyVerticalGrid(
        columns = GridCells.Fixed(2),
        modifier = modifier.fillMaxWidth(),
        contentPadding = adminListPadding(),
        horizontalArrangement = Arrangement.spacedBy(10.dp),
        verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
    ) {
        itemsIndexed(rows, key = { _, row -> row.volunteer.id }) { index, row ->
            AdminRowCard(
                Modifier.then(if (motion) Modifier.animateItem() else Modifier).adminEntrance(index, replay, entrance),
                onClick = { onOpen(row.volunteer) },
            ) {
                RowContent(row, model, currencyCode, avatar = 44.dp)
            }
        }
    }
}

/** Avatar, name, rank and last shift, credits on the right: one row of the phone and tablet lists. */
@Composable
private fun RowScope.RowContent(row: VolunteerRow, model: VolunteersModel, currencyCode: String, avatar: Dp) {
    Avatar(row.volunteer, avatar, row.active)
    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
        Text(row.volunteer.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            RankChip(row.rank)
            Text(lastShift(row, model), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
    Credits(row.balance, currencyCode)
}

// ---------- Phone ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneList(
    model: VolunteersModel,
    rows: List<VolunteerRow>,
    filter: VolunteerFilter,
    query: String,
    onQuery: (String) -> Unit,
    filterBar: @Composable () -> Unit,
    currencyCode: String,
    pending: @Composable (isPhone: Boolean) -> Unit,
    onOpen: (Volunteer) -> Unit,
    onAdd: () -> Unit,
    onSendForm: (() -> Unit)?,
) {
    val motion = adminMotionOn()
    val listState = rememberLazyListState()
    val entrance = rememberAdminEntrance(filter)
    Column(Modifier.fillMaxSize()) {
        AdminPhoneHeader(
            title = stringResource(Res.string.volunteers_title),
            titleTrailing = { CountBadge(model.rows.size) },
            actions = { PhoneAddAction(onAdd, onSendForm) },
            below = {
                PillSearchField(
                    value = query,
                    onValueChange = onQuery,
                    placeholder = stringResource(Res.string.volunteers_search_hint),
                    height = AdminPhoneControlHeight,
                    modifier = Modifier.fillMaxWidth(),
                )
                filterBar()
            },
        )
        LazyColumn(
            state = listState,
            modifier = Modifier.weight(1f).fillMaxWidth(),
            contentPadding = adminListPadding(horizontal = 12.dp, top = 12.dp),
            verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
        ) {
            item(key = "pending") { pending(true) }
            if (rows.isEmpty()) {
                item(key = "empty") { AdminEmptyState(stringResource(Res.string.volunteers_none_match), Modifier.adminEntrance(0)) }
            }
            itemsIndexed(rows, key = { _, row -> row.volunteer.id }) { index, row ->
                AdminRowCard(
                    Modifier.then(if (motion) Modifier.animateItem() else Modifier).adminEntrance(index, filter, entrance),
                    onClick = { onOpen(row.volunteer) },
                ) {
                    RowContent(row, model, currencyCode, avatar = 40.dp)
                }
            }
        }
    }
}

/** "Ajouter" of the phone header; with the sign-up form available it first asks how. */
@Composable
private fun PhoneAddAction(onAdd: () -> Unit, onSendForm: (() -> Unit)?) {
    var menu by remember { mutableStateOf(false) }
    Box {
        AdminHeaderAction(
            icon = Icons.Default.Add,
            description = stringResource(Res.string.volunteers_add),
            onClick = { if (onSendForm != null) menu = true else onAdd() },
            primary = true,
        )
        if (onSendForm != null) {
            AdminMenu(expanded = menu, onDismissRequest = { menu = false }) {
                AddChoices(onAdd, onSendForm) { menu = false }
            }
        }
    }
}
