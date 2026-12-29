package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.admin.noContentTransform
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.ui.components.admin.AdminDropdownTapArea
import androidx.compose.animation.AnimatedContent
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.Image
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.foundation.background
import androidx.compose.ui.graphics.Color
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.platform.PlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.AddNfcUidDialog
import com.eventmanager.app.ui.components.BirthdayDatePicker
import com.eventmanager.app.ui.components.GuestVenueDropdownField
import com.eventmanager.app.ui.components.NfcUidCaptureContent
import com.eventmanager.app.ui.components.NfcUidInfoRow
import com.eventmanager.app.ui.components.ProfileQrShareBridge
import com.eventmanager.app.ui.components.genderDisplayLabel
import com.eventmanager.app.utils.QRCodeUtils
import com.eventmanager.app.utils.ValidationUtils
import org.jetbrains.compose.resources.stringResource

enum class AdminSetupStep {
    INTRO, TYPE_SELECTION, CREATE_FORM, QR_DISPLAY, NFC_CAPTURE, DONE
}

private data class CreatedAdminProfile(
    val type: AdminType,
    val guest: Guest? = null,
    val volunteer: Volunteer? = null,
) {
    val displayName: String get() = guest?.fullName ?: volunteer?.fullName.orEmpty()
    val entityId: String get() = when (type) {
        AdminType.GUEST -> guest?.nanoId.orEmpty()
        AdminType.VOLUNTEER -> volunteer?.id.orEmpty()
    }
    val qrPayload: String get() = entityId
    val nfcUid: String get() = guest?.nfcCardUid ?: volunteer?.nfcCardUid.orEmpty()

    fun withNfc(uid: String): CreatedAdminProfile = when (type) {
        AdminType.GUEST -> copy(guest = guest?.copy(nfcCardUid = uid))
        AdminType.VOLUNTEER -> copy(volunteer = volunteer?.copy(nfcCardUid = uid))
    }
}

/**
 * Core first-admin / admin-recovery wizard. Used by full-screen [AdminSetupScreen] and
 * [NoAdminRecoveryDialog].
 */
