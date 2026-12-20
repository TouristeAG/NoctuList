package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.outlined.Send
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.VerifiedUser
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalUriHandler
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import com.eventmanager.app.onboarding.OnboardingField
import com.eventmanager.app.onboarding.OnboardingPerson
import com.eventmanager.app.onboarding.OnboardingTarget
import com.eventmanager.app.onboarding.WorkspaceState
import com.eventmanager.app.onboarding.valueOf
import com.eventmanager.app.onboarding.volunteerDraft
import com.eventmanager.app.onboarding.workspace.AddressCheck
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.NotAllowedReason
import com.eventmanager.app.onboarding.workspace.NotResettableReason
import com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome
import com.eventmanager.app.onboarding.workspace.checkWorkspaceAddress
import com.eventmanager.app.onboarding.workspace.suggestionNumber
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.onboarding_workspace_address
import com.eventmanager.app.resources.onboarding_workspace_address_invalid
import com.eventmanager.app.resources.onboarding_workspace_already_there
import com.eventmanager.app.resources.onboarding_workspace_attach
import com.eventmanager.app.resources.onboarding_workspace_consent
import com.eventmanager.app.resources.onboarding_workspace_consent_refused
import com.eventmanager.app.resources.onboarding_workspace_create
import com.eventmanager.app.resources.onboarding_workspace_create_button
import com.eventmanager.app.resources.onboarding_workspace_err_api
import com.eventmanager.app.resources.onboarding_workspace_err_domain
import com.eventmanager.app.resources.onboarding_workspace_err_failed
import com.eventmanager.app.resources.onboarding_workspace_err_invalid
import com.eventmanager.app.resources.onboarding_workspace_err_licenses
import com.eventmanager.app.resources.onboarding_workspace_err_network
import com.eventmanager.app.resources.onboarding_workspace_err_not_admin
import com.eventmanager.app.resources.onboarding_workspace_err_not_found
import com.eventmanager.app.resources.onboarding_workspace_err_taken
import com.eventmanager.app.resources.onboarding_workspace_for
import com.eventmanager.app.resources.onboarding_workspace_label
import com.eventmanager.app.resources.onboarding_workspace_mail_default
import com.eventmanager.app.resources.onboarding_workspace_mail_subject
import com.eventmanager.app.resources.onboarding_workspace_mail_subject_plain
import com.eventmanager.app.resources.onboarding_workspace_mail_to
import com.eventmanager.app.resources.onboarding_workspace_no_mail
import com.eventmanager.app.resources.onboarding_workspace_not_allowed
import com.eventmanager.app.resources.onboarding_workspace_other_address
import com.eventmanager.app.resources.onboarding_workspace_password_mail_failed
import com.eventmanager.app.resources.onboarding_workspace_password_no_mail
import com.eventmanager.app.resources.onboarding_workspace_password_not_saved
import com.eventmanager.app.resources.onboarding_workspace_resend
import com.eventmanager.app.resources.onboarding_workspace_err_busy
import com.eventmanager.app.resources.onboarding_workspace_err_taken_other
import com.eventmanager.app.resources.onboarding_workspace_not_allowed_because
import com.eventmanager.app.resources.onboarding_workspace_not_sent
import com.eventmanager.app.resources.onboarding_workspace_refused_busy
import com.eventmanager.app.resources.onboarding_workspace_refused_card
import com.eventmanager.app.resources.onboarding_workspace_refused_locked
import com.eventmanager.app.resources.onboarding_workspace_refused_not_admin
import com.eventmanager.app.resources.onboarding_workspace_refused_off
import com.eventmanager.app.resources.onboarding_workspace_refused_offline
import com.eventmanager.app.resources.onboarding_workspace_reset_admin
import com.eventmanager.app.resources.onboarding_workspace_reset_other_address
import com.eventmanager.app.resources.onboarding_workspace_reset_other_owner
import com.eventmanager.app.resources.onboarding_workspace_reset_domain
import com.eventmanager.app.resources.onboarding_workspace_reset_no_domains
import com.eventmanager.app.resources.onboarding_workspace_reset_signed_in
import com.eventmanager.app.resources.onboarding_workspace_resent
import com.eventmanager.app.resources.onboarding_workspace_see_help
import com.eventmanager.app.resources.onboarding_workspace_sent
import com.eventmanager.app.resources.onboarding_workspace_step_created
import com.eventmanager.app.resources.onboarding_workspace_step_login
import com.eventmanager.app.resources.onboarding_workspace_step_mail
import com.eventmanager.app.resources.onboarding_workspace_use
import com.eventmanager.app.ui.components.DialogWindowFollowsScreenSize
import com.eventmanager.app.ui.components.OneTimePasswordBox
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

