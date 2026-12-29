package com.eventmanager.app.ui.components.profile

import com.eventmanager.app.data.models.fullName
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Edit
import androidx.compose.material.icons.filled.Nfc
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Button
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.Gender
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.VenueEntity
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.remote.resolvedProfilePhotoPath
import com.eventmanager.app.data.sync.SettingsManager
import com.eventmanager.app.data.utils.VolunteerActivityManager
import com.eventmanager.app.data.utils.formatMoney
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.profile_last_12_months
import androidx.compose.foundation.layout.BoxWithConstraints
import com.eventmanager.app.data.security.LocalAdminTargetKind
import com.eventmanager.app.data.security.shouldShowLocalAdminRightsSection
import com.eventmanager.app.ui.components.rememberVolunteerPortalEnabled
import com.eventmanager.app.ui.components.portalAccessActions
import com.eventmanager.app.resources.date_of_birth
import com.eventmanager.app.resources.delete
import com.eventmanager.app.resources.edit
import com.eventmanager.app.resources.email
import com.eventmanager.app.resources.female
import com.eventmanager.app.resources.gender
import com.eventmanager.app.resources.male
import com.eventmanager.app.resources.nav_shifts
import com.eventmanager.app.resources.non_binary
import com.eventmanager.app.resources.not_specified
import com.eventmanager.app.resources.other
import com.eventmanager.app.resources.phone
import com.eventmanager.app.resources.prefer_not_to_disclose
import com.eventmanager.app.resources.profile_active
import com.eventmanager.app.resources.profile_add_shift
import com.eventmanager.app.resources.profile_card
import com.eventmanager.app.resources.profile_card_add
import com.eventmanager.app.resources.profile_card_change
import com.eventmanager.app.resources.profile_card_none
import com.eventmanager.app.resources.profile_card_remove_confirm
import com.eventmanager.app.resources.profile_inactive
import com.eventmanager.app.resources.profile_manage
import com.eventmanager.app.resources.profile_months
import com.eventmanager.app.resources.profile_no_shift
import com.eventmanager.app.resources.profile_quick_shift
import com.eventmanager.app.resources.profile_recent_shifts
import com.eventmanager.app.resources.profile_request_photo
import com.eventmanager.app.resources.profile_see_all
import com.eventmanager.app.resources.profile_stat_total
import com.eventmanager.app.resources.profile_tab_access
import com.eventmanager.app.resources.profile_tab_account
import com.eventmanager.app.resources.profile_tab_overview
import com.eventmanager.app.resources.remove
import com.eventmanager.app.resources.volunteers_access_card
import com.eventmanager.app.resources.volunteers_access_portal
import com.eventmanager.app.resources.volunteers_col_credits
import com.eventmanager.app.resources.volunteers_col_last_shift
import com.eventmanager.app.resources.volunteers_col_recent
import com.eventmanager.app.resources.volunteers_never
import com.eventmanager.app.resources.years_old
import com.eventmanager.app.resources.certificate_generate
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.ui.components.AddNfcUidDialog
import com.eventmanager.app.ui.components.ProfilePhotoHeaderAvatar
import com.eventmanager.app.ui.components.rememberLiveVolunteer
import com.eventmanager.app.ui.components.rememberProfilePhotosUploadEnabled
import com.eventmanager.app.ui.components.rememberVolunteerPhotoRequestLauncher
import com.eventmanager.app.ui.components.settings.certificate.CertificateReviewDialog
import com.eventmanager.app.ui.components.settings.certificate.CertificateReviewModel
import com.eventmanager.app.ui.components.settings.certificate.CertificateReviewTarget
import com.eventmanager.app.ui.components.settings.certificate.rememberCertificateReviewActive
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import com.eventmanager.app.ui.components.admin.adminMotionOn
import com.eventmanager.app.ui.components.admin.barEnter
import com.eventmanager.app.ui.components.admin.barExit
import com.eventmanager.app.ui.screens.shifts.MonthBars
import com.eventmanager.app.ui.screens.shifts.RankChip
import com.eventmanager.app.ui.screens.shifts.ShiftEditor
import com.eventmanager.app.ui.screens.shifts.ShiftsAddDialog
import com.eventmanager.app.ui.screens.shifts.ShiftsData
import com.eventmanager.app.ui.screens.shifts.ShiftsLocale
import com.eventmanager.app.ui.screens.shifts.nightShort
import com.eventmanager.app.ui.screens.shifts.rowHighlight
import com.eventmanager.app.ui.screens.shifts.venueLabel
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.material.icons.outlined.Delete
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog

