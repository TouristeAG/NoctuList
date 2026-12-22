package com.eventmanager.app.ui.screens

import com.eventmanager.app.portal.PortalGrantResult
import com.eventmanager.app.ui.components.AddVolunteerChoiceDialog
import com.eventmanager.app.ui.components.PortalAccessToggleRow
import com.eventmanager.app.ui.components.PortalGrantResultDialog
import com.eventmanager.app.ui.components.VolunteerSignupLinkDialog
import com.eventmanager.app.ui.components.rememberVolunteerPortalEnabled
import kotlinx.coroutines.launch
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.PersonAdd
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.filled.Circle
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.automirrored.filled.ArrowForward
import androidx.compose.material3.*
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.foundation.shape.RoundedCornerShape
import com.eventmanager.app.ui.components.VolunteerDetailPanel
import com.eventmanager.app.ui.components.ProfilePhotoFormPicker
import com.eventmanager.app.ui.components.rememberProfilePhotosUploadEnabled
import com.eventmanager.app.ui.components.genderDisplayLabel
import com.eventmanager.app.ui.components.BirthdayDatePicker
import com.eventmanager.app.ui.components.DeleteVolunteerDialog
import com.eventmanager.app.ui.components.fullScreenDialogProperties
import com.eventmanager.app.data.models.*
import com.eventmanager.app.onboarding.VolunteerDraft
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.utils.VolunteerActivityManager
import com.eventmanager.app.ui.components.SearchBarWithFilter
import com.eventmanager.app.utils.ValidationUtils
import com.eventmanager.app.ui.utils.*
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel

@OptIn(ExperimentalMaterial3Api::class, ExperimentalFoundationApi::class)
@Composable
fun VolunteerScreen(
    volunteers: List<Volunteer>,
    volunteerJobs: List<Job>,
    venues: List<VenueEntity>,
    onAddVolunteer: (Volunteer, ByteArray?) -> Unit,
    onUpdateVolunteer: (Volunteer) -> Unit,
    onDeleteVolunteer: (Volunteer, Boolean) -> Unit,
    jobTypeConfigs: List<JobTypeConfig> = emptyList(),
    onConfirmFutureEntry: ((Job, Int) -> Unit)? = null,
    scrollBehavior: String = SettingsManager.FULL_SCROLL,
    viewModel: EventManagerViewModel? = null
) {
    val platformContext = LocalPlatformContext.current
    val settingsManager = remember(platformContext) { SettingsManager(platformContext) }
    val currencyCode = remember { settingsManager.getCurrencyCode() }
    val accountTransfers = viewModel?.accountTransfers?.collectAsState()?.value ?: emptyList()
    val accountBalances = viewModel?.accountBalances?.collectAsState()?.value ?: emptyMap()
    var showAddDialog by remember { mutableStateOf(false) }
    val portalEnabled = rememberVolunteerPortalEnabled(viewModel)
    val portalAutoAccess = viewModel?.volunteerPortalAutoAccess?.collectAsState()?.value == true
    val portalSignupAvailable = portalEnabled && viewModel?.isVolunteerSignupLinkAvailable() == true
    var showAddChoice by remember { mutableStateOf(false) }
    var showSignupLink by remember { mutableStateOf(false) }
    // « Comptes à valider »: only in the admin area, and only while a request waits.
    val reviewVisible = viewModel?.signupReviewVisible?.collectAsState()?.value == true
    val signupForms = viewModel?.signupForms?.collectAsState()?.value.orEmpty()
    val reviewCount = if (reviewVisible) com.eventmanager.app.portal.reviewQueue(signupForms).size else 0
    var showReviewList by remember { mutableStateOf(false) }
    var portalGrant by remember { mutableStateOf<Pair<Volunteer, PortalGrantResult>?>(null) }
    val portalScope = rememberCoroutineScope()
    var showEditDialog by remember { mutableStateOf<Volunteer?>(null) }
    var showDetailPanel by remember { mutableStateOf<Volunteer?>(null) }
    var showDeleteDialog by remember { mutableStateOf<Volunteer?>(null) }
    val isCompact = isCompactScreen()

    // Same calculation as the Shifts page: ranks, event days and the animations setting.
    val offsetHours = remember(settingsManager) { settingsManager.getDateChangeOffsetHours() }
    val refreshNonce = com.eventmanager.app.ui.platform.AppAppearanceState.refreshNonce
    val motion = remember(settingsManager, refreshNonce) { settingsManager.isPageAnimationsEnabled() }
    val languageTag = com.eventmanager.app.ui.platform.LocalAppLocale.current
    com.eventmanager.app.ui.screens.shifts.ShiftsLocale.current = remember(languageTag) {
        languageTag.takeIf { it.isNotBlank() }?.let { java.util.Locale.forLanguageTag(it) } ?: java.util.Locale.getDefault()
    }
    val listModel = remember(volunteers, volunteerJobs, jobTypeConfigs, venues, offsetHours, accountBalances, portalEnabled) {
        val data = com.eventmanager.app.ui.screens.shifts.ShiftsData(volunteerJobs, volunteers, jobTypeConfigs, venues, offsetHours)
        val balances = volunteers.associate { v ->
            v.id to (accountBalances[AccountHolderKey(AccountHolderType.VOLUNTEER, v.id)]
                ?: viewModel?.getVolunteerAccountBalance(v.id)
                ?: 0.0)
        }
        com.eventmanager.app.ui.screens.volunteers.VolunteersModel(data, balances, portalFeature = portalEnabled)
    }

    // The page draws no background of its own: the admin area's animated background shows through.
    CompositionLocalProvider(com.eventmanager.app.ui.screens.shifts.LocalShiftsMotion provides motion) {
        androidx.compose.runtime.key(languageTag) {
            com.eventmanager.app.ui.screens.volunteers.VolunteersList(
                model = listModel,
                currencyCode = currencyCode,
                pending = { phone ->
                    if (viewModel != null || reviewCount > 0) {
                        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                            if (reviewCount > 0) {
                                com.eventmanager.app.ui.components.SignupReviewRow(count = reviewCount, onClick = { showReviewList = true })
                            }
                            if (viewModel != null) {
                                com.eventmanager.app.ui.components.settings.certificate.CertificateReviewCard(viewModel, isPhone = phone)
                            }
                        }
                    }
                },
                onOpen = { showDetailPanel = it },
                onAdd = { showAddDialog = true },
                onSendForm = if (portalSignupAvailable) ({ showSignupLink = true }) else null,
            )
        }
    }

    if (showAddChoice) {
        AddVolunteerChoiceDialog(
            onFillIn = {
                showAddChoice = false
                showAddDialog = true
            },
            onSendForm = {
                showAddChoice = false
                showSignupLink = true
            },
            onDismiss = { showAddChoice = false },
        )
    }

    if (showReviewList && viewModel != null && reviewVisible) {
        com.eventmanager.app.ui.components.SignupReviewListDialog(
            viewModel = viewModel,
            compact = isCompact,
            onDismiss = { showReviewList = false },
        )
    }

    if (showSignupLink && viewModel != null) {
        VolunteerSignupLinkDialog(viewModel = viewModel, onDismiss = { showSignupLink = false })
    }

    portalGrant?.let { (volunteer, result) ->
        PortalGrantResultDialog(viewModel, volunteer, result, onDismiss = { portalGrant = null })
    }

    // Add Volunteer Dialog
    if (showAddDialog) {
        AddVolunteerDialog(
            onDismiss = { showAddDialog = false },
            profilePhotosEnabled = rememberProfilePhotosUploadEnabled(viewModel),
            portalAccessAvailable = portalEnabled && viewModel != null,
            portalAccessAlways = portalAutoAccess,
            onConfirm = { name, abbreviation, email, phone, dateOfBirth, gender, photo, createPortalAccess ->
                val newVolunteer = Volunteer(
                    name = name,
                    lastNameAbbreviation = abbreviation,
                    email = email,
                    phoneNumber = phone,
                    dateOfBirth = dateOfBirth,
                    gender = gender
                )
                if (createPortalAccess && viewModel != null) {
                    portalScope.launch {
                        val result = viewModel.addVolunteerWithPortalAccess(newVolunteer, photo)
                        portalGrant = newVolunteer to result
                    }
                } else {
                    onAddVolunteer(newVolunteer, photo)
                }
                showAddDialog = false
            }
        )
    }
    
    // Edit Volunteer Dialog
    showEditDialog?.let { volunteer ->
        EditVolunteerDialog(
            volunteer = volunteer,
            onDismiss = { showEditDialog = null },
            viewModel = viewModel,
            onConfirm = { updatedVolunteer ->
                onUpdateVolunteer(updatedVolunteer)
                showEditDialog = null
            }
        )
    }
    
    // Volunteer Detail Panel
    if (showDetailPanel != null) {
        // Memoize filtered jobs to prevent unnecessary recompositions
        val filteredJobsForVolunteer = remember(showDetailPanel?.id, volunteerJobs) {
            volunteerJobs.filter { it.volunteerId == showDetailPanel?.id }
        }
        Dialog(
            onDismissRequest = { showDetailPanel = null },
            properties = fullScreenDialogProperties(),
        ) {
            DialogWindowFollowsScreenSize()
            Box(
                modifier = Modifier
                    .fillMaxSize()
                    .padding(getProfileDialogScreenEdgeInset())
            ) {
                VolunteerDetailPanel(
                    modifier = Modifier.fillMaxSize(),
                    volunteer = showDetailPanel!!,
                    volunteerJobs = filteredJobsForVolunteer,
                    venues = venues,
                    jobTypeConfigs = jobTypeConfigs,
                    onConfirmFutureEntry = onConfirmFutureEntry,
                    onEdit = { volunteer ->
                        showDetailPanel = null
                        showEditDialog = volunteer
                    },
                    onAssignNfcUid = { volunteer, uid ->
                        onUpdateVolunteer(
                            volunteer.copy(
                                nfcCardUid = uid,
                                lastModified = System.currentTimeMillis()
                            )
                        )
                        showDetailPanel = volunteer.copy(nfcCardUid = uid)
                    },
                    onDelete = { volunteer ->
                        showDetailPanel = null
                        showDeleteDialog = volunteer
                    },
                    onClose = { showDetailPanel = null },
                    accountBalance = accountBalances[AccountHolderKey(AccountHolderType.VOLUNTEER, showDetailPanel!!.id)]
                        ?: viewModel?.getVolunteerAccountBalance(showDetailPanel!!.id)
                        ?: 0.0,
                    currencyCode = currencyCode,
                    recentTransfers = accountTransfers.filter {
                        it.holderType == AccountHolderType.VOLUNTEER && it.holderId == showDetailPanel!!.id
                    },
                    onManualAccountAdjust = if (viewModel != null) { amount, note ->
                        viewModel.applyManualAccountAdjustment(
                            AccountHolderType.VOLUNTEER,
                            showDetailPanel!!.id,
                            showDetailPanel!!.name,
                            amount,
                            note
                        )
                    } else null,
                    viewModel = viewModel
                )
            }
        }
    }
    
    // Delete Volunteer Dialog
    showDeleteDialog?.let { volunteerToDelete ->
        val shiftCount = remember(volunteerToDelete.id, volunteerJobs) {
            volunteerJobs.count { it.volunteerId == volunteerToDelete.id }
        }
        
        DeleteVolunteerDialog(
            volunteer = volunteerToDelete,
            shiftCount = shiftCount,
            onConfirm = { deleteShifts ->
                onDeleteVolunteer(volunteerToDelete, deleteShifts)
                showDeleteDialog = null
            },
            onDismiss = { showDeleteDialog = null }
        )
    }
}