private val WINDOW_WIDTH = 520.dp
private val WINDOW_MARGIN = 24.dp

/** Where Google explains how to turn the Admin SDK API on in a project. */
private const val ADMIN_SDK_HELP_URL = "https://console.cloud.google.com/apis/library/admin.googleapis.com"

/** A creation runs to its end even when the window is closed meanwhile: Google and the card stay in step. */
private val workspaceWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Creating the account, or giving an existing one a new temporary password. */
internal enum class WorkspaceWindowMode { CREATE, RESEND }

/** Why the temporary password is on screen. */
internal enum class WorkspacePasswordReason { NO_MAIL, MAIL_FAILED, NOT_SAVED }

/** What the last press gave. The password lives only here, in the window's memory. */
internal sealed interface WorkspaceWindowResult {
    data class Sent(val to: String) : WorkspaceWindowResult

    data class Password(val password: String, val reason: WorkspacePasswordReason) : WorkspaceWindowResult {
        override fun toString(): String = "Password(reason=$reason)"
    }

    /**
     * [error] null: the app refused before asking Google (offline, update lock, not admin of the organisation), for
     * the reason [refused] when it can tell.
     */
    data class Error(
        val error: DirectoryError?,
        val status: Int,
        val suggestion: String?,
        val refused: NotAllowedReason? = null,
    ) : WorkspaceWindowResult

    /** The account exists but neither a mail went out nor a password came back: « Renvoyer le mail » gives one. */
    data object NotSent : WorkspaceWindowResult

    /** The address is taken by an unused account, probably an earlier try: it can be tied to this card. */
    data class AlreadyThere(val address: String) : WorkspaceWindowResult

    /** The account may not get a new password from here; nothing was changed at Google. */
    data class NotResettable(val reason: NotResettableReason) : WorkspaceWindowResult
}

/** Everything the window shows, apart from the view model. */
internal data class WorkspaceWindowState(
    val mode: WorkspaceWindowMode,
    val name: String,
    val address: String,
    val check: AddressCheck,
    val personalEmail: String,
    val consentNeeded: Boolean,
    val consentRefused: Boolean,
    val running: Boolean,
    val result: WorkspaceWindowResult?,
) {
    /** A password, a sent mail, or an account that may not be reset from here: only « Fermer » is left. */
    val finished: Boolean
        get() = result is WorkspaceWindowResult.Sent || result is WorkspaceWindowResult.Password ||
            result is WorkspaceWindowResult.NotResettable || result is WorkspaceWindowResult.NotSent
}

internal class WorkspaceWindowActions(
    val onAddress: (String) -> Unit,
    val onPrimary: () -> Unit,
    val onUseSuggestion: (String) -> Unit,
    val onAttach: () -> Unit,
    val onOtherAddress: () -> Unit,
    val onHelp: () -> Unit,
    val onDismiss: () -> Unit,
)

/**
 * The window of « Créer le compte » and « Renvoyer le mail ». It asks for Google's Directory access on the first
 * use, then creates the account at the address (proposed from the rule, editable) or sets a new temporary
 * password. The password is held in this window's memory only and is gone when it closes.
 */