/**
 * The volunteer profile, the same on every device. Platform code keeps only what differs:
 * the QR window and its e-mail sending.
 */
@Composable
fun VolunteerProfile(
    volunteer: Volunteer,
    volunteerJobs: List<Job>,
    venues: List<VenueEntity>,
    jobTypeConfigs: List<JobTypeConfig>,
    onEdit: (Volunteer) -> Unit,
    onAssignNfcUid: (Volunteer, String) -> Unit,
    onDelete: (Volunteer) -> Unit,
    onClose: () -> Unit,
    onConfirmFutureEntry: ((Job, Int) -> Unit)?,
    accountBalance: Double,
    currencyCode: String,
    recentTransfers: List<AccountTransfer>,
    onManualAccountAdjust: ((Double, String) -> Unit)?,
    viewModel: EventManagerViewModel?,
    onShowQr: () -> Unit,
    onSendQr: () -> Unit,
    modifier: Modifier = Modifier,
    initialTab: String = "overview",
) {
    val volunteer = rememberLiveVolunteer(volunteer, viewModel)
    val platformContext = LocalPlatformContext.current
    val settings = remember(platformContext) { SettingsManager(platformContext) }
    val offsetHours = remember(settings) { settings.getDateChangeOffsetHours() }
    val languageTag = com.eventmanager.app.ui.platform.LocalAppLocale.current
    ShiftsLocale.current = remember(languageTag) {
        languageTag.takeIf { it.isNotBlank() }?.let { java.util.Locale.forLanguageTag(it) } ?: java.util.Locale.getDefault()
    }

    // Everyone's shifts when the app has them, so the add window can suggest nights and the rank matches the Shifts page.
    val allJobs = viewModel?.jobs?.collectAsState()?.value
    val allVolunteers = viewModel?.volunteers?.collectAsState()?.value
    val data = remember(allJobs, allVolunteers, volunteerJobs, volunteer, jobTypeConfigs, venues, offsetHours) {
        ShiftsData(
            jobs = allJobs ?: volunteerJobs,
            volunteers = allVolunteers?.takeIf { list -> list.any { it.id == volunteer.id } } ?: listOf(volunteer),
            configs = jobTypeConfigs,
            venues = venues,
            offsetHours = offsetHours,
        )
    }
    val jobs = remember(data, volunteer.id) { data.jobsOf(volunteer.id).sortedByDescending { it.date } }
    val nights = remember(jobs) { jobs.map { data.nightOf(it) } }
    val rank = remember(data, volunteer.id) { data.rankOf(volunteer.id) }
    val active = remember(volunteer, jobs) { VolunteerActivityManager.isVolunteerActive(volunteer, jobs) }
    val benefitStatus = remember(volunteer.id, volunteerJobs, jobTypeConfigs, offsetHours) {
        BenefitCalculator.calculateVolunteerBenefitStatus(volunteer, volunteerJobs, jobTypeConfigs, offsetHours = offsetHours)
    }
    val meetingExcluded = remember(volunteerJobs, jobTypeConfigs, offsetHours) {
        BenefitCalculator.isVolunteerOrionActive(volunteerJobs, jobTypeConfigs, offsetHours = offsetHours)
    }
    val portalOn = rememberVolunteerPortalEnabled(viewModel)
    val portal = remember(viewModel, volunteer, portalOn) { if (portalOn) viewModel?.portalAccessActions(volunteer) else null }
    val admin = if (viewModel != null && shouldShowLocalAdminRightsSection(viewModel.getActiveBackendType(), readOnly = false, guest = null, volunteer = volunteer)) {
        AdminTarget(volunteer.isAdmin, volunteer.fullName, LocalAdminTargetKind.VOLUNTEER, volunteer.id)
    } else null
    val grants = rememberGuestListGrants(viewModel, portal?.holder)
    val invites = rememberInviteOffers(viewModel, portal?.holder)

    var tab by rememberSaveable(volunteer.id) { mutableStateOf(initialTab) }
    var addShift by remember { mutableStateOf(false) }
    var addShiftCompact by remember { mutableStateOf(false) }
    var nfcDialog by remember { mutableStateOf(false) }
    var removeCard by remember { mutableStateOf(false) }
    var certificate by remember { mutableStateOf(false) }

    val photoEnabled = rememberProfilePhotosUploadEnabled(viewModel)
    val requestPhoto = rememberVolunteerPhotoRequestLauncher(viewModel, volunteer)
    val certificateOn = viewModel != null && rememberCertificateReviewActive(viewModel) &&
        remember(volunteer.id, allJobs) { CertificateReviewModel.hasPastJob(volunteer, allJobs ?: volunteerJobs) }

    val facts = buildList {
        if (volunteer.email.isNotBlank()) add(ProfileFact(stringResource(Res.string.email), volunteer.email))
        if (volunteer.phoneNumber.isNotBlank()) add(ProfileFact(stringResource(Res.string.phone), volunteer.phoneNumber))
        birthFact(volunteer.dateOfBirth)?.let { add(it) }
        add(ProfileFact(stringResource(Res.string.gender), genderLabel(volunteer.gender)))
    }

    val menu = buildList {
        if (certificateOn) add(ProfileMenuItem(stringResource(Res.string.certificate_generate)) { certificate = true })
        if (requestPhoto != null) add(ProfileMenuItem(stringResource(Res.string.profile_request_photo), onClick = requestPhoto))
        add(ProfileMenuItem(stringResource(Res.string.delete), destructive = true) { onDelete(volunteer) })
    }

    val tabs = listOf(
        ProfileTab("overview", stringResource(Res.string.profile_tab_overview)) {
            Overview(
                jobs, nights, data, currencyCode, accountBalance,
                benefits = {
                    ProfileBenefits(benefitStatus, volunteerJobs, jobTypeConfigs, offsetHours, meetingExcluded, onConfirmFutureEntry)
                },
                onSeeShifts = { tab = "shifts" },
            )
            AccessSummaryCard(
                hasCard = volunteer.nfcCardUid.isNotBlank(),
                portal = portal?.holder,
                guestListAccess = guestListAccessText(grants, invites).takeIf { portal?.holder?.portalUiState == PortalUiState.ACTIVE },
                admin = admin,
                onManage = { tab = "access" },
            )
        },
        ProfileTab("shifts", stringResource(Res.string.nav_shifts)) {
            ShiftsTab(volunteer, jobs, data, onUpdate = { viewModel?.updateJob(it) }, canEdit = viewModel != null)
        },
        ProfileTab("account", stringResource(Res.string.profile_tab_account)) {
            ProfileAccountTab(accountBalance, currencyCode, recentTransfers, onManualAccountAdjust, viewModel)
        },
        ProfileTab("access", stringResource(Res.string.profile_tab_access)) {
            ProfileAccessTab(
                nfcUid = volunteer.nfcCardUid,
                onChangeCard = { nfcDialog = true },
                onRemoveCard = { removeCard = true },
                viewModel = viewModel,
                portal = portal,
                admin = admin,
            )
        },
    )

    ProfileLayout(
        name = volunteer.fullName,
        avatar = { size ->
            ProfilePhotoHeaderAvatar(
                name = volunteer.name,
                photoUrl = volunteer.profilePhotoUrl,
                photoPath = volunteer.resolvedProfilePhotoPath(),
                size = size,
                canExport = true,
                canManage = photoEnabled,
                fullQuality = true,
                onUpload = { bytes -> viewModel?.uploadProfilePhotoForVolunteer(volunteer, bytes) },
                onRemove = { viewModel?.removeProfilePhotoForVolunteer(volunteer) },
            )
        },
        badges = {
            RankChip(rank)
            ProfileStatusPill(stringResource(if (active) Res.string.profile_active else Res.string.profile_inactive), active)
        },
        facts = facts,
        tabs = tabs,
        selectedTab = tab,
        onSelectTab = { tab = it },
        onClose = onClose,
        modifier = modifier,
        idText = volunteer.id,
        onShowQr = onShowQr,
        onSendQr = onSendQr,
        actions = { compact ->
            if (compact) {
                if (viewModel != null) ProfileQuickAction(Icons.Default.Add, stringResource(Res.string.profile_quick_shift), { addShiftCompact = true; addShift = true }, Modifier.weight(1f))
                ProfileQuickAction(Icons.Default.Edit, stringResource(Res.string.edit), { onEdit(volunteer) }, Modifier.weight(1f))
            } else {
                OutlinedButton(onClick = { onEdit(volunteer) }, colors = androidx.compose.material3.ButtonDefaults.outlinedButtonColors(containerColor = adminFieldColor())) {
                    Icon(Icons.Default.Edit, contentDescription = null, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(stringResource(Res.string.edit))
                }
                if (viewModel != null) {
                    Button(onClick = { addShiftCompact = false; addShift = true }) {
                        Icon(Icons.Default.Add, contentDescription = null, modifier = Modifier.size(16.dp))
                        Spacer(Modifier.width(6.dp))
                        Text(stringResource(Res.string.profile_add_shift))
                    }
                }
            }
        },
        menu = menu,
    )

    if (addShift && viewModel != null && addShiftCompact) {
        // The phone profile opens the same add window as the Shifts page on a phone.
        com.eventmanager.app.ui.screens.AddJobDialog(
            volunteers = data.volunteers,
            jobTypeConfigs = data.configs,
            venues = data.venues,
            onDismiss = { addShift = false },
            onConfirm = { job ->
                viewModel.addJob(job)
                addShift = false
            },
            jobs = data.jobs,
            initialVolunteer = volunteer,
        )
    } else if (addShift && viewModel != null) {
        ShiftsAddDialog(
            data = data,
            initialDay = null,
            initialVolunteer = volunteer,
            driveImportAvailable = false,
            onAddOne = { viewModel.addJob(it) },
            onAddMany = { list, done -> viewModel.importJobs(list, done) },
            onDismiss = { addShift = false },
        )
    }
    if (nfcDialog) {
        AddNfcUidDialog(
            platformContext = platformContext,
            onDismiss = { nfcDialog = false },
            onConfirmUid = { uid -> onAssignNfcUid(volunteer, uid); nfcDialog = false },
        )
    }
    if (removeCard) {
        AdminConfirmDialog(
            title = stringResource(Res.string.profile_card_remove_confirm),
            confirmLabel = stringResource(Res.string.remove),
            onConfirm = { onAssignNfcUid(volunteer, ""); removeCard = false },
            onDismiss = { removeCard = false },
            danger = true,
        )
    }
    if (certificate && viewModel != null) {
        CertificateReviewDialog(target = CertificateReviewTarget.Direct(volunteer), viewModel = viewModel, onDismiss = { certificate = false })
    }
}

// ---------- Aperçu ----------

@Composable
private fun Overview(
    jobs: List<Job>,
    nights: List<LocalDate>,
    data: ShiftsData,
    currencyCode: String,
    balance: Double,
    benefits: @Composable () -> Unit,
    onSeeShifts: () -> Unit,
) {
    val today = data.today
    val recent = nights.count { !it.isAfter(today) && it.isAfter(today.minusDays(30)) }
    ProfileStatRow(
        listOf(
            ProfileStat(stringResource(Res.string.volunteers_col_recent), recent.toString()),
            ProfileStat(stringResource(Res.string.profile_stat_total), jobs.size.toString()),
            ProfileStat(stringResource(Res.string.volunteers_col_last_shift), nights.maxOrNull()?.let { nightShort(it, today) } ?: stringResource(Res.string.volunteers_never)),
            ProfileStat(stringResource(Res.string.volunteers_col_credits), moneyNumber(balance), currencySuffix(currencyCode)),
        ),
    )
    benefits()
    ProfileCard(
        title = stringResource(Res.string.profile_recent_shifts),
        trailing = if (jobs.size > 4) ({ TextButton(onClick = onSeeShifts) { Text(stringResource(Res.string.profile_see_all)) } }) else null,
    ) {
        if (jobs.isEmpty()) {
            Text(stringResource(Res.string.profile_no_shift), color = MaterialTheme.colorScheme.onSurfaceVariant)
        } else {
            BoxWithConstraints(Modifier.fillMaxWidth()) {
                val wide = maxWidth >= 560.dp
                Column {
                    jobs.take(4).forEach { job ->
                        HorizontalDivider(color = adminBorderColor())
                        ShiftTableRow(job, data, data.configOf(job), wide)
                    }
                }
            }
        }
    }
}

// ---------- Shifts ----------

@Composable
private fun ShiftsTab(volunteer: Volunteer, jobs: List<Job>, data: ShiftsData, onUpdate: (Job) -> Unit, canEdit: Boolean) {
    ProfileCard(
        title = stringResource(Res.string.profile_months),
        trailing = { Text(stringResource(Res.string.profile_last_12_months), style = MaterialTheme.typography.labelMedium, color = MaterialTheme.colorScheme.onSurfaceVariant) },
    ) {
        MonthBars(remember(data, volunteer.id) { data.monthlyCounts(volunteer.id) }, Modifier.fillMaxWidth(), barHeight = 80)
    }
    ProfileCard {
        if (jobs.isEmpty()) {
            Text(stringResource(Res.string.profile_no_shift), color = MaterialTheme.colorScheme.onSurfaceVariant)
            return@ProfileCard
        }
        var open by remember { mutableStateOf<Long?>(null) }
        val motion = adminMotionOn()
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = maxWidth >= 560.dp
            Column {
                if (wide) ShiftTableHeader(trailingSpace = canEdit)
                jobs.forEach { job ->
                    HorizontalDivider(color = adminBorderColor())
                    ShiftTableRow(
                        job, data, data.configOf(job), wide,
                        trailing = if (canEdit) ({ ShiftEditButton(open == job.id) { open = if (open == job.id) null else job.id } }) else null,
                    )
                    AnimatedVisibility(
                        visible = open == job.id,
                        enter = barEnter(motion),
                        exit = barExit(motion),
                    ) {
                        Box(Modifier.padding(vertical = 8.dp)) { ShiftEditor(job, data, onUpdate) }
                    }
                }
            }
        }
    }
}

// ---------- Small helpers ----------

@Composable
internal fun genderLabel(gender: Gender?): String = when (gender) {
    Gender.FEMALE -> stringResource(Res.string.female)
    Gender.MALE -> stringResource(Res.string.male)
    Gender.NON_BINARY -> stringResource(Res.string.non_binary)
    Gender.OTHER -> stringResource(Res.string.other)
    Gender.PREFER_NOT_TO_DISCLOSE -> stringResource(Res.string.prefer_not_to_disclose)
    null -> stringResource(Res.string.not_specified)
}

/** "12.03.1998 · 28 ans", or null when the date is missing or unreadable. */
@Composable
private fun birthFact(dateOfBirth: String): ProfileFact? {
    if (dateOfBirth.isBlank()) return null
    val date = remember(dateOfBirth) { runCatching { LocalDate.parse(dateOfBirth.take(10)) }.getOrNull() } ?: return null
    val age = remember(date) { java.time.Period.between(date, LocalDate.now()).years }
    val shown = date.format(DateTimeFormatter.ofPattern("dd.MM.yyyy"))
    return ProfileFact(stringResource(Res.string.date_of_birth), "$shown · ${stringResource(Res.string.years_old, age)}")
}
