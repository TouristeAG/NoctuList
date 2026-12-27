package com.eventmanager.app.ui.screens.guestlist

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
 * The volunteer profile of the Bénévoles page, opened from a volunteer row of the Guest-List
 * (Android and desktop admin pages). Same panel, edit and delete dialogs as on Bénévoles.
 * Keep it in the composition: [volunteer] null hides the profile, its dialogs stay open.
 */
@Composable
internal fun GuestListVolunteerProfile(
    volunteer: Volunteer?,
    jobs: List<Job>,
    venues: List<VenueEntity>,
    jobTypeConfigs: List<JobTypeConfig>,
    currencyCode: String,
    viewModel: EventManagerViewModel?,
    onConfirmEntry: ((Job, Int) -> Unit)?,
    onUpdateVolunteer: (Volunteer) -> Unit,
    onShow: (Volunteer?) -> Unit,
) {
    var editing by remember { mutableStateOf<Volunteer?>(null) }
    var deleting by remember { mutableStateOf<Volunteer?>(null) }
    val accountTransfers = viewModel?.accountTransfers?.collectAsState()?.value ?: emptyList()
    val accountBalances = viewModel?.accountBalances?.collectAsState()?.value ?: emptyMap()
    // The edit window opens over the profile: saving or leaving it comes back to the profile.
    if (volunteer != null) {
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
                    onConfirmFutureEntry = onConfirmEntry,
                    onEdit = { editing = it },
                    onAssignNfcUid = { v, uid ->
                        onUpdateVolunteer(v.copy(nfcCardUid = uid, lastModified = System.currentTimeMillis()))
                        onShow(v.copy(nfcCardUid = uid))
                    },
                    onDelete = { onShow(null); deleting = it },
                    onClose = { onShow(null) },
                    accountBalance = accountBalances[AccountHolderKey(AccountHolderType.VOLUNTEER, volunteer.id)]
                        ?: viewModel?.getVolunteerAccountBalance(volunteer.id)
                        ?: 0.0,
                    currencyCode = currencyCode,
                    recentTransfers = accountTransfers.filter { it.holderType == AccountHolderType.VOLUNTEER && it.holderId == volunteer.id },
                    onManualAccountAdjust = if (viewModel != null) { amount, note ->
                        viewModel.applyManualAccountAdjustment(AccountHolderType.VOLUNTEER, volunteer.id, volunteer.fullName, amount, note)
                    } else null,
                    viewModel = viewModel,
                )
            }
        }
    }
    GuestListVolunteerDialogs(
        editing, deleting, jobs, viewModel,
        onUpdateVolunteer = { updated -> onUpdateVolunteer(updated); if (volunteer?.id == updated.id) onShow(updated) },
        onDoneEditing = { editing = null },
        onDoneDeleting = { deleting = null },
    )
}

@Composable
private fun GuestListVolunteerDialogs(
    editing: Volunteer?,
    deleting: Volunteer?,
    jobs: List<Job>,
    viewModel: EventManagerViewModel?,
    onUpdateVolunteer: (Volunteer) -> Unit,
    onDoneEditing: () -> Unit,
    onDoneDeleting: () -> Unit,
) {
    editing?.let { v ->
        EditVolunteerDialog(
            volunteer = v,
            onDismiss = onDoneEditing,
            viewModel = viewModel,
            onConfirm = { updated -> onUpdateVolunteer(updated); onDoneEditing() },
        )
    }
    deleting?.let { v ->
        val shiftCount = remember(v.id, jobs) { jobs.count { it.volunteerId == v.id } }
        DeleteVolunteerDialog(
            volunteer = v,
            shiftCount = shiftCount,
            onConfirm = { deleteShifts -> viewModel?.deleteVolunteer(v, deleteShifts); onDoneDeleting() },
            onDismiss = onDoneDeleting,
        )
    }
}
