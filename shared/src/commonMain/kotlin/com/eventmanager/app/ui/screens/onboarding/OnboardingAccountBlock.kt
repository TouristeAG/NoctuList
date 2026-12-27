package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.FactCheck
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.outlined.AlternateEmail
import androidx.compose.material.icons.outlined.Computer
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import com.eventmanager.app.onboarding.WorkspaceState
import com.eventmanager.app.resources.onboarding_workspace_finish
import com.eventmanager.app.resources.onboarding_workspace_row_left_both_many
import com.eventmanager.app.resources.onboarding_workspace_row_left_both_one
import com.eventmanager.app.resources.onboarding_workspace_row_left_groups_many
import com.eventmanager.app.resources.onboarding_workspace_row_left_groups_one
import com.eventmanager.app.resources.onboarding_workspace_row_left_photo
import androidx.compose.material.icons.outlined.WarningAmber
import com.eventmanager.app.resources.onboarding_workspace_create
import com.eventmanager.app.resources.onboarding_workspace_created
import com.eventmanager.app.resources.onboarding_workspace_done
import com.eventmanager.app.resources.onboarding_workspace_from_computer
import com.eventmanager.app.resources.onboarding_workspace_mail_sent
import com.eventmanager.app.resources.onboarding_workspace_none
import com.eventmanager.app.resources.onboarding_workspace_resend
import com.eventmanager.app.resources.onboarding_workspace_step_created
import com.eventmanager.app.resources.onboarding_workspace_step_login
import com.eventmanager.app.resources.onboarding_workspace_step_mail
import com.eventmanager.app.resources.onboarding_workspace_title
import com.eventmanager.app.resources.onboarding_workspace_sim_sign_in
import com.eventmanager.app.resources.onboarding_workspace_sim_sign_in_failed
import com.eventmanager.app.resources.onboarding_workspace_sim_clear
import com.eventmanager.app.resources.onboarding_workspace_sim_clear_body
import com.eventmanager.app.resources.onboarding_workspace_sim_clear_confirm
import com.eventmanager.app.resources.onboarding_workspace_sim_clear_failed
import com.eventmanager.app.resources.onboarding_workspace_sim_clear_title
import com.eventmanager.app.resources.onboarding_workspace_refused_real_account
import com.eventmanager.app.resources.onboarding_workspace_refused_locked
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.HowToReg
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.onboarding.AccountAction
import com.eventmanager.app.onboarding.AccountDisplay
import com.eventmanager.app.onboarding.CardCreationOutcomes
import com.eventmanager.app.onboarding.DuplicateReason
import com.eventmanager.app.onboarding.OnboardingAccount
import com.eventmanager.app.onboarding.OnboardingField
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingService
import com.eventmanager.app.onboarding.VolunteerMatch
import com.eventmanager.app.onboarding.accountActions
import com.eventmanager.app.onboarding.accountState
import com.eventmanager.app.onboarding.nextAccountExpiry
import com.eventmanager.app.onboarding.volunteerDraft
import com.eventmanager.app.onboarding.volunteerMatches
import com.eventmanager.app.portal.PortalGrantResult
import com.eventmanager.app.portal.SignupFormView
import com.eventmanager.app.portal.VolunteerSignupForm
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.back
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.onboarding_account_action_failed
import com.eventmanager.app.resources.onboarding_account_active
import com.eventmanager.app.resources.onboarding_account_by_hand
import com.eventmanager.app.resources.onboarding_account_cancel_confirm
import com.eventmanager.app.resources.onboarding_account_cancel_form
import com.eventmanager.app.resources.onboarding_account_card_not_saved
import com.eventmanager.app.resources.onboarding_account_creating
import com.eventmanager.app.resources.onboarding_account_expired
import com.eventmanager.app.resources.onboarding_account_form_unavailable
import com.eventmanager.app.resources.onboarding_account_noctulist
import com.eventmanager.app.resources.onboarding_account_none
import com.eventmanager.app.resources.onboarding_account_profile
import com.eventmanager.app.resources.onboarding_account_refused
import com.eventmanager.app.resources.onboarding_account_review
import com.eventmanager.app.resources.onboarding_account_send_form
import com.eventmanager.app.resources.onboarding_account_sent
import com.eventmanager.app.resources.onboarding_account_show_link
import com.eventmanager.app.resources.onboarding_account_to_review
import com.eventmanager.app.resources.onboarding_accounts
import com.eventmanager.app.resources.onboarding_duplicate_both
import com.eventmanager.app.resources.onboarding_duplicate_confirm
import com.eventmanager.app.resources.onboarding_duplicate_confirm_button
import com.eventmanager.app.resources.onboarding_duplicate_email
import com.eventmanager.app.resources.onboarding_duplicate_header
import com.eventmanager.app.resources.onboarding_duplicate_link
import com.eventmanager.app.resources.onboarding_duplicate_phone
import com.eventmanager.app.resources.onboarding_duplicate_title
import com.eventmanager.app.ui.components.rememberProfilePhotosUploadEnabled
import com.eventmanager.app.ui.components.rememberVolunteerPortalEnabled
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import com.eventmanager.app.ui.components.personform.VolunteerAddDialog as AddVolunteerDialog
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** From this width of the block, the buttons sit at the end of the text instead of under it. */
private val ACCOUNT_WIDE_MIN = 420.dp

/** Start of the texts in a row: the 20 dp icon and its 14 dp gap. Buttons and lines under the text start there too. */
private val TEXT_INSET = 34.dp

/**
 * Narrower than this, the buttons under the text start under the icon instead: on a phone the indent
 * would push « Annuler le formulaire » to a line of its own.
 */
