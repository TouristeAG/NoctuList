package com.eventmanager.app.ui.screens

import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.layout.*
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.*
import com.eventmanager.app.data.sync.DateFormatUtils
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.ui.utils.*
import com.eventmanager.app.ui.components.driveimport.DriveShiftImportEntry
import com.eventmanager.app.ui.components.driveimport.DriveImportProfileCard
import com.eventmanager.app.ui.components.driveimport.DriveImportRow
import com.eventmanager.app.ui.components.driveimport.DriveImportRowFactory
import com.eventmanager.app.ui.components.driveimport.SharedImportSettingsCard
import com.eventmanager.app.data.utils.orionMandateChoiceApplies
import java.text.Collator
import java.util.*
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonState

/**
 * The admin shifts page: by night, every shift or by volunteer on a wide screen, and the same in
 * successive screens on a phone. [scrollBehavior] is kept for the callers and has no effect here.
 */
@Composable
fun JobTrackingScreen(
    jobs: List<Job>,
    volunteers: List<Volunteer>,
    jobTypeConfigs: List<JobTypeConfig>,
    venues: List<VenueEntity>,
    onAddJob: (Job) -> Unit,
    onUpdateJob: (Job) -> Unit,
    onDeleteJob: (Job) -> Unit,
    @Suppress("UNUSED_PARAMETER") scrollBehavior: String = SettingsManager.FULL_SCROLL,
    driveImportAvailable: Boolean = false,
    onImportJobs: (List<Job>, (Result<Int>) -> Unit) -> Unit = { _, callback -> callback(Result.success(0)) },
) {
    com.eventmanager.app.ui.screens.shifts.ShiftsScreen(
        jobs = jobs,
        volunteers = volunteers,
        jobTypeConfigs = jobTypeConfigs,
        venues = venues,
        onAddJob = onAddJob,
        onUpdateJob = onUpdateJob,
        onDeleteJob = onDeleteJob,
        driveImportAvailable = driveImportAvailable,
        onImportJobs = onImportJobs,
    )
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AddJobDialog(
    volunteers: List<Volunteer>,
    jobTypeConfigs: List<JobTypeConfig>,
    venues: List<VenueEntity>,
    onDismiss: () -> Unit,
    onConfirm: (Job) -> Unit,
    driveImportAvailable: Boolean = false,
    onImportJobs: (List<Job>, (Result<Int>) -> Unit) -> Unit = { _, callback -> callback(Result.success(0)) },
    jobs: List<Job> = emptyList(),
    /** Date and time the first row starts with; now when null. */
    initialDateTime: Long? = null,
    /** Volunteer the first row starts with. */
    initialVolunteer: Volunteer? = null,
) {
    val platformContext = LocalPlatformContext.current
    val offsetHours = remember(platformContext) { SettingsManager(platformContext).getDateChangeOffsetHours() }
    var nextRowKey by remember { mutableStateOf(1) }
    var rows by remember {
        mutableStateOf(
            listOf(
                DriveImportRowFactory.manualRow("manual_0", null, initialDateTime ?: System.currentTimeMillis())
                    .copy(volunteer = initialVolunteer)
            )
        )
    }
    var useSharedDateTime by remember { mutableStateOf(true) }
    var sharedDateTime by remember { mutableStateOf(rows.first().dateTime) }
    var selectedVenueName by remember(venues) {
        mutableStateOf(venues.firstOrNull { it.isActive }?.name ?: "GROOVE")
    }
    var showVenueDropdown by remember { mutableStateOf(false) }
    var saving by remember { mutableStateOf(false) }
    // Set once a save is sent, never reset: a failed batch may already be partly saved, so it must not be resent.
    var submitted by remember { mutableStateOf(false) }
    var saveError by remember { mutableStateOf<String?>(null) }

    val activeJobTypeConfigs = remember(jobTypeConfigs) { jobTypeConfigs.filter { it.isActive } }
    val volunteersAlphabetical = remember(volunteers) { volunteersSortedAlphabetically(volunteers) }
    val duplicateVolunteerIds = remember(rows) {
        rows.mapNotNull { it.volunteer?.id }.groupingBy { it }.eachCount().filter { it.value > 1 }.keys
    }

    fun orionMandateChoice(row: DriveImportRow): Boolean = orionMandateChoiceApplies(
        row.volunteer?.id,
        row.jobTypeConfig,
        if (useSharedDateTime) sharedDateTime else row.dateTime,
        jobs,
        jobTypeConfigs,
        offsetHours,
    )

    fun update(key: String, transform: (DriveImportRow) -> DriveImportRow) {
        rows = rows.map { if (it.key == key) transform(it) else it }
    }

    val isCompact = isCompactScreen()
    val confirmLabel = if (rows.size > 1) stringResource(Res.string.add_shift_confirm_count, rows.size) else stringResource(Res.string.add_job)
    AdminDialog(
        onDismissRequest = onDismiss,
        title = if (isCompact) stringResource(Res.string.add_shift) else stringResource(Res.string.add_new_shift),
        maxWidth = 680.dp,
        dismissible = !saving,
        actions = {
            CancelAction(enabled = !saving)
            Action(
                text = confirmLabel,
                state = if (saving) AdminButtonState.Loading else AdminButtonState.Idle,
                enabled = !submitted && rows.isNotEmpty() && rows.all { it.isReady },
                onClick = {
                    if (saving || submitted) return@Action
                    val shared = sharedDateTime.takeIf { useSharedDateTime }
                    val newJobs = rows.mapNotNull { row ->
                        row.toJob(selectedVenueName, shared, orionMandateChoice(row))
                    }
                    if (newJobs.size != rows.size) return@Action
                    submitted = true
                    if (newJobs.size == 1) {
                        close { onConfirm(newJobs.first()) }
                    } else {
                        saving = true
                        saveError = null
                        onImportJobs(newJobs) { result ->
                            saving = false
                            result
                                .onSuccess { close() }
                                .onFailure { saveError = it.message ?: it.toString() }
                        }
                    }
                },
            )
        },
    ) {
        // Bulk import from a Google Docs/Sheets planning document or meeting minutes.
        if (driveImportAvailable) {
            DriveShiftImportEntry(
                volunteers = volunteersAlphabetical,
                jobTypeConfigs = jobTypeConfigs,
                venues = venues,
                defaultDateTime = sharedDateTime,
                jobs = jobs,
                onImport = onImportJobs,
                onImported = onDismiss,
            )
        }

        SharedImportSettingsCard(
            selectedVenueName = selectedVenueName,
            showVenueDropdown = showVenueDropdown,
            onVenueDropdownChange = { showVenueDropdown = it },
            onVenueSelected = { selectedVenueName = it },
            venues = venues,
            useSharedDateTime = useSharedDateTime,
            onUseSharedDateTimeChange = { shared ->
                // Each card starts from the date already picked, not the moment the dialog opened.
                if (!shared) rows = rows.map { it.copy(dateTime = sharedDateTime) }
                useSharedDateTime = shared
            },
            sharedDateTime = sharedDateTime,
            onSharedDateTimeChanged = { sharedDateTime = it },
        )

        rows.forEach { row ->
            key(row.key) {
                DriveImportProfileCard(
                    row = row,
                    volunteers = volunteersAlphabetical,
                    activeConfigs = activeJobTypeConfigs,
                    showDateTime = !useSharedDateTime,
                    onVolunteerChanged = { volunteer -> update(row.key) { it.copy(volunteer = volunteer) } },
                    onJobTypeChanged = { config -> update(row.key) { it.copy(jobTypeConfig = config) } },
                    onShiftTimeChanged = { time -> update(row.key) { it.copy(shiftTime = time) } },
                    onDateTimeChanged = { millis -> update(row.key) { it.copy(dateTime = millis) } },
                    onNotesChanged = { text -> update(row.key) { it.copy(notes = text) } },
                    showOrionMandate = orionMandateChoice(row),
                    onOutsideOrionMandateChanged = { outside ->
                        update(row.key) { it.copy(outsideOrionMandate = outside) }
                    },
                    onRemove = { if (!saving) rows = rows.filterNot { it.key == row.key } },
                    isDuplicateVolunteer = row.volunteer?.id in duplicateVolunteerIds,
                    canRemove = rows.size > 1,
                )
            }
        }

        OutlinedButton(
            onClick = {
                val previous = rows.lastOrNull()
                rows = rows + DriveImportRowFactory.manualRow(
                    key = "manual_$nextRowKey",
                    previous = previous,
                    defaultDateTime = previous?.dateTime ?: sharedDateTime,
                )
                nextRowKey += 1
            },
            enabled = !saving,
            modifier = Modifier.fillMaxWidth(),
        ) {
            Icon(Icons.Default.PersonAdd, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(stringResource(Res.string.add_shift_add_volunteer))
        }
        saveError?.let {
            Text(
                text = it + "\n" + stringResource(Res.string.add_shift_batch_failed),
                color = MaterialTheme.colorScheme.error,
                style = MaterialTheme.typography.bodySmall,
            )
        }
    }
}

private fun formatDate(timestamp: Long, platformContext: com.eventmanager.app.platform.PlatformContext): String {
    return DateFormatUtils.formatDateTime(timestamp, platformContext)
}

private fun volunteersSortedAlphabetically(volunteers: List<Volunteer>): List<Volunteer> {
    val collator = Collator.getInstance().apply { strength = Collator.SECONDARY }
    return volunteers.sortedWith(
        compareBy<Volunteer, String>(collator) { it.name.trim() }
            .thenBy(collator) { it.lastNameAbbreviation.trim() }
    )
}

