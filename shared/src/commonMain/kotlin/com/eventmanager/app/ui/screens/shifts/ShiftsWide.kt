package com.eventmanager.app.ui.screens.shifts

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.ui.components.admin.AdminDialogMotion
import com.eventmanager.app.ui.components.admin.panelExit
import com.eventmanager.app.ui.components.admin.panelEnter
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.EnterTransition
import androidx.compose.animation.ExitTransition
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.slideInHorizontally
import androidx.compose.animation.slideOutHorizontally
import androidx.compose.material3.LocalContentColor
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.ui.graphics.Color
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ChevronLeft
import androidx.compose.material.icons.filled.ChevronRight
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.Card
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.ShiftNight
import com.eventmanager.app.data.utils.orionMandateChoiceApplies
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import com.eventmanager.app.ui.components.admin.AdminAddButton
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminPageTitle
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.GlassCard
import com.eventmanager.app.ui.components.admin.MainSwitch
import com.eventmanager.app.ui.components.admin.PillPicker
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminBottomPadding
import com.eventmanager.app.ui.components.admin.adminEntrance
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.components.admin.fadeThrough
import com.eventmanager.app.ui.components.admin.rememberAdminEntrance
import com.eventmanager.app.ui.components.admin.rowHighlight
import com.eventmanager.app.ui.components.admin.slideThrough
import com.eventmanager.app.ui.components.admin.swipeToPage
import com.eventmanager.app.ui.utils.rankStringResource
import com.eventmanager.app.ui.components.OrionMandateToggleRow
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.YearMonth
import java.time.format.TextStyle
import java.util.Locale

internal enum class ShiftsView { Nights, All, Volunteers }

/** What the shifts screens can do with the data. */
internal class ShiftsActions(
    val add: (Job) -> Unit,
    val addMany: (List<Job>, (Result<Int>) -> Unit) -> Unit,
    val update: (Job) -> Unit,
    val delete: (Job) -> Unit,
    /** Opens the full add-shift dialog, with a date or a volunteer already chosen. */
    val openAddDialog: (LocalDate?, Volunteer?) -> Unit,
)

internal enum class VolunteerSort { LastShift, Name, Count }

/** Order of the shifts of one day: by type (the default), by venue or by volunteer name. */
internal enum class NightSort { Type, Venue, Name }

internal fun nightOrder(data: ShiftsData, sort: NightSort): Comparator<Job> {
    val name: (Job) -> String = { data.volunteerName(it).lowercase() }
    // Shifts for every venue come after those of one venue.
    val venue: (Job) -> String = { if (it.venueName == "BOTH") "\uFFFF" else it.venueName.trim().lowercase() }
    return when (sort) {
        NightSort.Type -> compareBy<Job>({ it.jobTypeName }, name)
        NightSort.Venue -> compareBy<Job>(venue, { it.jobTypeName }, name)
        NightSort.Name -> compareBy<Job>(name, { it.jobTypeName })
    }
}

@Composable
internal fun nightSortLabel(sort: NightSort): String = when (sort) {
    NightSort.Type -> stringResource(Res.string.shifts_col_type)
    NightSort.Venue -> stringResource(Res.string.shifts_col_venue)
    NightSort.Name -> stringResource(Res.string.shifts_sort_name)
}

/** "Trier par": how the shifts of one day are ordered. */
@Composable
internal fun NightSortPicker(sort: NightSort, onSort: (NightSort) -> Unit, modifier: Modifier = Modifier) {
    PillPicker(
        label = stringResource(Res.string.shifts_sort_label),
        value = nightSortLabel(sort),
        options = NightSort.entries,
        optionLabel = { nightSortLabel(it) },
        onPick = onSort,
        modifier = modifier,
        prefix = stringResource(Res.string.shifts_sort_label),
    )
}

/** Builds a new shift for one volunteer, as the add-shift dialog would. */
internal fun newShift(
    volunteer: Volunteer,
    config: JobTypeConfig,
    profited: Boolean,
    date: Long,
    venueName: String,
    data: ShiftsData,
    /** The admin's answer to "outside the Orion mandate?"; null when not asked, as in the add dialog. */
    outsideMandate: Boolean? = null,
): Job {
    val showsTime = config.requiresShiftTime && config.novaJobType == NovaJobType.DEFAULT_SHIFT
    val mandate = orionMandateChoiceApplies(volunteer.id, config, date, data.jobs, data.configs, data.offsetHours)
    return Job(
        volunteerId = volunteer.id,
        jobType = JobType.OTHER,
        jobTypeName = config.name,
        venueName = venueName,
        date = date,
        shiftTime = if (showsTime && !profited) ShiftTime.AFTER_MIDNIGHT else ShiftTime.BEFORE_MIDNIGHT,
        outsideOrionMandate = outsideMandate.takeIf { mandate },
    )
}

internal fun JobTypeConfig.showsProfit(): Boolean = requiresShiftTime && novaJobType == NovaJobType.DEFAULT_SHIFT

