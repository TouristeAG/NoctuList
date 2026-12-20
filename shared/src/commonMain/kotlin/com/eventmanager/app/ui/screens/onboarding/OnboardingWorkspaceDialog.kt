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
import androidx.compose.material.icons.outlined.Badge
import androidx.compose.material.icons.outlined.DoneAll
import androidx.compose.material.icons.outlined.Info
import androidx.compose.material.icons.outlined.Key
import androidx.compose.material.icons.outlined.PersonAdd
import androidx.compose.material.icons.outlined.RadioButtonUnchecked
import androidx.compose.material.icons.outlined.Science
import androidx.compose.material.icons.outlined.Refresh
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
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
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
import com.eventmanager.app.onboarding.workspace.PhotoOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceCardDetails
import com.eventmanager.app.onboarding.workspace.WorkspaceConsent
import com.eventmanager.app.onboarding.workspace.WorkspaceCreateOutcome
import com.eventmanager.app.onboarding.workspace.WorkspaceFollowUp
import com.eventmanager.app.onboarding.workspace.WorkspaceGroup
import com.eventmanager.app.onboarding.workspace.WorkspaceOrgUnit
import com.eventmanager.app.onboarding.workspace.WorkspaceStep
import com.eventmanager.app.onboarding.workspace.checkWorkspaceAddress
import com.eventmanager.app.onboarding.workspace.groupChoice
import com.eventmanager.app.onboarding.workspace.savedUnitIn
import com.eventmanager.app.onboarding.workspace.suggestionNumber
import com.eventmanager.app.resources.*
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

/** The list of groups scrolls inside this height: about six rows. */
private val GROUPS_MAX_HEIGHT = 300.dp

/** Where Google explains how to turn the Admin SDK API on in a project. */
private const val ADMIN_SDK_HELP_URL = "https://console.cloud.google.com/apis/library/admin.googleapis.com"

/** A creation runs to its end even when the window is closed meanwhile: Google and the card stay in step. */
private val workspaceWrites = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)

/** Creating the account, giving an existing one a new temporary password, or finishing what a creation left. */
internal enum class WorkspaceWindowMode { CREATE, RESEND, FINISH }

/** Why the temporary password is on screen. */
internal enum class WorkspacePasswordReason { NO_MAIL, MAIL_FAILED, NOT_SAVED }

/** What the last press gave. The password lives only here, in the window's memory. */
internal sealed interface WorkspaceWindowResult {
    /** [simulated]: the simulated Workspace kept the mail back; [to] is where it would have gone. */
    data class Sent(val to: String, val simulated: Boolean = false) : WorkspaceWindowResult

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

    /** « Terminer » ran: the summary of the steps says what was done. */
    data object Finished : WorkspaceWindowResult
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
    /** Google's consent covers the accounts but not the groups and units: why « Autoriser Google » is asked again. */
    val consentAgain: Boolean = false,
    val groups: DirectoryLoad<List<WorkspaceGroup>> = DirectoryLoad.Waiting,
    /** Ticked groups, by address in lower case. */
    val ticked: Set<String> = emptySet(),
    /** The groups ticked by default, listed first. */
    val firstGroups: Set<String> = emptySet(),
    /** Default groups Google no longer has: shown, never sent. */
    val goneGroups: List<WorkspaceGroup> = emptyList(),
    val query: String = "",
    val unitPath: String = "/",
    /** The saved unit is gone at Google and none was chosen here yet: nothing is created until one is. */
    val unitGone: Boolean = false,
    val unitsLoad: DirectoryLoad<List<WorkspaceOrgUnit>> = DirectoryLoad.Waiting,
    val details: WorkspaceCardDetails? = null,
    /** Where a run is, while [running]. */
    val step: WorkspaceStep? = null,
    /** What the steps after the account did, once a run ended. */
    val followUp: WorkspaceFollowUp? = null,
    /** Why « Réessayer » could not run. */
    val retryProblem: WorkspaceWindowResult? = null,
    /** « Terminer »: what the card says is left. */
    val pendingGroups: List<String> = emptyList(),
    val pendingPhoto: Boolean = false,
    /** Group names by address in lower case, for the lines that list groups. */
    val groupNames: Map<String, String> = emptyMap(),
    /** The simulated Workspace acts here: its domains (empty when its file cannot be read); null for the real one. */
    val simulation: List<String>? = null,
) {
    /** A password, a sent mail, a finished « Terminer », or an account that may not be reset: only « Fermer » is left. */
    val finished: Boolean
        get() = result is WorkspaceWindowResult.Sent || result is WorkspaceWindowResult.Password ||
            result is WorkspaceWindowResult.NotResettable || result is WorkspaceWindowResult.NotSent ||
            result is WorkspaceWindowResult.Finished

    /** What is left can be tried again from here: it is kept on the card. */
    val canRetry: Boolean
        get() = finished && mode != WorkspaceWindowMode.RESEND && followUp?.let { it.hasLeft && it.leftSaved } == true

    /** The groups and the unit can still be chosen. */
    val choosing: Boolean
        get() = mode == WorkspaceWindowMode.CREATE && !running && !finished

    fun nameOf(address: String): String = groupNames[address.lowercase()] ?: address
}

