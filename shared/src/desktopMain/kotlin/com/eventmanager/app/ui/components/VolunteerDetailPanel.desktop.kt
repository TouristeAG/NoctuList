package com.eventmanager.app.ui.components

import com.eventmanager.app.data.models.fullName
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.*
import com.eventmanager.app.data.remote.hasStoredProfilePhoto
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.sync.DateFormatUtils
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.VolunteerActivityManager
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.material.icons.outlined.Delete

@Composable
actual fun VolunteerDetailPanel(
    volunteer: Volunteer,
    volunteerJobs: List<Job>,
    venues: List<VenueEntity>,
    onEdit: (Volunteer) -> Unit,
    onAssignNfcUid: (Volunteer, String) -> Unit,
    onDelete: (Volunteer) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    jobTypeConfigs: List<JobTypeConfig>,
    onConfirmFutureEntry: ((Job, Int) -> Unit)?,
    accountBalance: Double,
    currencyCode: String,
    recentTransfers: List<AccountTransfer>,
    onManualAccountAdjust: ((Double, String) -> Unit)?,
    viewModel: EventManagerViewModel?
) {
    val volunteer = rememberLiveVolunteer(volunteer, viewModel)
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showEmailConfirm by remember { mutableStateOf(false) }
    var showNoEmailDialog by remember { mutableStateOf(false) }

    val age = remember(volunteer.dateOfBirth) { desktopCalculateAge(volunteer.dateOfBirth) }
    val sortedJobs = remember(volunteerJobs) { volunteerJobs.sortedByDescending { it.date } }
    val activityVolunteer = remember(volunteer, volunteerJobs) {
        VolunteerActivityManager.calculateActivityFromJobs(volunteer, volunteerJobs)
    }
    val isActive = VolunteerActivityManager.isVolunteerActive(activityVolunteer)
    val activityStatus = VolunteerActivityManager.getActivityStatusText(activityVolunteer)
    val offsetHours = remember { settingsManager.getDateChangeOffsetHours() }
    val benefitStatus = remember(volunteer.id, volunteerJobs, jobTypeConfigs, offsetHours) {
        BenefitCalculator.calculateVolunteerBenefitStatus(volunteer, volunteerJobs, jobTypeConfigs, offsetHours = offsetHours)
    }
    val meetingExcluded = remember(volunteerJobs, jobTypeConfigs, offsetHours) {
        BenefitCalculator.isVolunteerOrionActive(volunteerJobs, jobTypeConfigs, offsetHours = offsetHours)
    }

    fun requestSendEmail() {
        showQrDialog = false
        if (volunteer.email.isNotBlank()) showEmailConfirm = true else showNoEmailDialog = true
    }

    com.eventmanager.app.ui.components.profile.VolunteerProfile(
        volunteer = volunteer,
        volunteerJobs = volunteerJobs,
        venues = venues,
        jobTypeConfigs = jobTypeConfigs,
        onEdit = onEdit,
        onAssignNfcUid = onAssignNfcUid,
        // The list page asks for confirmation before deleting.
        onDelete = onDelete,
        onClose = onClose,
        onConfirmFutureEntry = onConfirmFutureEntry,
        accountBalance = accountBalance,
        currencyCode = currencyCode,
        recentTransfers = recentTransfers,
        onManualAccountAdjust = onManualAccountAdjust,
        viewModel = viewModel,
        onShowQr = { showQrDialog = true },
        onSendQr = { requestSendEmail() },
        modifier = modifier,
    )

    if (showQrDialog) {
        DesktopQrCodeDialog(
            title = stringResource(Res.string.volunteer_qr_code),
            displayName = volunteer.fullName,
            qrPayload = volunteer.id,
            onDismiss = { showQrDialog = false },
            onRequestSendEmail = { requestSendEmail() }
        )
    }

    if (showEmailConfirm) {
        DesktopEmailConfirmDialog(
            profile = DesktopQrEmailProfile.Volunteer,
            recipientEmail = volunteer.email,
            recipientName = volunteer.fullName,
            qrPayload = volunteer.id,
            settingsManager = settingsManager,
            platformContext = platformContext,
            onDismiss = { showEmailConfirm = false },
            onSent = { showEmailConfirm = false }
        )
    }

    if (showNoEmailDialog) {
        AdminDialog(
            onDismissRequest = { showNoEmailDialog = false },
            title = stringResource(Res.string.email_no_email_title),
            icon = Icons.Default.Warning,
            actions = {
                Action(text = stringResource(Res.string.ok), onClick = { close { showNoEmailDialog = false } }, kind = AdminButtonKind.Primary)
            },
        ) {
            Text(stringResource(Res.string.email_no_email_message))
        }
    }
}