@Composable
internal fun ShiftsWideLayout(
    data: ShiftsData,
    actions: ShiftsActions,
    maxWidth: Dp,
    initialView: ShiftsView = ShiftsView.Nights,
    initialJobId: Long? = null,
) {
    var view by rememberSaveable { mutableStateOf(initialView) }
    var pickedDay by remember { mutableStateOf<LocalDate?>(null) }
    var pickedVolunteer by remember { mutableStateOf<String?>(null) }
    var selectedJobId by remember { mutableStateOf(initialJobId) }
    var checked by remember { mutableStateOf(setOf<Long>()) }
    var typeFilter by remember { mutableStateOf<String?>(null) }
    var venueFilter by rememberSaveable { mutableStateOf<String?>(null) }
    var nightSort by rememberSaveable { mutableStateOf(NightSort.Type) }
    var query by remember { mutableStateOf("") }
    var pendingDelete by remember { mutableStateOf<List<Job>?>(null) }
    var bulkType by remember { mutableStateOf(false) }
    var bulkMove by remember { mutableStateOf(false) }

    val day = pickedDay ?: data.nights.firstOrNull()?.day ?: data.today
    val night = data.nightsByDay[day]
    val volunteerId = pickedVolunteer?.takeIf { it in data.volunteersById }
        ?: data.jobs.maxByOrNull { it.date }?.volunteerId
        ?: data.volunteers.firstOrNull()?.id
    val volunteer = volunteerId?.let { data.volunteersById[it] }

    LaunchedEffect(view, day, volunteerId) {
        checked = emptySet()
        typeFilter = null
        query = ""
    }

    val baseRows: List<Job> = when (view) {
        ShiftsView.Nights -> night?.jobs.orEmpty().sortedWith(nightOrder(data, nightSort))
        ShiftsView.All -> data.jobs.sortedByDescending { it.date }
        ShiftsView.Volunteers -> volunteerId?.let { data.jobsOf(it) }.orEmpty().sortedByDescending { it.date }
    }
    val rows = baseRows.filter { job ->
        (typeFilter == null || job.jobTypeName == typeFilter) &&
            (venueFilter == null || job.venueName == venueFilter || job.venueName == "BOTH") &&
            matchesQuery(job, query, data)
    }
    val selectedJob = data.jobs.firstOrNull { it.id == selectedJobId }
    val checkedJobs = rows.filter { it.id in checked }
    val panelInline = maxWidth >= 1100.dp

    val motion = adminMotionOn()
    val scheme = MaterialTheme.colorScheme
    CompositionLocalProvider(LocalContentColor provides scheme.onSurface) {
    Column(
        Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 18.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        PageTopBar(
            view = view,
            onView = { view = it; selectedJobId = null },
            onAdd = {
                when (view) {
                    ShiftsView.Nights -> actions.openAddDialog(day, null)
                    ShiftsView.Volunteers -> actions.openAddDialog(null, volunteer)
                    ShiftsView.All -> actions.openAddDialog(null, null)
                }
            },
        )
        Row(Modifier.fillMaxSize(), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            AnimatedContent(
                targetState = view,
                transitionSpec = { fadeThrough(motion) },
                contentAlignment = Alignment.TopStart,
                label = "shiftsSidebar",
            ) { shown ->
                when (shown) {
                    ShiftsView.Nights -> GlassCard(Modifier.fillMaxHeight()) {
                        NightsSidebar(data, day, onPick = { pickedDay = it; selectedJobId = null })
                    }
                    ShiftsView.Volunteers -> GlassCard(Modifier.fillMaxHeight()) {
                        VolunteersSidebar(data, volunteerId, onPick = { pickedVolunteer = it; selectedJobId = null })
                    }
                    ShiftsView.All -> Box(Modifier.width(0.dp))
                }
            }

            GlassCard(Modifier.weight(1f).fillMaxHeight()) {
                Column(
                    Modifier.fillMaxSize().padding(horizontal = 24.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(16.dp),
                ) {
                    AnimatedContent(
                        targetState = Triple(view, day, volunteerId),
                        transitionSpec = { fadeThrough(motion) },
                        contentAlignment = Alignment.TopStart,
                        label = "shiftsHeader",
                    ) { (shownView, shownDay, shownVolunteerId) ->
                        when (shownView) {
                            ShiftsView.Nights -> NightHeader(data, shownDay, data.nightsByDay[shownDay])
                            ShiftsView.All -> AllHeader(data)
                            ShiftsView.Volunteers -> shownVolunteerId?.let { data.volunteersById[it] }?.let { VolunteerHeader(data, it) }
                        }
                    }
                    FilterRow(
                        data, baseRows, typeFilter, onType = { typeFilter = it },
                        venueFilter = venueFilter, onVenue = { venueFilter = it },
                        sort = nightSort.takeIf { view == ShiftsView.Nights }, onSort = { nightSort = it },
                        query = query, onQuery = { query = it },
                    )
                    AnimatedVisibility(visible = checkedJobs.isNotEmpty(), enter = barEnter(motion), exit = barExit(motion)) {
                        BulkBar(
                            count = checkedJobs.size,
                            onChangeType = { bulkType = true },
                            onProfit = { profited ->
                                checkedJobs.filter { data.profitRelevant(it) }.forEach { actions.update(it.withProfit(profited)) }
                            },
                            onMove = { bulkMove = true },
                            onDelete = { pendingDelete = checkedJobs },
                            onClear = { checked = emptySet() },
                        )
                    }
                    ShiftTable(
                        view = view,
                        rows = rows,
                        data = data,
                        checked = checked,
                        selectedId = selectedJobId,
                        onCheck = { id, on -> checked = if (on) checked + id else checked - id },
                        onCheckAll = { on -> checked = if (on) rows.map { it.id }.toSet() else emptySet() },
                        onSelect = { selectedJobId = if (selectedJobId == it.id) null else it.id },
                        entranceKey = listOf(view, day, volunteerId, typeFilter, venueFilter),
                        bottomRoom = view == ShiftsView.All,
                        footer = {
                            when (view) {
                                ShiftsView.Nights -> NightQuickAdd(data, day, night, actions)
                                ShiftsView.Volunteers -> if (volunteer != null) VolunteerQuickAdd(data, volunteer, actions)
                                ShiftsView.All -> Unit
                            }
                        },
                        modifier = Modifier.weight(1f),
                    )
                }
            }

            AnimatedVisibility(
                visible = selectedJob != null && panelInline,
                enter = panelEnter(motion),
                exit = panelExit(motion),
            ) {
                // Keeps the last shift on screen while the panel slides away.
                var lastJob by remember { mutableStateOf(selectedJob) }
                if (selectedJob != null) lastJob = selectedJob
                val job = lastJob ?: return@AnimatedVisibility
                GlassCard(Modifier.width(340.dp).fillMaxHeight()) {
                    AnimatedContent(targetState = job.id, transitionSpec = { fadeThrough(motion) }, label = "shiftDetail") { id ->
                        val shown = data.jobs.firstOrNull { it.id == id } ?: return@AnimatedContent
                        ShiftDetailPanel(
                            job = shown,
                            data = data,
                            view = view,
                            onUpdate = actions.update,
                            onClose = { selectedJobId = null },
                            onOpenVolunteer = { pickedVolunteer = shown.volunteerId; view = ShiftsView.Volunteers },
                            onOpenNight = { pickedDay = data.nightOf(shown); view = ShiftsView.Nights },
                            onDelete = { pendingDelete = listOf(shown) },
                        )
                    }
                }
            }
        }
    }
    }

    if (selectedJob != null && !panelInline) {
        Dialog(onDismissRequest = { selectedJobId = null }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
            AdminDialogMotion(onDismissed = { selectedJobId = null }) { close ->
            com.eventmanager.app.ui.components.admin.OpaquePopupSurfaces {
            Card(Modifier.width(420.dp).heightIn(max = 760.dp), shape = RoundedCornerShape(16.dp)) {
                ShiftDetailPanel(
                    job = selectedJob,
                    data = data,
                    view = view,
                    onUpdate = actions.update,
                    onClose = close,
                    onOpenVolunteer = { pickedVolunteer = selectedJob.volunteerId; view = ShiftsView.Volunteers; selectedJobId = null },
                    onOpenNight = { pickedDay = data.nightOf(selectedJob); view = ShiftsView.Nights; selectedJobId = null },
                    onDelete = { pendingDelete = listOf(selectedJob) },
                )
            }
            }
            }
        }
    }

    pendingDelete?.let { list ->
        DeleteShiftsDialog(
            count = list.size,
            onConfirm = {
                list.forEach(actions.delete)
                if (list.any { it.id == selectedJobId }) selectedJobId = null
                checked = checked - list.map { it.id }.toSet()
                pendingDelete = null
            },
            onDismiss = { pendingDelete = null },
        )
    }
    if (bulkType) {
        ChangeTypeDialog(
            data,
            onApply = { config ->
                checkedJobs.forEach { actions.update(it.withType(config, data)) }
                bulkType = false
            },
            onDismiss = { bulkType = false },
        )
    }
    if (bulkMove) {
        MoveShiftsDialog(
            data,
            onApply = { target ->
                checkedJobs.forEach { actions.update(it.copy(date = data.moveTo(it, target), lastModified = System.currentTimeMillis())) }
                checked = emptySet()
                bulkMove = false
            },
            onDismiss = { bulkMove = false },
        )
    }
}

internal fun matchesQuery(job: Job, query: String, data: ShiftsData): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    val volunteer = data.volunteersById[job.volunteerId]
    return volunteer?.matchesSearch(q) == true ||
        job.jobTypeName.lowercase().contains(q) ||
        job.notes.lowercase().contains(q) ||
        job.venueName.lowercase().contains(q)
}