private val BUTTONS_INDENT_MIN = 380.dp

private val BannerShape = RoundedCornerShape(16.dp)

/** From this block width, a row's link button sits at the end of its text instead of under it. */
private val INLINE_BUTTON_MIN = 360.dp

/**
 * The account actions outlive the sheet: a volunteer being saved when the sheet closes still gets
 * its card marked.
 */
private val accountWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)


/** The dates the NoctuList row can show, from the form when it is there, otherwise from the card. */
internal data class AccountDates(val sent: Long, val until: Long, val filled: Long, val since: Long, val refused: Long)

internal fun accountDates(account: OnboardingAccount, form: SignupFormView?): AccountDates {
    val own = form?.takeIf { it.formId == account.formId && account.formId.isNotBlank() }
    val sent = own?.createdAt?.takeIf { it > 0L } ?: account.at
    return AccountDates(
        sent = sent,
        until = own?.expiresAtMillis?.takeIf { it > 0L } ?: (sent + VolunteerSignupForm.VALIDITY_MILLIS),
        filled = own?.submittedAt?.takeIf { it > 0L } ?: account.at,
        since = account.at,
        refused = own?.refusedAt?.takeIf { it > 0L } ?: account.at,
    )
}

/** The name a volunteer is shown with in the block: first name and last-name letters. */
internal fun volunteerLabel(volunteer: Volunteer): String = "${volunteer.name} ${volunteer.lastNameAbbreviation}".trim()

/**
 * The section « Comptes » of the fiche: the banner « Déjà bénévole » when the card's e-mail or phone
 * belongs to a volunteer, then the NoctuList row with the account's state and its actions. [enabled]
 * false (update lock, offline) disables every button; the sheet's read-only line says why.
 * [onSendForm], [onShowLink] and [onReview] open the windows of the form and of the review.
 */