@Composable
internal fun OnboardingWorkspaceDialog(
    viewModel: EventManagerViewModel,
    person: OnboardingPerson,
    fields: List<OnboardingField>,
    compact: Boolean,
    onDismiss: () -> Unit,
) {
    val id = person.id
    val mode = remember(id) {
        if (person.workspace.state == WorkspaceState.NONE) WorkspaceWindowMode.CREATE else WorkspaceWindowMode.RESEND
    }
    val domains by viewModel.volunteerPortalGoogleDomains.collectAsState()
    var address by remember(id) {
        mutableStateOf(if (mode == WorkspaceWindowMode.CREATE) viewModel.proposedWorkspaceAddressFor(person, fields) else person.workspace.email.trim())
    }
    var consentNeeded by remember(id) { mutableStateOf(!viewModel.workspaceConsentGranted()) }
    var consentRefused by remember(id) { mutableStateOf(false) }
    var running by remember(id) { mutableStateOf(false) }
    var result by remember(id) { mutableStateOf<WorkspaceWindowResult?>(null) }
    // Where the suggestion on screen came from, and the suggestion in use with its number: a suggestion Google then
    // refuses (a group, an alias) is never offered again.
    var offeredFrom by remember(id) { mutableStateOf<String?>(null) }
    var inUse by remember(id) { mutableStateOf<Pair<String, Int>?>(null) }

    val personalEmail = valueOf(person, fields, OnboardingTarget.EMAIL).trim()
    val name = remember(person, fields) { volunteerDraft(person, fields).let { "${it.firstName} ${it.lastName}".trim() } }
    val association = viewModel.certificateAssociationName()
    val subject = if (association.isNotBlank()) {
        stringResource(Res.string.onboarding_workspace_mail_subject, association)
    } else {
        stringResource(Res.string.onboarding_workspace_mail_subject_plain)
    }
    val mailText = stringResource(Res.string.onboarding_workspace_mail_default)
    val uriHandler = LocalUriHandler.current

    val state = WorkspaceWindowState(
        mode = mode,
        name = name,
        address = address,
        check = checkWorkspaceAddress(address, domains),
        personalEmail = personalEmail,
        consentNeeded = consentNeeded,
        consentRefused = consentRefused,
        running = running,
        result = result,
    )

    fun run(block: suspend () -> Unit) {
        if (running) return
        running = true
        workspaceWrites.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                result = WorkspaceWindowResult.Error(null, 0, null)
            } finally {
                running = false
            }
        }
    }

    val actions = WorkspaceWindowActions(
        onAddress = {
            address = it
            if (result is WorkspaceWindowResult.Error || result is WorkspaceWindowResult.AlreadyThere) result = null
        },
        onPrimary = {
            if (consentNeeded) {
                run {
                    val granted = viewModel.requestWorkspaceConsent()
                    consentNeeded = !granted
                    consentRefused = !granted
                }
            } else if (!state.running && !state.finished) {
                val target = state.address.trim()
                val from = inUse?.takeIf { (base, n) -> suggestionNumber(base, target) == n }
                run {
                    val outcome = if (mode == WorkspaceWindowMode.CREATE) {
                        viewModel.createWorkspaceAccount(id, target, personalEmail, subject, mailText, from?.first, from?.second ?: 1)
                    } else {
                        viewModel.resendWorkspaceMail(id, personalEmail, subject, mailText)
                    }
                    if (outcome is WorkspaceCreateOutcome.Refused && outcome.suggestion != null) offeredFrom = from?.first ?: target
                    if (outcome is WorkspaceCreateOutcome.Refused && outcome.error == DirectoryError.NO_CONSENT) {
                        consentNeeded = true
                        result = null
                    } else {
                        result = windowResult(outcome, personalEmail)
                    }
                }
            }
        },
        onUseSuggestion = { suggestion ->
            inUse = offeredFrom?.let { base -> suggestionNumber(base, suggestion)?.let { base to it } }
            address = suggestion
            result = null
        },
        onAttach = {
            val there = result as? WorkspaceWindowResult.AlreadyThere
            if (there != null && !running) {
                run { result = windowResult(viewModel.attachWorkspaceAccount(id, there.address, personalEmail, subject, mailText), personalEmail) }
            }
        },
        onOtherAddress = { if (!running) result = null },
        onHelp = { runCatching { uriHandler.openUri(ADMIN_SDK_HELP_URL) } },
        onDismiss = { if (!running) onDismiss() },
    )

    Dialog(
        onDismissRequest = actions.onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        DialogWindowFollowsScreenSize()
        OnboardingWorkspaceWindow(compact = compact, state = state, actions = actions)
    }
}