internal class WorkspaceWindowActions(
    val onAddress: (String) -> Unit,
    val onPrimary: () -> Unit,
    val onUseSuggestion: (String) -> Unit,
    val onAttach: () -> Unit,
    val onOtherAddress: () -> Unit,
    val onHelp: () -> Unit,
    val onDismiss: () -> Unit,
    val onQuery: (String) -> Unit = {},
    val onToggleGroup: (WorkspaceGroup) -> Unit = {},
    val onReloadGroups: () -> Unit = {},
    val onConsent: () -> Unit = {},
    val onChangeUnit: () -> Unit = {},
    val onRetry: () -> Unit = {},
)

/**
 * The window of « Créer le compte », « Renvoyer le mail » and « Terminer ». It asks for Google's Directory access
 * on the first use (again when the consent lacks the groups and units), then creates the account at the address
 * (proposed from the rule, editable) with the ticked groups and the unit, or sets a new temporary password, or
 * finishes what a creation left. The password is held in this window's memory only and is gone when it closes.
 */
@Composable
internal fun OnboardingWorkspaceDialog(
    viewModel: EventManagerViewModel,
    person: OnboardingPerson,
    fields: List<OnboardingField>,
    compact: Boolean,
    onDismiss: () -> Unit,
    /** Opened from « Terminer »: the card has something left to do. */
    finish: Boolean = false,
) {
    val id = person.id
    val mode = remember(id) {
        when {
            finish && person.workspace.state != WorkspaceState.NONE && person.workspace.hasPending -> WorkspaceWindowMode.FINISH
            person.workspace.state == WorkspaceState.NONE -> WorkspaceWindowMode.CREATE
            else -> WorkspaceWindowMode.RESEND
        }
    }
    val domains by viewModel.volunteerPortalGoogleDomains.collectAsState()
    val defaultGroups by viewModel.onboardingWorkspaceGroups.collectAsState()
    val savedUnit by viewModel.onboardingWorkspaceOrgUnit.collectAsState()
    var address by remember(id) {
        mutableStateOf(if (mode == WorkspaceWindowMode.CREATE) viewModel.proposedWorkspaceAddressFor(person, fields) else person.workspace.email.trim())
    }
    var consentLevel by remember(id) { mutableStateOf(viewModel.workspaceConsentLevel()) }
    // Asked once in this window: a consent that still lacks the groups does not block the creation.
    var consentAsked by remember(id) { mutableStateOf(false) }
    var consentRefused by remember(id) { mutableStateOf(false) }
    var running by remember(id) { mutableStateOf(false) }
    var result by remember(id) { mutableStateOf<WorkspaceWindowResult?>(null) }
    var step by remember(id) { mutableStateOf<WorkspaceStep?>(null) }
    var followUp by remember(id) { mutableStateOf<WorkspaceFollowUp?>(null) }
    var retryProblem by remember(id) { mutableStateOf<WorkspaceWindowResult?>(null) }
    // Where the suggestion on screen came from, and the suggestion in use with its number: a suggestion Google then
    // refuses (a group, an alias) is never offered again.
    var offeredFrom by remember(id) { mutableStateOf<String?>(null) }
    var inUse by remember(id) { mutableStateOf<Pair<String, Int>?>(null) }

    var groupsLoad by remember(id) { mutableStateOf<DirectoryLoad<List<WorkspaceGroup>>>(DirectoryLoad.Waiting) }
    var unitsLoad by remember(id) { mutableStateOf<DirectoryLoad<List<WorkspaceOrgUnit>>>(DirectoryLoad.Waiting) }
    var groupsAttempt by remember(id) { mutableIntStateOf(0) }
    var unitsAttempt by remember(id) { mutableIntStateOf(0) }
    var userTicked by remember(id) { mutableStateOf<Set<String>?>(null) }
    var query by remember(id) { mutableStateOf("") }
    var chosenUnit by remember(id) { mutableStateOf<String?>(null) }
    var pickingUnit by remember(id) { mutableStateOf(false) }

    val personalEmail = valueOf(person, fields, OnboardingTarget.EMAIL).trim()
    val name = remember(person, fields) { volunteerDraft(person, fields).let { "${it.firstName} ${it.lastName}".trim() } }
    val details = remember(person, fields) { viewModel.workspaceCardDetails(person, fields) }
    val association = viewModel.certificateAssociationName()
    val subject = if (association.isNotBlank()) {
        stringResource(Res.string.onboarding_workspace_mail_subject, association)
    } else {
        stringResource(Res.string.onboarding_workspace_mail_subject_plain)
    }
    val mailText = stringResource(Res.string.onboarding_workspace_mail_default)
    val uriHandler = LocalUriHandler.current
    val simulation = remember(id) { if (viewModel.workspaceSimulated) viewModel.workspaceSimulationDomains() else null }
    fun windowResult(outcome: WorkspaceCreateOutcome, personalEmail: String) =
        windowResult(outcome, personalEmail, mailSimulated = viewModel.workspaceMailSimulated())

    val needsGroups = mode == WorkspaceWindowMode.CREATE || (mode == WorkspaceWindowMode.FINISH && person.workspace.pendingGroups.isNotEmpty())
    val consentNeeded = consentLevel == WorkspaceConsent.NONE ||
        (needsGroups && consentLevel == WorkspaceConsent.ACCOUNTS_ONLY && !consentAsked)

    // The lists are read once Google's consent allows it, and again on « Réessayer ».
    LaunchedEffect(mode, consentLevel, consentNeeded, groupsAttempt) {
        if (mode != WorkspaceWindowMode.CREATE) return@LaunchedEffect
        groupsLoad = when {
            consentNeeded -> DirectoryLoad.Waiting
            consentLevel != WorkspaceConsent.FULL -> DirectoryLoad.NoAccess
            else -> {
                groupsLoad = DirectoryLoad.Loading
                viewModel.loadWorkspaceGroups().toLoad()
            }
        }
    }
    LaunchedEffect(mode, consentLevel, consentNeeded, unitsAttempt) {
        if (mode != WorkspaceWindowMode.CREATE) return@LaunchedEffect
        unitsLoad = when {
            consentNeeded -> DirectoryLoad.Waiting
            consentLevel != WorkspaceConsent.FULL -> DirectoryLoad.NoAccess
            else -> {
                unitsLoad = DirectoryLoad.Loading
                viewModel.loadWorkspaceOrgUnits().toLoad()
            }
        }
    }

    val readyGroups = (groupsLoad as? DirectoryLoad.Ready)?.items
    val choice = remember(readyGroups, defaultGroups) { groupChoice(readyGroups.orEmpty(), defaultGroups) }
    val ticked = if (readyGroups == null) emptySet() else userTicked ?: choice.ticked
    val readyUnits = (unitsLoad as? DirectoryLoad.Ready)?.items
    val unitPath = chosenUnit ?: readyUnits?.let { savedUnitIn(it, savedUnit) } ?: savedUnit
    val unitGone = chosenUnit == null && readyUnits != null && savedUnitIn(readyUnits, savedUnit) == null
    val groupNames = remember(readyGroups, defaultGroups) {
        (defaultGroups + readyGroups.orEmpty()).associate { it.email.lowercase() to it.name }
    }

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
        consentAgain = consentNeeded && consentLevel == WorkspaceConsent.ACCOUNTS_ONLY,
        groups = groupsLoad,
        ticked = ticked,
        firstGroups = choice.ticked,
        goneGroups = if (readyGroups == null) emptyList() else choice.gone,
        query = query,
        unitPath = unitPath,
        unitGone = unitGone,
        unitsLoad = unitsLoad,
        details = details.takeIf { !it.isEmpty },
        step = step,
        followUp = followUp,
        retryProblem = retryProblem,
        pendingGroups = person.workspace.pendingGroups,
        pendingPhoto = person.workspace.pendingPhoto,
        groupNames = groupNames,
        simulation = simulation,
    )

    fun run(block: suspend () -> Unit) {
        if (running) return
        running = true
        step = null
        workspaceWrites.launch {
            try {
                block()
            } catch (e: CancellationException) {
                throw e
            } catch (_: Exception) {
                result = WorkspaceWindowResult.Error(null, 0, null)
            } finally {
                running = false
                step = null
            }
        }
    }

    /** Asks Google's consent; true when accounts may be created afterwards. */
    suspend fun askConsent(): Boolean {
        val granted = viewModel.requestWorkspaceConsent()
        consentLevel = viewModel.workspaceConsentLevel()
        consentAsked = true
        consentRefused = !granted
        return granted
    }

    val actions = WorkspaceWindowActions(
        onAddress = {
            address = it
            if (result is WorkspaceWindowResult.Error || result is WorkspaceWindowResult.AlreadyThere) result = null
        },
        onPrimary = {
            if (state.consentNeeded) {
                run { askConsent() }
            } else if (!state.running && !state.finished) {
                when (mode) {
                    WorkspaceWindowMode.CREATE -> {
                        val target = state.address.trim()
                        val from = inUse?.takeIf { (base, n) -> suggestionNumber(base, target) == n }
                        // Google's own spelling of each ticked group; the defaults Google no longer has are left out.
                        val groups = readyGroups.orEmpty().filter { it.email.lowercase() in ticked }.map { it.email }
                        run {
                            val outcome = viewModel.createWorkspaceAccount(
                                id, target, personalEmail, subject, mailText, from?.first, from?.second ?: 1,
                                groups = groups,
                                orgUnitPath = unitPath,
                                onStep = { step = it },
                            )
                            if (outcome is WorkspaceCreateOutcome.Refused && outcome.suggestion != null) offeredFrom = from?.first ?: target
                            if (outcome is WorkspaceCreateOutcome.Refused && outcome.error == DirectoryError.NO_CONSENT) {
                                consentLevel = WorkspaceConsent.NONE
                                result = null
                            } else {
                                if (outcome is WorkspaceCreateOutcome.Refused && outcome.error == DirectoryError.ORG_UNIT) {
                                    chosenUnit = null
                                    unitsAttempt++
                                }
                                result = windowResult(outcome, personalEmail)
                                followUp = followUpOf(outcome)
                            }
                        }
                    }
                    WorkspaceWindowMode.RESEND -> run {
                        val outcome = viewModel.resendWorkspaceMail(id, personalEmail, subject, mailText)
                        if (outcome is WorkspaceCreateOutcome.Refused && outcome.error == DirectoryError.NO_CONSENT) {
                            consentLevel = WorkspaceConsent.NONE
                            result = null
                        } else {
                            result = windowResult(outcome, personalEmail)
                        }
                    }
                    WorkspaceWindowMode.FINISH -> run {
                        val outcome = viewModel.finishWorkspaceAccount(id) { step = it }
                        result = windowResult(outcome, personalEmail)
                        followUp = followUpOf(outcome)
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
                val groups = readyGroups.orEmpty().filter { it.email.lowercase() in ticked }.map { it.email }
                run {
                    val outcome = viewModel.attachWorkspaceAccount(id, there.address, personalEmail, subject, mailText, groups) { step = it }
                    result = windowResult(outcome, personalEmail)
                    followUp = followUpOf(outcome)
                }
            }
        },
        onOtherAddress = { if (!running) result = null },
        onHelp = { runCatching { uriHandler.openUri(ADMIN_SDK_HELP_URL) } },
        onDismiss = { if (!running) onDismiss() },
        onQuery = { query = it },
        onToggleGroup = { group ->
            val key = group.email.lowercase()
            userTicked = if (key in ticked) ticked - key else ticked + key
        },
        onReloadGroups = { groupsAttempt++ },
        onConsent = {
            run {
                askConsent()
                groupsAttempt++
                unitsAttempt++
            }
        },
        onChangeUnit = { if (!running) pickingUnit = true },
        onRetry = {
            if (!running && state.canRetry) {
                run {
                    // Google asked again, or the consent lacks the groups: ask before trying.
                    val groupsLeft = followUp?.groupsLeft.orEmpty().isNotEmpty()
                    if (followUp?.needsConsent == true || (groupsLeft && viewModel.workspaceConsentLevel() != WorkspaceConsent.FULL)) {
                        askConsent()
                    }
                    val before = followUp
                    when (val outcome = viewModel.finishWorkspaceAccount(id) { step = it }) {
                        is WorkspaceCreateOutcome.Finished -> {
                            retryProblem = null
                            followUp = outcome.followUp.copy(
                                // What the creation already did stays said.
                                groupsAdded = before?.groupsAdded.orEmpty() + outcome.followUp.groupsAdded,
                                groupsGone = before?.groupsGone.orEmpty() + outcome.followUp.groupsGone,
                                photo = if (outcome.followUp.photo == PhotoOutcome.NONE && before?.photo != PhotoOutcome.LEFT) {
                                    before?.photo ?: PhotoOutcome.NONE
                                } else {
                                    outcome.followUp.photo
                                },
                                detailsDropped = before?.detailsDropped == true,
                            )
                        }
                        else -> retryProblem = windowResult(outcome, personalEmail)
                    }
                }
            }
        },
    )

    Dialog(
        onDismissRequest = actions.onDismiss,
        properties = DialogProperties(usePlatformDefaultWidth = false, dismissOnBackPress = true, dismissOnClickOutside = false),
    ) {
        DialogWindowFollowsScreenSize()
        OnboardingWorkspaceWindow(compact = compact, state = state, actions = actions)
    }

    if (pickingUnit) {
        WorkspaceUnitPickerDialog(
            viewModel = viewModel,
            initial = unitPath,
            onChoose = {
                chosenUnit = it
                pickingUnit = false
                if (result is WorkspaceWindowResult.Error) result = null
            },
            onDismiss = { pickingUnit = false },
        )
    }
}

private fun followUpOf(outcome: WorkspaceCreateOutcome): WorkspaceFollowUp? = when (outcome) {
    is WorkspaceCreateOutcome.Done -> outcome.followUp
    is WorkspaceCreateOutcome.CreatedNotSaved -> outcome.followUp
    is WorkspaceCreateOutcome.Finished -> outcome.followUp
    else -> null
}

private fun windowResult(outcome: WorkspaceCreateOutcome, personalEmail: String, mailSimulated: Boolean): WorkspaceWindowResult = when (outcome) {
    is WorkspaceCreateOutcome.Done -> when {
        outcome.mailSent -> WorkspaceWindowResult.Sent(personalEmail, simulated = mailSimulated)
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
    is WorkspaceCreateOutcome.Finished -> WorkspaceWindowResult.Finished
    else -> WorkspaceWindowResult.Error(null, 0, null)
}

/** The window itself: 520 dp on a wide screen, the whole screen with a top bar under the compact width. */
@Composable
internal fun OnboardingWorkspaceWindow(compact: Boolean, state: WorkspaceWindowState, actions: WorkspaceWindowActions) {
    val scheme = MaterialTheme.colorScheme
    val title = stringResource(
        when (state.mode) {
            WorkspaceWindowMode.CREATE -> Res.string.onboarding_workspace_create
            WorkspaceWindowMode.RESEND -> Res.string.onboarding_workspace_resend
            WorkspaceWindowMode.FINISH -> Res.string.onboarding_workspace_finish_title
        },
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

/** A section title inside the window, with an optional count at its end. */
@Composable
private fun SectionHeader(title: String, end: String? = null) {
    Row(Modifier.fillMaxWidth().padding(start = 4.dp, end = 4.dp, top = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(
            title,
            style = MaterialTheme.typography.titleSmall,
            fontWeight = FontWeight.SemiBold,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = Modifier.weight(1f),
        )
        if (end != null) {
            Text(end, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun WorkspaceBody(state: WorkspaceWindowState, compact: Boolean, actions: WorkspaceWindowActions) {
    val scheme = MaterialTheme.colorScheme
    // Once the window is finished (a password, a sent mail, a refusal to reset) the address is only read.
    val editable = state.choosing
    Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
        state.simulation?.let { WorkspaceSimulationBanner(it) }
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
            if (state.mode != WorkspaceWindowMode.FINISH) {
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
        }
        if (state.choosing) {
            GroupsSection(state, actions)
            UnitSection(state, compact, actions)
            state.details?.let { FromCardLine(it) }
        }
        if (state.mode == WorkspaceWindowMode.FINISH && !state.running && !state.finished) LeftToDo(state)
        if (state.running && !state.consentNeeded) RunningSteps(state)
        ResultView(state, compact, actions)
        if (!state.running) {
            state.followUp?.let { FollowUpSummary(state, it) }
            state.retryProblem?.let { ProblemView(it, state, compact, actions) }
        }
    }
}

/** « Groupes »: Google's groups with the defaults ticked, or why they are not there yet. */
@Composable
private fun GroupsSection(state: WorkspaceWindowState, actions: WorkspaceWindowActions) {
    val scheme = MaterialTheme.colorScheme
    val ready = (state.groups as? DirectoryLoad.Ready)?.items
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(
            stringResource(Res.string.onboarding_workspace_groups),
            end = ready?.takeIf { it.isNotEmpty() }?.let {
                stringResource(Res.string.onboarding_workspace_groups_count, state.ticked.size, it.size)
            },
        )
        Block {
            val padded = Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 14.dp)
            when (val load = state.groups) {
                DirectoryLoad.Waiting -> Text(
                    stringResource(Res.string.onboarding_workspace_groups_after_consent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = padded,
                )
                DirectoryLoad.Loading -> LoadingLine(stringResource(Res.string.onboarding_workspace_groups_loading), padded)
                DirectoryLoad.NoAccess -> Box(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    ProblemLine(
                        stringResource(Res.string.onboarding_workspace_groups_no_access),
                        actions.onConsent,
                        stringResource(Res.string.onboarding_workspace_consent),
                    )
                }
                is DirectoryLoad.Failed -> Box(Modifier.padding(start = 16.dp, end = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    ProblemLine(stringResource(Res.string.onboarding_workspace_groups_error, load.status), actions.onReloadGroups)
                }
                is DirectoryLoad.Ready -> if (load.items.isEmpty()) {
                    Text(
                        stringResource(Res.string.onboarding_workspace_groups_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                        modifier = padded,
                    )
                } else {
                    GroupChecklist(
                        groups = remember(load.items, state.firstGroups) {
                            defaultsFirst(groupChoice(load.items, emptyList()).groups, state.firstGroups)
                        },
                        ticked = state.ticked,
                        query = state.query,
                        enabled = !state.running,
                        maxHeight = GROUPS_MAX_HEIGHT,
                        onQuery = actions.onQuery,
                        onToggle = actions.onToggleGroup,
                        gone = state.goneGroups,
                    )
                }
            }
        }
    }
}

/** « Unité d'organisation »: the unit the account goes to, and « Changer »; a saved unit Google lost is said. */
@Composable
private fun UnitSection(state: WorkspaceWindowState, compact: Boolean, actions: WorkspaceWindowActions) {
    val scheme = MaterialTheme.colorScheme
    if (state.unitGone) {
        val choose: @Composable (Modifier) -> Unit = { modifier ->
            NoticeButton(stringResource(Res.string.onboarding_accounts_choose), modifier, actions.onChangeUnit)
        }
        NoticeBox(
            text = stringResource(Res.string.onboarding_workspace_unit_gone, state.unitPath),
            icon = Icons.Outlined.WarningAmber,
            warn = true,
            trailing = if (!compact) choose else null,
            below = if (compact) choose else null,
        )
        return
    }
    Block {
        Row(
            Modifier.fillMaxWidth().padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f)) {
                FieldLabel(stringResource(Res.string.onboarding_workspace_unit))
                Text(
                    unitLabel(state.unitPath),
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = scheme.onSurface,
                )
            }
            if (state.unitsLoad == DirectoryLoad.Loading) {
                CircularProgressIndicator(Modifier.padding(end = 12.dp).size(16.dp), strokeWidth = 2.dp)
            } else {
                TextButton(
                    onClick = actions.onChangeUnit,
                    enabled = state.unitsLoad != DirectoryLoad.Waiting && !state.running,
                    contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp),
                ) {
                    Text(stringResource(Res.string.onboarding_workspace_unit_change), fontWeight = FontWeight.SemiBold)
                }
            }
        }
    }
}

/** « Repris de la fiche : photo et téléphone », only for what the card has. */
@Composable
private fun FromCardLine(details: WorkspaceCardDetails) {
    val text = stringResource(
        when {
            details.photo && details.phone.isNotEmpty() -> Res.string.onboarding_workspace_from_card_both
            details.photo -> Res.string.onboarding_workspace_from_card_photo
            else -> Res.string.onboarding_workspace_from_card_phone
        },
    )
    IconLine(
        text = text,
        icon = Icons.Outlined.Badge,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        style = MaterialTheme.typography.bodySmall,
        modifier = Modifier.padding(start = 4.dp),
    )
}

/** « Terminer »: what the card says is left, before the run. */
@Composable
private fun LeftToDo(state: WorkspaceWindowState) {
    val scheme = MaterialTheme.colorScheme
    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
        SectionHeader(stringResource(Res.string.onboarding_workspace_left))
        Block {
            Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                if (state.pendingGroups.isNotEmpty()) {
                    IconLine(
                        text = stringResource(Res.string.onboarding_workspace_left_groups, state.pendingGroups.joinToString(", ") { state.nameOf(it) }),
                        icon = Icons.Outlined.RadioButtonUnchecked,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
                if (state.pendingPhoto) {
                    IconLine(
                        text = stringResource(Res.string.onboarding_workspace_left_photo),
                        icon = Icons.Outlined.RadioButtonUnchecked,
                        color = scheme.onSurface,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                }
            }
        }
    }
}

/** One step of a run: what it is about, and whether it is planned for this run. */
private enum class PlannedStep { ACCOUNT, MAIL, GROUPS, PHOTO }

/** The steps of this run, in order. */
private fun plannedSteps(state: WorkspaceWindowState): List<PlannedStep> = when (state.mode) {
    WorkspaceWindowMode.CREATE -> buildList {
        add(PlannedStep.ACCOUNT)
        add(PlannedStep.MAIL)
        if (state.ticked.isNotEmpty()) add(PlannedStep.GROUPS)
        if (state.details?.photo == true) add(PlannedStep.PHOTO)
    }
    WorkspaceWindowMode.RESEND -> listOf(PlannedStep.MAIL)
    WorkspaceWindowMode.FINISH -> buildList {
        // « Réessayer » after a creation tries what the creation left; « Terminer » what the card says.
        val groups = state.followUp?.groupsLeft ?: state.pendingGroups
        val photo = state.followUp?.let { it.photo == PhotoOutcome.LEFT } ?: state.pendingPhoto
        if (groups.isNotEmpty()) add(PlannedStep.GROUPS)
        if (photo) add(PlannedStep.PHOTO)
    }
}

private fun WorkspaceStep.planned(): PlannedStep = when (this) {
    WorkspaceStep.Account -> PlannedStep.ACCOUNT
    WorkspaceStep.Mail -> PlannedStep.MAIL
    is WorkspaceStep.Groups -> PlannedStep.GROUPS
    WorkspaceStep.Photo -> PlannedStep.PHOTO
}

/** The steps while Google works, the current one named with its spinner; the ones before it ticked. */
@Composable
private fun RunningSteps(state: WorkspaceWindowState) {
    val scheme = MaterialTheme.colorScheme
    val ok = pillColors(PillTone.OK).content
    // A retry after a creation runs the steps « Terminer » runs.
    val plan = plannedSteps(if (state.finished) state.copy(mode = WorkspaceWindowMode.FINISH) else state)
    val current = state.step?.planned()?.let { plan.indexOf(it) }?.takeIf { it >= 0 } ?: 0
    Block {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            plan.forEachIndexed { index, planned ->
                val label = when (planned) {
                    PlannedStep.ACCOUNT -> stringResource(Res.string.onboarding_workspace_running_account)
                    PlannedStep.MAIL -> stringResource(Res.string.onboarding_workspace_running_mail)
                    PlannedStep.GROUPS -> {
                        val groups = state.step as? WorkspaceStep.Groups
                        if (index == current && groups != null) {
                            stringResource(Res.string.onboarding_workspace_running_groups, groups.done + 1, groups.total)
                        } else {
                            stringResource(Res.string.onboarding_workspace_running_groups_plain)
                        }
                    }
                    PlannedStep.PHOTO -> stringResource(Res.string.onboarding_workspace_running_photo)
                }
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
                        label,
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = if (index == current) FontWeight.Medium else null,
                        color = if (index <= current) scheme.onSurface else scheme.onSurfaceVariant,
                    )
                }
            }
        }
    }
}

/** What the steps after the account did and what is left, one line each, in a block. */
@Composable
private fun FollowUpSummary(state: WorkspaceWindowState, followUp: WorkspaceFollowUp) {
    val scheme = MaterialTheme.colorScheme
    val ok = pillColors(PillTone.OK).content
    val warn = pillColors(PillTone.ATTENTION).content
    val lines = mutableListOf<Triple<String, ImageVector, Color>>()
    fun names(list: List<String>) = list.joinToString(", ") { state.nameOf(it) }
    if (followUp.groupsAdded.isNotEmpty()) {
        lines += Triple(stringResource(Res.string.onboarding_workspace_done_groups, names(followUp.groupsAdded)), Icons.Filled.CheckCircle, ok)
    }
    if (followUp.groupsLeft.isNotEmpty()) {
        val text = if (followUp.groupsLeft.size == 1) {
            stringResource(Res.string.onboarding_workspace_done_groups_left_one, names(followUp.groupsLeft))
        } else {
            stringResource(Res.string.onboarding_workspace_done_groups_left_many, followUp.groupsLeft.size, names(followUp.groupsLeft))
        }
        lines += Triple(text, Icons.Outlined.WarningAmber, warn)
    }
    if (followUp.groupsGone.isNotEmpty()) {
        lines += Triple(stringResource(Res.string.onboarding_workspace_done_groups_gone, names(followUp.groupsGone)), Icons.Outlined.Info, scheme.onSurfaceVariant)
    }
    when (followUp.photo) {
        PhotoOutcome.NONE -> Unit
        PhotoOutcome.ADDED -> lines += Triple(stringResource(Res.string.onboarding_workspace_done_photo), Icons.Filled.CheckCircle, ok)
        PhotoOutcome.LEFT -> lines += Triple(stringResource(Res.string.onboarding_workspace_done_photo_left), Icons.Outlined.WarningAmber, warn)
        PhotoOutcome.DROPPED ->
            lines += Triple(stringResource(Res.string.onboarding_workspace_done_photo_dropped), Icons.Outlined.Info, scheme.onSurfaceVariant)
        PhotoOutcome.SIGNED_IN ->
            lines += Triple(stringResource(Res.string.onboarding_workspace_done_photo_signed_in), Icons.Outlined.Info, scheme.onSurfaceVariant)
    }
    if (followUp.detailsDropped) {
        lines += Triple(stringResource(Res.string.onboarding_workspace_done_details_dropped), Icons.Outlined.Info, scheme.onSurfaceVariant)
    }
    if (followUp.needsConsent && followUp.hasLeft) {
        lines += Triple(stringResource(Res.string.onboarding_workspace_done_consent), Icons.Outlined.VerifiedUser, warn)
    }
    if (followUp.hasLeft && !followUp.leftSaved) {
        lines += Triple(stringResource(Res.string.onboarding_workspace_done_not_kept), Icons.Outlined.WarningAmber, warn)
    }
    if (state.mode == WorkspaceWindowMode.FINISH && !followUp.hasLeft) {
        lines += Triple(stringResource(Res.string.onboarding_workspace_done_all), Icons.Outlined.DoneAll, ok)
    }
    if (lines.isEmpty()) return
    Block {
        Column(Modifier.fillMaxWidth().padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            lines.forEach { (text, icon, color) ->
                IconLine(
                    text = text,
                    icon = icon,
                    color = if (color == ok) scheme.onSurface else color,
                    style = MaterialTheme.typography.bodyMedium,
                    iconSize = 18.dp,
                )
            }
        }
    }
}

@Composable
private fun ResultView(state: WorkspaceWindowState, compact: Boolean, actions: WorkspaceWindowActions) {
    if (state.consentRefused && state.consentNeeded && !state.running) {
        NoticeBox(text = stringResource(Res.string.onboarding_workspace_consent_refused), icon = Icons.Outlined.WarningAmber, warn = true)
    }
    state.result?.let { ProblemView(it, state, compact, actions) }
}

/** One result: the sent mail, the password, or what went wrong. */
@Composable
private fun ProblemView(result: WorkspaceWindowResult, state: WorkspaceWindowState, compact: Boolean, actions: WorkspaceWindowActions) {
    when (result) {
        WorkspaceWindowResult.Finished -> Unit
        is WorkspaceWindowResult.Sent -> if (result.simulated) {
            IconLine(
                text = stringResource(Res.string.onboarding_workspace_sim_mail, result.to),
                icon = Icons.Outlined.Science,
                color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.bodyMedium,
                iconSize = 18.dp,
            )
        } else IconLine(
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
                    else -> Res.string.onboarding_workspace_reset_other_address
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
                DirectoryError.ORG_UNIT -> stringResource(Res.string.onboarding_workspace_err_org_unit)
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
        else -> Res.string.onboarding_workspace_refused_busy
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

/** « Annuler » and the main button; once a password or a sent mail is shown, « Fermer », with « Réessayer » when something is left. */
@Composable
private fun WorkspaceFooter(state: WorkspaceWindowState, actions: WorkspaceWindowActions) {
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.End)) {
        if (state.finished) {
            if (state.canRetry) {
                TextButton(onClick = actions.onDismiss, enabled = !state.running) { Text(stringResource(Res.string.close)) }
                Button(
                    onClick = actions.onRetry,
                    enabled = !state.running,
                    contentPadding = PaddingValues(start = 16.dp, end = 20.dp, top = 10.dp, bottom = 10.dp),
                ) {
                    Box(Modifier.size(18.dp), contentAlignment = Alignment.Center) {
                        if (state.running) {
                            CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                        } else {
                            Icon(Icons.Outlined.Refresh, contentDescription = null, modifier = Modifier.size(18.dp))
                        }
                    }
                    Spacer(Modifier.width(8.dp))
                    Text(stringResource(Res.string.onboarding_workspace_retry), fontWeight = FontWeight.SemiBold)
                }
            } else {
                FilledTonalButton(onClick = actions.onDismiss, enabled = !state.running) { Text(stringResource(Res.string.close)) }
            }
            return@Row
        }
        TextButton(onClick = actions.onDismiss, enabled = !state.running) { Text(stringResource(Res.string.cancel)) }
        // An account is already there: the choice is in the notice, « Créer » would only find it again.
        if (state.result is WorkspaceWindowResult.AlreadyThere) return@Row
        val label = when {
            state.consentNeeded -> stringResource(Res.string.onboarding_workspace_consent)
            state.mode == WorkspaceWindowMode.CREATE -> stringResource(Res.string.onboarding_workspace_create_button)
            state.mode == WorkspaceWindowMode.FINISH -> stringResource(Res.string.onboarding_workspace_finish)
            else -> stringResource(Res.string.onboarding_workspace_resend)
        }
        // A creation waits for the lists being read, and for a unit when the saved one is gone.
        val listsRead = state.groups != DirectoryLoad.Loading && state.unitsLoad != DirectoryLoad.Loading
        val ready = when {
            state.consentNeeded -> true
            state.mode == WorkspaceWindowMode.CREATE -> state.check == AddressCheck.OK && listsRead && !state.unitGone
            else -> true
        }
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
                            state.mode == WorkspaceWindowMode.FINISH -> Icons.Outlined.DoneAll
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