@Composable
private fun PaneDivider() {
    Box(Modifier.fillMaxHeight().width(1.dp).background(MaterialTheme.colorScheme.outlineVariant.copy(alpha = 0.45f)))
}

@Composable
internal fun ViewTabs(view: ShiftsView, onChange: (ShiftsView) -> Unit) {
    MainSwitch(
        options = listOf(
            ShiftsView.Nights to stringResource(Res.string.shifts_view_nights),
            ShiftsView.All to stringResource(Res.string.shifts_view_all),
            ShiftsView.Volunteers to stringResource(Res.string.shifts_view_volunteers),
        ),
        selected = view,
        onSelect = onChange,
    )
}

/** Page title, the main switch between the three ways to look at shifts, and the add button. */
@Composable
private fun PageTopBar(view: ShiftsView, onView: (ShiftsView) -> Unit, onAdd: () -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(20.dp)) {
        AdminPageTitle(stringResource(Res.string.shifts_title))
        ViewTabs(view, onView)
        Spacer(Modifier.weight(1f))
        AdminAddButton(stringResource(Res.string.shifts_add_shifts), onAdd)
    }
}

// ---------- Headers ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NightHeader(data: ShiftsData, day: LocalDate, night: ShiftNight?) {
    Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        Text(nightTitle(day, data.today), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        if (night != null) {
            Text(nightVenues(night), style = MaterialTheme.typography.bodyLarge, color = MaterialTheme.colorScheme.onSurfaceVariant)
            NightStats(data, night)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun NightStats(data: ShiftsData, night: ShiftNight) {
    val people = night.jobs.map { it.volunteerId }.distinct().size
    val relevant = night.jobs.filter { data.profitRelevant(it) }
    val profited = relevant.count { data.isProfited(it) }
    FlowRow(horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        StatChip(countText(people, Res.string.shifts_count_volunteers_one, Res.string.shifts_count_volunteers_other))
        if (relevant.isNotEmpty()) {
            StatChip(stringResource(Res.string.shifts_count_profited, profited))
            StatChip(stringResource(Res.string.shifts_count_not_profited, relevant.size - profited))
        }
    }
}

@Composable
private fun AllHeader(data: ShiftsData) {
    Text(
        countText(data.jobs.size, Res.string.shifts_count_shifts_one, Res.string.shifts_count_shifts_other),
        style = MaterialTheme.typography.headlineSmall,
        fontWeight = FontWeight.Bold,
    )
}

@Composable
private fun VolunteerHeader(data: ShiftsData, volunteer: Volunteer) {
    val jobs = data.jobsOf(volunteer.id)
    val rank = data.rankOf(volunteer.id)
    val standing = data.standingOf(volunteer.id)
    Column(verticalArrangement = Arrangement.spacedBy(14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            ProfilePhotoAvatar(name = volunteer.name, photoUrl = volunteer.profilePhotoUrl, photoPath = volunteer.profilePhotoPath, size = 56.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(volunteer.fullName, style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
                RankChip(rank)
            }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(10.dp)) {
                Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    val relevant = jobs.filter { data.profitRelevant(it) }
                    val profited = relevant.count { data.isProfited(it) }
                    StatTile(stringResource(Res.string.shifts_stat_total), jobs.size.toString(), Modifier.weight(1f))
                    StatTile(stringResource(Res.string.shifts_stat_profit), "$profited / ${relevant.size - profited}", Modifier.weight(1f))
                    StatTile(
                        stringResource(Res.string.shifts_stat_last),
                        jobs.maxByOrNull { it.date }?.let { nightShort(data.nightOf(it), data.today) } ?: stringResource(Res.string.shifts_no_shift),
                        Modifier.weight(1.2f),
                    )
                }
                GalaxieCard(standing, rank, data)
            }
            Surface(Modifier.weight(1f), shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
                Column(Modifier.fillMaxWidth().padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Text(stringResource(Res.string.shifts_months_chart), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                    MonthBars(data.monthlyCounts(volunteer.id), barHeight = 56)
                }
            }
        }
    }
}

@Composable
private fun StatTile(label: String, value: String, modifier: Modifier = Modifier) {
    Surface(modifier = modifier, shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.surfaceContainerLow) {
        Column(Modifier.padding(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            Text(label, style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 2, overflow = TextOverflow.Ellipsis)
            Text(value, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold, maxLines = 1, overflow = TextOverflow.Ellipsis)
        }
    }
}

// ---------- Filters and bulk actions ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun FilterRow(
    data: ShiftsData,
    allRows: List<Job>,
    typeFilter: String?,
    onType: (String?) -> Unit,
    venueFilter: String?,
    onVenue: (String?) -> Unit,
    /** Only for the shifts of one day; null hides the picker. */
    sort: NightSort?,
    onSort: (NightSort) -> Unit,
    query: String,
    onQuery: (String) -> Unit,
) {
    val rows = allRows.filter { venueFilter == null || it.venueName == venueFilter || it.venueName == "BOTH" }
    val counts = rows.groupingBy { it.jobTypeName }.eachCount().toList().sortedByDescending { it.second }
    val venues = venueChoices(data)
    val chips: @Composable (Modifier) -> Unit = { modifier ->
        FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(8.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            AdminFilterPill(stringResource(Res.string.shifts_filter_all), selected = typeFilter == null, onClick = { onType(null) }, count = rows.size)
            counts.forEach { (name, count) ->
                AdminFilterPill(
                    name,
                    selected = typeFilter == name,
                    onClick = { onType(if (typeFilter == name) null else name) },
                    count = count,
                )
            }
        }
    }
    val venuePicker: @Composable () -> Unit = {
        if (venues.size > 1) {
            val allVenues = stringResource(Res.string.shifts_all_venues)
            PillPicker(
                label = stringResource(Res.string.shifts_col_venue),
                value = venueFilter ?: allVenues,
                options = listOf<String?>(null) + venues,
                optionLabel = { it ?: allVenues },
                onPick = onVenue,
                modifier = Modifier.width(170.dp),
            )
        }
    }
    val search: @Composable (Modifier) -> Unit = { modifier ->
        PillSearchField(
            value = query,
            onValueChange = onQuery,
            placeholder = stringResource(Res.string.shifts_filter_placeholder),
            modifier = modifier,
        )
    }
    if (sort == null) {
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.Top, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            chips(Modifier.weight(1f))
            venuePicker()
            search(Modifier.width(220.dp))
        }
    } else {
        // The shifts of one day sit in a narrower column: the type chips keep the whole width and
        // the pickers go on a line of their own, so nothing gets squeezed into a single column.
        Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            chips(Modifier.fillMaxWidth())
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                venuePicker()
                NightSortPicker(sort, onSort, Modifier.width(190.dp))
                search(Modifier.weight(1f))
            }
        }
    }
}