@Composable
internal fun OnboardingAccountBlock(
    viewModel: EventManagerViewModel,
    service: OnboardingService,
    person: OnboardingPerson,
    fields: List<OnboardingField>,
    compact: Boolean,
    enabled: Boolean,
    onSendForm: () -> Unit,
    onShowLink: () -> Unit,
    onReview: (SignupFormView) -> Unit,
    /** Opens the Workspace window of this card (creation, or a new temporary password). */
    onWorkspace: () -> Unit = {},
    /** Opens the window on « Terminer »: what a creation left on the card (groups, photo). */
    onWorkspaceFinish: () -> Unit = {},
) {
    val forms by viewModel.signupForms.collectAsState()
    val workspaceOn by viewModel.onboardingWorkspaceEnabled.collectAsState()
    val formsLoaded by viewModel.signupFormsLoaded.collectAsState()
    val duplicatesOn by viewModel.onboardingDuplicatesEnabled.collectAsState()
    val volunteers by viewModel.volunteers.collectAsState()
    val autoAccess by viewModel.volunteerPortalAutoAccess.collectAsState()
    val portalEnabled = rememberVolunteerPortalEnabled(viewModel)
    val photosEnabled = rememberProfilePhotosUploadEnabled(viewModel)
    val unlinked by viewModel.onboardingUnlinkedCards.collectAsState()
    val readOnly = rememberOnboardingReadOnlyReason(viewModel)

    val account = person.account
    val form = forms.firstOrNull { account.formId.isNotBlank() && it.formId == account.formId }
    // The clock is only looked at again when this card's link expires.
    val now = rememberAccountClock { at -> nextAccountExpiry(listOf(person), forms, formsLoaded, at) }
    val display = accountState(account, form, formsLoaded, now)
    val matches = remember(person, fields, volunteers, service.orgId) {
        volunteerMatches(person, fields, volunteers, service.orgId)
    }
    val profile = account.volunteerId.takeIf { it.isNotBlank() }?.let { id -> volunteers.firstOrNull { it.id == id } }
    val id = person.id
    // The volunteer « Créer à la main » saved for this card while the card could not be marked.
    val savedVolunteerId = unlinked[id]?.takeIf { display != AccountDisplay.ACTIVE }
    LaunchedEffect(id, display, unlinked[id]) {
        if (display == AccountDisplay.ACTIVE && unlinked[id] != null) viewModel.forgetOnboardingUnlinkedCard(id)
    }

    var busy by remember(id) { mutableStateOf(false) }
    var failed by remember(id) { mutableStateOf(false) }
    var confirmCancel by remember(id) { mutableStateOf(false) }
    var confirmLink by remember(id) { mutableStateOf<Volunteer?>(null) }
    var adding by remember(id) { mutableStateOf(false) }
    var simulationFailed by remember(id) { mutableStateOf(false) }
    var clearFailed by remember(id) { mutableStateOf(false) }
    var confirmClear by remember(id) { mutableStateOf(false) }

    fun act(block: suspend () -> Unit) {
        if (busy) return
        busy = true
        failed = false
        accountWrites.launch {
            try {
                block()
            } finally {
                busy = false
            }
        }
    }

    OnboardingAccountSection(
        display = display,
        dates = accountDates(account, form),
        profileName = profile?.let(::volunteerLabel),
        matches = if (duplicatesOn) matches else emptyList(),
        linkAvailable = viewModel.isVolunteerSignupLinkAvailable(),
        enabled = enabled && !busy,
        failed = failed,
        reviewReady = form != null,
        cardNotSaved = savedVolunteerId != null,
        onLinkSaved = {
            val volunteerId = savedVolunteerId ?: return@OnboardingAccountSection
            act {
                if (viewModel.linkOnboardingPerson(id, volunteerId)) viewModel.forgetOnboardingUnlinkedCard(id) else failed = true
            }
        },
        readOnlyReason = readOnly?.takeIf { !enabled }?.let { stringResource(onboardingReadOnlyMessage(it)) },
        compact = compact,
        onAction = { action ->
            when (action) {
                AccountAction.SEND_FORM -> onSendForm()
                AccountAction.SHOW_LINK -> onShowLink()
                AccountAction.REVIEW -> form?.let(onReview)
                AccountAction.CANCEL_FORM -> confirmCancel = true
                AccountAction.CREATE_BY_HAND -> adding = true
            }
        },
        onLink = { confirmLink = it },
        workspace = person.workspace.takeIf { workspaceOn || it.state != WorkspaceState.NONE }?.let {
            WorkspaceRowModel(
                it.state,
                it.email.trim(),
                it.mailAt,
                canCreate = viewModel.workspaceCreationSupported(),
                switchOn = workspaceOn,
                pendingGroups = it.pendingGroups.size,
                pendingPhoto = it.pendingPhoto,
                simulated = viewModel.workspaceSimulated,
                simulationFailed = simulationFailed,
                sim = it.sim,
                clearFailed = clearFailed,
            )
        },
        onWorkspace = onWorkspace,
        onWorkspaceFinish = onWorkspaceFinish,
        onSimulateSignIn = {
            simulationFailed = false
            clearFailed = false
            act { if (!viewModel.simulateWorkspaceFirstSignIn(id)) simulationFailed = true }
        },
        onClearSimulated = { confirmClear = true },
    )

    if (confirmClear) {
        ClearSimulatedDialog(
            onConfirm = {
                confirmClear = false
                simulationFailed = false
                clearFailed = false
                act { if (!viewModel.clearSimulatedWorkspaceAccount(id)) clearFailed = true }
            },
            onDismiss = { confirmClear = false },
        )
    }

    if (confirmCancel) {
        AlertDialog(
            onDismissRequest = { confirmCancel = false },
            text = { Text(stringResource(Res.string.onboarding_account_cancel_confirm), style = MaterialTheme.typography.bodyLarge) },
            confirmButton = {
                TextButton(onClick = {
                    confirmCancel = false
                    val formId = account.formId
                    act {
                        if (!viewModel.cancelOnboardingForm(id)) {
                            // Refused because the form was answered meanwhile: the row already says so.
                            val answered = viewModel.signupForms.value
                                .firstOrNull { it.formId == formId }
                                ?.let { it.status != VolunteerSignupForm.STATUS_OPEN } == true
                            if (!answered) failed = true
                        }
                    }
                }) {
                    Text(stringResource(Res.string.onboarding_account_cancel_form), color = MaterialTheme.colorScheme.error)
                }
            },
            dismissButton = { TextButton(onClick = { confirmCancel = false }) { Text(stringResource(Res.string.back)) } },
        )
    }

    confirmLink?.let { volunteer ->
        AlertDialog(
            onDismissRequest = { confirmLink = null },
            text = {
                Text(
                    stringResource(Res.string.onboarding_duplicate_confirm, volunteerLabel(volunteer)),
                    style = MaterialTheme.typography.bodyLarge,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    confirmLink = null
                    act { if (!viewModel.linkOnboardingPerson(id, volunteer.id)) failed = true }
                }) { Text(stringResource(Res.string.onboarding_duplicate_confirm_button)) }
            },
            dismissButton = { TextButton(onClick = { confirmLink = null }) { Text(stringResource(Res.string.cancel)) } },
        )
    }

    if (adding) {
        AddVolunteerDialog(
            onDismiss = { adding = false },
            profilePhotosEnabled = photosEnabled,
            portalAccessAvailable = portalEnabled,
            portalAccessAlways = autoAccess,
            initial = remember(person, fields) { volunteerDraft(person, fields) },
            onConfirm = { name, abbreviation, email, phone, dateOfBirth, gender, photo, createPortalAccess ->
                adding = false
                val volunteer = Volunteer(
                    name = name,
                    lastNameAbbreviation = abbreviation,
                    email = email,
                    phoneNumber = phone,
                    dateOfBirth = dateOfBirth,
                    gender = gender,
                )
                act {
                    // The access result and a card left unmarked are held by the view model, shown by the board and
                    // by this block even after the fiche closed. Only a refusal, or a failed save without access
                    // (no window then), is said here.
                    val (_, result) = viewModel.createVolunteerFromCard(id, volunteer, photo, createPortalAccess)
                    if (result is PortalGrantResult.Failed && (!createPortalAccess || result.code == CardCreationOutcomes.REFUSED)) {
                        failed = true
                    }
                }
            },
        )
    }
}

/**
 * The time, looked at again only at [nextAfter] (the next expiry after a given time; null: never). The board
 * does not recompose every 30 seconds for nothing.
 */
@Composable
internal fun rememberAccountClock(nextAfter: (Long) -> Long?): Long {
    var now by remember { mutableStateOf(System.currentTimeMillis()) }
    val next = nextAfter(now)
    LaunchedEffect(next) {
        if (next == null) return@LaunchedEffect
        delay((next - System.currentTimeMillis()).coerceAtLeast(0L) + 1_000L)
        now = System.currentTimeMillis()
    }
    return now
}

