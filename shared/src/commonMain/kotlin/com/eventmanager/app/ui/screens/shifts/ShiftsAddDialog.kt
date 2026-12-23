package com.eventmanager.app.ui.screens.shifts

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.PillPicker
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.adminSpring
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.animateContentSize
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.CalendarToday
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.Button
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DatePicker
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberDatePickerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.utils.orionMandateChoiceApplies
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.EventDatePickerDialog
import com.eventmanager.app.ui.components.ProfilePhotoAvatar
import com.eventmanager.app.ui.components.driveimport.DriveShiftImportEntry
import com.eventmanager.app.ui.utils.rankStringResource
import org.jetbrains.compose.resources.stringResource
import java.time.DayOfWeek
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneOffset
import java.time.temporal.TemporalAdjusters

/** One volunteer in the add window. [outsideMandate] stays null until the admin answers. */
private data class AddRow(
    val key: Int,
    val volunteer: Volunteer,
    val config: JobTypeConfig?,
    val profited: Boolean = true,
    val day: LocalDate,
    val notes: String = "",
    val outsideMandate: Boolean? = null,
)

/**
 * The desktop window for adding shifts: shared date and venue on top, one line per volunteer,
 * and a search field at the bottom that adds a line. Each Orion meeting line has its own mandate answer.
 */