private fun windowResult(outcome: WorkspaceCreateOutcome, personalEmail: String): WorkspaceWindowResult = when (outcome) {
    is WorkspaceCreateOutcome.Done -> when {
        outcome.mailSent -> WorkspaceWindowResult.Sent(personalEmail)
        outcome.password != null -> WorkspaceWindowResult.Password(
            outcome.password,
            if (personalEmail.isBlank()) WorkspacePasswordReason.NO_MAIL else WorkspacePasswordReason.MAIL_FAILED,
        )
        else -> WorkspaceWindowResult.NotSent
    }
    is WorkspaceCreateOutcome.CreatedNotSaved -> WorkspaceWindowResult.Password(outcome.password, WorkspacePasswordReason.NOT_SAVED)
    is WorkspaceCreateOutcome.Refused -> WorkspaceWindowResult.Error(outcome.error, outcome.status, outcome.suggestion)
    is WorkspaceCreateOutcome.NotResettable -> WorkspaceWindowResult.NotResettable(outcome.reason)
    is WorkspaceCreateOutcome.AlreadyThere -> WorkspaceWindowResult.AlreadyThere(outcome.address)
    is WorkspaceCreateOutcome.NotAllowed -> WorkspaceWindowResult.Error(null, 0, null, outcome.reason)
}

/** The window itself: 520 dp on a wide screen, the whole screen with a top bar under the compact width. */
@Composable
internal fun OnboardingWorkspaceWindow(compact: Boolean, state: WorkspaceWindowState, actions: WorkspaceWindowActions) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(
        if (state.mode == WorkspaceWindowMode.CREATE) Res.string.onboarding_workspace_create else Res.string.onboarding_workspace_resend,
    )
    val intro = state.name.takeIf { it.isNotBlank() }?.let { stringResource(Res.string.onboarding_workspace_for, it) }
    val body: @Composable ColumnScope.() -> Unit = { WorkspaceBody(state, compact, actions) }
    val footer: @Composable () -> Unit = { WorkspaceFooter(state, actions) }

    if (compact) {
        Surface(Modifier.fillMaxSize(), color = scheme.surface) {
            Column(Modifier.fillMaxSize()) {
                Row(
                    Modifier.fillMaxWidth().padding(start = 4.dp, end = 16.dp, top = 8.dp, bottom = 4.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    IconButton(onClick = actions.onDismiss, enabled = !state.running) {
                        Icon(Icons.Filled.Close, contentDescription = stringResource(Res.string.close))
                    }
                    Spacer(Modifier.width(4.dp))
                    Text(
                        title,
                        style = MaterialTheme.typography.titleLarge,
                        fontWeight = FontWeight.SemiBold,
                        color = scheme.onSurface,
                        modifier = Modifier.weight(1f),
                    )
                }
                Column(
                    Modifier.weight(1f).fillMaxWidth().verticalScroll(rememberScrollState())
                        .padding(start = 16.dp, end = 16.dp, top = 4.dp, bottom = 16.dp),
                ) {
                    Overline()
                    if (intro != null) {
                        Text(
                            intro,
                            style = MaterialTheme.typography.bodyMedium,
                            color = scheme.onSurfaceVariant,
                            modifier = Modifier.padding(top = 4.dp),
                        )
                    }
                    Spacer(Modifier.size(16.dp))
                    body()
                }
                HorizontalDivider(color = scheme.outlineVariant.copy(alpha = 0.45f))
                Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 10.dp, bottom = 14.dp)) { footer() }
            }
        }
    } else {
        BoxWithConstraints(Modifier.fillMaxSize().padding(WINDOW_MARGIN), contentAlignment = Alignment.Center) {
            Surface(
                modifier = Modifier.width(WINDOW_WIDTH).heightIn(max = maxHeight),
                shape = MaterialTheme.shapes.extraLarge,
                color = scheme.surfaceContainerHigh,
            ) {
                Column {
                    Column(Modifier.padding(start = 24.dp, end = 24.dp, top = 22.dp)) {
                        Overline()
                        Text(
                            title,
                            style = MaterialTheme.typography.titleLarge,
                            fontWeight = FontWeight.SemiBold,
                            color = scheme.onSurface,
                            modifier = Modifier.padding(top = 10.dp),
                        )
                        if (intro != null) {
                            Text(
                                intro,
                                style = MaterialTheme.typography.bodyMedium,
                                color = scheme.onSurfaceVariant,
                                modifier = Modifier.padding(top = 4.dp),
                            )
                        }
                    }
                    Column(
                        Modifier.weight(1f, fill = false).fillMaxWidth().verticalScroll(rememberScrollState())
                            .padding(start = 24.dp, end = 24.dp, top = 16.dp, bottom = 4.dp),
                    ) { body() }
                    Box(Modifier.fillMaxWidth().padding(start = 24.dp, end = 24.dp, top = 12.dp, bottom = 18.dp)) { footer() }
                }
            }
        }
    }
}