/**
 * What the section shows, apart from the view model: the banner (only for the states where a card
 * can still be linked), the NoctuList row, the line saying why the form cannot be sent, and the
 * [notice] of the last action.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun OnboardingAccountSection(
    display: AccountDisplay,
    dates: AccountDates,
    profileName: String?,
    matches: List<VolunteerMatch>,
    linkAvailable: Boolean,
    enabled: Boolean,
    failed: Boolean,
    compact: Boolean,
    onAction: (AccountAction) -> Unit,
    onLink: (Volunteer) -> Unit,
    /** Why every button is off (update lock, offline): the full-screen sheet of a phone hides the board's line. */
    readOnlyReason: String? = null,
    /** False while the card's form is not loaded: « Relire » has nothing to open yet. */
    reviewReady: Boolean = true,
    /** The volunteer was saved by « Créer à la main » but the card was not marked: [onLinkSaved] links them. */
    cardNotSaved: Boolean = false,
    onLinkSaved: () -> Unit = {},
    /** The Workspace row under the NoctuList one; null hides it (the switch off and no account yet). */
    workspace: WorkspaceRowModel? = null,
    onWorkspace: () -> Unit = {},
    onWorkspaceFinish: () -> Unit = {},
    /** Simulated Workspace only: the person signs in for the first time. */
    onSimulateSignIn: () -> Unit = {},
    /** Simulated Workspace only: « Effacer le compte fictif », already confirmed by the caller's dialog. */
    onClearSimulated: () -> Unit = {},
) {
    val formatDate = rememberOnboardingDateFormatter()
    val showBanner = matches.isNotEmpty() &&
        display != AccountDisplay.ACTIVE && display != AccountDisplay.TO_REVIEW && display != AccountDisplay.CREATING
    Section(stringResource(Res.string.onboarding_accounts), soft = false) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val wide = !compact && maxWidth >= ACCOUNT_WIDE_MIN
            val buttonsMax = maxWidth * 0.55f
            val buttonsIndent = if (maxWidth >= BUTTONS_INDENT_MIN) TEXT_INSET - 4.dp else 0.dp
            val inline = maxWidth >= INLINE_BUTTON_MIN
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (showBanner) {
                    DuplicateBanner(matches = matches, wide = wide, inline = inline, buttonsMax = buttonsMax, enabled = enabled, onLink = onLink)
                }
                Block {
                    NoctuListRow(
                        display = display,
                        line = statusLine(display, dates, formatDate),
                        profileName = profileName?.takeIf { display == AccountDisplay.ACTIVE },
                        actions = accountActions(display),
                        linkAvailable = linkAvailable,
                        enabled = enabled,
                        reviewReady = reviewReady,
                        failed = failed,
                        cardNotSaved = cardNotSaved,
                        onLinkSaved = onLinkSaved,
                        inline = inline,
                        readOnlyReason = readOnlyReason?.takeIf { showBanner || accountActions(display).isNotEmpty() },
                        wide = wide,
                        buttonsMax = buttonsMax,
                        buttonsIndent = buttonsIndent,
                        onAction = onAction,
                    )
                    if (workspace != null) {
                        RowDivider()
                        WorkspaceRow(
                            model = workspace,
                            mailDate = formatDate(workspace.mailAt),
                            enabled = enabled,
                            wide = wide,
                            buttonsMax = buttonsMax,
                            buttonsIndent = buttonsIndent,
                            onAction = onWorkspace,
                            onFinish = onWorkspaceFinish,
                            onSimulateSignIn = onSimulateSignIn,
                            onClearSimulated = onClearSimulated,
                        )
                    }
                }
            }
        }
    }
}

@Composable
private fun statusLine(display: AccountDisplay, dates: AccountDates, formatDate: (Long) -> String): String = when (display) {
    AccountDisplay.NONE -> stringResource(Res.string.onboarding_account_none)
    AccountDisplay.FORM_SENT -> stringResource(Res.string.onboarding_account_sent, formatDate(dates.sent), formatDate(dates.until))
    AccountDisplay.LINK_EXPIRED -> stringResource(Res.string.onboarding_account_expired)
    AccountDisplay.TO_REVIEW -> stringResource(Res.string.onboarding_account_to_review, formatDate(dates.filled))
    AccountDisplay.CREATING -> stringResource(Res.string.onboarding_account_creating)
    AccountDisplay.ACTIVE -> stringResource(Res.string.onboarding_account_active, formatDate(dates.since))
    AccountDisplay.REFUSED -> stringResource(Res.string.onboarding_account_refused, formatDate(dates.refused))
}

