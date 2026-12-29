package com.eventmanager.app.ui.screens.shifts

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.AdminDropdownTapArea
import com.eventmanager.app.ui.components.admin.adminCardColor
import com.eventmanager.app.ui.components.admin.animatedProgress
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material3.IconButton
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Checkbox
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.RankNames
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.GalaxieRule
import com.eventmanager.app.data.utils.GalaxieStanding
import com.eventmanager.app.data.utils.ShiftNight
import com.eventmanager.app.data.utils.orionMandateChoiceApplies
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.EventDatePickerField
import com.eventmanager.app.ui.components.admin.AdminControlHeight
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.AdminSurfaceAlpha
import com.eventmanager.app.ui.components.admin.PillPicker
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.SmallClearButton
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.rankColors
import com.eventmanager.app.ui.components.OrionMandateToggleRow
import com.eventmanager.app.ui.utils.rankStringResource
import kotlinx.coroutines.delay
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import java.text.Collator
import java.time.Instant
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.adminTween
import com.eventmanager.app.ui.components.admin.adminEntrance
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.lazy.itemsIndexed
import com.eventmanager.app.ui.components.admin.AdminMenu
import com.eventmanager.app.ui.components.admin.AdminMenuItem

// ---------- Text helpers ----------

/**
 * Language for day and month names: the one chosen in the app, not the system's. Set by
 * [ShiftsScreen], which rebuilds the page when it changes.
 */
internal object ShiftsLocale {
    @Volatile
    var current: Locale = Locale.getDefault()
}

@Composable
internal fun countText(count: Int, one: StringResource, other: StringResource, rank: Boolean = false): String {
    val res = if (count == 1) one else other
    return if (rank) rankStringResource(res).replace("%1\$d", count.toString()) else stringResource(res, count)
}

private fun capitalized(text: String): String = text.replaceFirstChar { it.titlecase(ShiftsLocale.current) }

/** "Samedi 19 décembre", with the year when it is not the current one. */
internal fun nightTitle(day: LocalDate, today: LocalDate): String {
    val pattern = if (day.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy"
    return capitalized(day.format(DateTimeFormatter.ofPattern(pattern, ShiftsLocale.current)))
}

/** "Sam. 19 déc." */
internal fun nightShort(day: LocalDate, today: LocalDate): String {
    val pattern = if (day.year == today.year) "EEE d MMM" else "EEE d MMM yyyy"
    return capitalized(day.format(DateTimeFormatter.ofPattern(pattern, ShiftsLocale.current)))
}

internal fun monthTitle(day: LocalDate): String =
    capitalized(day.format(DateTimeFormatter.ofPattern("MMMM yyyy", ShiftsLocale.current)))

internal fun dayOfMillis(millis: Long, data: ShiftsData): String =
    Instant.ofEpochMilli(millis).atZone(data.zone).toLocalDate()
        .format(DateTimeFormatter.ofPattern("d MMMM", ShiftsLocale.current))

@Composable
internal fun venueLabel(venueName: String): String =
    if (venueName == "BOTH") stringResource(Res.string.shifts_all_venues) else venueName

@Composable
internal fun nightVenues(night: ShiftNight): String = night.venueNames.map { venueLabel(it) }.joinToString(" + ")

internal fun volunteersAlphabetical(volunteers: List<Volunteer>): List<Volunteer> {
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    return volunteers.sortedWith(compareBy(collator) { it.fullName })
}

// ---------- Ranks ----------

@Composable
internal fun rankLabel(rank: VolunteerRank): String = when (rank) {
    VolunteerRank.NOVA, VolunteerRank.ETOILE -> rankStringResource(Res.string.stats_rank_nova)
    VolunteerRank.GALAXIE -> rankStringResource(Res.string.stats_rank_galaxie)
    VolunteerRank.ORION -> rankStringResource(Res.string.stats_rank_orion)
    VolunteerRank.VETERAN -> rankStringResource(Res.string.stats_rank_veteran)
    VolunteerRank.SPECIAL -> RankNames.display(rank, stringResource(Res.string.shifts_rank_special))
}

@Composable
internal fun RankChip(rank: VolunteerRank?, modifier: Modifier = Modifier) {
    if (rank == null) return
    val colors = rankColors(rank)
    Text(
        text = rankLabel(rank),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = colors.content,
        maxLines = 1,
        modifier = modifier.clip(AdminShapes.pill).background(colors.container).padding(horizontal = 8.dp, vertical = 2.dp),
    )
}

// ---------- Small pieces ----------

@Composable
internal fun StatChip(text: String, highlight: Boolean = false) {
    val scheme = MaterialTheme.colorScheme
    Surface(
        shape = RoundedCornerShape(50),
        color = if (highlight) scheme.primaryContainer else scheme.surface,
        contentColor = if (highlight) scheme.onPrimaryContainer else scheme.onSurface,
        border = if (highlight) null else androidx.compose.foundation.BorderStroke(1.dp, adminBorderColor()),
    ) {
        Text(text, style = MaterialTheme.typography.labelLarge, modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp))
    }
}

