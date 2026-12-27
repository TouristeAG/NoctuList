package com.eventmanager.app.ui.components.profile

import com.eventmanager.app.data.models.fullName
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.window.Dialog
import com.eventmanager.app.data.models.AccountHolderKey
import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.ui.components.DeleteVolunteerDialog
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.components.VolunteerDetailPanel
import com.eventmanager.app.ui.components.fullScreenDialogProperties
import com.eventmanager.app.ui.components.personform.VolunteerEditDialog as EditVolunteerDialog
import com.eventmanager.app.ui.utils.getProfileDialogScreenEdgeInset
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

/**
 * The volunteer profile in its full-size window, with the edit and delete windows it leads to.
 * Every admin page that opens a volunteer uses this one. [shown] is the open profile, null when closed.
 */
@Composable
internal fun VolunteerProfileWindow(
    shown: Volunteer?,
    onShow: (Volunteer?) -> Unit,
    jobs: List<Job>,
    venues: List<VenueEntity>,
    jobTypeConfigs: List<JobTypeConfig>,
    currencyCode: String,
    onUpdateVolunteer: (Volunteer) -> Unit,
    onDeleteVolunteer: (Volunteer, Boolean) -> Unit,
    onConfirmFutureEntry: ((Job, Int) -> Unit)?,
    viewModel: EventManagerViewModel?,
) {
    var editing by remember { mutableStateOf<Volunteer?>(null) }
    var deleting by remember { mutableStateOf<Volunteer?>(null) }

    shown?.let { volunteer ->
        val transfers = viewModel?.accountTransfers?.collectAsState()?.value ?: emptyList()
        val balances = viewModel?.accountBalances?.collectAsState()?.value ?: emptyMap()
        val volunteerJobs = remember(volunteer.id, jobs) { jobs.filter { it.volunteerId == volunteer.id } }
        Dialog(onDismissRequest = { onShow(null) }, properties = fullScreenDialogProperties()) {
            DialogWindowFollowsScreenSize()
            Box(Modifier.fillMaxSize().padding(getProfileDialogScreenEdgeInset())) {
                VolunteerDetailPanel(
                    modifier = Modifier.fillMaxSize(),
                    volunteer = volunteer,
                    volunteerJobs = volunteerJobs,
                    venues = venues,
                    jobTypeConfigs = jobTypeConfigs,
                    onConfirmFutureEntry = onConfirmFutureEntry,
                    // The edit window opens over the profile, which stays open behind it.
                    onEdit = { editing = it },
                    onAssignNfcUid = { v, uid ->
                        onUpdateVolunteer(v.copy(nfcCardUid = uid, lastModified = System.currentTimeMillis()))
                        onShow(v.copy(nfcCardUid = uid))
                    },
                    onDelete = {
                        onShow(null)
                        deleting = it
                    },
                    onClose = { onShow(null) },
                    accountBalance = balances[AccountHolderKey(AccountHolderType.VOLUNTEER, volunteer.id)]
                        ?: viewModel?.getVolunteerAccountBalance(volunteer.id)
                        ?: 0.0,
                    currencyCode = currencyCode,
                    recentTransfers = transfers.filter {
                        it.holderType == AccountHolderType.VOLUNTEER && it.holderId == volunteer.id
                    },
                    onManualAccountAdjust = if (viewModel != null) { amount, note ->
                        viewModel.applyManualAccountAdjustment(AccountHolderType.VOLUNTEER, volunteer.id, volunteer.fullName, amount, note)
                    } else null,
                    viewModel = viewModel,
                )
            }
        }
    }

    editing?.let { volunteer ->
        EditVolunteerDialog(
            volunteer = volunteer,
            onDismiss = { editing = null },
            viewModel = viewModel,
            onConfirm = { updated ->
                onUpdateVolunteer(updated)
                editing = null
                // Back on the profile, with what was just saved.
                if (shown?.id == updated.id) onShow(updated)
            },
        )
    }

    deleting?.let { volunteer ->
        DeleteVolunteerDialog(
            volunteer = volunteer,
            shiftCount = remember(volunteer.id, jobs) { jobs.count { it.volunteerId == volunteer.id } },
            onConfirm = { deleteShifts ->
                onDeleteVolunteer(volunteer, deleteShifts)
                deleting = null
            },
            onDismiss = { deleting = null },
        )
    }
}
