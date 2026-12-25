package com.eventmanager.app.ui.screens.shifts

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.adminScrollRow
import androidx.compose.material.icons.filled.QrCodeScanner

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminHeaderAction
import com.eventmanager.app.ui.components.admin.AdminPhoneControlHeight
import com.eventmanager.app.ui.components.admin.AdminPhoneHeader
import com.eventmanager.app.ui.components.admin.AdminRowCard
import com.eventmanager.app.ui.components.admin.AdminRowSpacing
import com.eventmanager.app.ui.components.admin.AdminSectionLabel
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminSurfaceAlpha
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.HideAdminFloatingButtons
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.PillPicker
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminSpring
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.fadeThrough
import com.eventmanager.app.ui.components.admin.pushPop
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.admin.slideThrough
import com.eventmanager.app.ui.components.admin.swipeToPage
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import com.eventmanager.app.ui.components.admin.AdminBottomSheet
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem

internal sealed interface PhoneScreen {
    data object Home : PhoneScreen
    data class Night(val day: LocalDate) : PhoneScreen
    data class Person(val volunteerId: String) : PhoneScreen
}

/** Search and rank filter of the phone volunteer list; kept while a volunteer is open. */
private class VolunteerFilter(val query: String, val rank: VolunteerRank?)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ShiftsPhoneLayout(
    data: ShiftsData,
    actions: ShiftsActions,
    initialScreen: PhoneScreen = PhoneScreen.Home,
    initialVolunteersTab: Boolean = false,
    initialSheetJobId: Long? = null,
) {
    var showVolunteers by rememberSaveable { mutableStateOf(initialVolunteersTab) }
    var screen by remember { mutableStateOf(initialScreen) }
    var sheetJobId by remember { mutableStateOf(initialSheetJobId) }
    var pendingDelete by remember { mutableStateOf<List<Job>?>(null) }
    var query by rememberSaveable { mutableStateOf("") }
    var rankFilter by remember { mutableStateOf<VolunteerRank?>(null) }

    PlatformBackHandler(enabled = screen != PhoneScreen.Home) { screen = PhoneScreen.Home }
    PlatformBackHandler(enabled = screen == PhoneScreen.Home && showVolunteers && query.isNotEmpty()) { query = "" }

    val motion = adminMotionOn()
    Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = { pushPop(motion, forward = targetState != PhoneScreen.Home) },
            label = "phoneShiftsScreen",
        ) { s ->
        when (s) {
            PhoneScreen.Home -> PhoneHome(
                data, showVolunteers, onTab = { showVolunteers = it },
                filter = VolunteerFilter(query, rankFilter),
                onQuery = { query = it },
                onRank = { rankFilter = it },
                onOpenNight = { screen = PhoneScreen.Night(it) },
                onOpenVolunteer = { screen = PhoneScreen.Person(it) },
                onAdd = { actions.openAddDialog(null, null) },
            )
            is PhoneScreen.Night -> PhoneNight(
                data, s.day, actions,
                onBack = { screen = PhoneScreen.Home },
                onOpenJob = { sheetJobId = it.id },
                onDelete = { pendingDelete = it },
            )
            is PhoneScreen.Person -> data.volunteersById[s.volunteerId]?.let { v ->
                PhonePerson(data, v, actions, onBack = { screen = PhoneScreen.Home }, onOpenJob = { sheetJobId = it.id })
            }
        }
        }
    }

    val sheetJob = data.jobs.firstOrNull { it.id == sheetJobId }
    if (sheetJob != null) {
        AdminBottomSheet(onDismissRequest = { sheetJobId = null }) {
            PhoneShiftSheet(
                job = sheetJob,
                data = data,
                fromPerson = screen is PhoneScreen.Person,
                onUpdate = actions.update,
                onOpenVolunteer = { screen = PhoneScreen.Person(sheetJob.volunteerId); sheetJobId = null },
                onOpenNight = { screen = PhoneScreen.Night(data.nightOf(sheetJob)); sheetJobId = null },
                onDelete = { pendingDelete = listOf(sheetJob) },
            )
        }
    }

    pendingDelete?.let { list ->
        DeleteShiftsDialog(
            count = list.size,
            onConfirm = {
                list.forEach(actions.delete)
                if (list.any { it.id == sheetJobId }) sheetJobId = null
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
}

// ---------- Home ----------

@Composable
private fun PhoneHome(
    data: ShiftsData,
    showVolunteers: Boolean,
    onTab: (Boolean) -> Unit,
    filter: VolunteerFilter,
    onQuery: (String) -> Unit,
    onRank: (VolunteerRank?) -> Unit,
    onOpenNight: (LocalDate) -> Unit,
    onOpenVolunteer: (String) -> Unit,
    onAdd: () -> Unit,
) {
    val motion = adminMotionOn()
    Column(Modifier.fillMaxSize()) {
        AdminPhoneHeader(
            title = stringResource(Res.string.shifts_title),
            actions = {
                AdminHeaderAction(Icons.Default.Add, stringResource(Res.string.shifts_add_shifts), onAdd, primary = true)
            },
            below = {
                MainSwitch(
                    options = listOf(
                        false to stringResource(Res.string.shifts_tab_nights),
                        true to stringResource(Res.string.shifts_tab_volunteers),
                    ),
                    selected = showVolunteers,
                    onSelect = onTab,
                    segmentWidth = null,
                    modifier = Modifier.fillMaxWidth(),
                )
                AnimatedVisibility(visible = !showVolunteers, enter = barEnter(motion), exit = barExit(motion)) {
                    WeekStrip(data, onOpenNight)
                }
                // No clip: the pill row runs to the screen edges.
                AnimatedVisibility(visible = showVolunteers, enter = barEnter(motion, clip = false), exit = barExit(motion, clip = false)) {
                    VolunteerFilters(filter, onQuery, onRank)
                }
            },
        )
        AnimatedContent(targetState = showVolunteers, transitionSpec = { fadeThrough(motion) }, label = "phoneTab") { volunteersTab ->
            if (volunteersTab) PhoneVolunteerList(data, filter, onOpenVolunteer) else PhoneNightList(data, onOpenNight)
        }
    }
}

/** One week of nights; swipe or use the arrows to move a week. */
@Composable
private fun WeekStrip(data: ShiftsData, onOpenNight: (LocalDate) -> Unit) {
    val start = data.nights.firstOrNull()?.day?.takeIf { it > data.today } ?: data.today
    var monday by remember(data.today) { mutableStateOf(start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) }
    var forward by remember { mutableStateOf(true) }
    fun move(weeks: Long) {
        forward = weeks > 0
        monday = monday.plusWeeks(weeks)
    }
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    Column(
        Modifier.swipeToPage(onPrevious = { move(-1) }, onNext = { move(1) }),
        verticalArrangement = Arrangement.spacedBy(4.dp),
    ) {
        AnimatedContent(
            targetState = monthTitle(monday.plusDays(3)),
            transitionSpec = { slideThrough(motion, forward) },
            modifier = Modifier.clipToBounds(),
            label = "weekMonth",
        ) { title ->
            Text(title, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { move(-1) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ChevronLeft, contentDescription = stringResource(Res.string.shifts_previous_week))
            }
            AnimatedContent(
                targetState = monday,
                transitionSpec = { slideThrough(motion, forward) },
                modifier = Modifier.weight(1f).clipToBounds(),
                label = "weekDays",
            ) { shownMonday ->
                Row {
                    for (i in 0 until 7) {
                        val day = shownMonday.plusDays(i.toLong())
                        val has = day in data.nightsByDay
                        val isToday = day == data.today
                        Column(
                            Modifier
                                .weight(1f)
                                .clip(AdminShapes.tile)
                                .then(if (isToday) Modifier.border(1.5.dp, scheme.primary, AdminShapes.tile) else Modifier)
                                .clickable { onOpenNight(day) }
                                .heightIn(min = 56.dp)
                                .padding(vertical = 6.dp),
                            horizontalAlignment = Alignment.CenterHorizontally,
                            verticalArrangement = Arrangement.spacedBy(2.dp),
                        ) {
                            Text(
                                day.dayOfWeek.getDisplayName(TextStyle.NARROW, ShiftsLocale.current),
                                style = MaterialTheme.typography.labelMedium,
                                fontWeight = FontWeight.Medium,
                                color = scheme.onSurfaceVariant,
                            )
                            Text(
                                day.dayOfMonth.toString(),
                                style = MaterialTheme.typography.titleMedium,
                                fontWeight = if (has) FontWeight.Bold else FontWeight.Normal,
                                color = if (has) scheme.onSurface else scheme.onSurfaceVariant,
                            )
                            Box(Modifier.size(5.dp).clip(CircleShape).background(if (has) scheme.primary else Color.Transparent))
                        }
                    }
                }
            }
            IconButton(onClick = { move(1) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ChevronRight, contentDescription = stringResource(Res.string.shifts_next_week))
            }
        }
    }
}

@Composable
private fun PhoneNightList(data: ShiftsData, onOpenNight: (LocalDate) -> Unit) {
    if (data.nights.isEmpty()) {
        AdminEmptyState(stringResource(Res.string.shifts_no_nights), Modifier.padding(12.dp).adminEntrance(0))
        return
    }
    val entrance = rememberAdminEntrance(Unit)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = adminListPadding(horizontal = 12.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
    ) {
        var lastMonth: YearMonth? = null
        var order = 0
        data.nights.forEach { night ->
            val month = YearMonth.from(night.day)
            if (month != lastMonth) {
                lastMonth = month
                val index = order++
                item(key = "m$month") { MonthLabel(monthTitle(night.day), Modifier.adminEntrance(index, entrance = entrance)) }
            }
            val index = order++
            item(key = night.day.toEpochDay()) {
                AdminRowCard(Modifier.adminEntrance(index, entrance = entrance), onClick = { onOpenNight(night.day) }) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(nightShort(night.day, data.today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(nightVenues(night), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(night.jobs.map { it.volunteerId }.distinct().size.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(Res.string.shifts_volunteers_word), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/** Search and rank pills of the volunteer list, in the pinned header. */
@Composable
private fun VolunteerFilters(filter: VolunteerFilter, onQuery: (String) -> Unit, onRank: (VolunteerRank?) -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        PillSearchField(
            value = filter.query,
            onValueChange = onQuery,
            placeholder = stringResource(Res.string.shifts_search_volunteers),
            height = AdminPhoneControlHeight,
            modifier = Modifier.fillMaxWidth(),
        )
        Row(Modifier.adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            AdminFilterPill(stringResource(Res.string.shifts_filter_all), selected = filter.rank == null, onClick = { onRank(null) })
            listOf(VolunteerRank.NOVA, VolunteerRank.GALAXIE, VolunteerRank.ORION).forEach { rank ->
                AdminFilterPill(
                    rankLabel(rank),
                    selected = filter.rank == rank,
                    onClick = { onRank(if (filter.rank == rank) null else rank) },
                )
            }
        }
    }
}

@Composable
private fun PhoneVolunteerList(data: ShiftsData, filter: VolunteerFilter, onOpenVolunteer: (String) -> Unit) {
    val list = remember(data, filter.query, filter.rank) {
        val q = filter.query.trim().lowercase()
        data.volunteers.filter { v ->
            v.matchesSearch(q) &&
                (filter.rank == null || data.rankOf(v.id) == filter.rank)
        }.sortedByDescending { v -> data.jobsOf(v.id).maxOfOrNull { it.date } ?: Long.MIN_VALUE }
    }
    if (list.isEmpty()) {
        AdminEmptyState(stringResource(Res.string.shifts_empty_list), Modifier.padding(12.dp).adminEntrance(0))
        return
    }
    val entrance = rememberAdminEntrance(filter.rank)
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = adminListPadding(horizontal = 12.dp, top = 12.dp),
        verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
    ) {
        itemsIndexed(list, key = { _, v -> v.id }) { index, v ->
            val jobs = data.jobsOf(v.id)
            AdminRowCard((if (adminMotionOn()) Modifier.animateItem() else Modifier).adminEntrance(index, filter.rank, entrance), onClick = { onOpenVolunteer(v.id) }) {
                ProfilePhotoAvatar(name = v.name, photoUrl = v.profilePhotoUrl, photoPath = v.profilePhotoPath, size = 40.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        Text(v.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                        RankChip(data.rankOf(v.id))
                    }
                    Text(
                        jobs.maxByOrNull { it.date }?.let { stringResource(Res.string.shifts_last_shift, nightShort(data.nightOf(it), data.today)) }
                            ?: stringResource(Res.string.shifts_no_shift),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 1,
                    )
                }
                Text(jobs.size.toString(), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

// ---------- One night ----------

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun PhoneNight(
    data: ShiftsData,
    day: LocalDate,
    actions: ShiftsActions,
    onBack: () -> Unit,
    onOpenJob: (Job) -> Unit,
    onDelete: (List<Job>) -> Unit,
) {
    val night = data.nightsByDay[day]
    var typeFilter by remember(day) { mutableStateOf<String?>(null) }
    var venueFilter by remember { mutableStateOf<String?>(null) }
    var sort by remember { mutableStateOf(NightSort.Type) }
    var selection by remember(day) { mutableStateOf(setOf<Long>()) }
    var menu by remember { mutableStateOf(false) }
    val jobs = night?.jobs.orEmpty().sortedWith(nightOrder(data, sort))
    val shown = jobs.filter {
        (typeFilter == null || it.jobTypeName == typeFilter) &&
            (venueFilter == null || it.venueName == venueFilter || it.venueName == "BOTH")
    }
    val venues = remember(data) { venueChoices(data) }
    val selecting = selection.isNotEmpty()
    val motion = adminMotionOn()

    PlatformBackHandler(enabled = selecting) { selection = emptySet() }
    // The quick add or the selection bar is always docked at the bottom here: the shell's
    // scanner and sync pill would sit on top of it.
    HideAdminFloatingButtons()

    Column(Modifier.fillMaxSize()) {
        AdminPhoneHeader(
            title = nightTitle(day, data.today),
            subtitle = night?.let { nightVenues(it) },
            onBack = onBack,
            backDescription = stringResource(Res.string.shifts_back),
            actions = {
                Box {
                    IconButton(onClick = { menu = true }) {
                        Icon(Icons.Default.MoreVert, contentDescription = stringResource(Res.string.shifts_more_actions))
                    }
                    AdminMenu(expanded = menu, onDismissRequest = { menu = false }) {
                        AdminMenuItem(
                            text = stringResource(Res.string.shifts_add_shifts),
                            onClick = { menu = false; actions.openAddDialog(day, null) },
                            icon = Icons.Default.Add,
                        )
                    }
                }
            },
            below = {
                if (night != null) NightStats(data, night)
                val counts = jobs.groupingBy { it.jobTypeName }.eachCount().toList().sortedByDescending { it.second }
                if (counts.size > 1 || venues.size > 1) {
                    Row(Modifier.adminScrollRow(), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        NightSortPicker(sort, { sort = it }, Modifier.width(180.dp))
                        if (venues.size > 1) {
                            val allVenues = stringResource(Res.string.shifts_all_venues)
                            PillPicker(
                                label = stringResource(Res.string.shifts_col_venue),
                                value = venueFilter ?: allVenues,
                                options = listOf<String?>(null) + venues,
                                optionLabel = { it ?: allVenues },
                                onPick = { venueFilter = it },
                                modifier = Modifier.width(150.dp),
                            )
                        }
                        AdminFilterPill(stringResource(Res.string.shifts_filter_all), selected = typeFilter == null, onClick = { typeFilter = null }, count = jobs.size)
                        counts.forEach { (name, count) ->
                            AdminFilterPill(
                                name,
                                selected = typeFilter == name,
                                onClick = { typeFilter = if (typeFilter == name) null else name },
                                count = count,
                            )
                        }
                    }
                }
            },
        )

        val listKey = Triple(day, typeFilter, venueFilter)
        if (shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth()) {
                AdminEmptyState(stringResource(Res.string.shifts_empty_night), Modifier.padding(12.dp).adminEntrance(0, listKey))
            }
        } else {
            val entrance = rememberAdminEntrance(listKey)
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                // The docked bar below ends the screen, so the list only needs its own margin.
                contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
                verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
            ) {
                itemsIndexed(shown, key = { _, job -> job.id }) { index, job ->
                    val volunteer = data.volunteersById[job.volunteerId]
                    val name = volunteer?.fullName ?: stringResource(Res.string.unknown_volunteer)
                    val isSelected = job.id in selection
                    AdminRowCard(
                        modifier = (if (motion) Modifier.animateItem() else Modifier).adminEntrance(index, listKey, entrance),
                        selected = isSelected,
                        onClick = {
                            if (selecting) selection = if (isSelected) selection - job.id else selection + job.id
                            else onOpenJob(job)
                        },
                        onLongClick = { selection = selection + job.id },
                    ) {
                        if (selecting) Checkbox(checked = isSelected, onCheckedChange = { on -> selection = if (on) selection + job.id else selection - job.id })
                        ProfilePhotoAvatar(name = name, photoUrl = volunteer?.profilePhotoUrl.orEmpty(), photoPath = volunteer?.profilePhotoPath.orEmpty(), size = 40.dp)
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                val evening = when {
                                    !data.profitRelevant(job) -> null
                                    data.isProfited(job) -> stringResource(Res.string.shift_time_evening_profited)
                                    else -> stringResource(Res.string.shift_time_evening_non_profited)
                                }
                                Text(
                                    // Sorted by venue, the venue leads the line so the groups can be told apart.
                                    listOfNotNull(venueLabel(job.venueName).takeIf { sort == NightSort.Venue && it.isNotBlank() }, job.jobTypeName, evening).joinToString(" · "),
                                    style = MaterialTheme.typography.bodySmall,
                                    color = if (isSelected) MaterialTheme.colorScheme.onSecondaryContainer else MaterialTheme.colorScheme.onSurfaceVariant,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f, fill = false),
                                )
                                RankChip(data.rankOf(job.volunteerId))
                            }
                        }
                    }
                }
            }
        }

        val dockMotion = adminMotionOn()
        DockedBar {
            // The quick add and the selection bar trade places like any other view switch.
            AnimatedContent(targetState = selecting, transitionSpec = { fadeThrough(dockMotion) }, label = "dockedBar") { selecting ->
            if (selecting) {
                val picked = jobs.filter { it.id in selection }
                Row(
                    Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { selection = emptySet() }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.shifts_bulk_clear))
                    }
                    Text(countText(picked.size, Res.string.shifts_selected_one, Res.string.shifts_selected_other), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f).popOn(picked.size))
                    TextButton(onClick = { picked.filter { data.profitRelevant(it) }.forEach { actions.update(it.withProfit(true)) }; selection = emptySet() }) {
                        Text(stringResource(Res.string.shift_time_evening_profited))
                    }
                    TextButton(onClick = { picked.filter { data.profitRelevant(it) }.forEach { actions.update(it.withProfit(false)) }; selection = emptySet() }) {
                        Text(stringResource(Res.string.shift_time_evening_non_profited))
                    }
                    TextButton(onClick = { onDelete(picked); selection = emptySet() }, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error)) {
                        Text(stringResource(Res.string.shifts_delete_confirm))
                    }
                }
            } else {
                PhoneQuickAdd(data, day, night, jobs, actions)
            }
            }
        }
    }
}

/**
 * A bar docked at the bottom of a phone sub-screen, on the same band as the header. The
 * screen hides the shell's floating buttons while it shows one.
 */
@Composable
private fun DockedBar(content: @Composable () -> Unit) {
    Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = AdminSurfaceAlpha), contentColor = MaterialTheme.colorScheme.onSurface) {
        Column {
            HorizontalDivider(color = adminBorderColor())
            content()
        }
    }
}

/** Pick a volunteer first, then the type and the evening, then add. */
@Composable
private fun PhoneQuickAdd(
    data: ShiftsData,
    day: LocalDate,
    night: com.eventmanager.app.data.utils.ShiftNight?,
    jobs: List<Job>,
    actions: ShiftsActions,
) {
    var picked by remember(day) { mutableStateOf<Volunteer?>(null) }
    var config by remember(day) { mutableStateOf(data.mainType(night?.jobs.orEmpty())) }
    var profited by remember(day) { mutableStateOf(true) }
    var outside by remember(day, picked) { mutableStateOf<Boolean?>(null) }
    var venue by remember(day) { mutableStateOf(data.mainVenue(night)) }
    val mandate = mandateQuestion(data, picked, config, data.dateForNight(day), outside) { outside = it }
    Column(
        Modifier
            .fillMaxWidth()
            .animateContentSize(adminSpring(stiffness = 420f))
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            // The floating scanner is hidden while this bar shows: it moves here.
            com.eventmanager.app.ui.components.admin.LocalAdminOpenScanner.current?.let { openScanner ->
                com.eventmanager.app.ui.components.admin.AdminHeaderAction(
                    icon = androidx.compose.material.icons.Icons.Default.QrCodeScanner,
                    description = stringResource(Res.string.billeterie_button_scanner),
                    onClick = openScanner,
                )
            }
            VolunteerSearchField(
                volunteers = data.volunteers,
                exclude = emptySet(),
                placeholder = stringResource(Res.string.shifts_quick_add_placeholder),
                onPick = { picked = it },
                selected = picked,
                onClear = { picked = null },
                height = AdminPhoneControlHeight,
                modifier = Modifier.weight(1f),
            )
        }
        if (picked != null) {
            PickerField(
                label = stringResource(Res.string.shifts_col_type),
                value = config?.name.orEmpty(),
                options = data.activeConfigs,
                optionLabel = { it.name },
                onPick = { config = it },
                modifier = Modifier.fillMaxWidth(),
                dense = true,
            )
            VenuePicker(data, venue, { venue = it }, Modifier.fillMaxWidth())
            if (config?.showsProfit() == true) {
                ProfitToggle(profited, onChange = { profited = it }, modifier = Modifier.fillMaxWidth(), dense = false)
            }
            mandate?.invoke()
            Button(
                onClick = {
                    val volunteer = picked ?: return@Button
                    val type = config ?: return@Button
                    actions.add(newShift(volunteer, type, profited, data.dateForNight(day), venue, data, outside))
                    picked = null
                },
                enabled = config != null,
                modifier = Modifier.fillMaxWidth().height(48.dp),
            ) { Text(stringResource(Res.string.shifts_add)) }
        }
    }
}