/** Profité / Pas profité as two linked buttons. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun ProfitToggle(profited: Boolean, onChange: (Boolean) -> Unit, modifier: Modifier = Modifier, dense: Boolean = true) {
    val labels = listOf(
        stringResource(Res.string.shift_time_evening_profited) to true,
        stringResource(Res.string.shift_time_evening_non_profited) to false,
    )
    SingleChoiceSegmentedButtonRow(modifier = modifier) {
        labels.forEachIndexed { index, (label, value) ->
            SegmentedButton(
                selected = profited == value,
                onClick = { if (profited != value) onChange(value) },
                shape = SegmentedButtonDefaults.itemShape(index, labels.size),
                icon = {},
                modifier = if (dense) Modifier.height(34.dp) else Modifier.height(44.dp),
            ) {
                Text(label, style = if (dense) MaterialTheme.typography.labelMedium else MaterialTheme.typography.labelLarge, maxLines = 1)
            }
        }
    }
}

@Composable
internal fun NotApplicable() {
    Text(
        stringResource(Res.string.shifts_not_applicable),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
internal fun SectionLabel(text: String, modifier: Modifier = Modifier) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = modifier,
    )
}

/** Progress toward Galaxie, with one sentence on where the volunteer stands. */
@Composable
internal fun GalaxieCard(
    standing: GalaxieStanding,
    rank: VolunteerRank?,
    data: ShiftsData,
    modifier: Modifier = Modifier,
    /** Drawn straight on the page background, like the cards around it, instead of inside a panel. */
    onBackground: Boolean = false,
) {
    val required = GalaxieRule.REQUIRED_CONTRIBUTIONS
    val shown = standing.contributions.coerceAtMost(required)
    val warn = standing.keepsUntil == null && rank == VolunteerRank.GALAXIE
    Surface(
        modifier = modifier.fillMaxWidth(),
        shape = if (onBackground) AdminShapes.row else AdminShapes.tile,
        color = if (onBackground) adminCardColor() else MaterialTheme.colorScheme.surfaceContainerLow,
        border = if (onBackground) androidx.compose.foundation.BorderStroke(1.dp, adminBorderColor()) else null,
    ) {
        val galaxieFill = animatedProgress(if (required > 0) shown / required.toFloat() else 0f)
        Column(Modifier.padding(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
                Text(rankStringResource(Res.string.stats_rank_galaxie), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
                Text(
                    stringResource(Res.string.shifts_galaxie_progress, shown, required),
                    style = MaterialTheme.typography.labelLarge,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            LinearProgressIndicator(
                progress = { galaxieFill },
                modifier = Modifier.fillMaxWidth().height(6.dp).clip(RoundedCornerShape(50)),
                color = if (warn) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.primary,
                trackColor = MaterialTheme.colorScheme.surfaceVariant,
            )
            Text(
                galaxieSentence(standing, rank, data),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

@Composable
internal fun galaxieSentence(standing: GalaxieStanding, rank: VolunteerRank?, data: ShiftsData): String {
    val until = standing.keepsUntil
    return when {
        rank == VolunteerRank.ORION -> rankStringResource(Res.string.shifts_galaxie_orion_note)
        until != null -> rankStringResource(Res.string.shifts_galaxie_keeps_until).replace("%1\$s", dayOfMillis(until, data))
        else -> countText(standing.missing, Res.string.shifts_galaxie_missing_one, Res.string.shifts_galaxie_missing_other, rank = true)
    }
}

// ---------- Dropdowns ----------

@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun <T> PickerField(
    label: String,
    value: String,
    options: List<T>,
    optionLabel: @Composable (T) -> String,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    dense: Boolean = false,
) {
    if (dense) {
        PillPicker(label, value, options, optionLabel, onPick, modifier)
        return
    }
    var open by remember { mutableStateOf(false) }
    ExposedDropdownMenuBox(expanded = open, onExpandedChange = { open = it }, modifier = modifier) {
        Box {
            OutlinedTextField(
                value = value,
                onValueChange = {},
                readOnly = true,
                singleLine = true,
                label = if (dense) null else ({ Text(label) }),
                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = open) },
                textStyle = if (dense) MaterialTheme.typography.bodyMedium else MaterialTheme.typography.bodyLarge,
                modifier = Modifier.menuAnchor().fillMaxWidth().semantics { contentDescription = label },
            )
            AdminDropdownTapArea(expanded = open) { open = !open }
        }
        ExposedDropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(text = { Text(optionLabel(option)) }, onClick = { onPick(option); open = false })
            }
        }
    }
}

@Composable
internal fun venueOptions(data: ShiftsData, current: String?): List<String> {
    val names = data.venues.filter { it.isActive }.map { it.name }
    return (names + "BOTH" + listOfNotNull(current)).distinct()
}

/** Types offered for a shift: active ones, plus its own type if it was deactivated since. */
internal fun typeOptions(data: ShiftsData, current: String?): List<JobTypeConfig> {
    val own = data.configs.firstOrNull { it.name == current }
    return if (own != null && data.activeConfigs.none { it.name == own.name }) listOf(own) + data.activeConfigs else data.activeConfigs
}

// ---------- Shift editing ----------

/** The shift as it should be saved once its type changes. */
internal fun Job.withType(config: JobTypeConfig, data: ShiftsData): Job {
    val keepsTime = config.novaJobType == NovaJobType.DEFAULT_SHIFT && config.requiresShiftTime
    val mandate = orionMandateChoiceApplies(volunteerId, config, date, data.jobs, data.configs, data.offsetHours)
    return copy(
        jobTypeName = config.name,
        shiftTime = if (keepsTime) shiftTime else ShiftTime.BEFORE_MIDNIGHT,
        outsideOrionMandate = outsideOrionMandate.takeIf { mandate },
        lastModified = System.currentTimeMillis(),
    )
}

internal fun Job.withProfit(profited: Boolean): Job =
    copy(shiftTime = if (profited) ShiftTime.BEFORE_MIDNIGHT else ShiftTime.AFTER_MIDNIGHT, lastModified = System.currentTimeMillis())

/** Every field of one shift, saved as soon as it changes. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun ShiftEditor(job: Job, data: ShiftsData, onUpdate: (Job) -> Unit, touch: Boolean = false) {
    var saved by remember(job.id) { mutableStateOf(false) }
    var notes by remember(job.id) { mutableStateOf(job.notes) }
    val latestJob by rememberUpdatedState(job)
    val latestNotes by rememberUpdatedState(notes)
    val latestOnUpdate by rememberUpdatedState(onUpdate)
    // Every save carries the notes typed so far, so a quick change never drops or reverts them.
    fun save(updated: Job) {
        latestOnUpdate(updated.copy(notes = notes))
        saved = true
    }
    LaunchedEffect(job.id, notes) {
        if (notes == latestJob.notes) return@LaunchedEffect
        delay(700)
        save(latestJob.copy(lastModified = System.currentTimeMillis()))
    }
    // Closing the editor before the pause ends still keeps the notes.
    DisposableEffect(job.id) {
        onDispose {
            if (latestNotes != latestJob.notes) {
                latestOnUpdate(latestJob.copy(notes = latestNotes, lastModified = System.currentTimeMillis()))
            }
        }
    }

    val config = data.configs.firstOrNull { it.name == job.jobTypeName }
    val types = typeOptions(data, job.jobTypeName)
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        if (touch) {
            SectionLabel(stringResource(Res.string.shifts_col_type))
            FlowRow(horizontalArrangement = Arrangement.spacedBy(6.dp), verticalArrangement = Arrangement.spacedBy(6.dp)) {
                types.forEach { type ->
                    AdminFilterPill(
                        label = type.name,
                        selected = type.name == job.jobTypeName,
                        onClick = { if (type.name != job.jobTypeName) save(job.withType(type, data)) },
                    )
                }
            }
        } else {
            PickerField(
                label = stringResource(Res.string.shifts_col_type),
                value = job.jobTypeName,
                options = types,
                optionLabel = { it.name },
                onPick = { if (it.name != job.jobTypeName) save(job.withType(it, data)) },
            )
        }

        if (data.profitRelevant(job)) {
            if (touch) SectionLabel(stringResource(Res.string.shifts_col_evening))
            ProfitToggle(
                profited = data.isProfited(job),
                onChange = { save(job.withProfit(it)) },
                modifier = Modifier.fillMaxWidth(),
                dense = !touch,
            )
        }

        val venues = venueOptions(data, job.venueName)
        PickerField(
            label = stringResource(Res.string.shifts_col_venue),
            value = venueLabel(job.venueName),
            options = venues,
            optionLabel = { venueLabel(it) },
            onPick = { if (it != job.venueName) save(job.copy(venueName = it, lastModified = System.currentTimeMillis())) },
        )

        val night = data.nightOf(job)
        EventDatePickerField(
            selectedDateMillis = night.atStartOfDay(data.zone).toInstant().toEpochMilli(),
            onDateSelected = { millis ->
                val day = millis?.let { Instant.ofEpochMilli(it).atZone(data.zone).toLocalDate() }
                if (day != null && day != night) save(job.copy(date = data.moveTo(job, day), lastModified = System.currentTimeMillis()))
            },
            label = stringResource(Res.string.shifts_col_date),
        )

        if (orionMandateChoiceApplies(job.volunteerId, config, job.date, data.jobs, data.configs, data.offsetHours)) {
            OrionMandateToggleRow(
                outsideMandate = job.outsideOrionMandate == true,
                onOutsideMandateChange = { save(job.copy(outsideOrionMandate = it, lastModified = System.currentTimeMillis())) },
            )
        }

        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(Res.string.shifts_col_notes)) },
            minLines = 2,
            modifier = Modifier.fillMaxWidth(),
        )

        if (saved) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                Icon(Icons.Default.Check, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(16.dp))
                Text(stringResource(Res.string.shifts_saved), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.primary)
            }
        }
    }
}

// ---------- Adding volunteers ----------

/**
 * A search field for volunteers on any of their details. Picking one, or pressing Enter on a single match
 * (a card reader typing the UID), hands the volunteer over.
 */
@Composable
internal fun VolunteerSearchField(
    volunteers: List<Volunteer>,
    exclude: Set<String>,
    placeholder: String,
    onPick: (Volunteer) -> Unit,
    modifier: Modifier = Modifier,
    /** The volunteer already picked; shown in the field with a button to clear it. */
    selected: Volunteer? = null,
    onClear: () -> Unit = {},
    initialQuery: String = "",
    height: androidx.compose.ui.unit.Dp = AdminControlHeight,
) {
    if (selected != null) {
        val clearLabel = stringResource(Res.string.shifts_clear_volunteer)
        PillSearchField(
            value = selected.fullName,
            onValueChange = {},
            placeholder = placeholder,
            readOnly = true,
            height = height,
            trailing = { SmallClearButton(clearLabel, onClear) },
            modifier = modifier,
        )
        return
    }
    var query by remember { mutableStateOf(initialQuery) }
    val matches = remember(query, volunteers, exclude) {
        val q = query.trim().lowercase()
        if (q.isEmpty()) emptyList()
        else volunteersAlphabetical(volunteers).filter { it.id !in exclude && it.matchesSearch(q) }.take(8)
    }
    fun pick(v: Volunteer) {
        onPick(v)
        query = ""
    }
    Box(modifier) {
        PillSearchField(
            value = query,
            onValueChange = { query = it },
            placeholder = placeholder,
            onDone = { matches.singleOrNull()?.let { pick(it) } },
            height = height,
            modifier = Modifier.fillMaxWidth(),
        )
        AdminMenu(
            expanded = matches.isNotEmpty(),
            onDismissRequest = { query = "" },
            properties = androidx.compose.ui.window.PopupProperties(focusable = false),
        ) {
            matches.forEach { v ->
                AdminMenuItem(text = v.fullName, onClick = { pick(v) })
            }
        }
    }
}

/**
 * True when [query] (already lower case) is found in any detail of the person: name, last name
 * initial, e-mails, phone (digits only also match), birth date or card number.
 */
internal fun Volunteer.matchesSearch(query: String): Boolean {
    val q = query.trim().lowercase()
    if (q.isEmpty()) return true
    val fields = listOf(
        name, lastNameAbbreviation, fullName, email, portalGoogleEmail,
        phoneNumber, dateOfBirth, nfcCardUid,
    )
    if (fields.any { it.isNotBlank() && it.lowercase().contains(q) }) return true
    val digits = q.filter { it.isDigit() }
    return digits.length >= 3 && phoneNumber.filter { it.isDigit() }.contains(digits)
}

// ---------- Dialogs ----------

@Composable
internal fun DeleteShiftsDialog(count: Int, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AdminConfirmDialog(
        title = countText(count, Res.string.shifts_delete_title_one, Res.string.shifts_delete_title_other),
        message = stringResource(Res.string.shifts_delete_body),
        confirmLabel = stringResource(Res.string.shifts_delete_confirm),
        onConfirm = onConfirm,
        onDismiss = onDismiss,
        danger = true,
    )
}

@Composable
internal fun ChangeTypeDialog(data: ShiftsData, onApply: (JobTypeConfig) -> Unit, onDismiss: () -> Unit) {
    var picked by remember { mutableStateOf<JobTypeConfig?>(null) }
    val scheme = MaterialTheme.colorScheme
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.shifts_bulk_change_type),
        scrollable = false,
        actions = {
            CancelAction()
            Action(
                text = stringResource(Res.string.shifts_apply),
                onClick = { picked?.let { config -> close { onApply(config) } } },
                enabled = picked != null,
            )
        },
    ) {
        LazyColumn(Modifier.heightIn(max = 360.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
            itemsIndexed(data.activeConfigs) { index, config ->
                val on = picked?.name == config.name
                val fill by animateColorAsState(
                    if (on) scheme.primaryContainer.copy(alpha = 0.55f) else Color.Transparent,
                    adminTween(180),
                    label = "typeRow",
                )
                Row(
                    Modifier
                        .fillMaxWidth()
                        .adminEntrance(index)
                        .clip(AdminShapes.tile)
                        .background(fill)
                        .clickable { picked = config }
                        .padding(end = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    RadioButton(selected = on, onClick = { picked = config })
                    Text(config.name, style = MaterialTheme.typography.bodyLarge, fontWeight = if (on) FontWeight.SemiBold else FontWeight.Normal)
                }
            }
        }
    }
}

@Composable
internal fun MoveShiftsDialog(data: ShiftsData, onApply: (LocalDate) -> Unit, onDismiss: () -> Unit) {
    var millis by remember { mutableStateOf<Long?>(null) }
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.shifts_bulk_move),
        actions = {
            CancelAction()
            Action(
                text = stringResource(Res.string.shifts_move_confirm),
                onClick = { millis?.let { m -> close { onApply(Instant.ofEpochMilli(m).atZone(data.zone).toLocalDate()) } } },
                enabled = millis != null,
            )
        },
    ) {
        EventDatePickerField(selectedDateMillis = millis, onDateSelected = { millis = it }, label = stringResource(Res.string.shifts_col_date))
    }
}

/** Copies the volunteers of an earlier night to [target], same type and venue, skipping those already there. */

// ---------- Month bars ----------

/** Shifts per month over the last year, as small bars. */
@Composable
internal fun MonthBars(counts: List<Pair<java.time.YearMonth, Int>>, modifier: Modifier = Modifier, barHeight: Int = 56) {
    val max = (counts.maxOfOrNull { it.second } ?: 0).coerceAtLeast(1)
    Row(modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(6.dp), verticalAlignment = Alignment.Bottom) {
        counts.forEach { (month, count) ->
            Column(Modifier.weight(1f), horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(3.dp)) {
                if (count > 0) Text(count.toString(), style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                Box(
                    Modifier
                        .width(18.dp)
                        .height((4 + (barHeight - 4) * count / max).dp)
                        .clip(RoundedCornerShape(4.dp))
                        .background(if (count > 0) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.surfaceVariant),
                )
                Text(
                    month.month.getDisplayName(java.time.format.TextStyle.NARROW, ShiftsLocale.current),
                    style = MaterialTheme.typography.labelSmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Clip,
                )
            }
        }
    }
}

@Composable
internal fun SelectBox(checked: Boolean, onChange: (Boolean) -> Unit, description: String) {
    Checkbox(checked = checked, onCheckedChange = onChange, modifier = Modifier.semantics { contentDescription = description })
}