/** Venues worth filtering on: the active ones, plus any still found on a shift. */
internal fun venueChoices(data: ShiftsData): List<String> =
    (data.venues.filter { it.isActive }.map { it.name } + data.jobs.map { it.venueName })
        .filter { it.isNotBlank() && it != "BOTH" }
        .distinct()

@Composable
internal fun BulkBar(
    count: Int,
    onChangeType: () -> Unit,
    onProfit: (Boolean) -> Unit,
    onMove: () -> Unit,
    onDelete: () -> Unit,
    onClear: () -> Unit,
) {
    Surface(shape = RoundedCornerShape(12.dp), color = MaterialTheme.colorScheme.inverseSurface, contentColor = MaterialTheme.colorScheme.inverseOnSurface) {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 6.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Text(
                countText(count, Res.string.shifts_selected_one, Res.string.shifts_selected_other),
                fontWeight = FontWeight.SemiBold,
                maxLines = 1,
                softWrap = false,
                modifier = Modifier.popOn(count),
            )
            Spacer(Modifier.width(12.dp))
            Row(
                Modifier.weight(1f).horizontalScroll(rememberScrollState()),
                horizontalArrangement = Arrangement.End,
            ) {
                val onBar = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inverseOnSurface)
                TextButton(onClick = onChangeType, colors = onBar) { Text(stringResource(Res.string.shifts_bulk_change_type), maxLines = 1, softWrap = false) }
                TextButton(onClick = { onProfit(true) }, colors = onBar) { Text(stringResource(Res.string.shifts_bulk_profited), maxLines = 1, softWrap = false) }
                TextButton(onClick = { onProfit(false) }, colors = onBar) { Text(stringResource(Res.string.shifts_bulk_not_profited), maxLines = 1, softWrap = false) }
                TextButton(onClick = onMove, colors = onBar) { Text(stringResource(Res.string.shifts_bulk_move), maxLines = 1, softWrap = false) }
                TextButton(onClick = onDelete, colors = ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.inversePrimary)) {
                    Text(stringResource(Res.string.shifts_delete_confirm), maxLines = 1, softWrap = false)
                }
            }
            IconButton(onClick = onClear) {
                Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.shifts_bulk_clear))
            }
        }
    }
}

// ---------- Table ----------

private class Col(val weight: Float)