/** The colour of the state line: green once active, amber while the request waits for the admin. */
@Composable
private fun statusColor(display: AccountDisplay): Color = when (display) {
    AccountDisplay.ACTIVE -> pillColors(PillTone.OK).content
    AccountDisplay.TO_REVIEW -> pillColors(PillTone.ATTENTION).content
    else -> MaterialTheme.colorScheme.onSurfaceVariant
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun NoctuListRow(
    display: AccountDisplay,
    line: String,
    profileName: String?,
    actions: List<AccountAction>,
    linkAvailable: Boolean,
    enabled: Boolean,
    reviewReady: Boolean,
    failed: Boolean,
    cardNotSaved: Boolean,
    onLinkSaved: () -> Unit,
    inline: Boolean,
    readOnlyReason: String?,
    wide: Boolean,
    buttonsMax: Dp,
    buttonsIndent: Dp,
    onAction: (AccountAction) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val texts: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Text(
                stringResource(Res.string.onboarding_account_noctulist),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = scheme.onSurface,
            )
            Text(
                line,
                style = MaterialTheme.typography.bodySmall,
                fontWeight = if (display == AccountDisplay.TO_REVIEW) FontWeight.Medium else null,
                color = statusColor(display),
                modifier = Modifier.padding(top = 1.dp),
            )
            if (profileName != null) {
                Text(
                    stringResource(Res.string.onboarding_account_profile, profileName),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
            }
        }
    }
    val buttons: @Composable (Modifier, Arrangement.Horizontal) -> Unit = { modifier, arrangement ->
        FlowRow(
            modifier = modifier,
            horizontalArrangement = arrangement,
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            actions.forEachIndexed { index, action ->
                AccountButton(
                    action = action,
                    primary = index == 0,
                    enabled = enabled &&
                        (action != AccountAction.SEND_FORM || linkAvailable) &&
                        (action != AccountAction.REVIEW || reviewReady),
                    onClick = { onAction(action) },
                )
            }
        }
    }
    val unavailable = AccountAction.SEND_FORM in actions && !linkAvailable
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (wide) 10.dp else 16.dp, top = 12.dp, bottom = 12.dp)) {
        // Top-aligned also when wide: buttons wrapping on two lines keep the title at the top.
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.Badge,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp).size(20.dp),
            )
            Spacer(Modifier.width(14.dp))
            texts(Modifier.weight(1f))
            if (wide && actions.isNotEmpty()) {
                Spacer(Modifier.width(8.dp))
                buttons(Modifier.widthIn(max = buttonsMax), Arrangement.spacedBy(4.dp, Alignment.End))
            }
        }
        if (!wide && actions.isNotEmpty()) {
            buttons(
                Modifier.fillMaxWidth().padding(start = buttonsIndent, top = 8.dp),
                Arrangement.spacedBy(4.dp),
            )
        }
        if (unavailable) {
            InfoLine(
                text = stringResource(Res.string.onboarding_account_form_unavailable),
                icon = Icons.Outlined.Info,
                color = scheme.onSurfaceVariant,
            )
        }
        if (readOnlyReason != null) {
            InfoLine(text = readOnlyReason, icon = Icons.Outlined.Info, color = scheme.onSurfaceVariant)
        }
        if (cardNotSaved) {
            CardNotSavedLine(inline = inline, enabled = enabled, onLink = onLinkSaved)
        }
        if (failed) {
            InfoLine(
                text = stringResource(Res.string.onboarding_account_action_failed),
                icon = Icons.Outlined.ErrorOutline,
                color = scheme.error,
            )
        }
    }
}

/** A line under the row's text, at the text's start: why an action is unavailable, or what failed. */
@Composable
private fun InfoLine(text: String, icon: ImageVector, color: Color) {
    Row(Modifier.padding(start = TEXT_INSET, top = 8.dp), verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 1.dp).size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodySmall, color = color)
    }
}

private fun iconFor(action: AccountAction): ImageVector? = when (action) {
    AccountAction.SEND_FORM -> Icons.AutoMirrored.Outlined.Send
    AccountAction.SHOW_LINK -> Icons.Outlined.Link
    AccountAction.REVIEW -> Icons.AutoMirrored.Outlined.FactCheck
    AccountAction.CANCEL_FORM, AccountAction.CREATE_BY_HAND -> null
}

@Composable
private fun labelFor(action: AccountAction): String = stringResource(
    when (action) {
        AccountAction.SEND_FORM -> Res.string.onboarding_account_send_form
        AccountAction.CREATE_BY_HAND -> Res.string.onboarding_account_by_hand
        AccountAction.SHOW_LINK -> Res.string.onboarding_account_show_link
        AccountAction.CANCEL_FORM -> Res.string.onboarding_account_cancel_form
        AccountAction.REVIEW -> Res.string.onboarding_account_review
    },
)

/** The first action is tonal with its icon, the others are text buttons; « Annuler le formulaire » is neutral. */
@Composable
private fun AccountButton(action: AccountAction, primary: Boolean, enabled: Boolean, onClick: () -> Unit) {
    RowButton(labelFor(action), iconFor(action), primary, enabled, neutral = action == AccountAction.CANCEL_FORM, onClick = onClick)
}

@Composable
private fun RowButton(label: String, icon: ImageVector?, primary: Boolean, enabled: Boolean, neutral: Boolean = false, onClick: () -> Unit) {
    if (primary) {
        FilledTonalButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(start = if (icon != null) 12.dp else 16.dp, end = 16.dp, top = 8.dp, bottom = 8.dp),
            modifier = Modifier.heightIn(min = 40.dp),
        ) {
            if (icon != null) {
                Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
                Spacer(Modifier.width(8.dp))
            }
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    } else {
        TextButton(
            onClick = onClick,
            enabled = enabled,
            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 8.dp),
            colors = if (neutral) {
                ButtonDefaults.textButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant)
            } else {
                ButtonDefaults.textButtonColors()
            },
            modifier = Modifier.heightIn(min = 40.dp),
        ) {
            Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
}

