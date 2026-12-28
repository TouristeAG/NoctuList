package com.eventmanager.app.ui.screens

import com.eventmanager.app.ui.components.admin.AdminDropdownTapArea
import com.eventmanager.app.portal.PortalGrantResult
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
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.Close
import androidx.compose.material3.*
import androidx.compose.material3.ExposedDropdownMenuBox
import androidx.compose.material3.ExposedDropdownMenuDefaults
import androidx.compose.runtime.*
import androidx.compose.runtime.collectAsState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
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
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors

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
    val accountBalances = viewModel?.accountBalances?.collectAsState()?.value ?: emptyMap()
    var showAddDialog by remember { mutableStateOf(false) }
    val portalEnabled = rememberVolunteerPortalEnabled(viewModel)
    val portalAutoAccess = viewModel?.volunteerPortalAutoAccess?.collectAsState()?.value == true
    val portalSignupAvailable = portalEnabled && viewModel?.isVolunteerSignupLinkAvailable() == true
    var showSignupLink by remember { mutableStateOf(false) }
    // « Comptes à valider »: only in the admin area, and only while a request waits.
    val reviewVisible = viewModel?.signupReviewVisible?.collectAsState()?.value == true
    val signupForms = viewModel?.signupForms?.collectAsState()?.value.orEmpty()
    val reviewCount = if (reviewVisible) com.eventmanager.app.portal.reviewQueue(signupForms).size else 0
    var showReviewList by remember { mutableStateOf(false) }
    var portalGrant by remember { mutableStateOf<Pair<Volunteer, PortalGrantResult>?>(null) }
    val portalScope = rememberCoroutineScope()
    var showDetailPanel by remember { mutableStateOf<Volunteer?>(null) }
    val isCompact = isCompactScreen()

    // Same calculation as the Shifts page: ranks, event days and the animations setting.
    val offsetHours = remember(settingsManager) { settingsManager.getDateChangeOffsetHours() }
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
    com.eventmanager.app.ui.components.admin.ProvideAdminMotion(settingsManager) {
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
        com.eventmanager.app.ui.components.personform.VolunteerAddDialog(
            onDismiss = { showAddDialog = false },
            profilePhotosEnabled = rememberProfilePhotosUploadEnabled(viewModel),
            portalAccessAvailable = portalEnabled && viewModel != null,
            portalAccessAlways = portalAutoAccess,
            onSendSignupForm = if (portalSignupAvailable) ({
                showAddDialog = false
                showSignupLink = true
            }) else null,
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
    
    com.eventmanager.app.ui.components.profile.VolunteerProfileWindow(
        shown = showDetailPanel,
        onShow = { showDetailPanel = it },
        jobs = volunteerJobs,
        venues = venues,
        jobTypeConfigs = jobTypeConfigs,
        currencyCode = currencyCode,
        onUpdateVolunteer = onUpdateVolunteer,
        onDeleteVolunteer = onDeleteVolunteer,
        onConfirmFutureEntry = onConfirmFutureEntry,
        viewModel = viewModel,
    )
}
