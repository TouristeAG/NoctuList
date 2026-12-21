package com.eventmanager.app.ui.screens.shifts

import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.animation.core.spring
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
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
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.ArrowBack
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.MoreVert
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExtendedFloatingActionButton
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.platform.PlatformBackHandler
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.time.temporal.TemporalAdjusters
import java.util.Locale

internal sealed interface PhoneScreen {
    data object Home : PhoneScreen
    data class Night(val day: LocalDate) : PhoneScreen
    data class Person(val volunteerId: String) : PhoneScreen
}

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

    PlatformBackHandler(enabled = screen != PhoneScreen.Home) { screen = PhoneScreen.Home }

    val motion = LocalShiftsMotion.current
    Surface(Modifier.fillMaxSize(), color = Color.Transparent, contentColor = MaterialTheme.colorScheme.onSurface) {
        AnimatedContent(
            targetState = screen,
            transitionSpec = { pushPop(motion, forward = targetState != PhoneScreen.Home) },
            label = "phoneShiftsScreen",
        ) { s ->
        when (s) {
            PhoneScreen.Home -> PhoneHome(
                data, showVolunteers, onTab = { showVolunteers = it },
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
        ModalBottomSheet(
            onDismissRequest = { sheetJobId = null },
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
        ) {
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

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PhoneHome(
    data: ShiftsData,
    showVolunteers: Boolean,
    onTab: (Boolean) -> Unit,
    onOpenNight: (LocalDate) -> Unit,
    onOpenVolunteer: (String) -> Unit,
    onAdd: () -> Unit,
) {
    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize()) {
            Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) {
                Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
                    Text(stringResource(Res.string.shifts_title), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Bold)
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
                    AnimatedVisibility(visible = !showVolunteers, enter = barEnter(LocalShiftsMotion.current), exit = barExit(LocalShiftsMotion.current)) {
                        WeekStrip(data, onOpenNight)
                    }
                }
            }
            val motion = LocalShiftsMotion.current
            AnimatedContent(targetState = showVolunteers, transitionSpec = { fadeThrough(motion) }, label = "phoneTab") { volunteersTab ->
                if (volunteersTab) PhoneVolunteerList(data, onOpenVolunteer) else PhoneNightList(data, onOpenNight)
            }
        }
        if (!showVolunteers) {
            ExtendedFloatingActionButton(
                onClick = onAdd,
                icon = { Icon(Icons.Default.Add, contentDescription = null) },
                text = { Text(stringResource(Res.string.shifts_add)) },
                modifier = Modifier.align(Alignment.BottomEnd).padding(16.dp),
            )
        }
    }
}

@Composable
private fun WeekStrip(data: ShiftsData, onOpenNight: (LocalDate) -> Unit) {
    val start = data.nights.firstOrNull()?.day?.takeIf { it > data.today } ?: data.today
    var monday by remember(data.today) { mutableStateOf(start.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))) }
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(monthTitle(monday.plusDays(3)), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = { monday = monday.minusWeeks(1) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ChevronLeft, contentDescription = stringResource(Res.string.shifts_previous_week))
            }
            for (i in 0 until 7) {
                val day = monday.plusDays(i.toLong())
                val has = day in data.nightsByDay
                val isToday = day == data.today
                Column(
                    Modifier
                        .weight(1f)
                        .clip(RoundedCornerShape(12.dp))
                        .then(if (isToday) Modifier.border(1.dp, scheme.primary, RoundedCornerShape(12.dp)) else Modifier)
                        .clickable { onOpenNight(day) }
                        .heightIn(min = 56.dp)
                        .padding(vertical = 6.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.spacedBy(2.dp),
                ) {
                    Text(day.dayOfWeek.getDisplayName(TextStyle.NARROW, ShiftsLocale.current), style = MaterialTheme.typography.labelSmall, color = scheme.onSurfaceVariant)
                    Text(
                        day.dayOfMonth.toString(),
                        style = MaterialTheme.typography.titleMedium,
                        fontWeight = if (has) FontWeight.Bold else FontWeight.Normal,
                        color = if (has) scheme.onSurface else scheme.onSurfaceVariant,
                    )
                    Box(Modifier.size(5.dp).clip(CircleShape).background(if (has) scheme.primary else Color.Transparent))
                }
            }
            IconButton(onClick = { monday = monday.plusWeeks(1) }, modifier = Modifier.size(36.dp)) {
                Icon(Icons.Default.ChevronRight, contentDescription = stringResource(Res.string.shifts_next_week))
            }
        }
    }
}

