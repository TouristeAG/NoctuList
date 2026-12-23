package com.eventmanager.app.ui.components

import com.eventmanager.app.ui.components.profile.GuestProfile

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueAccessCatalog
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.activeBarDiscountPercent
import com.eventmanager.app.data.models.temporaryAccessIdSet
import com.eventmanager.app.data.models.temporaryEntryValidated
import com.eventmanager.app.email.QrEmailRecipientCode
import com.eventmanager.app.data.remote.hasStoredProfilePhoto
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.DateTimeUtils
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.utils.getVenueDisplayString
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.material.icons.outlined.Delete

@Composable
actual fun GuestDetailPanel(
    guest: Guest,
    venues: List<VenueEntity>,
    onEdit: (Guest) -> Unit,
    onAssignNfcUid: (Guest, String) -> Unit,
    onDelete: (Guest) -> Unit,
    onClose: () -> Unit,
    modifier: Modifier,
    readOnly: Boolean,
    accountBalance: Double,
    currencyCode: String,
    recentTransfers: List<AccountTransfer>,
    onManualAccountAdjust: ((Double, String) -> Unit)?,
    viewModel: EventManagerViewModel?
) {
    val guest = rememberLiveGuest(guest, viewModel)
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { settingsManagerFor(platformContext) }
    var showQrDialog by remember { mutableStateOf(false) }
    var showEmailConfirm by remember { mutableStateOf(false) }
    var showEmailInput by remember { mutableStateOf(false) }
    var showNoEmailStaff by remember { mutableStateOf(false) }
    var emailInputValue by remember { mutableStateOf("") }
    var showTempSendChoice by remember { mutableStateOf(false) }
    var tempSendScope by remember { mutableStateOf(TemporaryGuestSendScope.SinglePerson) }
    var showGroupPortal by remember { mutableStateOf(false) }
    // Address and default password handed over by the group space window, for the next group mail only.
    var groupMailHandover by remember { mutableStateOf<GroupMailHandover?>(null) }
    val groupPortalOn = rememberTemporaryGroupPortalEnabled(viewModel)

    val tempFeatures = rememberTemporaryGuestFeatures(viewModel)
    val temporaryEnabled = tempFeatures.enabled && guest.isTemporaryGuest
    val guestAccesses = remember(guest.temporaryAccessIds, tempFeatures.venueAccesses) {
        VenueAccessCatalog.resolve(tempFeatures.venueAccesses, guest.temporaryAccessIdSet())
    }
    val batch = remember(guest.nanoId, temporaryEnabled) {
        if (temporaryEnabled) viewModel?.temporaryGuestBatch(guest).orEmpty() else emptyList()
    }

    val staffSafeQrMode = readOnly
    val temporaryTargetEmail = if (tempSendScope == TemporaryGuestSendScope.WholeBatch &&
        guest.temporaryContactEmail.isNotBlank()
    ) {
        guest.temporaryContactEmail
    } else {
        emailInputValue
    }
    val targetEmail = when {
        temporaryEnabled -> temporaryTargetEmail
        guest.email.isNotBlank() -> guest.email
        else -> emailInputValue
    }

    fun requestSendEmail() {
        showQrDialog = false
        when {
            temporaryEnabled -> {
                if (batch.size > 1) {
                    showTempSendChoice = true
                } else {
                    tempSendScope = TemporaryGuestSendScope.WholeBatch
                    if (guest.temporaryContactEmail.isNotBlank()) {
                        showEmailConfirm = true
                    } else {
                        emailInputValue = ""
                        showEmailInput = true
                    }
                }
            }
            guest.email.isNotBlank() -> showEmailConfirm = true
            readOnly -> showNoEmailStaff = true
            else -> {
                emailInputValue = ""
                showEmailInput = true
            }
        }
    }

    GuestProfile(
        guest = guest,
        venues = venues,
        onEdit = onEdit,
        onAssignNfcUid = onAssignNfcUid,
        onDelete = onDelete,
        onClose = onClose,
        readOnly = readOnly,
        accountBalance = accountBalance,
        currencyCode = currencyCode,
        recentTransfers = recentTransfers,
        onManualAccountAdjust = onManualAccountAdjust,
        viewModel = viewModel,
        onShowQr = { showQrDialog = true },
        onSendQr = { requestSendEmail() },
        onOpenGroupPortal = { showGroupPortal = true },
        modifier = modifier,
    )

    if (showQrDialog) {
        DesktopQrCodeDialog(
            title = stringResource(Res.string.guest_qr_code),
            displayName = guest.name,
            qrPayload = guest.nanoId,
            onDismiss = { showQrDialog = false },
            onRequestSendEmail = { requestSendEmail() },
            staffSafeMode = staffSafeQrMode
        )
    }

    if (showTempSendChoice) {
        TemporaryGuestSendChoiceDialog(
            artistName = guest.temporaryArtistName.ifBlank { guest.name },
            batchSize = batch.size,
            onDismiss = { showTempSendChoice = false },
            onChoose = { scope ->
                showTempSendChoice = false
                tempSendScope = scope
                val known = scope == TemporaryGuestSendScope.WholeBatch &&
                    guest.temporaryContactEmail.isNotBlank()
                if (known) {
                    showEmailConfirm = true
                } else {
                    emailInputValue = ""
                    showEmailInput = true
                }
            },
        )
    }

    if (showEmailInput) {
        DesktopGuestEmailInputDialog(
            emailValue = emailInputValue,
            onEmailChange = { emailInputValue = it },
            onDismiss = { showEmailInput = false },
            onContinue = {
                showEmailInput = false
                // Only the artist address is worth keeping; a one-off recipient is not.
                if (temporaryEnabled && tempSendScope == TemporaryGuestSendScope.WholeBatch) {
                    viewModel?.setTemporaryGuestBatchContactEmail(guest, emailInputValue)
                }
                showEmailConfirm = true
            }
        )
    }

    if (showGroupPortal && viewModel != null) {
        TemporaryGroupPortalDialog(
            viewModel = viewModel,
            guest = guest,
            onSendGroupMail = { handover ->
                showGroupPortal = false
                groupMailHandover = handover
                tempSendScope = TemporaryGuestSendScope.WholeBatch
                showEmailConfirm = true
            },
            onDismiss = { showGroupPortal = false },
        )
    }

    if (showEmailConfirm && targetEmail.isNotBlank()) {
        val sendWholeBatch = temporaryEnabled && tempSendScope == TemporaryGuestSendScope.WholeBatch
        val portalAccount = if (sendWholeBatch) {
            viewModel?.groupMailPortalAccount(guest, targetEmail, groupMailHandover)
        } else {
            null
        }
        DesktopEmailConfirmDialog(
            profile = if (temporaryEnabled) DesktopQrEmailProfile.TempGuest else DesktopQrEmailProfile.Guest,
            recipientEmail = targetEmail,
            recipientName = if (sendWholeBatch) {
                guest.temporaryArtistName.ifBlank { guest.name }
            } else {
                guest.name
            },
            qrPayload = guest.nanoId,
            settingsManager = settingsManager,
            platformContext = platformContext,
            onDismiss = {
                showEmailConfirm = false
                groupMailHandover = null
            },
            onSent = {
                showEmailConfirm = false
                groupMailHandover = null
            },
            codes = if (sendWholeBatch) {
                batch.map { QrEmailRecipientCode(holderName = it.name, qrPayload = it.nanoId) }
            } else {
                emptyList()
            },
            portalAccount = portalAccount,
        )
    }

    if (showNoEmailStaff) {
        AdminDialog(
            onDismissRequest = { showNoEmailStaff = false },
            title = stringResource(Res.string.email_no_email_title),
            icon = Icons.Default.Warning,
            actions = {
                Action(text = stringResource(Res.string.ok), onClick = { close { showNoEmailStaff = false } }, kind = AdminButtonKind.Primary)
            },
        ) {
            Text(stringResource(Res.string.email_no_email_guest_staff_message))
        }
    }
}