@Composable
fun VolunteerCard(
    volunteer: Volunteer,
    onClick: (Volunteer) -> Unit,
    accountBalance: Double = 0.0,
    currencyCode: String = "CHF",
    isActive: Boolean = VolunteerActivityManager.isVolunteerActive(volunteer),
    modifier: Modifier = Modifier
) {
    val platformContext = LocalPlatformContext.current
    val isCompact = isCompactScreen()
    val responsivePadding = getResponsiveCardPadding()
    
    Card(
        modifier = modifier
            .fillMaxWidth()
            .clickable { onClick(volunteer) },
        elevation = CardDefaults.cardElevation(defaultElevation = getResponsiveCardElevation())
    ) {
        Column(
            modifier = Modifier.padding(responsivePadding)
        ) {
            // Header with volunteer info
            Row(
                modifier = Modifier.fillMaxWidth(),
                verticalAlignment = Alignment.Top
            ) {
                Column(
                    modifier = Modifier.weight(1f)
                ) {
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        Text(
                            text = volunteer.name,
                            style = getResponsiveTitleTypography(),
                            fontWeight = FontWeight.Bold
                        )
                        
                        // Activity indicator
                        Icon(
                            Icons.Default.Circle,
                            contentDescription = if (isActive) stringResource(Res.string.active_status) else stringResource(Res.string.inactive_status),
                            modifier = Modifier.size(12.dp),
                            tint = if (isActive) Color(0xFF4CAF50) else Color(0xFF9E9E9E)
                        )
                    }
                    
                    Text(
                        text = "${volunteer.lastNameAbbreviation} • ${volunteer.email}",
                        style = getResponsiveBodyTypography(),
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    Text(
                        text = volunteer.phoneNumber,
                        style = if (isCompact) MaterialTheme.typography.labelMedium else MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant
                    )
                    
                    // Activity status text
                    Text(
                        text = if (isActive) stringResource(Res.string.active_status) else stringResource(Res.string.inactive_status),
                        style = if (isCompact) MaterialTheme.typography.labelSmall else MaterialTheme.typography.bodySmall,
                        color = if (isActive) Color(0xFF4CAF50) else Color(0xFF9E9E9E)
                    )
                    Text(
                        text = "${stringResource(Res.string.account_amount_label)}: ${formatMoney(accountBalance, currencyCode)}",
                        style = MaterialTheme.typography.bodySmall,
                        fontWeight = FontWeight.Medium,
                        color = if (accountBalance < 0) {
                            MaterialTheme.colorScheme.error
                        } else {
                            MaterialTheme.colorScheme.primary
                        }
                    )
                }
                
                // Click indicator
                Icon(
                    Icons.AutoMirrored.Filled.ArrowForward,
                    contentDescription = stringResource(Res.string.view_details),
                    modifier = Modifier.size(20.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        }
    }
}

@Composable
fun AddVolunteerDialog(
    onDismiss: () -> Unit,
    onConfirm: (String, String, String, String, String, Gender?, ByteArray?, Boolean) -> Unit,
    profilePhotosEnabled: Boolean = false,
    portalAccessAvailable: Boolean = false,
    /** Team setting "open access for every new volunteer": no switch, access always opened. */
    portalAccessAlways: Boolean = false,
    /** Values the window opens with (« Créer à la main » from an Intégration card); a blank one stays empty. */
    initial: VolunteerDraft? = null,
) {
    val platformContext = LocalPlatformContext.current
    var name by remember { mutableStateOf(initial?.firstName.orEmpty()) }
    var abbreviation by remember { mutableStateOf(initial?.lastName.orEmpty().uppercase()) }
    var email by remember { mutableStateOf(initial?.email.orEmpty()) }
    var phone by remember { mutableStateOf(initial?.phone.orEmpty()) }
    var dateOfBirth by remember { mutableStateOf(ValidationUtils.convertDateToDisplayFormat(initial?.dateOfBirthIso.orEmpty())) }
    var selectedGender by remember { mutableStateOf(initial?.gender) }
    var expandedGender by remember { mutableStateOf(false) }
    var pendingPhotoBytes by remember { mutableStateOf<ByteArray?>(null) }
    var createPortalAccess by remember { mutableStateOf(portalAccessAvailable) }
    
    // Validation states; prefilled values are checked as if typed.
    var emailError by remember { mutableStateOf(email.takeIf { it.isNotBlank() }?.let { ValidationUtils.getEmailErrorMessage(it) }) }
    var dateError by remember { mutableStateOf(dateOfBirth.takeIf { it.isNotBlank() }?.let { ValidationUtils.getDateErrorMessage(it) }) }

    val isCompact = isCompactScreen()
    val scrollState = rememberScrollState()
    val isTabletDevice = isTablet()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        DialogWindowFollowsScreenSize()
        Box(
            modifier = Modifier
                .then(
                    if (isTabletDevice) {
                        Modifier
                            .fillMaxSize()
                            .padding(getTabletDialogScreenEdgeInset())
                    } else {
                        Modifier
                            .fillMaxWidth(0.92f)
                            .fillMaxHeight(0.9f)
                            .padding(16.dp)
                    }
                )
        ) {
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isCompact) stringResource(Res.string.add_volunteer) else stringResource(Res.string.add_new_volunteer),
                            style = if (isTabletDevice) getTabletConstrainedTitleTypography() else getResponsiveTypography(),
                            fontWeight = FontWeight.Bold
                        )
                        
                        IconButton(onClick = onDismiss) {
                            Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                        }
                    }
                    
                    // Scrollable Content
                    Column(
                        modifier = Modifier
                            .weight(1f)
                            .verticalScroll(scrollState)
                            .padding(horizontal = 16.dp),
                        verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp)
                    ) {
                        OutlinedTextField(
                            value = name,
                            onValueChange = { name = it },
                            label = { Text(stringResource(Res.string.full_name)) },
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = abbreviation,
                            onValueChange = { abbreviation = it.uppercase() },
                            label = { Text(stringResource(Res.string.last_name_abbreviation)) },
                            modifier = Modifier.fillMaxWidth(),
                            placeholder = { Text(stringResource(Res.string.last_name_abbreviation_placeholder)) }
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
                            modifier = Modifier.fillMaxWidth()
                        )

                        OutlinedTextField(
                            value = phone,
                            onValueChange = { phone = it },
                            label = { Text(stringResource(Res.string.phone_number)) },
                            modifier = Modifier.fillMaxWidth()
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
                            supportingText = dateError?.let { { Text(it) } }
                        )

                        // Gender Dropdown
                        @OptIn(ExperimentalMaterial3Api::class)
                        ExposedDropdownMenuBox(
                            expanded = expandedGender,
                            onExpandedChange = { expandedGender = !expandedGender },
                            modifier = Modifier.fillMaxWidth()
                        ) {
                            OutlinedTextField(
                                value = selectedGender?.let { genderDisplayLabel(it) } ?: "",
                                onValueChange = { },
                                readOnly = true,
                                label = { Text(stringResource(Res.string.gender)) },
                                placeholder = { Text(stringResource(Res.string.select_gender)) },
                                trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedGender) },
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .menuAnchor()
                            )
                            
                            ExposedDropdownMenu(
                                expanded = expandedGender,
                                onDismissRequest = { expandedGender = false }
                            ) {
                                Gender.values().forEach { gender ->
                                    DropdownMenuItem(
                                        text = { Text(genderDisplayLabel(gender)) },
                                        onClick = {
                                            selectedGender = gender
                                            expandedGender = false
                                        }
                                    )
                                }
                            }
                        }

                        ProfilePhotoFormPicker(
                            enabled = profilePhotosEnabled,
                            currentUrl = "",
                            name = name,
                            pendingBytes = pendingPhotoBytes,
                            onPicked = { pendingPhotoBytes = it },
                            onClearPending = { pendingPhotoBytes = null },
                        )

                        if (portalAccessAvailable && !portalAccessAlways) {
                            PortalAccessToggleRow(
                                checked = createPortalAccess,
                                onCheckedChange = { createPortalAccess = it },
                                enabled = true,
                            )
                        }
                    }
                    
                    // Action Buttons
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.spacedBy(8.dp)
                    ) {
                        OutlinedButton(
                            onClick = onDismiss,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(Res.string.cancel))
                        }
                        
                        Button(
                            onClick = { 
                                val storageDate = ValidationUtils.convertDateToStorageFormat(dateOfBirth) ?: dateOfBirth
                                onConfirm(name, abbreviation, email, phone, storageDate, selectedGender, pendingPhotoBytes, portalAccessAvailable && (portalAccessAlways || createPortalAccess)) 
                            },
                            enabled = name.isNotBlank() && abbreviation.isNotBlank() && 
                                     email.isNotBlank() && phone.isNotBlank() && dateOfBirth.isNotBlank() &&
                                     emailError == null && dateError == null,
                            modifier = Modifier.weight(1f)
                        ) {
                            Text(stringResource(Res.string.add_volunteer))
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun EditVolunteerDialog(
    volunteer: Volunteer,
    onDismiss: () -> Unit,
    onConfirm: (Volunteer) -> Unit,
    viewModel: EventManagerViewModel? = null,
) {
    val platformContext = LocalPlatformContext.current
    var name by remember { mutableStateOf(volunteer.name) }
    var abbreviation by remember { mutableStateOf(volunteer.lastNameAbbreviation) }
    var email by remember { mutableStateOf(volunteer.email) }
    var phone by remember { mutableStateOf(volunteer.phoneNumber) }
    var dateOfBirth by remember { mutableStateOf(ValidationUtils.convertDateToDisplayFormat(volunteer.dateOfBirth)) }
    var selectedGender by remember { mutableStateOf(volunteer.gender) }
    var expandedGender by remember { mutableStateOf(false) }
    var pendingPhotoBytes by remember { mutableStateOf<ByteArray?>(null) }
    
    // Validation states
    var emailError by remember { mutableStateOf<String?>(null) }
    var dateError by remember { mutableStateOf<String?>(null) }

    val isCompact = isCompactScreen()
    val scrollState = rememberScrollState()
    val isTabletDevice = isTablet()

    Dialog(
        onDismissRequest = onDismiss,
        properties = DialogProperties(
            usePlatformDefaultWidth = false
        )
    ) {
        DialogWindowFollowsScreenSize()
        Box(
            modifier = Modifier
                .then(
                    if (isTabletDevice) {
                        Modifier
                            .fillMaxSize()
                            .padding(getTabletDialogScreenEdgeInset())
                    } else {
                        Modifier
                            .fillMaxWidth(0.92f)
                            .fillMaxHeight(0.9f)
                            .padding(16.dp)
                    }
                )
        ) {
            Card(
                modifier = Modifier.fillMaxSize(),
                shape = RoundedCornerShape(16.dp)
            ) {
                Column(
                    modifier = Modifier.fillMaxSize()
                ) {
                    // Header
                    Row(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(16.dp),
                        horizontalArrangement = Arrangement.SpaceBetween,
                        verticalAlignment = Alignment.CenterVertically
                    ) {
                        Text(
                            text = if (isCompact) stringResource(Res.string.edit_volunteer) else stringResource(Res.string.edit_volunteer_details),
                        style = if (isTabletDevice) getTabletConstrainedTitleTypography() else getResponsiveTypography(),
                        fontWeight = FontWeight.Bold
                    )
                    
                    IconButton(onClick = onDismiss) {
                        Icon(Icons.Default.Close, contentDescription = stringResource(Res.string.close))
                    }
                }
                
                // Scrollable Content
                Column(
                    modifier = Modifier
                        .weight(1f)
                        .verticalScroll(scrollState)
                        .padding(horizontal = 16.dp),
                    verticalArrangement = Arrangement.spacedBy(if (isCompact) 8.dp else 12.dp)
                ) {
                    OutlinedTextField(
                        value = name,
                        onValueChange = { name = it },
                        label = { Text(stringResource(Res.string.full_name)) },
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = abbreviation,
                        onValueChange = { abbreviation = it.uppercase() },
                        label = { Text(stringResource(Res.string.last_name_abbreviation)) },
                        modifier = Modifier.fillMaxWidth(),
                        placeholder = { Text(stringResource(Res.string.last_name_abbreviation_placeholder)) }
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
                        modifier = Modifier.fillMaxWidth()
                    )

                    OutlinedTextField(
                        value = phone,
                        onValueChange = { phone = it },
                        label = { Text(stringResource(Res.string.phone_number)) },
                        modifier = Modifier.fillMaxWidth()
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
                        supportingText = dateError?.let { { Text(it) } }
                    )

                    // Gender Dropdown
                    @OptIn(ExperimentalMaterial3Api::class)
                    ExposedDropdownMenuBox(
                        expanded = expandedGender,
                        onExpandedChange = { expandedGender = !expandedGender },
                        modifier = Modifier.fillMaxWidth()
                    ) {
                        OutlinedTextField(
                            value = selectedGender?.let { genderDisplayLabel(it) } ?: "",
                            onValueChange = { },
                            readOnly = true,
                            label = { Text(stringResource(Res.string.gender)) },
                            placeholder = { Text(stringResource(Res.string.select_gender)) },
                            trailingIcon = { ExposedDropdownMenuDefaults.TrailingIcon(expanded = expandedGender) },
                            modifier = Modifier
                                .fillMaxWidth()
                                .menuAnchor()
                        )
                        
                        ExposedDropdownMenu(
                            expanded = expandedGender,
                            onDismissRequest = { expandedGender = false }
                        ) {
                            Gender.values().forEach { gender ->
                                DropdownMenuItem(
                                    text = { Text(genderDisplayLabel(gender)) },
                                    onClick = {
                                        selectedGender = gender
                                        expandedGender = false
                                    }
                                )
                            }
                        }
                    }

                    ProfilePhotoFormPicker(
                            enabled = rememberProfilePhotosUploadEnabled(viewModel),
                            currentUrl = volunteer.profilePhotoUrl,
                            currentPath = volunteer.resolvedProfilePhotoPath(),
                            name = name,
                            pendingBytes = pendingPhotoBytes,
                            onPicked = { pendingPhotoBytes = it },
                            onClearPending = { pendingPhotoBytes = null },
                            onRemoveExisting = { viewModel?.removeProfilePhotoForVolunteer(volunteer) },
                    )
                }
                    
                // Action Buttons
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(16.dp),
                    horizontalArrangement = Arrangement.spacedBy(8.dp)
                ) {
                    OutlinedButton(
                        onClick = onDismiss,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.cancel))
                    }
                    
                    Button(
                        onClick = { 
                            val storageDate = ValidationUtils.convertDateToStorageFormat(dateOfBirth) ?: dateOfBirth
                            val updatedVolunteer = volunteer.copy(
                                name = name,
                                lastNameAbbreviation = abbreviation,
                                email = email,
                                phoneNumber = phone,
                                dateOfBirth = storageDate,
                                gender = selectedGender
                            )
                            onConfirm(updatedVolunteer)
                            pendingPhotoBytes?.let { viewModel?.uploadProfilePhotoForVolunteer(updatedVolunteer, it) }
                        },
                        enabled = name.isNotBlank() && abbreviation.isNotBlank() && 
                                 email.isNotBlank() && phone.isNotBlank() && dateOfBirth.isNotBlank() &&
                                 emailError == null && dateError == null,
                        modifier = Modifier.weight(1f)
                    ) {
                        Text(stringResource(Res.string.update_volunteer))
                    }
                }
                }
            }
        }
    }
}