// ---------- One volunteer ----------

@Composable
private fun PhonePerson(
    data: ShiftsData,
    volunteer: Volunteer,
    actions: ShiftsActions,
    onBack: () -> Unit,
    onOpenJob: (Job) -> Unit,
) {
    val jobs = data.jobsOf(volunteer.id).sortedByDescending { it.date }
    val rank = data.rankOf(volunteer.id)
    val standing = data.standingOf(volunteer.id)
    // The add button is docked at the bottom, where the scanner and sync pill would cover it.
    HideAdminFloatingButtons()
    Column(Modifier.fillMaxSize()) {
        AdminPhoneHeader(
            title = volunteer.fullName,
            onBack = onBack,
            backDescription = stringResource(Res.string.shifts_back),
            titleTrailing = { RankChip(rank) },
            actions = {
                ProfilePhotoAvatar(name = volunteer.name, photoUrl = volunteer.profilePhotoUrl, photoPath = volunteer.profilePhotoPath, size = 40.dp)
                Spacer(Modifier.width(4.dp))
            },
        )
        val entrance = rememberAdminEntrance(volunteer.id)
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 12.dp, bottom = 16.dp),
            verticalArrangement = Arrangement.spacedBy(AdminRowSpacing),
        ) {
            item(key = "stats") {
                val relevant = jobs.filter { data.profitRelevant(it) }
                val profited = relevant.count { data.isProfited(it) }
                Row(Modifier.adminEntrance(0, entrance = entrance), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneStat(jobs.size.toString(), stringResource(Res.string.shifts_stat_total), Modifier.weight(1f))
                    PhoneStat("$profited / ${relevant.size - profited}", stringResource(Res.string.shifts_stat_profit), Modifier.weight(1f))
                    PhoneStat(
                        jobs.firstOrNull()?.let { nightShort(data.nightOf(it), data.today) } ?: "-",
                        stringResource(Res.string.shifts_stat_last),
                        Modifier.weight(1.3f),
                    )
                }
            }
            item(key = "galaxie") { GalaxieCard(standing, rank, data, Modifier.adminEntrance(1, entrance = entrance), onBackground = true) }
            item(key = "months") {
                GlassCard(Modifier.fillMaxWidth().adminEntrance(2, entrance = entrance), shape = AdminShapes.row) {
                    Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.shifts_months_chart), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        MonthBars(data.monthlyCounts(volunteer.id), barHeight = 40)
                    }
                }
            }
            if (jobs.isEmpty()) item(key = "empty") { AdminEmptyState(stringResource(Res.string.shifts_no_shift), Modifier.adminEntrance(3, entrance = entrance)) }
            var lastMonth: YearMonth? = null
            var order = 3
            jobs.forEach { job ->
                val nightDay = data.nightOf(job)
                val month = YearMonth.from(nightDay)
                if (month != lastMonth) {
                    lastMonth = month
                    val index = order++
                    item(key = "m$month") { MonthLabel(monthTitle(nightDay), Modifier.adminEntrance(index, entrance = entrance)) }
                }
                val index = order++
                item(key = job.id) {
                    AdminRowCard(Modifier.adminEntrance(index, entrance = entrance), onClick = { onOpenJob(job) }) {
                        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                            Text(nightShort(nightDay, data.today), style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold)
                            Text(
                                "${job.jobTypeName} · ${venueLabel(job.venueName)}",
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                        Text(
                            when {
                                !data.profitRelevant(job) -> stringResource(Res.string.shifts_not_applicable)
                                data.isProfited(job) -> stringResource(Res.string.shift_time_evening_profited)
                                else -> stringResource(Res.string.shift_time_evening_non_profited)
                            },
                            style = MaterialTheme.typography.labelLarge,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        DockedBar {
            Button(
                onClick = { actions.openAddDialog(null, volunteer) },
                modifier = Modifier.fillMaxWidth().padding(12.dp).height(48.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.shifts_quick_add_for, volunteer.fullName), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PhoneStat(value: String, label: String, modifier: Modifier = Modifier) {
    GlassCard(modifier, shape = AdminShapes.tile) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
        }
    }
}

// ---------- Sheet ----------

@Composable
private fun PhoneShiftSheet(
    job: Job,
    data: ShiftsData,
    fromPerson: Boolean,
    onUpdate: (Job) -> Unit,
    onOpenVolunteer: () -> Unit,
    onOpenNight: () -> Unit,
    onDelete: () -> Unit,
) {
    val volunteer = data.volunteersById[job.volunteerId]
    val name = volunteer?.fullName ?: stringResource(Res.string.unknown_volunteer)
    val rank = data.rankOf(job.volunteerId)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(start = 20.dp, end = 20.dp, bottom = 24.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfilePhotoAvatar(name = name, photoUrl = volunteer?.profilePhotoUrl.orEmpty(), photoPath = volunteer?.profilePhotoPath.orEmpty(), size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                RankChip(rank)
            }
            if (fromPerson) {
                TextButton(onClick = onOpenNight) { Text(stringResource(Res.string.shifts_detail_open_night)) }
            } else {
                TextButton(onClick = onOpenVolunteer) { Text(stringResource(Res.string.shifts_detail_volunteer_shifts)) }
            }
        }
        GalaxieCard(data.standingOf(job.volunteerId), rank, data)
        ShiftEditor(job, data, onUpdate, touch = true)
        TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.error), modifier = Modifier.heightIn(min = 44.dp)) {
            Text(stringResource(Res.string.shifts_delete_one))
        }
    }
}

// ---------- Pieces ----------

@Composable
private fun MonthLabel(text: String, modifier: Modifier = Modifier) {
    AdminSectionLabel(text, modifier.padding(start = 4.dp, top = 8.dp))
}