@Composable
private fun PhoneNightList(data: ShiftsData, onOpenNight: (LocalDate) -> Unit) {
    if (data.nights.isEmpty()) {
        EmptyText(stringResource(Res.string.shifts_no_nights))
        return
    }
    LazyColumn(
        Modifier.fillMaxSize(),
        contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 96.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        var lastMonth: YearMonth? = null
        data.nights.forEach { night ->
            val month = YearMonth.from(night.day)
            if (month != lastMonth) {
                lastMonth = month
                item(key = "m$month") { MonthLabel(monthTitle(night.day)) }
            }
            item(key = night.day.toEpochDay()) {
                PhoneCard(onClick = { onOpenNight(night.day) }) {
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(nightShort(night.day, data.today), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
                        Text(nightVenues(night), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Column(horizontalAlignment = Alignment.End) {
                        Text(night.jobs.map { it.volunteerId }.distinct().size.toString(), style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                        Text(stringResource(Res.string.shifts_volunteers_word), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Icon(Icons.Default.ChevronRight, contentDescription = null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

@Composable
private fun PhoneVolunteerList(data: ShiftsData, onOpenVolunteer: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var rankFilter by remember { mutableStateOf<VolunteerRank?>(null) }
    val list = remember(data, query, rankFilter) {
        val q = query.trim().lowercase()
        data.volunteers.filter { v ->
            v.matchesSearch(q) &&
                (rankFilter == null || data.rankOf(v.id) == rankFilter)
        }.sortedByDescending { v -> data.jobsOf(v.id).maxOfOrNull { it.date } ?: Long.MIN_VALUE }
    }
    Column(Modifier.fillMaxSize()) {
        Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            PillSearchField(
                value = query,
                onValueChange = { query = it },
                placeholder = stringResource(Res.string.shifts_search_volunteers),
                modifier = Modifier.fillMaxWidth().height(44.dp),
            )
            Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                FilterChip(selected = rankFilter == null, onClick = { rankFilter = null }, label = { Text(stringResource(Res.string.shifts_filter_all)) }, modifier = Modifier.height(40.dp))
                listOf(VolunteerRank.NOVA, VolunteerRank.GALAXIE, VolunteerRank.ORION).forEach { rank ->
                    FilterChip(
                        selected = rankFilter == rank,
                        onClick = { rankFilter = if (rankFilter == rank) null else rank },
                        label = { Text(rankLabel(rank)) },
                        modifier = Modifier.height(40.dp),
                    )
                }
            }
        }
        LazyColumn(
            Modifier.fillMaxSize(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(start = 12.dp, end = 12.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(6.dp),
        ) {
            items(list, key = { it.id }) { v ->
                val jobs = data.jobsOf(v.id)
                PhoneCard(onClick = { onOpenVolunteer(v.id) }) {
                    ProfilePhotoAvatar(name = v.name, photoUrl = v.profilePhotoUrl, photoPath = v.profilePhotoPath, size = 40.dp)
                    Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                            Text(v.name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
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
    var selection by remember(day) { mutableStateOf(setOf<Long>()) }
    var menu by remember { mutableStateOf(false) }
    val jobs = night?.jobs.orEmpty().sortedWith(compareBy({ it.jobTypeName }, { data.volunteerName(it).lowercase() }))
    val shown = jobs.filter {
        (typeFilter == null || it.jobTypeName == typeFilter) &&
            (venueFilter == null || it.venueName == venueFilter || it.venueName == "BOTH")
    }
    val venues = remember(data) { venueChoices(data) }
    val selecting = selection.isNotEmpty()

    PlatformBackHandler(enabled = selecting) { selection = emptySet() }

    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) {
            Column(Modifier.fillMaxWidth().padding(bottom = 12.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(Modifier.padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    IconButton(onClick = onBack) {
                        Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.shifts_back))
                    }
                    Column(Modifier.weight(1f)) {
                        Text(nightTitle(day, data.today), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
                        if (night != null) Text(nightVenues(night), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                    Box {
                        IconButton(onClick = { menu = true }) {
                            Icon(Icons.Default.MoreVert, contentDescription = stringResource(Res.string.shifts_more_actions))
                        }
                        DropdownMenu(expanded = menu, onDismissRequest = { menu = false }) {
                            DropdownMenuItem(
                                text = { Text(stringResource(Res.string.shifts_add_shifts)) },
                                onClick = { menu = false; actions.openAddDialog(day, null) },
                            )
                        }
                    }
                }
                if (night != null) Box(Modifier.padding(horizontal = 16.dp)) { NightStats(data, night) }
                val counts = jobs.groupingBy { it.jobTypeName }.eachCount().toList().sortedByDescending { it.second }
                if (counts.size > 1 || venues.size > 1) {
                    Row(Modifier.horizontalScroll(rememberScrollState()).padding(horizontal = 16.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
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
                        FilterChip(selected = typeFilter == null, onClick = { typeFilter = null }, label = { Text(stringResource(Res.string.shifts_filter_all)) }, modifier = Modifier.height(40.dp))
                        counts.forEach { (name, count) ->
                            FilterChip(
                                selected = typeFilter == name,
                                onClick = { typeFilter = if (typeFilter == name) null else name },
                                label = { Text("$name  $count") },
                                modifier = Modifier.height(40.dp),
                            )
                        }
                    }
                }
            }
        }

        if (shown.isEmpty()) {
            Box(Modifier.weight(1f).fillMaxWidth()) { EmptyText(stringResource(Res.string.shifts_empty_night)) }
        } else {
            LazyColumn(
                Modifier.weight(1f).fillMaxWidth(),
                contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
                verticalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                items(shown, key = { it.id }) { job ->
                    Box(if (LocalShiftsMotion.current) Modifier.animateItem() else Modifier) {
                    val volunteer = data.volunteersById[job.volunteerId]
                    val name = volunteer?.name ?: stringResource(Res.string.unknown_volunteer)
                    val isSelected = job.id in selection
                    Surface(
                        shape = RoundedCornerShape(14.dp),
                        color = if (isSelected) MaterialTheme.colorScheme.secondaryContainer else MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
                        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
                        modifier = Modifier.fillMaxWidth().combinedClickable(
                            onClick = {
                                if (selecting) selection = if (isSelected) selection - job.id else selection + job.id
                                else onOpenJob(job)
                            },
                            onLongClick = { selection = selection + job.id },
                        ),
                    ) {
                        Row(
                            Modifier.heightIn(min = 60.dp).padding(horizontal = 10.dp, vertical = 6.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            horizontalArrangement = Arrangement.spacedBy(10.dp),
                        ) {
                            if (selecting) Checkbox(checked = isSelected, onCheckedChange = { on -> selection = if (on) selection + job.id else selection - job.id })
                            ProfilePhotoAvatar(name = name, photoUrl = volunteer?.profilePhotoUrl.orEmpty(), photoPath = volunteer?.profilePhotoPath.orEmpty(), size = 38.dp)
                            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                                Text(name, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                    val evening = when {
                                        !data.profitRelevant(job) -> null
                                        data.isProfited(job) -> stringResource(Res.string.shift_time_evening_profited)
                                        else -> stringResource(Res.string.shift_time_evening_non_profited)
                                    }
                                    Text(
                                        listOfNotNull(job.jobTypeName, evening).joinToString(" · "),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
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
            }
        }

        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
            if (selecting) {
                val picked = jobs.filter { it.id in selection }
                Row(
                    Modifier.fillMaxWidth().navigationBarsPadding().padding(horizontal = 8.dp, vertical = 8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = { selection = emptySet() }) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.shifts_bulk_clear))
                    }
                    Text(countText(picked.size, Res.string.shifts_selected_one, Res.string.shifts_selected_other), fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f))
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
    val motion = LocalShiftsMotion.current
    Column(
        Modifier
            .fillMaxWidth()
            .then(if (motion) Modifier.animateContentSize(spring(dampingRatio = 0.9f, stiffness = 420f)) else Modifier)
            .navigationBarsPadding()
            .padding(12.dp),
        verticalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        VolunteerSearchField(
            volunteers = data.volunteers,
            exclude = emptySet(),
            placeholder = stringResource(Res.string.shifts_quick_add_placeholder),
            onPick = { picked = it },
            selected = picked,
            onClear = { picked = null },
            modifier = Modifier.fillMaxWidth(),
        )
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
    Column(Modifier.fillMaxSize()) {
        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f)) {
            Row(Modifier.fillMaxWidth().padding(4.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                IconButton(onClick = onBack) {
                    Icon(Icons.AutoMirrored.Filled.ArrowBack, contentDescription = stringResource(Res.string.shifts_back))
                }
                ProfilePhotoAvatar(name = volunteer.name, photoUrl = volunteer.profilePhotoUrl, photoPath = volunteer.profilePhotoPath, size = 44.dp)
                Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(3.dp)) {
                    Text(volunteer.name, style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    RankChip(rank)
                }
            }
        }
        LazyColumn(
            Modifier.weight(1f).fillMaxWidth(),
            contentPadding = androidx.compose.foundation.layout.PaddingValues(12.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "stats") {
                val relevant = jobs.filter { data.profitRelevant(it) }
                val profited = relevant.count { data.isProfited(it) }
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    PhoneStat(jobs.size.toString(), stringResource(Res.string.shifts_stat_total), Modifier.weight(1f))
                    PhoneStat("$profited / ${relevant.size - profited}", stringResource(Res.string.shifts_stat_profit), Modifier.weight(1f))
                    PhoneStat(
                        jobs.firstOrNull()?.let { nightShort(data.nightOf(it), data.today) } ?: "-",
                        stringResource(Res.string.shifts_stat_last),
                        Modifier.weight(1.3f),
                    )
                }
            }
            item(key = "galaxie") { GalaxieCard(standing, rank, data) }
            item(key = "months") {
                Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                    Column(Modifier.fillMaxWidth().padding(12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(stringResource(Res.string.shifts_months_chart), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                        MonthBars(data.monthlyCounts(volunteer.id), barHeight = 40)
                    }
                }
            }
            if (jobs.isEmpty()) item(key = "empty") { EmptyText(stringResource(Res.string.shifts_no_shift)) }
            var lastMonth: YearMonth? = null
            jobs.forEach { job ->
                val nightDay = data.nightOf(job)
                val month = YearMonth.from(nightDay)
                if (month != lastMonth) {
                    lastMonth = month
                    item(key = "m$month") { MonthLabel(monthTitle(nightDay)) }
                }
                item(key = job.id) {
                    PhoneCard(onClick = { onOpenJob(job) }) {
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
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }
        }
        Surface(color = MaterialTheme.colorScheme.surface.copy(alpha = 0.94f)) {
            Button(
                onClick = { actions.openAddDialog(null, volunteer) },
                modifier = Modifier.fillMaxWidth().navigationBarsPadding().padding(12.dp).height(48.dp),
            ) {
                Icon(Icons.Default.Add, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.shifts_quick_add_for, volunteer.name), maxLines = 1, overflow = TextOverflow.Ellipsis)
            }
        }
    }
}

@Composable
private fun PhoneStat(value: String, label: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(10.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(label, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2)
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
    val name = volunteer?.name ?: stringResource(Res.string.unknown_volunteer)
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
private fun PhoneCard(onClick: () -> Unit, content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit) {
    Surface(
        onClick = onClick,
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surface.copy(alpha = 0.9f),
        border = BorderStroke(1.dp, MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.5f)),
        modifier = Modifier.fillMaxWidth(),
    ) {
        Row(
            Modifier.heightIn(min = 60.dp).padding(horizontal = 14.dp, vertical = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
            content = content,
        )
    }
}

@Composable
private fun MonthLabel(text: String) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = 8.dp),
    )
}

@Composable
private fun EmptyText(text: String) {
    Box(Modifier.fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
        Text(text, color = MaterialTheme.colorScheme.onSurfaceVariant, textAlign = TextAlign.Center)
    }
}