/** « Lier à ce profil », a text button with the link icon; [shift] lines its icon up with the text above it. */
@Composable
private fun LinkButton(enabled: Boolean, color: Color, onClick: () -> Unit, modifier: Modifier = Modifier) {
    TextButton(
        onClick = onClick,
        enabled = enabled,
        contentPadding = PaddingValues(start = 10.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
        colors = ButtonDefaults.textButtonColors(contentColor = color),
        modifier = modifier.heightIn(min = 40.dp),
    ) {
        Icon(Icons.Outlined.Link, contentDescription = null, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(
            stringResource(Res.string.onboarding_duplicate_link),
            style = MaterialTheme.typography.labelLarge,
            fontWeight = FontWeight.SemiBold,
        )
    }
}

/**
 * « Le bénévole est créé, mais la fiche n'a pas pu être mise à jour » with its own « Lier à ce profil »: at the
 * end of the line when [inline], under it otherwise.
 */
@Composable
private fun CardNotSavedLine(inline: Boolean, enabled: Boolean, onLink: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val line: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = scheme.error, modifier = Modifier.padding(top = 1.dp).size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(Res.string.onboarding_account_card_not_saved), style = MaterialTheme.typography.bodySmall, color = scheme.error)
        }
    }
    if (inline) {
        Row(Modifier.padding(start = TEXT_INSET, top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            line(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            LinkButton(enabled = enabled, color = scheme.primary, onClick = onLink)
        }
    } else {
        Column(Modifier.padding(start = TEXT_INSET, top = 8.dp)) {
            line(Modifier)
            LinkButton(enabled = enabled, color = scheme.primary, onClick = onLink, modifier = Modifier.offset(x = (-10).dp))
        }
    }
}

@Composable
private fun reasonText(reason: DuplicateReason): String = stringResource(
    when (reason) {
        DuplicateReason.EMAIL -> Res.string.onboarding_duplicate_email
        DuplicateReason.PHONE -> Res.string.onboarding_duplicate_phone
        DuplicateReason.BOTH -> Res.string.onboarding_duplicate_both
    },
)

/**
 * « Déjà bénévole », on the tertiary container. One match: its title with the name, the reason and the button.
 * Several: one header, then a compact row per volunteer (name, reason), the button at the end of the row when
 * [inline], under the texts otherwise.
 */
@Composable
private fun DuplicateBanner(
    matches: List<VolunteerMatch>,
    wide: Boolean,
    inline: Boolean,
    buttonsMax: Dp,
    enabled: Boolean,
    onLink: (Volunteer) -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    val content = scheme.onTertiaryContainer
    val divider = content.copy(alpha = 0.14f)
    Column(Modifier.fillMaxWidth().clip(BannerShape).background(scheme.tertiaryContainer)) {
        val single = matches.singleOrNull()
        if (single != null) {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (wide) 8.dp else 16.dp, top = 12.dp, bottom = if (wide) 12.dp else 6.dp)) {
                Row(verticalAlignment = if (wide) Alignment.CenterVertically else Alignment.Top) {
                    Icon(
                        Icons.Outlined.HowToReg,
                        contentDescription = null,
                        tint = content,
                        modifier = Modifier.padding(top = if (wide) 0.dp else 1.dp).size(20.dp),
                    )
                    Spacer(Modifier.width(14.dp))
                    Column(Modifier.weight(1f)) {
                        Text(
                            stringResource(Res.string.onboarding_duplicate_title, volunteerLabel(single.volunteer)),
                            style = MaterialTheme.typography.bodyMedium,
                            fontWeight = FontWeight.SemiBold,
                            color = content,
                        )
                        Text(reasonText(single.reason), style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f))
                    }
                    if (wide) {
                        Spacer(Modifier.width(8.dp))
                        LinkButton(enabled, content, { onLink(single.volunteer) }, Modifier.widthIn(max = buttonsMax))
                    }
                }
                if (!wide) LinkButton(enabled, content, { onLink(single.volunteer) }, Modifier.padding(start = TEXT_INSET - 10.dp, top = 4.dp))
            }
            return@Column
        }
        Row(Modifier.padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Icon(Icons.Outlined.HowToReg, contentDescription = null, tint = content, modifier = Modifier.size(20.dp))
            Spacer(Modifier.width(14.dp))
            Text(
                stringResource(Res.string.onboarding_duplicate_header),
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.SemiBold,
                color = content,
            )
        }
        matches.forEachIndexed { index, match ->
            if (index > 0) HorizontalDivider(Modifier.padding(start = 16.dp + TEXT_INSET), color = divider)
            val texts: @Composable (Modifier) -> Unit = { modifier ->
                Column(modifier) {
                    Text(
                        volunteerLabel(match.volunteer),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = content,
                    )
                    Text(reasonText(match.reason), style = MaterialTheme.typography.bodySmall, color = content.copy(alpha = 0.8f))
                }
            }
            val rowPadding = Modifier.fillMaxWidth().padding(start = 16.dp + TEXT_INSET, end = if (inline) 8.dp else 16.dp)
            if (inline) {
                Row(rowPadding.padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
                    texts(Modifier.weight(1f))
                    Spacer(Modifier.width(8.dp))
                    LinkButton(enabled, content, { onLink(match.volunteer) }, Modifier.widthIn(max = buttonsMax))
                }
            } else {
                Column(rowPadding.padding(top = 8.dp)) {
                    texts(Modifier)
                    LinkButton(enabled, content, { onLink(match.volunteer) }, Modifier.offset(x = (-10).dp))
                }
            }
        }
        Spacer(Modifier.height(if (inline) 6.dp else 4.dp))
    }
}

/**
 * What the Workspace row shows: the card's state and address, whether this device can create, and whether the
 * creation switch is on (off, a card that already has an account keeps its row without the action).
 */
internal data class WorkspaceRowModel(
    val state: WorkspaceState,
    val email: String,
    val mailAt: Long,
    val canCreate: Boolean,
    val switchOn: Boolean = true,
    /** What a creation left to do: groups not joined yet, the photo not put. */
    val pendingGroups: Int = 0,
    val pendingPhoto: Boolean = false,
    /** The simulated Workspace acts on this computer: the row is tagged and offers the first sign-in. */
    val simulated: Boolean = false,
    /** The last simulated sign-in did not go through. */
    val simulationFailed: Boolean = false,
    /** The card's account was made by the simulated Workspace (`sim` on the card). */
    val sim: Boolean = false,
    /** The last « Effacer le compte fictif » did not go through. */
    val clearFailed: Boolean = false,
) {
    /**
     * In the simulation, a real account on the card: shown, never acted on. A block of a newer version
     * ([WorkspaceState.UNKNOWN]) is shown the same way.
     */
    val readOnly: Boolean
        get() = state == WorkspaceState.UNKNOWN || (simulated && state != WorkspaceState.NONE && !sim)

    val hasPending: Boolean get() = state != WorkspaceState.NONE && !readOnly && (pendingGroups > 0 || pendingPhoto)

    /** The account waits for its first sign-in, which the simulation can play. */
    val canSimulateSignIn: Boolean
        get() = simulated && sim && canCreate && switchOn && (state == WorkspaceState.CREATED || state == WorkspaceState.MAIL_SENT)

    /** A simulated account the simulation can take off the card again. */
    val canClearSimulated: Boolean
        get() = simulated && sim && canCreate && switchOn && state != WorkspaceState.NONE && state != WorkspaceState.UNKNOWN
}