@Composable
internal fun ShiftsAddDialog(
    data: ShiftsData,
    initialDay: LocalDate?,
    initialVolunteer: Volunteer?,
    driveImportAvailable: Boolean,
    onAddOne: (Job) -> Unit,
    onAddMany: (List<Job>, (Result<Int>) -> Unit) -> Unit,
    onDismiss: () -> Unit,
) {
    val startDay = initialDay ?: data.today
    var sharedDay by remember { mutableStateOf(startDay) }
    var perRowDate by remember { mutableStateOf(false) }
    var venue by remember { mutableStateOf(data.mainVenue(data.nightsByDay[startDay])) }
    var nextKey by remember { mutableStateOf(1) }
    val firstType = remember { data.mainType(data.nightsByDay[startDay]?.jobs.orEmpty()) }
    var rows by remember {
        mutableStateOf(listOfNotNull(initialVolunteer?.let { AddRow(0, it, firstType, day = startDay) }))
    }
    var saving by remember { mutableStateOf(false) }
    var submitted by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    fun dayOf(row: AddRow) = if (perRowDate) row.day else sharedDay
    fun mandateApplies(row: AddRow) = orionMandateChoiceApplies(
        row.volunteer.id, row.config, data.dateForNight(dayOf(row)), data.jobs, data.configs, data.offsetHours,
    )
    fun update(key: Int, change: (AddRow) -> AddRow) {
        rows = rows.map { if (it.key == key) change(it) else it }
    }
    fun addRow(volunteer: Volunteer) {
        val type = rows.lastOrNull()?.config ?: firstType
        rows = rows + AddRow(nextKey, volunteer, type, day = sharedDay)
        nextKey += 1
    }
    fun toJob(row: AddRow): Job? {
        val config = row.config ?: return null
        val showsProfit = config.showsProfit()
        return Job(
            volunteerId = row.volunteer.id,
            jobType = JobType.OTHER,
            jobTypeName = config.name,
            venueName = venue,
            date = data.dateForNight(dayOf(row)),
            shiftTime = if (showsProfit && !row.profited) ShiftTime.AFTER_MIDNIGHT else ShiftTime.BEFORE_MIDNIGHT,
            outsideOrionMandate = row.outsideMandate.takeIf { mandateApplies(row) },
            notes = row.notes.trim(),
        )
    }

    val missingMandate = rows.any { mandateApplies(it) && it.outsideMandate == null }
    val ready = rows.isNotEmpty() && rows.all { it.config != null } && !missingMandate
    val scheme = MaterialTheme.colorScheme
    val motion = adminMotionOn()

    Dialog(onDismissRequest = { if (!saving) onDismiss() }, properties = DialogProperties(usePlatformDefaultWidth = false)) {
        BoxWithConstraints(Modifier.fillMaxSize().padding(24.dp), contentAlignment = Alignment.Center) {
            Surface(
                shape = RoundedCornerShape(24.dp),
                color = scheme.surface,
                tonalElevation = 2.dp,
                shadowElevation = 12.dp,
                modifier = Modifier.widthIn(max = 1080.dp).fillMaxWidth().heightIn(max = 840.dp).fillMaxHeight(),
            ) {
                Column(Modifier.fillMaxSize()) {
                    // Title
                    Row(
                        Modifier.fillMaxWidth().padding(start = 28.dp, end = 16.dp, top = 18.dp, bottom = 12.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        Text(
                            stringResource(Res.string.shifts_add_shifts),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                            modifier = Modifier.weight(1f),
                        )
                        if (driveImportAvailable) {
                            DriveShiftImportEntry(
                                volunteers = data.volunteers,
                                jobTypeConfigs = data.configs,
                                venues = data.venues,
                                defaultDateTime = data.dateForNight(sharedDay),
                                jobs = data.jobs,
                                onImport = onAddMany,
                                onImported = onDismiss,
                                compact = true,
                            )
                        }
                        IconButton(onClick = onDismiss, enabled = !saving) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                        }
                    }

                    // Date and venue for everyone
                    Row(
                        Modifier
                            .padding(horizontal = 24.dp)
                            .fillMaxWidth()
                            .clip(RoundedCornerShape(16.dp))
                            .background(scheme.surfaceContainerLow)
                            .padding(horizontal = 16.dp, vertical = 12.dp),
                        verticalAlignment = Alignment.Bottom,
                        horizontalArrangement = Arrangement.spacedBy(20.dp),
                    ) {
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FieldLabel(stringResource(Res.string.shifts_col_date))
                            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                if (perRowDate) {
                                    Text(
                                        stringResource(Res.string.shifts_add_dates_per_row),
                                        style = MaterialTheme.typography.bodyMedium,
                                        color = scheme.onSurfaceVariant,
                                        modifier = Modifier.height(40.dp).padding(top = 10.dp),
                                    )
                                } else {
                                    DayButton(sharedDay, data, onPick = { sharedDay = it }, width = null)
                                    DateShortcuts(data.today, sharedDay) { sharedDay = it }
                                }
                            }
                        }
                        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                            FieldLabel(stringResource(Res.string.shifts_col_venue))
                            VenuePicker(data, venue, { venue = it }, Modifier.width(190.dp))
                        }
                        Spacer(Modifier.weight(1f))
                        Row(
                            Modifier
                                .height(40.dp)
                                .clip(RoundedCornerShape(12.dp))
                                .clickable {
                                    if (!perRowDate) rows = rows.map { it.copy(day = sharedDay) }
                                    perRowDate = !perRowDate
                                }
                                .padding(end = 8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Checkbox(checked = perRowDate, onCheckedChange = null, modifier = Modifier.padding(horizontal = 8.dp))
                            Text(stringResource(Res.string.shifts_add_date_per_row), style = MaterialTheme.typography.bodyMedium)
                        }
                    }

                    // Lines
                    BoxWithConstraints(Modifier.weight(1f).fillMaxWidth().padding(horizontal = 24.dp)) {
                        val columns = AddColumns(perRowDate)
                        Column(Modifier.fillMaxSize()) {
                            Spacer(Modifier.height(10.dp))
                            ColumnsRow(columns, Modifier.height(32.dp)) { index ->
                                val label = when (columns.kinds[index]) {
                                    AddCol.Volunteer -> stringResource(Res.string.shifts_col_volunteer)
                                    AddCol.Type -> stringResource(Res.string.shifts_col_type)
                                    AddCol.Date -> stringResource(Res.string.shifts_col_date)
                                    AddCol.Evening -> stringResource(Res.string.shifts_col_evening)
                                    AddCol.Notes -> stringResource(Res.string.shifts_col_notes)
                                    AddCol.Remove -> ""
                                }
                                Text(label, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = scheme.onSurfaceVariant)
                            }
                            HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                            LazyColumn(Modifier.weight(1f, fill = false)) {
                                items(rows, key = { it.key }) { row ->
                                    Column(if (motion) Modifier.animateItem() else Modifier) {
                                        AddLine(
                                            row = row,
                                            data = data,
                                            columns = columns,
                                            day = dayOf(row),
                                            showMandate = mandateApplies(row),
                                            onChange = { change -> update(row.key, change) },
                                            onRemove = { rows = rows.filterNot { it.key == row.key } },
                                        )
                                        HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.4f))
                                    }
                                }
                            }
                            VolunteerSearchField(
                                volunteers = data.volunteers,
                                exclude = emptySet(),
                                placeholder = stringResource(Res.string.shifts_add_search_placeholder),
                                onPick = { addRow(it) },
                                modifier = Modifier.padding(vertical = 14.dp).widthIn(max = 520.dp).fillMaxWidth(),
                            )
                        }
                    }

                    // Footer
                    HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.6f))
                    Row(
                        Modifier.fillMaxWidth().padding(horizontal = 24.dp, vertical = 14.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(12.dp),
                    ) {
                        val count = rows.size
                        val summary = when {
                            saveError != null -> saveError + " " + stringResource(Res.string.add_shift_batch_failed)
                            count == 0 -> stringResource(Res.string.shifts_add_empty)
                            missingMandate -> rankStringResource(Res.string.shifts_add_answer_mandate)
                            else -> listOfNotNull(
                                countText(count, Res.string.shifts_count_shifts_one, Res.string.shifts_count_shifts_other),
                                if (perRowDate) null else nightTitle(sharedDay, data.today),
                                venueLabel(venue),
                            ).joinToString(", ")
                        }
                        Text(
                            summary,
                            style = MaterialTheme.typography.bodyMedium,
                            color = if (saveError != null) scheme.error else if (missingMandate) scheme.primary else scheme.onSurfaceVariant,
                            modifier = Modifier.weight(1f),
                        )
                        OutlinedButton(onClick = onDismiss, enabled = !saving, modifier = Modifier.height(44.dp)) {
                            Text(stringResource(Res.string.cancel))
                        }
                        Button(
                            onClick = {
                                if (saving || submitted) return@Button
                                val jobs = rows.mapNotNull { toJob(it) }
                                if (jobs.size != rows.size) return@Button
                                submitted = true
                                if (jobs.size == 1) {
                                    onAddOne(jobs.first())
                                    onDismiss()
                                } else {
                                    saving = true
                                    saveError = null
                                    onAddMany(jobs) { result ->
                                        saving = false
                                        result.onSuccess { onDismiss() }.onFailure { saveError = it.message ?: it.toString() }
                                    }
                                }
                            },
                            enabled = ready && !saving && !submitted,
                            modifier = Modifier.height(44.dp),
                        ) {
                            if (saving) {
                                CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = scheme.onPrimary)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(
                                if (count > 1) stringResource(Res.string.add_shift_confirm_count, count)
                                else stringResource(Res.string.shifts_add_one_shift)
                            )
                        }
                    }
                }
            }
        }
    }
}