/** « COMPTE GOOGLE WORKSPACE », the small label above the title, as in the form window. */
@Composable
private fun Overline() {
    Text(
        stringResource(Res.string.onboarding_workspace_label).uppercase(),
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.Bold,
        letterSpacing = 0.6.sp,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
    )
}

@Composable
private fun FieldLabel(text: String) {
    Text(text, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
}

@Composable
private fun WorkspaceBody(state: WorkspaceWindowState, compact: Boolean, actions: WorkspaceWindowActions) {
    val scheme = MaterialTheme.colorScheme
    // Once the window is finished (a password, a sent mail, a refusal to reset) the address is only read.
    val editable = state.mode == WorkspaceWindowMode.CREATE && !state.running && !state.finished
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        Block {
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
                if (editable) {
                    val wrong = state.check == AddressCheck.INVALID || state.check == AddressCheck.DOMAIN
                    OutlinedTextField(
                        value = state.address,
                        onValueChange = actions.onAddress,
                        label = { Text(stringResource(Res.string.onboarding_workspace_address)) },
                        singleLine = true,
                        isError = wrong,
                        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Email),
                        supportingText = if (wrong) {
                            {
                                Text(
                                    stringResource(
                                        if (state.check == AddressCheck.DOMAIN) Res.string.onboarding_workspace_err_domain
                                        else Res.string.onboarding_workspace_address_invalid,
                                    ),
                                )
                            }
                        } else {
                            null
                        },
                        modifier = Modifier.fillMaxWidth(),
                    )
                } else {
                    FieldLabel(stringResource(Res.string.onboarding_workspace_address))
                    Text(
                        state.address,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                }
            }
            RowDivider()
            Column(Modifier.fillMaxWidth().padding(start = 16.dp, end = 16.dp, top = 12.dp, bottom = 14.dp)) {
                FieldLabel(stringResource(Res.string.onboarding_workspace_mail_to))
                if (state.personalEmail.isNotBlank()) {
                    Text(
                        state.personalEmail,
                        style = MaterialTheme.typography.bodyLarge,
                        fontWeight = FontWeight.Medium,
                        color = scheme.onSurface,
                    )
                } else {
                    IconLine(
                        text = stringResource(Res.string.onboarding_workspace_no_mail),
                        icon = Icons.Outlined.Info,
                        color = scheme.onSurfaceVariant,
                        modifier = Modifier.padding(top = 4.dp),
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
        if (state.running && !state.consentNeeded) RunningSteps(state)
        ResultView(state, compact, actions)
    }
}

/**
 * The three steps while Google works: creating the account, then the mail. The first login cannot happen here, so
 * it stays open.
 */
@Composable
private fun RunningSteps(state: WorkspaceWindowState) {
    val scheme = MaterialTheme.colorScheme
    val ok = pillColors(PillTone.OK).content
    // A resend starts on an account that exists: only the mail is being done.
    val current = if (state.mode == WorkspaceWindowMode.CREATE) 0 else 1
    val steps = listOf(
        Res.string.onboarding_workspace_step_created,
        Res.string.onboarding_workspace_step_mail,
        Res.string.onboarding_workspace_step_login,
    )
    Column(Modifier.padding(start = 4.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
        steps.forEachIndexed { index, label ->
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                    when {
                        index < current -> Icon(Icons.Filled.CheckCircle, contentDescription = null, tint = ok, modifier = Modifier.size(18.dp))
                        index == current -> CircularProgressIndicator(Modifier.size(15.dp), strokeWidth = 2.dp)
                        else -> Icon(Icons.Outlined.RadioButtonUnchecked, contentDescription = null, tint = scheme.outline, modifier = Modifier.size(18.dp))
                    }
                }
                Spacer(Modifier.width(10.dp))
                Text(
                    stringResource(label),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = if (index == current) FontWeight.Medium else null,
                    color = if (index <= current) scheme.onSurface else scheme.onSurfaceVariant,
                )
            }
        }
    }
}

@Composable
private fun ResultView(state: WorkspaceWindowState, compact: Boolean, actions: WorkspaceWindowActions) {
    val scheme = MaterialTheme.colorScheme
    if (state.consentRefused && state.consentNeeded && !state.running) {
        NoticeBox(text = stringResource(Res.string.onboarding_workspace_consent_refused), icon = Icons.Outlined.WarningAmber, warn = true)
    }
    when (val result = state.result) {
        null -> Unit
        is WorkspaceWindowResult.Sent -> IconLine(
            text = stringResource(
                if (state.mode == WorkspaceWindowMode.CREATE) Res.string.onboarding_workspace_sent else Res.string.onboarding_workspace_resent,
                result.to,
            ),
            icon = Icons.Filled.CheckCircle,
            color = pillColors(PillTone.OK).content,
            style = MaterialTheme.typography.bodyMedium,
            iconSize = 18.dp,
        )
        WorkspaceWindowResult.NotSent -> NoticeBox(
            text = stringResource(Res.string.onboarding_workspace_not_sent, stringResource(Res.string.onboarding_workspace_resend)),
            icon = Icons.Outlined.WarningAmber,
            warn = true,
        )
        is WorkspaceWindowResult.Password -> Column(verticalArrangement = Arrangement.spacedBy(10.dp)) {
            val text = stringResource(
                when (result.reason) {
                    WorkspacePasswordReason.NO_MAIL -> Res.string.onboarding_workspace_password_no_mail
                    WorkspacePasswordReason.MAIL_FAILED -> Res.string.onboarding_workspace_password_mail_failed
                    WorkspacePasswordReason.NOT_SAVED -> Res.string.onboarding_workspace_password_not_saved
                },
            )
            NoticeBox(text = text, icon = Icons.Outlined.Key, warn = result.reason != WorkspacePasswordReason.NO_MAIL)
            OneTimePasswordBox(result.password)
        }
        is WorkspaceWindowResult.AlreadyThere -> NoticeBox(
            text = stringResource(Res.string.onboarding_workspace_already_there),
            icon = Icons.Outlined.Info,
            warn = true,
            below = { modifier ->
                val attach = stringResource(Res.string.onboarding_workspace_attach)
                val other = stringResource(Res.string.onboarding_workspace_other_address)
                if (compact) {
                    Column(modifier) {
                        NoticeButton(attach, Modifier, actions.onAttach)
                        NoticeButton(other, Modifier, actions.onOtherAddress)
                    }
                } else {
                    Row(modifier, horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                        NoticeButton(attach, Modifier, actions.onAttach)
                        NoticeButton(other, Modifier, actions.onOtherAddress)
                    }
                }
            },
        )
        is WorkspaceWindowResult.NotResettable -> NoticeBox(
            text = stringResource(
                when (result.reason) {
                    NotResettableReason.SIGNED_IN -> Res.string.onboarding_workspace_reset_signed_in
                    NotResettableReason.ADMIN -> Res.string.onboarding_workspace_reset_admin
                    NotResettableReason.DOMAIN -> Res.string.onboarding_workspace_reset_domain
                    NotResettableReason.GONE -> Res.string.onboarding_workspace_err_not_found
                    NotResettableReason.NO_DOMAINS -> Res.string.onboarding_workspace_reset_no_domains
                    NotResettableReason.OTHER_OWNER -> Res.string.onboarding_workspace_reset_other_owner
                    NotResettableReason.OTHER_ADDRESS -> Res.string.onboarding_workspace_reset_other_address
                },
            ),
            icon = if (result.reason == NotResettableReason.SIGNED_IN) Icons.Outlined.Info else Icons.Outlined.WarningAmber,
            warn = result.reason != NotResettableReason.SIGNED_IN,
        )
        is WorkspaceWindowResult.Error -> {
            val suggestion = result.suggestion?.takeIf { result.error == DirectoryError.TAKEN && state.mode == WorkspaceWindowMode.CREATE }
            val text = when (result.error) {
                null -> notAllowedText(result.refused)
                DirectoryError.NOT_ADMIN -> stringResource(Res.string.onboarding_workspace_err_not_admin)
                DirectoryError.TAKEN -> stringResource(
                    if (suggestion != null) Res.string.onboarding_workspace_err_taken else Res.string.onboarding_workspace_err_taken_other,
                )
                DirectoryError.BUSY -> stringResource(Res.string.onboarding_workspace_err_busy)
                DirectoryError.DOMAIN -> stringResource(Res.string.onboarding_workspace_err_domain)
                DirectoryError.INVALID -> stringResource(Res.string.onboarding_workspace_err_invalid)
                DirectoryError.LICENSES -> stringResource(Res.string.onboarding_workspace_err_licenses)
                DirectoryError.API_DISABLED -> stringResource(Res.string.onboarding_workspace_err_api)
                DirectoryError.NETWORK -> stringResource(Res.string.onboarding_workspace_err_network)
                DirectoryError.NOT_FOUND -> stringResource(Res.string.onboarding_workspace_err_not_found)
                DirectoryError.FAILED, DirectoryError.NO_CONSENT -> stringResource(Res.string.onboarding_workspace_err_failed, result.status)
            }
            val button: (@Composable (Modifier) -> Unit)? = when {
                suggestion != null -> { modifier ->
                    NoticeButton(stringResource(Res.string.onboarding_workspace_use, suggestion), modifier) { actions.onUseSuggestion(suggestion) }
                }
                result.error == DirectoryError.API_DISABLED -> { modifier ->
                    NoticeButton(stringResource(Res.string.onboarding_workspace_see_help), modifier, actions.onHelp)
                }
                else -> null
            }
            NoticeBox(
                text = text,
                icon = Icons.Outlined.WarningAmber,
                warn = true,
                trailing = if (!compact) button else null,
                below = if (compact) button else null,
            )
        }
    }
}

/** « Impossible pour le moment. », then why when the app can tell. */
@Composable
private fun notAllowedText(reason: NotAllowedReason?): String {
    val why = when (reason) {
        null -> return stringResource(Res.string.onboarding_workspace_not_allowed)
        NotAllowedReason.OFF -> Res.string.onboarding_workspace_refused_off
        NotAllowedReason.NOT_ADMIN -> Res.string.onboarding_workspace_refused_not_admin
        NotAllowedReason.LOCKED -> Res.string.onboarding_workspace_refused_locked
        NotAllowedReason.OFFLINE -> Res.string.onboarding_workspace_refused_offline
        NotAllowedReason.CARD -> Res.string.onboarding_workspace_refused_card
        NotAllowedReason.BUSY -> Res.string.onboarding_workspace_refused_busy
    }
    return stringResource(Res.string.onboarding_workspace_not_allowed_because, stringResource(why))
}

@Composable
private fun NoticeButton(label: String, modifier: Modifier, onClick: () -> Unit) {
    TextButton(
        onClick = onClick,
        contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
        modifier = modifier.heightIn(min = 36.dp),
    ) {
        Text(label, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold, color = pillColors(PillTone.ATTENTION).content)
    }
}

/** « Annuler » and the main button; once a password or a sent mail is shown, only « Fermer ». */
@Composable
private fun WorkspaceFooter(state: WorkspaceWindowState, actions: WorkspaceWindowActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        if (state.finished) {
            FilledTonalButton(onClick = actions.onDismiss) { Text(stringResource(Res.string.close)) }
            return@Row
        }
        TextButton(onClick = actions.onDismiss, enabled = !state.running) { Text(stringResource(Res.string.cancel)) }
        // An account is already there: the choice is in the notice, « Créer » would only find it again.
        if (state.result is WorkspaceWindowResult.AlreadyThere) return@Row
        val label = when {
            state.consentNeeded -> stringResource(Res.string.onboarding_workspace_consent)
            state.mode == WorkspaceWindowMode.CREATE -> stringResource(Res.string.onboarding_workspace_create_button)
            else -> stringResource(Res.string.onboarding_workspace_resend)
        }
        val ready = state.consentNeeded || state.mode == WorkspaceWindowMode.RESEND || state.check == AddressCheck.OK
        Button(
            onClick = actions.onPrimary,
            enabled = !state.running && ready,
            contentPadding = PaddingValues(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
        ) {
            Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                if (state.running) {
                    CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                } else {
                    Icon(
                        when {
                            state.consentNeeded -> Icons.Outlined.VerifiedUser
                            state.mode == WorkspaceWindowMode.CREATE -> Icons.Outlined.PersonAdd
                            else -> Icons.AutoMirrored.Outlined.Send
                        },
                        contentDescription = null,
                        modifier = Modifier.size(18.dp),
                    )
                }
            }
            Spacer(Modifier.width(8.dp))
            Text(label, fontWeight = FontWeight.SemiBold)
        }
    }
}