@Composable
private fun ShiftTable(
    view: ShiftsView,
    rows: List<Job>,
    data: ShiftsData,
    checked: Set<Long>,
    selectedId: Long?,
    onCheck: (Long, Boolean) -> Unit,
    onCheckAll: (Boolean) -> Unit,
    onSelect: (Job) -> Unit,
    entranceKey: Any?,
    /** True when nothing sits below the table: its last rows must scroll above the shell's QR button. */
    bottomRoom: Boolean,
    footer: @Composable () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val showDate = view != ShiftsView.Nights
    val showVolunteer = view != ShiftsView.Volunteers
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = RoundedCornerShape(16.dp),
        color = Color.Transparent,
        border = BorderStroke(1.dp, adminBorderColor()),
    ) {
        Column {
            Row(
                Modifier.fillMaxWidth().background(scheme.surfaceContainerLow.copy(alpha = 0.7f)).padding(horizontal = 12.dp, vertical = 2.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Box(Modifier.width(48.dp)) {
                    SelectBox(
                        checked = rows.isNotEmpty() && rows.all { it.id in checked },
                        onChange = onCheckAll,
                        description = stringResource(Res.string.shifts_select_all),
                    )
                }
                if (showDate) HeaderCell(stringResource(Res.string.shifts_col_date), 1.3f)
                if (showVolunteer) HeaderCell(stringResource(Res.string.shifts_col_volunteer), 2.2f)
                HeaderCell(stringResource(Res.string.shifts_col_type), 1.4f)
                HeaderCell(stringResource(Res.string.shifts_col_venue), 1.4f)
                HeaderCell(stringResource(Res.string.shifts_col_evening), 1.4f)
                HeaderCell(stringResource(Res.string.shifts_col_notes), 2.0f)
            }
            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
            val motion = adminMotionOn()
            if (rows.isEmpty()) {
                Box(Modifier.weight(1f).fillMaxWidth().padding(32.dp), contentAlignment = Alignment.Center) {
                    Text(
                        stringResource(Res.string.shifts_empty_list),
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.adminEntrance(0, entranceKey),
                    )
                }
            } else {
                val entrance = rememberAdminEntrance(entranceKey)
                LazyColumn(
                    Modifier.weight(1f),
                    contentPadding = androidx.compose.foundation.layout.PaddingValues(bottom = if (bottomRoom) adminBottomPadding(0.dp) else 0.dp),
                ) {
                    itemsIndexed(rows, key = { _, job -> job.id }) { index, job ->
                        Column((if (motion) Modifier.animateItem() else Modifier).adminEntrance(index, entranceKey, entrance)) {
                        ShiftRow(
                            job = job,
                            data = data,
                            showDate = showDate,
                            showVolunteer = showVolunteer,
                            checked = job.id in checked,
                            selected = job.id == selectedId,
                            onCheck = { onCheck(job.id, it) },
                            onSelect = { onSelect(job) },
                        )
                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.35f))
                        }
                    }
                }
            }
            footer()
        }
    }
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.HeaderCell(text: String, weight: Float) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.weight(weight).padding(end = 8.dp),
        maxLines = 1,
    )
}