@Composable
fun AdminSetupFlow(
    platformContext: PlatformContext,
    venues: List<VenueEntity>,
    onCreateAdminGuest: (Guest, (Boolean, Guest?, String?) -> Unit) -> Unit,
    onCreateAdminVolunteer: (Volunteer, (Boolean, Volunteer?, String?) -> Unit) -> Unit,
    onAssignNfcUid: (AdminType, String, String) -> Unit,
    onComplete: () -> Unit,
    modifier: Modifier = Modifier,
    allowSkip: Boolean = true,
    onSkip: () -> Unit = {},
    showIntroWarning: Boolean = true,
    skipIntro: Boolean = false,
    useInlineNfcCapture: Boolean = false,
    onRequestDismiss: () -> Unit = {},
    onUpdateAdminGuest: (Guest, (Boolean, Guest?, String?) -> Unit) -> Unit = { _, cb -> cb(false, null, null) },
    onUpdateAdminVolunteer: (Volunteer, (Boolean, Volunteer?, String?) -> Unit) -> Unit = { _, cb -> cb(false, null, null) },
    autoCompleteOnNfc: Boolean = false,
) {
    var step by remember(skipIntro, showIntroWarning) {
        mutableStateOf(
            when {
                skipIntro -> AdminSetupStep.TYPE_SELECTION
                else -> AdminSetupStep.INTRO
            },
        )
    }
    var pendingAdminType by remember { mutableStateOf<AdminType?>(null) }
    var createdProfile by remember { mutableStateOf<CreatedAdminProfile?>(null) }
    var creating by remember { mutableStateOf(false) }
    var createError by remember { mutableStateOf<String?>(null) }
    var nfcManualUid by remember { mutableStateOf("") }
    var nfcStatusMessage by remember { mutableStateOf<String?>(null) }
    var showNfcDialog by remember { mutableStateOf(false) }

    val adminName = createdProfile?.displayName.orEmpty()
    val canFinish = createdProfile != null

    fun onProfileCreated(profile: CreatedAdminProfile) {
        createdProfile = profile
        nfcManualUid = profile.nfcUid
        nfcStatusMessage = null
        step = AdminSetupStep.QR_DISPLAY
    }

    fun assignNfc(uid: String) {
        val profile = createdProfile ?: return
        if (profile.entityId.isBlank()) return
        onAssignNfcUid(profile.type, profile.entityId, uid)
        createdProfile = profile.withNfc(uid)
        nfcStatusMessage = null
        if (step == AdminSetupStep.NFC_CAPTURE) {
            step = AdminSetupStep.QR_DISPLAY
        }
        if (autoCompleteOnNfc) {
            onComplete()
        }
    }

    fun navigateBack() {
        step = when (step) {
            AdminSetupStep.TYPE_SELECTION -> {
                if (skipIntro) {
                    onRequestDismiss()
                    step
                } else {
                    AdminSetupStep.INTRO
                }
            }
            AdminSetupStep.CREATE_FORM -> {
                if (createdProfile != null) {
                    createError = null
                    AdminSetupStep.QR_DISPLAY
                } else {
                    createError = null
                    AdminSetupStep.TYPE_SELECTION
                }
            }
            AdminSetupStep.QR_DISPLAY -> AdminSetupStep.CREATE_FORM
            AdminSetupStep.NFC_CAPTURE -> AdminSetupStep.QR_DISPLAY
            else -> step
        }
    }

    val motion = adminMotionOn()
    Column(modifier.fillMaxWidth().fillMaxHeight()) {
        Box(Modifier.weight(1f).fillMaxWidth()) {
            AnimatedContent(
                targetState = step,
                transitionSpec = { if (motion) fadeIn() togetherWith fadeOut() else noContentTransform() },
                label = "adminSetupStep",
                modifier = Modifier.fillMaxWidth(),
            ) { currentStep ->
                when (currentStep) {
                    AdminSetupStep.INTRO -> IntroPage(showWarning = showIntroWarning)
                    AdminSetupStep.TYPE_SELECTION -> TypeSelectionPage(
                        onSelectGuest = {
                            pendingAdminType = AdminType.GUEST
                            step = AdminSetupStep.CREATE_FORM
                        },
                        onSelectVolunteer = {
                            pendingAdminType = AdminType.VOLUNTEER
                            step = AdminSetupStep.CREATE_FORM
                        },
                    )
                    AdminSetupStep.CREATE_FORM -> when (pendingAdminType) {
                        AdminType.GUEST -> AdminGuestFormPage(
                            venues = venues,
                            creating = creating,
                            error = createError,
                            initialGuest = createdProfile?.guest,
                            onSubmit = { guest ->
                                creating = true
                                createError = null
                                val existing = createdProfile?.guest
                                if (existing != null) {
                                    val updated = existing.copy(
                                        name = guest.name,
                                        lastNameAbbreviation = guest.lastNameAbbreviation,
                                        email = guest.email,
                                        phoneNumber = guest.phoneNumber,
                                        invitations = guest.invitations,
                                        venueName = guest.venueName,
                                        notes = guest.notes,
                                        isAdmin = true,
                                    )
                                    onUpdateAdminGuest(updated) { success, saved, err ->
                                        creating = false
                                        if (success && saved != null) {
                                            onProfileCreated(CreatedAdminProfile(AdminType.GUEST, guest = saved))
                                        } else {
                                            createError = err
                                        }
                                    }
                                } else {
                                    onCreateAdminGuest(guest) { success, saved, err ->
                                        creating = false
                                        if (success && saved != null) {
                                            onProfileCreated(CreatedAdminProfile(AdminType.GUEST, guest = saved))
                                        } else {
                                            createError = err
                                        }
                                    }
                                }
                            },
                        )
                        AdminType.VOLUNTEER -> AdminVolunteerFormPage(
                            creating = creating,
                            error = createError,
                            initialVolunteer = createdProfile?.volunteer,
                            onSubmit = { volunteer ->
                                creating = true
                                createError = null
                                val existing = createdProfile?.volunteer
                                if (existing != null) {
                                    val updated = existing.copy(
                                        name = volunteer.name,
                                        lastNameAbbreviation = volunteer.lastNameAbbreviation,
                                        email = volunteer.email,
                                        phoneNumber = volunteer.phoneNumber,
                                        dateOfBirth = volunteer.dateOfBirth,
                                        gender = volunteer.gender,
                                        isAdmin = true,
                                    )
                                    onUpdateAdminVolunteer(updated) { success, saved, err ->
                                        creating = false
                                        if (success && saved != null) {
                                            onProfileCreated(CreatedAdminProfile(AdminType.VOLUNTEER, volunteer = saved))
                                        } else {
                                            createError = err
                                        }
                                    }
                                } else {
                                    onCreateAdminVolunteer(volunteer) { success, saved, err ->
                                        creating = false
                                        if (success && saved != null) {
                                            onProfileCreated(CreatedAdminProfile(AdminType.VOLUNTEER, volunteer = saved))
                                        } else {
                                            createError = err
                                        }
                                    }
                                }
                            },
                        )
                        null -> Unit
                    }
                    AdminSetupStep.QR_DISPLAY -> {
                        val profile = createdProfile
                        if (profile != null) {
                            QrDisplayPage(
                                platformContext = platformContext,
                                profile = profile,
                                onAssignNfc = {
                                    if (useInlineNfcCapture) {
                                        step = AdminSetupStep.NFC_CAPTURE
                                    } else {
                                        showNfcDialog = true
                                    }
                                },
                                onContinue = {
                                    if (!canFinish) return@QrDisplayPage
                                    if (skipIntro) {
                                        onComplete()
                                    } else {
                                        step = AdminSetupStep.DONE
                                    }
                                },
                                canContinue = canFinish,
                            )
                        }
                    }
                    AdminSetupStep.NFC_CAPTURE -> {
                        Column(
                            Modifier.fillMaxWidth().verticalScroll(rememberScrollState()),
                            verticalArrangement = Arrangement.spacedBy(16.dp),
                        ) {
                            Text(
                                stringResource(Res.string.admin_setup_use_nfc),
                                style = MaterialTheme.typography.titleLarge,
                                fontWeight = FontWeight.Bold,
                            )
                            Text(
                                stringResource(Res.string.admin_setup_use_nfc_desc),
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                            )
                            NfcUidCaptureContent(
                                platformContext = platformContext,
                                manualUid = nfcManualUid,
                                onManualUidChange = { nfcManualUid = it },
                                onConfirmUid = ::assignNfc,
                                onCancel = { step = AdminSetupStep.QR_DISPLAY },
                                statusMessage = nfcStatusMessage,
                                onStatusMessageChange = { nfcStatusMessage = it },
                                modifier = Modifier.fillMaxWidth(),
                            )
                        }
                    }
                    AdminSetupStep.DONE -> DonePage(adminName)
                }
            }
        }

        Row(Modifier.fillMaxWidth().padding(vertical = 16.dp), horizontalArrangement = Arrangement.SpaceBetween) {
            if (step != AdminSetupStep.INTRO && step != AdminSetupStep.DONE) {
                OutlinedButton(onClick = { navigateBack() }) {
                    Text(stringResource(Res.string.setup_back))
                }
            } else Spacer(Modifier.width(8.dp))

            when (step) {
                AdminSetupStep.INTRO -> Button(onClick = { step = AdminSetupStep.TYPE_SELECTION }, modifier = Modifier.fillMaxWidth(0.6f)) {
                    Text(stringResource(Res.string.setup_continue))
                }
                AdminSetupStep.DONE -> Button(onClick = onComplete, modifier = Modifier.fillMaxWidth(0.6f)) {
                    Text(stringResource(Res.string.admin_setup_done))
                }
                else -> {
                    if (allowSkip && step == AdminSetupStep.INTRO) {
                        TextButton(onClick = onSkip) {
                            Text(stringResource(Res.string.admin_setup_btn_skip))
                        }
                    } else {
                        Spacer(Modifier.width(8.dp))
                    }
                }
            }
        }
    }

    if (!useInlineNfcCapture && showNfcDialog && createdProfile != null) {
        AddNfcUidDialog(
            platformContext = platformContext,
            onDismiss = { showNfcDialog = false },
            onConfirmUid = { uid ->
                showNfcDialog = false
                assignNfc(uid)
            },
        )
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun AdminSetupScreen(
    platformContext: PlatformContext,
    venues: List<VenueEntity>,
    onCreateAdminGuest: (Guest, (Boolean, Guest?, String?) -> Unit) -> Unit,
    onCreateAdminVolunteer: (Volunteer, (Boolean, Volunteer?, String?) -> Unit) -> Unit,
    onAssignNfcUid: (AdminType, String, String) -> Unit,
    onComplete: () -> Unit,
    onSkip: () -> Unit,
) {
    Scaffold(
        topBar = {
            com.eventmanager.app.ui.components.PageHeader(
                title = stringResource(Res.string.admin_setup_title),
                modifier = Modifier.windowInsetsPadding(TopAppBarDefaults.windowInsets),
                actions = {
                    TextButton(onClick = onSkip) {
                        Text(stringResource(Res.string.admin_setup_btn_skip))
                    }
                },
            )
        },
    ) { padding ->
        AdminSetupFlow(
            platformContext = platformContext,
            venues = venues,
            onCreateAdminGuest = onCreateAdminGuest,
            onCreateAdminVolunteer = onCreateAdminVolunteer,
            onAssignNfcUid = onAssignNfcUid,
            onComplete = onComplete,
            onSkip = onSkip,
            allowSkip = true,
            modifier = Modifier.fillMaxSize().padding(padding).padding(horizontal = 24.dp),
        )
    }
}

@Composable
fun NoAdminRecoveryDialog(
    platformContext: PlatformContext,
    venues: List<VenueEntity>,
    onCreateAdminGuest: (Guest, (Boolean, Guest?, String?) -> Unit) -> Unit,
    onCreateAdminVolunteer: (Volunteer, (Boolean, Volunteer?, String?) -> Unit) -> Unit,
    onUpdateAdminGuest: (Guest, (Boolean, Guest?, String?) -> Unit) -> Unit,
    onUpdateAdminVolunteer: (Volunteer, (Boolean, Volunteer?, String?) -> Unit) -> Unit,
    onAssignNfcUid: (AdminType, String, String) -> Unit,
    onComplete: () -> Unit,
    onDismiss: () -> Unit,
) {
    Box(
        modifier = Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.45f)),
    ) {
        Surface(
            shape = RoundedCornerShape(16.dp),
            tonalElevation = 6.dp,
            modifier = Modifier
                .align(Alignment.Center)
                .fillMaxWidth(0.96f)
                .fillMaxHeight(0.94f),
        ) {
            Column(Modifier.fillMaxSize().padding(horizontal = 20.dp, vertical = 12.dp)) {
                Row(
                    modifier = Modifier.fillMaxWidth(),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(
                        Icons.Default.Shield,
                        contentDescription = null,
                        tint = MaterialTheme.colorScheme.primary,
                    )
                    Spacer(Modifier.width(12.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(Res.string.no_admin_recovery_title),
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.Bold,
                        )
                        Text(
                            stringResource(Res.string.no_admin_recovery_description),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                    }
                }
                HorizontalDivider(Modifier.padding(vertical = 8.dp))
                AdminSetupFlow(
                    platformContext = platformContext,
                    venues = venues,
                    onCreateAdminGuest = onCreateAdminGuest,
                    onCreateAdminVolunteer = onCreateAdminVolunteer,
                    onAssignNfcUid = onAssignNfcUid,
                    onComplete = onComplete,
                    allowSkip = false,
                    showIntroWarning = false,
                    skipIntro = true,
                    useInlineNfcCapture = true,
                    onRequestDismiss = onDismiss,
                    onUpdateAdminGuest = onUpdateAdminGuest,
                    onUpdateAdminVolunteer = onUpdateAdminVolunteer,
                    autoCompleteOnNfc = true,
                    modifier = Modifier
                        .weight(1f)
                        .fillMaxWidth(),
                )
            }
        }
    }
}

@Composable private fun IntroPage(showWarning: Boolean) {
    Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(16.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Icon(Icons.Default.Shield, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(Res.string.admin_setup_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold, textAlign = TextAlign.Center)
        Text(stringResource(Res.string.admin_setup_description), style = MaterialTheme.typography.bodyLarge, textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (showWarning) {
            Card(colors = CardDefaults.cardColors(containerColor = MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.4f))) {
                Text(stringResource(Res.string.admin_setup_no_admin_warning), modifier = Modifier.padding(16.dp), style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onErrorContainer)
            }
        }
    }
}

@Composable private fun TypeSelectionPage(onSelectGuest: () -> Unit, onSelectVolunteer: () -> Unit) {
    Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
        Text(stringResource(Res.string.admin_setup_type_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.admin_setup_type_description), color = MaterialTheme.colorScheme.onSurfaceVariant)
        SelectionCard(Icons.Default.Person, stringResource(Res.string.admin_setup_type_guest), stringResource(Res.string.admin_setup_type_guest_desc), onSelectGuest)
        SelectionCard(Icons.Default.Group, stringResource(Res.string.admin_setup_type_volunteer), stringResource(Res.string.admin_setup_type_volunteer_desc), onSelectVolunteer)
    }
}

@Composable private fun SelectionCard(icon: androidx.compose.ui.graphics.vector.ImageVector, title: String, desc: String, onClick: () -> Unit) {
    Card(onClick = onClick, modifier = Modifier.fillMaxWidth()) {
        Row(Modifier.padding(16.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Icon(icon, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(40.dp))
            Column {
                Text(title, fontWeight = FontWeight.SemiBold)
                Text(desc, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminGuestFormPage(
    venues: List<VenueEntity>,
    creating: Boolean,
    error: String?,
    initialGuest: Guest? = null,
    onSubmit: (Guest) -> Unit,
) {
    var name by remember(initialGuest) { mutableStateOf(initialGuest?.name.orEmpty()) }
    var lastNameAbbreviation by remember(initialGuest) { mutableStateOf(initialGuest?.lastNameAbbreviation.orEmpty()) }
    var email by remember(initialGuest) { mutableStateOf(initialGuest?.email.orEmpty()) }
    var phone by remember(initialGuest) { mutableStateOf(initialGuest?.phoneNumber.orEmpty()) }
    var invitations by remember(initialGuest) { mutableStateOf((initialGuest?.invitations ?: 0).toString()) }
    var selectedVenueName by remember(initialGuest, venues) {
        mutableStateOf(initialGuest?.venueName?.takeIf { it.isNotBlank() } ?: venues.firstOrNull()?.name ?: "BOTH")
    }
    var notes by remember(initialGuest) { mutableStateOf(initialGuest?.notes.orEmpty()) }
    var emailError by remember { mutableStateOf<String?>(null) }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.admin_setup_create_guest_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.admin_setup_create_guest_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.guest_name)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = lastNameAbbreviation,
            onValueChange = { lastNameAbbreviation = it.uppercase() },
            label = { Text(stringResource(Res.string.last_name_abbreviation)) },
            placeholder = { Text(stringResource(Res.string.last_name_abbreviation_placeholder)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = email,
            onValueChange = {
                email = it
                emailError = if (it.isBlank()) null else ValidationUtils.getEmailErrorMessage(it)
            },
            label = { Text(stringResource(Res.string.guest_email)) },
            placeholder = { Text(stringResource(Res.string.guest_email_placeholder)) },
            isError = emailError != null,
            supportingText = emailError?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text(stringResource(Res.string.guest_phone_number)) },
            placeholder = { Text(stringResource(Res.string.guest_phone_placeholder)) },
            modifier = Modifier.fillMaxWidth(),
            singleLine = true,
        )
        OutlinedTextField(
            value = invitations,
            onValueChange = { invitations = it.filter { c -> c.isDigit() } },
            label = { Text(stringResource(Res.string.number_of_invitations)) },
            modifier = Modifier.fillMaxWidth(),
        )
        GuestVenueDropdownField(
            venues = venues,
            selectedVenueName = selectedVenueName,
            onVenueSelected = { selectedVenueName = it },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = notes,
            onValueChange = { notes = it },
            label = { Text(stringResource(Res.string.notes)) },
            modifier = Modifier.fillMaxWidth(),
            maxLines = 3,
        )
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                val defaultVenue = venues.firstOrNull { it.isActive }?.name ?: "BOTH"
                onSubmit(
                    (initialGuest ?: Guest(name = "", invitations = 0, venueName = "BOTH")).copy(
                        name = name.trim(),
                        lastNameAbbreviation = lastNameAbbreviation.trim(),
                        email = email.trim(),
                        phoneNumber = phone.trim(),
                        invitations = invitations.toIntOrNull() ?: 0,
                        venueName = selectedVenueName?.ifBlank { defaultVenue } ?: defaultVenue,
                        notes = notes.trim(),
                        isAdmin = true,
                    ),
                )
            },
            enabled = name.isNotBlank() && emailError == null && !creating,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (creating) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
            Text(if (creating) stringResource(Res.string.admin_setup_creating) else stringResource(Res.string.setup_continue))
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun AdminVolunteerFormPage(
    creating: Boolean,
    error: String?,
    initialVolunteer: Volunteer? = null,
    onSubmit: (Volunteer) -> Unit,
) {
    var name by remember(initialVolunteer) { mutableStateOf(initialVolunteer?.name.orEmpty()) }
    var abbreviation by remember(initialVolunteer) { mutableStateOf(initialVolunteer?.lastNameAbbreviation.orEmpty()) }
    var email by remember(initialVolunteer) { mutableStateOf(initialVolunteer?.email.orEmpty()) }
    var phone by remember(initialVolunteer) { mutableStateOf(initialVolunteer?.phoneNumber.orEmpty()) }
    var dateOfBirth by remember(initialVolunteer) {
        mutableStateOf(
            initialVolunteer?.dateOfBirth?.let { ValidationUtils.convertDateToDisplayFormat(it) }.orEmpty(),
        )
    }
    var selectedGender by remember(initialVolunteer) { mutableStateOf(initialVolunteer?.gender ?: Gender.PREFER_NOT_TO_DISCLOSE) }
    var expandedGender by remember { mutableStateOf(false) }
    var emailError by remember { mutableStateOf<String?>(null) }
    var dateError by remember { mutableStateOf<String?>(null) }

    Column(Modifier.verticalScroll(rememberScrollState()), verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Text(stringResource(Res.string.admin_setup_create_volunteer_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.admin_setup_create_volunteer_desc), color = MaterialTheme.colorScheme.onSurfaceVariant)
        OutlinedTextField(
            value = name,
            onValueChange = { name = it },
            label = { Text(stringResource(Res.string.full_name)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = abbreviation,
            onValueChange = { abbreviation = it.uppercase() },
            label = { Text(stringResource(Res.string.last_name_abbreviation)) },
            placeholder = { Text(stringResource(Res.string.last_name_abbreviation_placeholder)) },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = email,
            onValueChange = {
                email = it
                emailError = ValidationUtils.getEmailErrorMessage(it)
            },
            label = { Text(stringResource(Res.string.email)) },
            placeholder = { Text(stringResource(Res.string.email_placeholder)) },
            isError = emailError != null,
            supportingText = emailError?.let { { Text(it) } },
            modifier = Modifier.fillMaxWidth(),
        )
        OutlinedTextField(
            value = phone,
            onValueChange = { phone = it },
            label = { Text(stringResource(Res.string.phone_number)) },
            modifier = Modifier.fillMaxWidth(),
        )
        BirthdayDatePicker(
            dateString = dateOfBirth,
            onDateSelected = {
                dateOfBirth = it
                dateError = ValidationUtils.getDateErrorMessage(it)
            },
            label = { Text(stringResource(Res.string.date_of_birth)) },
            placeholder = { Text(stringResource(Res.string.date_of_birth_placeholder)) },
            isError = dateError != null,
            supportingText = dateError?.let { { Text(it) } },
        )
        ExposedDropdownMenuBox(
            expanded = expandedGender,
            onExpandedChange = { expandedGender = !expandedGender },
            modifier = Modifier.fillMaxWidth(),
        ) {
            Box {
                OutlinedTextField(
                    value = selectedGender?.let { genderDisplayLabel(it) }.orEmpty(),
                    onValueChange = {},
                    readOnly = true,
                    label = { Text(stringResource(Res.string.gender)) },
                    placeholder = { Text(stringResource(Res.string.select_gender)) },
                    trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedGender) },
                    modifier = Modifier.fillMaxWidth().menuAnchor(),
                )
                AdminDropdownTapArea(expanded = expandedGender) { expandedGender = !expandedGender }
            }
            ExposedDropdownMenu(
                expanded = expandedGender,
                onDismissRequest = { expandedGender = false },
            ) {
                Gender.values().forEach { gender ->
                    DropdownMenuItem(
                        text = { Text(genderDisplayLabel(gender)) },
                        onClick = {
                            selectedGender = gender
                            expandedGender = false
                        },
                    )
                }
            }
        }
        error?.let { Text(it, color = MaterialTheme.colorScheme.error) }
        Button(
            onClick = {
                val storageDate = ValidationUtils.convertDateToStorageFormat(dateOfBirth) ?: dateOfBirth
                onSubmit(
                    (initialVolunteer ?: Volunteer(name = "", lastNameAbbreviation = "", email = "", phoneNumber = "")).copy(
                        name = name.trim(),
                        lastNameAbbreviation = abbreviation.trim(),
                        email = email.trim(),
                        phoneNumber = phone.trim(),
                        dateOfBirth = storageDate,
                        gender = selectedGender,
                        currentRank = initialVolunteer?.currentRank ?: VolunteerRank.NOVA,
                        isAdmin = true,
                    ),
                )
            },
            enabled = name.isNotBlank() &&
                abbreviation.isNotBlank() &&
                email.isNotBlank() &&
                phone.isNotBlank() &&
                dateOfBirth.isNotBlank() &&
                emailError == null &&
                dateError == null &&
                !creating,
            modifier = Modifier.fillMaxWidth(),
        ) {
            if (creating) { CircularProgressIndicator(Modifier.size(20.dp), strokeWidth = 2.dp); Spacer(Modifier.width(8.dp)) }
            Text(if (creating) stringResource(Res.string.admin_setup_creating) else stringResource(Res.string.setup_continue))
        }
    }
}

@Composable private fun QrDisplayPage(
    platformContext: PlatformContext,
    profile: CreatedAdminProfile,
    onAssignNfc: () -> Unit,
    onContinue: () -> Unit,
    canContinue: Boolean,
) {
    val payload = profile.qrPayload
    val qrBitmap = remember(payload) { payload.takeIf { it.isNotBlank() }?.let { QRCodeUtils.generateQrImageBitmap(it, 512) } }
    val shareTitle = stringResource(Res.string.admin_setup_qr_title)
    Column(
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(16.dp),
        modifier = Modifier.verticalScroll(rememberScrollState()),
    ) {
        Text(stringResource(Res.string.admin_setup_qr_title), style = MaterialTheme.typography.titleLarge, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.admin_setup_qr_description), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
        if (qrBitmap != null) {
            Image(bitmap = qrBitmap, contentDescription = stringResource(Res.string.admin_setup_qr_title), modifier = Modifier.size(240.dp).clip(RoundedCornerShape(12.dp)))
        } else {
            Text(
                stringResource(Res.string.admin_setup_qr_unavailable),
                color = MaterialTheme.colorScheme.error,
                textAlign = TextAlign.Center,
            )
        }
        Text(profile.displayName, fontWeight = FontWeight.SemiBold)
        if (payload.isNotBlank()) {
            Text(
                payload,
                style = MaterialTheme.typography.labelSmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            OutlinedButton(
                onClick = {
                    ProfileQrShareBridge.shareProfileQrCode(
                        platformContext = platformContext,
                        qrPayload = payload,
                        fileName = "admin_qr_${payload.take(12)}.png",
                        title = shareTitle,
                    )
                },
                modifier = Modifier.fillMaxWidth(),
            ) {
                Icon(Icons.Default.Share, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.share_qr_code))
            }
        }
        if (profile.nfcUid.isNotBlank()) {
            NfcUidInfoRow(uid = profile.nfcUid, isPhone = true, modifier = Modifier.fillMaxWidth())
        } else {
            OutlinedButton(onClick = onAssignNfc, modifier = Modifier.fillMaxWidth()) {
                Icon(Icons.Default.Nfc, contentDescription = null)
                Spacer(Modifier.width(8.dp))
                Text(stringResource(Res.string.admin_setup_use_nfc))
            }
        }
        Text(
            stringResource(Res.string.admin_setup_qr_next_step_hint),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            textAlign = TextAlign.Center,
        )
        Button(onClick = onContinue, enabled = canContinue, modifier = Modifier.fillMaxWidth()) {
            Text(stringResource(Res.string.admin_setup_done))
        }
    }
}

@Composable private fun DonePage(adminName: String) {
    Column(horizontalAlignment = Alignment.CenterHorizontally, verticalArrangement = Arrangement.spacedBy(16.dp), modifier = Modifier.fillMaxWidth()) {
        Icon(Icons.Default.CheckCircle, contentDescription = null, modifier = Modifier.size(64.dp), tint = MaterialTheme.colorScheme.primary)
        Text(stringResource(Res.string.admin_setup_done_title), style = MaterialTheme.typography.headlineSmall, fontWeight = FontWeight.Bold)
        Text(stringResource(Res.string.admin_setup_created_line, adminName), textAlign = TextAlign.Center)
        Text(stringResource(Res.string.admin_setup_done_message, adminName), textAlign = TextAlign.Center, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

fun institutionHasLocalAdmin(guests: List<Guest>, volunteers: List<Volunteer>): Boolean =
    guests.any { it.isAdmin } || volunteers.any { it.isAdmin }
