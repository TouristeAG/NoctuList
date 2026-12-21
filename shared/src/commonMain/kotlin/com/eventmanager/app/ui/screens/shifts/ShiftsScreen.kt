package com.eventmanager.app.ui.screens.shifts

import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.ui.screens.AddJobDialog
import java.time.LocalDate

private data class AddRequest(val day: LocalDate?, val volunteer: Volunteer?)

/** Narrower than this, the page works as successive phone screens. */
private val PhoneLayoutMaxWidth = 700.dp

@Composable
internal fun ShiftsScreen(
    jobs: List<Job>,
    volunteers: List<Volunteer>,
    jobTypeConfigs: List<JobTypeConfig>,
    venues: List<VenueEntity>,
    onAddJob: (Job) -> Unit,
    onUpdateJob: (Job) -> Unit,
    onDeleteJob: (Job) -> Unit,
    driveImportAvailable: Boolean,
    onImportJobs: (List<Job>, (Result<Int>) -> Unit) -> Unit,
) {
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { SettingsManager(platformContext) }
    val offsetHours = remember(settings) { settings.getDateChangeOffsetHours() }
    val refreshNonce = com.eventmanager.app.ui.platform.AppAppearanceState.refreshNonce
    val motion = remember(settings, refreshNonce) { settings.isPageAnimationsEnabled() }
    val data = remember(jobs, volunteers, jobTypeConfigs, venues, offsetHours) {
        ShiftsData(jobs, volunteers, jobTypeConfigs, venues, offsetHours)
    }
    var addRequest by remember { mutableStateOf<AddRequest?>(null) }
    /** The add window follows the page: the table layout gets the desktop window, the phone layout the classic one. */
    var pageWide by remember { mutableStateOf(true) }
    val actions = remember(onAddJob, onUpdateJob, onDeleteJob, onImportJobs) {
        ShiftsActions(
            add = onAddJob,
            addMany = onImportJobs,
            update = onUpdateJob,
            delete = onDeleteJob,
            openAddDialog = { day, volunteer -> addRequest = AddRequest(day, volunteer) },
        )
    }

    // The page draws no background of its own: the admin area's topographic or arcs background shows through.
    val languageTag = com.eventmanager.app.ui.platform.LocalAppLocale.current
    ShiftsLocale.current = remember(languageTag) {
        languageTag.takeIf { it.isNotBlank() }?.let { java.util.Locale.forLanguageTag(it) } ?: java.util.Locale.getDefault()
    }
    CompositionLocalProvider(LocalShiftsMotion provides motion) {
        androidx.compose.runtime.key(languageTag) {
            BoxWithConstraints(Modifier.fillMaxSize()) {
                val wideNow = maxWidth >= PhoneLayoutMaxWidth
                androidx.compose.runtime.SideEffect { pageWide = wideNow }
                if (maxWidth < PhoneLayoutMaxWidth) ShiftsPhoneLayout(data, actions) else ShiftsWideLayout(data, actions, maxWidth)
            }
        }
    }

    addRequest?.let { request ->
        if (pageWide) {
            CompositionLocalProvider(LocalShiftsMotion provides motion) {
                ShiftsAddDialog(
                    data = data,
                    initialDay = request.day,
                    initialVolunteer = request.volunteer,
                    driveImportAvailable = driveImportAvailable,
                    onAddOne = onAddJob,
                    onAddMany = onImportJobs,
                    onDismiss = { addRequest = null },
                )
            }
            return@let
        }
        AddJobDialog(
            volunteers = volunteers,
            jobTypeConfigs = jobTypeConfigs,
            venues = venues,
            onDismiss = { addRequest = null },
            onConfirm = { job ->
                onAddJob(job)
                addRequest = null
            },
            driveImportAvailable = driveImportAvailable,
            onImportJobs = onImportJobs,
            jobs = jobs,
            initialDateTime = request.day?.let { data.dateForNight(it) },
            initialVolunteer = request.volunteer,
        )
    }
}