private enum class AddCol { Volunteer, Type, Date, Evening, Notes, Remove }

/** Column kinds and widths: fixed widths, or a weight for the ones that share what is left. */
private class AddColumns(perRowDate: Boolean) {
    val kinds = listOfNotNull(AddCol.Volunteer, AddCol.Type, AddCol.Date.takeIf { perRowDate }, AddCol.Evening, AddCol.Notes, AddCol.Remove)
    fun width(col: AddCol): Dp? = when (col) {
        AddCol.Type -> 160.dp
        AddCol.Date -> 150.dp
        AddCol.Evening -> 230.dp
        AddCol.Remove -> 40.dp
        else -> null
    }
    fun weight(col: AddCol): Float = if (col == AddCol.Volunteer) 1.4f else 1f
}

@Composable
private fun ColumnsRow(columns: AddColumns, modifier: Modifier = Modifier, cell: @Composable (Int) -> Unit) {
    Row(modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(14.dp)) {
        columns.kinds.forEachIndexed { index, col ->
            val width = columns.width(col)
            Box(if (width != null) Modifier.width(width) else Modifier.weight(columns.weight(col)), contentAlignment = Alignment.CenterStart) {
                cell(index)
            }
        }
    }
}

@Composable
private fun AddLine(
    row: AddRow,
    data: ShiftsData,
    columns: AddColumns,
    day: LocalDate,
    showMandate: Boolean,
    onChange: ((AddRow) -> AddRow) -> Unit,
    onRemove: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val v = row.volunteer
    Column(Modifier.fillMaxWidth().animateContentSize(adminSpring())) {
        ColumnsRow(columns, Modifier.heightIn(min = 60.dp).padding(vertical = 6.dp)) { index ->
            when (columns.kinds[index]) {
                AddCol.Volunteer -> Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ProfilePhotoAvatar(name = v.name, photoUrl = v.profilePhotoUrl, photoPath = v.profilePhotoPath, size = 36.dp)
                    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
                        Text(v.fullName, style = MaterialTheme.typography.bodyMedium, fontWeight = FontWeight.SemiBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                        RankChip(data.rankOf(v.id))
                    }
                }
                AddCol.Type -> PillPicker(
                    label = stringResource(Res.string.shifts_col_type),
                    value = row.config?.name.orEmpty(),
                    options = typeOptions(data, row.config?.name),
                    optionLabel = { it.name },
                    onPick = { picked -> onChange { it.copy(config = picked) } },
                    modifier = Modifier.fillMaxWidth(),
                )
                AddCol.Date -> DayButton(day, data, onPick = { picked -> onChange { it.copy(day = picked) } }, width = 150.dp)
                AddCol.Evening -> if (row.config?.showsProfit() == true) {
                    PillChoice(
                        labels = listOf(
                            stringResource(Res.string.shift_time_evening_profited),
                            stringResource(Res.string.shift_time_evening_non_profited),
                        ),
                        selected = if (row.profited) 0 else 1,
                        onSelect = { i -> onChange { it.copy(profited = i == 0) } },
                    )
                } else {
                    Text(stringResource(Res.string.shifts_not_applicable), style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
                AddCol.Notes -> PillTextField(
                    value = row.notes,
                    onValueChange = { text -> onChange { it.copy(notes = text) } },
                    placeholder = stringResource(Res.string.shifts_add_note_placeholder),
                )
                AddCol.Remove -> IconButton(onClick = onRemove, modifier = Modifier.size(36.dp)) {
                    Icon(
                        Icons.Default.Close,
                        contentDescription = stringResource(Res.string.shifts_add_remove_line, v.fullName),
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
        }
        AnimatedVisibility(visible = showMandate, enter = barEnter(adminMotionOn()), exit = barExit(adminMotionOn())) {
            Row(
                Modifier
                    .padding(start = 46.dp, bottom = 12.dp)
                    .fillMaxWidth()
                    .clip(RoundedCornerShape(12.dp))
                    .background(scheme.primaryContainer.copy(alpha = 0.45f))
                    .padding(horizontal = 12.dp, vertical = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                Text(
                    rankStringResource(Res.string.shifts_add_mandate_question).replace("%1\$s", v.fullName),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurface,
                    modifier = Modifier.weight(1f),
                )
                PillChoice(
                    labels = listOf(
                        stringResource(Res.string.shifts_add_mandate_in),
                        stringResource(Res.string.shifts_add_mandate_out),
                    ),
                    selected = when (row.outsideMandate) { false -> 0; true -> 1; null -> -1 },
                    onSelect = { i -> onChange { it.copy(outsideMandate = i == 1) } },
                    background = scheme.surface,
                )
            }
        }
    }
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.labelMedium, fontWeight = FontWeight.SemiBold, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

/** A pill showing a day; it opens the calendar. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun DayButton(day: LocalDate, data: ShiftsData, onPick: (LocalDate) -> Unit, width: Dp?) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Row(
        Modifier
            .then(if (width != null) Modifier.width(width) else Modifier)
            .height(40.dp)
            .clip(RoundedCornerShape(50))
            .background(scheme.onSurface.copy(alpha = 0.06f))
            .clickable { open = true }
            .semantics { role = Role.Button }
            .padding(horizontal = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Icon(Icons.Default.CalendarToday, contentDescription = null, tint = scheme.onSurfaceVariant, modifier = Modifier.size(16.dp))
        Text(
            if (width == null) nightTitle(day, data.today) else nightShort(day, data.today),
            style = MaterialTheme.typography.bodyMedium,
            fontWeight = FontWeight.Medium,
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
    }
    if (open) {
        val state = rememberDatePickerState(initialSelectedDateMillis = day.atStartOfDay(ZoneOffset.UTC).toInstant().toEpochMilli())
        EventDatePickerDialog(
            onDismissRequest = { open = false },
            confirmButton = {
                TextButton(onClick = {
                    state.selectedDateMillis?.let { onPick(Instant.ofEpochMilli(it).atZone(ZoneOffset.UTC).toLocalDate()) }
                    open = false
                }) { Text(stringResource(Res.string.ok)) }
            },
            dismissButton = { TextButton(onClick = { open = false }) { Text(stringResource(Res.string.cancel)) } },
        ) { DatePicker(state = state) }
    }
}

@Composable
private fun DateShortcuts(today: LocalDate, current: LocalDate, onPick: (LocalDate) -> Unit) {
    val shortcuts = listOf(
        stringResource(Res.string.date_shortcut_today) to today,
        stringResource(Res.string.date_shortcut_this_friday) to today.with(TemporalAdjusters.nextOrSame(DayOfWeek.FRIDAY)),
        stringResource(Res.string.date_shortcut_this_saturday) to today.with(TemporalAdjusters.nextOrSame(DayOfWeek.SATURDAY)),
    )
    Row(Modifier.horizontalScroll(rememberScrollState()), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        shortcuts.forEach { (label, date) ->
            val on = date == current
            val scheme = MaterialTheme.colorScheme
            Box(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(50))
                    .border(1.dp, if (on) scheme.primary else scheme.outlineVariant, RoundedCornerShape(50))
                    .background(if (on) scheme.primaryContainer else scheme.surface)
                    .clickable { onPick(date) }
                    .semantics { role = Role.Button; selected = on }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (on) scheme.onPrimaryContainer else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

/** Two or more options in one rounded track; [selected] -1 leaves all of them off. */
@Composable
internal fun PillChoice(
    labels: List<String>,
    selected: Int,
    onSelect: (Int) -> Unit,
    background: androidx.compose.ui.graphics.Color = MaterialTheme.colorScheme.onSurface.copy(alpha = 0.06f),
) {
    val scheme = MaterialTheme.colorScheme
    Row(Modifier.clip(RoundedCornerShape(50)).background(background).padding(3.dp)) {
        labels.forEachIndexed { index, label ->
            val on = index == selected
            Box(
                Modifier
                    .height(32.dp)
                    .clip(RoundedCornerShape(50))
                    .background(if (on) scheme.primary else androidx.compose.ui.graphics.Color.Transparent)
                    .clickable { onSelect(index) }
                    .semantics { role = Role.RadioButton; this.selected = on }
                    .padding(horizontal = 12.dp),
                contentAlignment = Alignment.Center,
            ) {
                Text(
                    label,
                    style = MaterialTheme.typography.labelLarge,
                    fontWeight = if (on) FontWeight.SemiBold else FontWeight.Medium,
                    color = if (on) scheme.onPrimary else scheme.onSurfaceVariant,
                    maxLines = 1,
                )
            }
        }
    }
}

/** A slim rounded text field without icon, for short notes. */
@Composable
private fun PillTextField(value: String, onValueChange: (String) -> Unit, placeholder: String) {
    val scheme = MaterialTheme.colorScheme
    BasicTextField(
        value = value,
        onValueChange = onValueChange,
        singleLine = true,
        textStyle = MaterialTheme.typography.bodyMedium.copy(color = scheme.onSurface),
        cursorBrush = SolidColor(scheme.primary),
        modifier = Modifier.fillMaxWidth().height(38.dp).semantics { contentDescription = placeholder },
        decorationBox = { inner ->
            Box(
                Modifier.fillMaxSize().clip(RoundedCornerShape(50)).background(scheme.onSurface.copy(alpha = 0.04f)).padding(horizontal = 12.dp),
                contentAlignment = Alignment.CenterStart,
            ) {
                if (value.isEmpty()) Text(placeholder, style = MaterialTheme.typography.bodyMedium, color = scheme.onSurfaceVariant, maxLines = 1)
                inner()
            }
        },
    )
}