@Composable
private fun ShiftRow(
    job: Job,
    data: ShiftsData,
    showDate: Boolean,
    showVolunteer: Boolean,
    checked: Boolean,
    selected: Boolean,
    onCheck: (Boolean) -> Unit,
    onSelect: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val volunteer = data.volunteersById[job.volunteerId]
    val name = volunteer?.fullName ?: stringResource(Res.string.unknown_volunteer)
    Row(
        Modifier
            .fillMaxWidth()
            .rowHighlight(selected, onClick = onSelect)
            .heightIn(min = 56.dp)
            .padding(horizontal = 12.dp, vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(48.dp)) {
            SelectBox(checked, onCheck, stringResource(Res.string.shifts_select_one, name))
        }
        if (showDate) {
            Text(
                nightShort(data.nightOf(job), data.today),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                modifier = Modifier.weight(1.3f).padding(end = 8.dp),
                maxLines = 1,
            )
        }
        if (showVolunteer) {
            Row(Modifier.weight(2.2f).padding(end = 8.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ProfilePhotoAvatar(name = name, photoUrl = volunteer?.profilePhotoUrl.orEmpty(), photoPath = volunteer?.profilePhotoPath.orEmpty(), size = 32.dp)
                Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                    Text(name, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    RankChip(data.rankOf(job.volunteerId))
                }
            }
        }
        Text(job.jobTypeName, style = MaterialTheme.typography.bodyMedium, modifier = Modifier.weight(1.4f).padding(end = 8.dp), maxLines = 1, overflow = TextOverflow.Ellipsis)
        Text(
            venueLabel(job.venueName),
            style = MaterialTheme.typography.bodyMedium,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(1.4f).padding(end = 8.dp),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Box(Modifier.weight(1.4f).padding(end = 8.dp)) {
            if (data.profitRelevant(job)) {
                Text(
                    stringResource(if (data.isProfited(job)) Res.string.shift_time_evening_profited else Res.string.shift_time_evening_non_profited),
                    style = MaterialTheme.typography.bodyMedium,
                    maxLines = 1,
                )
            } else {
                NotApplicable()
            }
        }
        Text(
            job.notes,
            style = MaterialTheme.typography.bodySmall,
            color = scheme.onSurfaceVariant,
            modifier = Modifier.weight(2.0f),
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

// ---------- Quick add ----------

@Composable
private fun QuickAddRow(
    below: (@Composable () -> Unit)? = null,
    content: @Composable androidx.compose.foundation.layout.RowScope.() -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
    Column(
        Modifier.fillMaxWidth().background(scheme.surfaceContainerLow.copy(alpha = 0.7f)).padding(horizontal = 12.dp, vertical = 8.dp),
    ) {
        Row(
            Modifier.fillMaxWidth(),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(10.dp),
            content = content,
        )
        AnimatedVisibility(visible = below != null, enter = barEnter(motion), exit = barExit(motion)) {
            Box(Modifier.padding(top = 8.dp, start = 4.dp, end = 4.dp)) { below?.invoke() }
        }
    }
}

/** The Orion mandate question of the add dialog, when it applies to this volunteer, type and date. */
@Composable
internal fun mandateQuestion(
    data: ShiftsData,
    volunteer: Volunteer?,
    config: JobTypeConfig?,
    date: Long?,
    outside: Boolean?,
    onOutside: (Boolean) -> Unit,
): (@Composable () -> Unit)? {
    val applies = volunteer != null && date != null &&
        orionMandateChoiceApplies(volunteer.id, config, date, data.jobs, data.configs, data.offsetHours)
    if (!applies) return null
    return { OrionMandateToggleRow(outsideMandate = outside == true, onOutsideMandateChange = onOutside) }
}

@Composable
internal fun NightQuickAdd(data: ShiftsData, day: LocalDate, night: ShiftNight?, actions: ShiftsActions) {
    var config by remember(day) { mutableStateOf(data.mainType(night?.jobs.orEmpty())) }
    var profited by remember(day) { mutableStateOf(true) }
    var picked by remember(day) { mutableStateOf<Volunteer?>(null) }
    var venue by remember(day) { mutableStateOf(data.mainVenue(night)) }
    var outside by remember(day, picked) { mutableStateOf<Boolean?>(null) }
    QuickAddRow(below = mandateQuestion(data, picked, config, data.dateForNight(day), outside) { outside = it }) {
        VolunteerSearchField(
            volunteers = data.volunteers,
            exclude = emptySet(),
            placeholder = stringResource(Res.string.shifts_quick_add_placeholder),
            onPick = { picked = it },
            selected = picked,
            onClear = { picked = null },
            modifier = Modifier.weight(1.3f),
        )
        VenuePicker(data, venue, { venue = it }, Modifier.weight(1f))
        TypeAndProfitPickers(data, config, { config = it }, profited, { profited = it })
        Button(
            onClick = {
                val volunteer = picked ?: return@Button
                val type = config ?: return@Button
                actions.add(newShift(volunteer, type, profited, data.dateForNight(day), venue, data, outside))
                picked = null
            },
            enabled = picked != null && config != null,
        ) { Text(stringResource(Res.string.shifts_add)) }
    }
}

@Composable
private fun VolunteerQuickAdd(data: ShiftsData, volunteer: Volunteer, actions: ShiftsActions) {
    val jobs = data.jobsOf(volunteer.id)
    val mine = jobs.map { data.nightOf(it) }.toSet()
    val choices = remember(data, volunteer.id) {
        (listOf(data.today) + data.nights.map { it.day }).distinct().filter { it !in mine }.take(12)
    }
    var day by remember(volunteer.id) { mutableStateOf(choices.firstOrNull()) }
    var config by remember(volunteer.id) { mutableStateOf(data.mainType(jobs)) }
    var profited by remember(volunteer.id) { mutableStateOf(true) }
    var outside by remember(volunteer.id, day) { mutableStateOf<Boolean?>(null) }
    var venue by remember(volunteer.id, day) { mutableStateOf(data.mainVenue(day?.let { data.nightsByDay[it] })) }
    val otherDate = stringResource(Res.string.shifts_other_date)
    QuickAddRow(below = mandateQuestion(data, volunteer, config, day?.let { data.dateForNight(it) }, outside) { outside = it }) {
        PickerField(
            label = stringResource(Res.string.shifts_col_date),
            value = day?.let { nightShort(it, data.today) } ?: otherDate,
            options = choices.map<LocalDate, LocalDate?> { it } + listOf(null),
            optionLabel = { it?.let { d -> nightShort(d, data.today) } ?: otherDate },
            onPick = { picked -> if (picked == null) actions.openAddDialog(null, volunteer) else day = picked },
            modifier = Modifier.weight(1.3f),
            dense = true,
        )
        VenuePicker(data, venue, { venue = it }, Modifier.weight(1f))
        TypeAndProfitPickers(data, config, { config = it }, profited, { profited = it })
        Button(
            onClick = {
                val d = day ?: return@Button
                val type = config ?: return@Button
                actions.add(newShift(volunteer, type, profited, data.dateForNight(d), venue, data, outside))
            },
            enabled = day != null && config != null,
        ) { Text(stringResource(Res.string.shifts_add_one_shift)) }
    }
}

@Composable
internal fun VenuePicker(data: ShiftsData, venue: String, onVenue: (String) -> Unit, modifier: Modifier = Modifier.width(170.dp)) {
    val options = venueOptions(data, venue)
    PickerField(
        label = stringResource(Res.string.shifts_col_venue),
        value = venueLabel(venue),
        options = options,
        optionLabel = { venueLabel(it) },
        onPick = onVenue,
        modifier = modifier,
        dense = true,
    )
}

@Composable
private fun androidx.compose.foundation.layout.RowScope.TypeAndProfitPickers(
    data: ShiftsData,
    config: JobTypeConfig?,
    onConfig: (JobTypeConfig) -> Unit,
    profited: Boolean,
    onProfited: (Boolean) -> Unit,
) {
    PickerField(
        label = stringResource(Res.string.shifts_col_type),
        value = config?.name.orEmpty(),
        options = data.activeConfigs,
        optionLabel = { it.name },
        onPick = onConfig,
        modifier = Modifier.weight(1f),
        dense = true,
    )
    if (config?.showsProfit() == true) {
        val yes = stringResource(Res.string.shift_time_evening_profited)
        val no = stringResource(Res.string.shift_time_evening_non_profited)
        PickerField(
            label = stringResource(Res.string.shifts_col_evening),
            value = if (profited) yes else no,
            options = listOf(true, false),
            optionLabel = { if (it) yes else no },
            onPick = onProfited,
            modifier = Modifier.weight(1f),
            dense = true,
        )
    }
}

// ---------- Sidebars ----------

@Composable
private fun SidebarColumn(width: Dp, content: @Composable androidx.compose.foundation.layout.ColumnScope.() -> Unit) {
    Column(
        Modifier.width(width).fillMaxHeight().padding(top = 16.dp, start = 12.dp, end = 12.dp),
        verticalArrangement = Arrangement.spacedBy(12.dp),
        content = content,
    )
}

@Composable
private fun SidebarSearch(value: String, onChange: (String) -> Unit, placeholder: String) {
    PillSearchField(value = value, onValueChange = onChange, placeholder = placeholder, modifier = Modifier.fillMaxWidth())
}

@Composable
private fun NightsSidebar(data: ShiftsData, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    var query by remember { mutableStateOf("") }
    val nights = remember(data, query) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) data.nights
        else data.nights.filter { night ->
            nightShort(night.day, data.today).lowercase().contains(q) ||
                nightTitle(night.day, data.today).lowercase().contains(q) ||
                night.venueNames.any { it.lowercase().contains(q) } ||
                night.jobs.any { data.volunteerName(it).lowercase().contains(q) }
        }
    }
    SidebarColumn(272.dp) {
        SidebarSearch(query, { query = it }, stringResource(Res.string.shifts_search_nights))
        MiniCalendar(data, selected, onPick)
        if (nights.isEmpty()) {
            Text(
                stringResource(if (data.nights.isEmpty()) Res.string.shifts_no_nights else Res.string.shifts_empty_list),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(8.dp),
            )
        }
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = adminListPadding(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            var lastMonth: YearMonth? = null
            nights.forEach { night ->
                val month = YearMonth.from(night.day)
                if (month != lastMonth) {
                    lastMonth = month
                    item(key = "m$month") {
                        SectionLabel(
                            monthTitle(night.day),
                            modifier = Modifier.padding(start = 12.dp, top = 12.dp, bottom = 4.dp),
                        )
                    }
                }
                item(key = night.day.toEpochDay()) {
                    SidebarItem(
                        selected = night.day == selected,
                        onClick = { onPick(night.day) },
                        title = nightShort(night.day, data.today),
                        subtitle = nightVenues(night),
                        badge = night.jobs.size.toString(),
                    )
                }
            }
        }
    }
}

@Composable
private fun SidebarItem(
    selected: Boolean,
    onClick: () -> Unit,
    title: String,
    subtitle: String,
    badge: String,
    leading: (@Composable () -> Unit)? = null,
    trailingChip: (@Composable () -> Unit)? = null,
) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .rowHighlight(selected, RoundedCornerShape(12.dp), onClick)
            .heightIn(min = 52.dp)
            .padding(horizontal = 12.dp, vertical = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(10.dp),
    ) {
        leading?.invoke()
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Text(title, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f, fill = false))
                trailingChip?.invoke()
            }
            Text(
                subtitle,
                style = MaterialTheme.typography.bodySmall,
                color = scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
        Text(
            badge,
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.SemiBold,
            color = scheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun MiniCalendar(data: ShiftsData, selected: LocalDate, onPick: (LocalDate) -> Unit) {
    var month by remember(selected) { mutableStateOf(YearMonth.from(selected)) }
    var forward by remember { mutableStateOf(true) }
    fun move(months: Long) {
        forward = months > 0
        month = month.plusMonths(months)
    }
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()
    Surface(
        shape = AdminShapes.row,
        border = BorderStroke(1.dp, adminBorderColor()),
        color = androidx.compose.ui.graphics.Color.Transparent,
        modifier = Modifier.swipeToPage(onPrevious = { move(-1) }, onNext = { move(1) }),
    ) {
        Column(Modifier.padding(8.dp)) {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                IconButton(onClick = { move(-1) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronLeft, contentDescription = stringResource(Res.string.shifts_previous_month))
                }
                AnimatedContent(
                    targetState = month,
                    transitionSpec = { slideThrough(motion, forward) },
                    modifier = Modifier.weight(1f).clipToBounds(),
                    label = "calendarTitle",
                ) { shown ->
                    Text(
                        monthTitle(shown.atDay(1)),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.fillMaxWidth(),
                    )
                }
                IconButton(onClick = { move(1) }, modifier = Modifier.size(32.dp)) {
                    Icon(Icons.Default.ChevronRight, contentDescription = stringResource(Res.string.shifts_next_month))
                }
            }
            Row(Modifier.fillMaxWidth()) {
                DayOfWeek.entries.forEach { dow ->
                    Text(
                        dow.getDisplayName(TextStyle.NARROW, ShiftsLocale.current),
                        style = MaterialTheme.typography.labelMedium,
                        color = scheme.onSurfaceVariant,
                        textAlign = TextAlign.Center,
                        modifier = Modifier.weight(1f),
                    )
                }
            }
            AnimatedContent(
                targetState = month,
                transitionSpec = { slideThrough(motion, forward) },
                modifier = Modifier.clipToBounds(),
                label = "calendarDays",
            ) { shown ->
                Column {
                    val first = shown.atDay(1)
                    val lead = first.dayOfWeek.value - 1
                    val cells = lead + shown.lengthOfMonth()
                    val weeks = (cells + 6) / 7
                    for (w in 0 until weeks) {
                        Row(Modifier.fillMaxWidth()) {
                            for (d in 0 until 7) {
                                val index = w * 7 + d - lead
                                Box(Modifier.weight(1f).height(30.dp), contentAlignment = Alignment.Center) {
                                    if (index in 0 until shown.lengthOfMonth()) {
                                        val date = shown.atDay(index + 1)
                                        CalendarDay(
                                            date = date,
                                            hasShifts = date in data.nightsByDay,
                                            isSelected = date == selected,
                                            isToday = date == data.today,
                                            onClick = { onPick(date) },
                                        )
                                    }
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun CalendarDay(date: LocalDate, hasShifts: Boolean, isSelected: Boolean, isToday: Boolean, onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Box(
        Modifier
            .size(28.dp)
            .clip(CircleShape)
            .background(if (isSelected) scheme.primary else androidx.compose.ui.graphics.Color.Transparent)
            .then(if (isToday && !isSelected) Modifier.border(1.dp, scheme.primary, CircleShape) else Modifier)
            .clickable(onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(
            date.dayOfMonth.toString(),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = if (hasShifts) FontWeight.Bold else FontWeight.Normal,
            color = when {
                isSelected -> scheme.onPrimary
                hasShifts -> scheme.onSurface
                else -> scheme.onSurfaceVariant
            },
        )
        if (hasShifts) {
            Box(
                Modifier.align(Alignment.BottomCenter).padding(bottom = 2.dp).size(4.dp).clip(CircleShape)
                    .background(if (isSelected) scheme.onPrimary else scheme.primary),
            )
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun VolunteersSidebar(data: ShiftsData, selected: String?, onPick: (String) -> Unit) {
    var query by remember { mutableStateOf("") }
    var rankFilter by remember { mutableStateOf<VolunteerRank?>(null) }
    var sort by remember { mutableStateOf(VolunteerSort.LastShift) }
    val list = remember(data, query, rankFilter, sort) {
        val q = query.trim().lowercase()
        val filtered = data.volunteers.filter { v ->
            v.matchesSearch(q) &&
                (rankFilter == null || data.rankOf(v.id) == rankFilter)
        }
        when (sort) {
            VolunteerSort.Name -> volunteersAlphabetical(filtered)
            VolunteerSort.Count -> filtered.sortedByDescending { data.jobsOf(it.id).size }
            VolunteerSort.LastShift -> filtered.sortedByDescending { v -> data.jobsOf(v.id).maxOfOrNull { it.date } ?: Long.MIN_VALUE }
        }
    }
    val sortLabels = mapOf(
        VolunteerSort.LastShift to stringResource(Res.string.shifts_sort_last),
        VolunteerSort.Name to stringResource(Res.string.shifts_sort_name),
        VolunteerSort.Count to stringResource(Res.string.shifts_sort_count),
    )
    SidebarColumn(300.dp) {
        SidebarSearch(query, { query = it }, stringResource(Res.string.shifts_search_volunteers))
        Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
            listOf(VolunteerRank.NOVA, VolunteerRank.GALAXIE, VolunteerRank.ORION).forEach { rank ->
                AdminFilterPill(rankLabel(rank), selected = rankFilter == rank, onClick = { rankFilter = if (rankFilter == rank) null else rank })
            }
        }
        PickerField(
            label = stringResource(Res.string.shifts_sort_label),
            value = sortLabels.getValue(sort),
            options = VolunteerSort.entries,
            optionLabel = { sortLabels.getValue(it) },
            onPick = { sort = it },
            dense = true,
        )
        LazyColumn(
            Modifier.weight(1f),
            contentPadding = adminListPadding(),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            items(list, key = { it.id }) { v ->
                val jobs = data.jobsOf(v.id)
                val last = jobs.maxByOrNull { it.date }
                SidebarItem(
                    selected = v.id == selected,
                    onClick = { onPick(v.id) },
                    title = v.fullName,
                    subtitle = last?.let { stringResource(Res.string.shifts_last_shift, nightShort(data.nightOf(it), data.today)) }
                        ?: stringResource(Res.string.shifts_no_shift),
                    badge = jobs.size.toString(),
                    leading = { ProfilePhotoAvatar(name = v.name, photoUrl = v.profilePhotoUrl, photoPath = v.profilePhotoPath, size = 34.dp) },
                    trailingChip = { RankChip(data.rankOf(v.id)) },
                )
            }
        }
    }
}

// ---------- Detail panel ----------

@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShiftDetailPanel(
    job: Job,
    data: ShiftsData,
    view: ShiftsView,
    onUpdate: (Job) -> Unit,
    onClose: () -> Unit,
    onOpenVolunteer: () -> Unit,
    onOpenNight: () -> Unit,
    onDelete: () -> Unit,
) {
    val volunteer = data.volunteersById[job.volunteerId]
    val name = volunteer?.fullName ?: stringResource(Res.string.unknown_volunteer)
    val rank = data.rankOf(job.volunteerId)
    Column(
        Modifier.fillMaxWidth().verticalScroll(rememberScrollState()).padding(20.dp),
        verticalArrangement = Arrangement.spacedBy(18.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ProfilePhotoAvatar(name = name, photoUrl = volunteer?.profilePhotoUrl.orEmpty(), photoPath = volunteer?.profilePhotoPath.orEmpty(), size = 48.dp)
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(name, style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.Bold)
                RankChip(rank)
            }
            IconButton(onClick = onClose) { Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close)) }
        }
        FlowRow(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
            if (view != ShiftsView.Volunteers) TextButton(onClick = onOpenVolunteer) { Text(stringResource(Res.string.shifts_detail_volunteer_shifts)) }
            if (view != ShiftsView.Nights) TextButton(onClick = onOpenNight) { Text(stringResource(Res.string.shifts_detail_open_night)) }
        }
        GalaxieCard(data.standingOf(job.volunteerId), rank, data)

        Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            SectionLabel(stringResource(Res.string.shifts_detail_this_shift))
            ShiftEditor(job, data, onUpdate)
        }

        if (view == ShiftsView.Volunteers) {
            val mates = data.nightsByDay[data.nightOf(job)]?.jobs.orEmpty()
                .filter { it.volunteerId != job.volunteerId }
                .map { data.volunteerName(it) }
                .filter { it.isNotBlank() }
                .distinct()
            if (mates.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    SectionLabel(stringResource(Res.string.shifts_detail_team))
                    FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                        mates.forEach { StatChip(it) }
                    }
                }
            }
        } else {
            val previous = data.jobsOf(job.volunteerId).filter { it.date < job.date }.sortedByDescending { it.date }.take(4)
            Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                SectionLabel(stringResource(Res.string.shifts_detail_previous))
                if (previous.isEmpty()) {
                    Text(stringResource(Res.string.shifts_detail_none_before), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                previous.forEach { p ->
                    Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), horizontalArrangement = Arrangement.SpaceBetween) {
                        Text(nightShort(data.nightOf(p), data.today), style = MaterialTheme.typography.bodyMedium)
                        Text(p.jobTypeName, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                    }
                }
            }
        }

        OutlinedButton(
            onClick = onDelete,
            modifier = Modifier.fillMaxWidth(),
            colors = ButtonDefaults.outlinedButtonColors(contentColor = MaterialTheme.colorScheme.error),
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.error.copy(alpha = 0.5f)),
        ) {
            Icon(Icons.Default.Delete, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.shifts_delete_one))
        }
    }
}