/**
 * The Google Workspace row, built like the NoctuList one: icon, title, state line, the address once it exists,
 * the three steps, and its one action. A phone, or a computer without the Google sign-in, says where it is done.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun WorkspaceRow(
    model: WorkspaceRowModel,
    mailDate: String,
    enabled: Boolean,
    wide: Boolean,
    buttonsMax: Dp,
    buttonsIndent: Dp,
    onAction: () -> Unit,
    onFinish: () -> Unit = {},
    onSimulateSignIn: () -> Unit = {},
    onClearSimulated: () -> Unit = {},
) {
    val scheme = MaterialTheme.colorScheme
    val state = model.state
    val line = when (state) {
        WorkspaceState.NONE -> stringResource(Res.string.onboarding_workspace_none)
        WorkspaceState.CREATED -> stringResource(Res.string.onboarding_workspace_created)
        WorkspaceState.MAIL_SENT -> stringResource(Res.string.onboarding_workspace_mail_sent, mailDate)
        WorkspaceState.DONE -> stringResource(Res.string.onboarding_workspace_done)
        // Written by a newer version of the app: this one only says to update.
        WorkspaceState.UNKNOWN -> stringResource(Res.string.onboarding_workspace_refused_locked)
    }
    val lineColor = when (state) {
        WorkspaceState.DONE -> pillColors(PillTone.OK).content
        WorkspaceState.CREATED -> pillColors(PillTone.ATTENTION).content
        else -> scheme.onSurfaceVariant
    }
    val action = when (state) {
        WorkspaceState.NONE -> stringResource(Res.string.onboarding_workspace_create)
        WorkspaceState.CREATED, WorkspaceState.MAIL_SENT -> stringResource(Res.string.onboarding_workspace_resend)
        WorkspaceState.DONE, WorkspaceState.UNKNOWN -> null
    }?.takeIf { model.canCreate && model.switchOn && !model.readOnly }
    // The mail never went out: sending it is the next thing to do.
    val primary = state != WorkspaceState.MAIL_SENT
    val icon = if (state == WorkspaceState.NONE) Icons.Outlined.PersonAdd else Icons.AutoMirrored.Outlined.Send
    val button: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier) { RowButton(action.orEmpty(), icon.takeIf { primary }, primary, enabled, onClick = onAction) }
    }
    Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = if (wide) 10.dp else 16.dp, top = 12.dp, bottom = 12.dp)) {
        Row(verticalAlignment = Alignment.Top) {
            Icon(
                Icons.Outlined.AlternateEmail,
                contentDescription = null,
                tint = scheme.onSurfaceVariant,
                modifier = Modifier.padding(top = 1.dp).size(20.dp),
            )
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.onboarding_workspace_title),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                    if (model.simulated) WorkspaceSimulationTag(Modifier.padding(start = 8.dp))
                }
                Text(
                    line,
                    style = MaterialTheme.typography.bodySmall,
                    fontWeight = if (state == WorkspaceState.CREATED) FontWeight.Medium else null,
                    color = lineColor,
                    modifier = Modifier.padding(top = 1.dp),
                )
                if (model.email.isNotEmpty()) {
                    Text(model.email, style = MaterialTheme.typography.bodySmall, color = scheme.onSurfaceVariant)
                }
            }
            if (wide && action != null) {
                Spacer(Modifier.width(8.dp))
                button(Modifier.widthIn(max = buttonsMax))
            }
        }
        if (state != WorkspaceState.NONE && state != WorkspaceState.UNKNOWN) WorkspaceSteps(state, Modifier.padding(start = TEXT_INSET, top = 8.dp))
        // What a creation left comes before « Renvoyer le mail »: it is the next thing to do.
        if (model.hasPending) PendingLine(model, wide, enabled && model.canCreate && model.switchOn, onFinish)
        if (!wide && action != null) {
            // A text button under the text: its label, not its padding, lines up with the edge of a tonal one.
            button(
                if (primary) Modifier.padding(start = buttonsIndent, top = 8.dp)
                else Modifier.padding(start = buttonsIndent, top = 2.dp).offset(x = (-12).dp),
            )
        }
        if (model.canSimulateSignIn || model.canClearSimulated) {
            SimulatedActions(model, enabled, buttonsIndent, onSimulateSignIn, onClearSimulated)
        }
        if (model.simulated && model.readOnly && state != WorkspaceState.UNKNOWN) {
            InfoLine(
                text = stringResource(Res.string.onboarding_workspace_refused_real_account),
                icon = Icons.Outlined.Info,
                color = scheme.onSurfaceVariant,
            )
        }
        if (model.switchOn && !model.canCreate && state != WorkspaceState.DONE && !model.readOnly) {
            InfoLine(
                text = stringResource(Res.string.onboarding_workspace_from_computer),
                icon = Icons.Outlined.Computer,
                color = scheme.onSurfaceVariant,
            )
        }
    }
}

/**
 * Simulated Workspace: « Simuler la première connexion » and « Effacer le compte fictif », discreet, under the row;
 * why one failed when it did.
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SimulatedActions(
    model: WorkspaceRowModel,
    enabled: Boolean,
    indent: Dp,
    onSignIn: () -> Unit,
    onClear: () -> Unit,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.padding(start = indent, top = 2.dp).offset(x = (-12).dp)) {
        FlowRow {
            if (model.canSimulateSignIn) {
                TextButton(onClick = onSignIn, enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    Icon(Icons.Outlined.Science, contentDescription = null, tint = scheme.tertiary, modifier = Modifier.size(16.dp))
                    Spacer(Modifier.width(6.dp))
                    Text(
                        stringResource(Res.string.onboarding_workspace_sim_sign_in),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.tertiary,
                    )
                }
            }
            if (model.canClearSimulated) {
                TextButton(onClick = onClear, enabled = enabled, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 4.dp)) {
                    Text(
                        stringResource(Res.string.onboarding_workspace_sim_clear),
                        style = MaterialTheme.typography.labelLarge,
                        color = scheme.tertiary,
                    )
                }
            }
        }
        val failed = when {
            model.simulationFailed -> Res.string.onboarding_workspace_sim_sign_in_failed
            model.clearFailed -> Res.string.onboarding_workspace_sim_clear_failed
            else -> null
        }
        if (failed != null) {
            Text(
                stringResource(failed),
                style = MaterialTheme.typography.bodySmall,
                color = scheme.error,
                modifier = Modifier.padding(start = 12.dp),
            )
        }
    }
}

/** « Effacer le compte fictif ? »: the card loses its simulated account; the test directory keeps it. */
@Composable
internal fun ClearSimulatedDialog(onConfirm: () -> Unit, onDismiss: () -> Unit) {
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_workspace_sim_clear_title)) },
        text = { Text(stringResource(Res.string.onboarding_workspace_sim_clear_body)) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(stringResource(Res.string.onboarding_workspace_sim_clear_confirm), fontWeight = FontWeight.SemiBold) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/**
 * « Reste à faire : 2 groupes et la photo » with « Terminer »: at the end of the line when [wide], under it
 * otherwise. Without the action (switch off, a phone) the line still says it.
 */
@Composable
private fun PendingLine(model: WorkspaceRowModel, wide: Boolean, canFinish: Boolean, onFinish: () -> Unit) {
    val color = pillColors(PillTone.ATTENTION).content
    val n = model.pendingGroups
    val text = when {
        n > 0 && model.pendingPhoto -> if (n == 1) {
            stringResource(Res.string.onboarding_workspace_row_left_both_one)
        } else {
            stringResource(Res.string.onboarding_workspace_row_left_both_many, n)
        }
        n > 0 -> if (n == 1) {
            stringResource(Res.string.onboarding_workspace_row_left_groups_one)
        } else {
            stringResource(Res.string.onboarding_workspace_row_left_groups_many, n)
        }
        else -> stringResource(Res.string.onboarding_workspace_row_left_photo)
    }
    val line: @Composable (Modifier) -> Unit = { modifier ->
        Row(modifier, verticalAlignment = Alignment.Top) {
            Icon(Icons.Outlined.WarningAmber, contentDescription = null, tint = color, modifier = Modifier.padding(top = 1.dp).size(16.dp))
            Spacer(Modifier.width(6.dp))
            Text(text, style = MaterialTheme.typography.bodySmall, fontWeight = FontWeight.Medium, color = color)
        }
    }
    val finish: @Composable (Modifier) -> Unit = { modifier ->
        TextButton(
            onClick = onFinish,
            contentPadding = PaddingValues(start = 12.dp, end = 12.dp, top = 8.dp, bottom = 8.dp),
            modifier = modifier.heightIn(min = 40.dp),
        ) {
            Text(stringResource(Res.string.onboarding_workspace_finish), style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
        }
    }
    when {
        !canFinish -> line(Modifier.padding(start = TEXT_INSET, top = 8.dp))
        wide -> Row(Modifier.padding(start = TEXT_INSET, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            line(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            finish(Modifier)
        }
        else -> Column(Modifier.padding(start = TEXT_INSET, top = 8.dp)) {
            line(Modifier)
            finish(Modifier.offset(x = (-12).dp))
        }
    }
}

/** « Compte créé », « Mail envoyé », « Première connexion »: ticked in green once reached. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun WorkspaceSteps(state: WorkspaceState, modifier: Modifier = Modifier) {
    val reached = when (state) {
        WorkspaceState.NONE -> 0
        WorkspaceState.CREATED -> 1
        WorkspaceState.MAIL_SENT -> 2
        WorkspaceState.DONE -> 3
        WorkspaceState.UNKNOWN -> 0
    }
    val steps = listOf(
        Res.string.onboarding_workspace_step_created,
        Res.string.onboarding_workspace_step_mail,
        Res.string.onboarding_workspace_step_login,
    )
    val ok = pillColors(PillTone.OK).content
    val scheme = MaterialTheme.colorScheme
    FlowRow(modifier, horizontalArrangement = Arrangement.spacedBy(12.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        steps.forEachIndexed { index, label ->
            val done = index < reached
            Row(verticalAlignment = Alignment.CenterVertically) {
                Icon(
                    if (done) Icons.Filled.CheckCircle else Icons.Outlined.RadioButtonUnchecked,
                    contentDescription = null,
                    tint = if (done) ok else scheme.outline,
                    modifier = Modifier.size(14.dp),
                )
                Spacer(Modifier.width(4.dp))
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.bodySmall,
                    color = if (done) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
        }
    }
}
