package com.eventmanager.app.ui.components.settings

import com.eventmanager.app.ui.components.admin.defaultExit
import com.eventmanager.app.ui.components.admin.defaultEnter
import com.eventmanager.app.ui.components.admin.adminMotionOn
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.KeyboardArrowRight
import androidx.compose.material.icons.automirrored.outlined.Assignment
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.ExpandLess
import androidx.compose.material.icons.filled.ExpandMore
import androidx.compose.material.icons.filled.Sync
import androidx.compose.material.icons.outlined.ContentCopy
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Link
import androidx.compose.material.icons.outlined.Schedule
import androidx.compose.material.icons.outlined.TableChart
import androidx.compose.material.icons.outlined.UploadFile
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.FilledTonalButton
import androidx.compose.material3.Icon
import androidx.compose.material3.LocalContentColor
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.onboarding.CheckAbility
import com.eventmanager.app.onboarding.CheckAgeSentence
import com.eventmanager.app.onboarding.CheckLine
import com.eventmanager.app.onboarding.checkAge
import com.eventmanager.app.onboarding.checkAgeSentence
import com.eventmanager.app.onboarding.CheckLineKind
import com.eventmanager.app.onboarding.CheckStatus
import com.eventmanager.app.onboarding.ChoiceBlock
import com.eventmanager.app.onboarding.FormChoice
import com.eventmanager.app.onboarding.FormChoiceState
import com.eventmanager.app.onboarding.HookAddressRead
import com.eventmanager.app.onboarding.HookRotation
import com.eventmanager.app.onboarding.HookState
import com.eventmanager.app.onboarding.LinkedPill
import com.eventmanager.app.onboarding.ServerSwitchLine
import com.eventmanager.app.onboarding.ImportResult
import com.eventmanager.app.onboarding.LinkOutcome
import com.eventmanager.app.onboarding.OnboardingFormSource
import com.eventmanager.app.onboarding.OnboardingServerInfo
import com.eventmanager.app.onboarding.OnboardingService
import com.eventmanager.app.onboarding.OnboardingSourceKind
import com.eventmanager.app.onboarding.ServerProblem
import com.eventmanager.app.onboarding.ServerRead
import com.eventmanager.app.onboarding.checkLine
import com.eventmanager.app.onboarding.checkStatus
import com.eventmanager.app.onboarding.formChoices
import com.eventmanager.app.onboarding.hookState
import com.eventmanager.app.onboarding.linkedPill
import com.eventmanager.app.onboarding.serverSwitchLine
import com.eventmanager.app.onboarding.displayBreaks
import com.eventmanager.app.ui.components.rememberSensitiveCopy
import com.eventmanager.app.onboarding.localCheckLine
import com.eventmanager.app.onboarding.onboardingSourceKey
import com.eventmanager.app.onboarding.serverAlive
import com.eventmanager.app.onboarding.serverRead
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.platform.rememberOnboardingCsvPicker
import com.eventmanager.app.ui.screens.onboarding.onboardingCheckText
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Under this width the linked form's pill and « Changer » go on their own line. */
private val SourceCompactWidth = 480.dp
private val TileSize = 40.dp

/** A dialog of the block. */
private sealed interface FormDialog {
    data class Link(val kind: OnboardingSourceKind, val address: String = "") : FormDialog
    data class ConfirmChange(val kind: OnboardingSourceKind) : FormDialog
    data object ConfirmRemove : FormDialog
    data object ConfirmReimport : FormDialog
    data class Linked(val done: LinkOutcome.Done, val kind: OnboardingSourceKind) : FormDialog
    data class CsvResult(val outcome: LinkOutcome) : FormDialog
    data class ReimportResult(val result: ImportResult?) : FormDialog
    data class Message(val text: String) : FormDialog

    /** Another form is linked: changing to the reception link asks first. */
    data object ConfirmHookChange : FormDialog
    data object NewHookLink : FormDialog
}

/** The reception link's address for the organisation admin: being read, then as read ([HookAddressRead]). */
private sealed interface HookAddress {
    data object Loading : HookAddress
    data class Read(val read: HookAddressRead) : HookAddress
}

private fun isGoogle(kind: OnboardingSourceKind) =
    kind == OnboardingSourceKind.GOOGLE_FORMS || kind == OnboardingSourceKind.GOOGLE_SHEETS

/**
 * The block « Formulaire », first on the Intégration settings page. Without a linked form: what the block is for and
 * where answers land, then one row per way to bring sign-ups in. With one: the form and its state, the last check,
 * consent when this computer needs it, re-import, and the CSV import, which stays available next to a form.
 *
 * Only the organisation admin ([canEdit]) changes it; « Vérifier » is open to anyone who can use the board. [enabled]
 * is false while the update lock is engaged or the server is unreachable: every action is then off. While
 * [fieldsLocked] (fields written by a newer app), changing the form, importing and re-importing are off too.
 */
@Composable
fun OnboardingFormBlock(
    viewModel: EventManagerViewModel,
    service: OnboardingService,
    canEdit: Boolean,
    enabled: Boolean,
    fieldsLocked: Boolean,
) {
    val source by service.source.collectAsState()
    val intake by service.intake.collectAsState()
    val server by service.server.collectAsState()
    val board by service.board.collectAsState()
    val serverCheck by viewModel.onboardingServerCheck.collectAsState()
    val ability by viewModel.onboardingCheckAbility.collectAsState()
    val checking by viewModel.onboardingChecking.collectAsState()
    val localProblem by viewModel.onboardingLocalCheckProblem.collectAsState()
    val googleSupported = viewModel.onboardingGoogleSupported
    val platformContext = LocalPlatformContext.current
    val scope = rememberCoroutineScope()
    val canAct = enabled && canEdit && !fieldsLocked
    val linked = source
    val now = rememberMinuteClock()
    val siteOrigin = remember(service) { viewModel.guestFormSiteOrigin() }
    val hook = hookState(server, siteOrigin, now)

    // Keyed on the service: switching organisation closes any dialog, so it can never act on the new one.
    var dialog by remember(service) { mutableStateOf<FormDialog?>(null) }
    // The choices under a linked form, open after « Changer »; closed again when the linked form changes.
    var changing by remember(onboardingSourceKey(linked)) { mutableStateOf(false) }
    var csvBusy by remember { mutableStateOf(false) }
    var reimportBusy by remember { mutableStateOf(false) }
    var consentBusy by remember { mutableStateOf(false) }
    var consentRefused by remember(onboardingSourceKey(linked)) { mutableStateOf(false) }
    var hookBusy by remember { mutableStateOf(false) }
    // The reception link's address, for the organisation admin only: read again when the linked source changes.
    var hookAddress by remember(service, onboardingSourceKey(linked)) { mutableStateOf<HookAddress>(HookAddress.Loading) }
    var hookReload by remember { mutableStateOf(0) }
    val showHookAddress = linked?.kind == OnboardingSourceKind.WEBHOOK && canEdit
    LaunchedEffect(service, onboardingSourceKey(linked), showHookAddress, hookReload) {
        if (!showHookAddress) return@LaunchedEffect
        if ((hookAddress as? HookAddress.Read)?.read is HookAddressRead.Shown && hookReload == 0) return@LaunchedEffect
        hookAddress = HookAddress.Loading
        hookAddress = HookAddress.Read(viewModel.onboardingHookAddress())
    }
    val hookFailed = stringResource(Res.string.onboarding_form_hook_failed)
    val hookNewFailed = stringResource(Res.string.onboarding_form_hook_new_failed)
    val hookNewUnknown = stringResource(Res.string.onboarding_form_hook_new_unknown)
    val hookForgetFailed = stringResource(Res.string.onboarding_form_hook_forget_failed)
    val createHook: () -> Unit = {
        hookBusy = true
        scope.launch {
            try {
                val address = viewModel.createOnboardingHook()
                if (address == null) dialog = FormDialog.Message(hookFailed) else hookAddress = HookAddress.Read(HookAddressRead.Shown(address))
            } finally {
                hookBusy = false
            }
        }
    }

    val pickCsv = rememberOnboardingCsvPicker(platformContext) { picked ->
        picked.fold(
            onSuccess = { (_, bytes) ->
                csvBusy = true
                scope.launch {
                    try {
                        dialog = FormDialog.CsvResult(viewModel.importOnboardingCsv(bytes))
                    } finally {
                        csvBusy = false
                    }
                }
            },
            onFailure = { dialog = FormDialog.CsvResult(LinkOutcome.Failed("UNREADABLE")) },
        )
    }
    val choose: (FormChoice) -> Unit = { choice ->
        when (choice) {
            FormChoice.CSV -> if (canAct && !csvBusy) pickCsv()
            FormChoice.GOOGLE_FORMS, FormChoice.GOOGLE_SHEETS -> if (canAct) {
                val kind = if (choice == FormChoice.GOOGLE_FORMS) OnboardingSourceKind.GOOGLE_FORMS else OnboardingSourceKind.GOOGLE_SHEETS
                dialog = if (linked != null) FormDialog.ConfirmChange(kind) else FormDialog.Link(kind)
            }
            FormChoice.WEBHOOK -> when {
                // Already the reception link: « Nouvelle adresse » is its own button, under the address.
                !canAct || hookBusy || linked?.kind == OnboardingSourceKind.WEBHOOK -> Unit
                hook != HookState.AVAILABLE -> Unit
                linked != null -> dialog = FormDialog.ConfirmHookChange
                else -> createHook()
            }
        }
    }
    val choices = formChoices(
        canEdit = canEdit,
        googleSupported = googleSupported,
        hookAvailable = hook == HookState.AVAILABLE || linked?.kind == OnboardingSourceKind.WEBHOOK,
    )
    val hookReason = hookReasonText(hook)

    SettingsBlock(title = stringResource(Res.string.onboarding_settings_form)) {
        // Why every action of the block is off: the fields were written by a newer app.
        if (fieldsLocked && canEdit) FieldsLockedLine()
        if (linked == null) {
            val arrival = board?.let { b -> b.columns.firstOrNull { it.id == b.arrivalColumnId }?.name }.orEmpty()
            if (arrival.isNotBlank()) {
                Text(
                    stringResource(Res.string.onboarding_form_intro, arrival),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(
                        start = SettingsKitDefaults.RowHorizontalPadding,
                        end = SettingsKitDefaults.RowHorizontalPadding,
                        top = 14.dp,
                        bottom = 4.dp,
                    ),
                )
            }
            choices.forEachIndexed { index, state ->
                key(state.choice) {
                    if (index > 0) SettingsDivider()
                    ChoiceRow(
                        state,
                        enabled = canAct,
                        busy = (state.choice == FormChoice.CSV && csvBusy) || (state.choice == FormChoice.WEBHOOK && hookBusy),
                        reason = if (state.choice == FormChoice.WEBHOOK) hookReason else null,
                        onClick = { choose(state.choice) },
                    )
                }
            }
        } else {
            LinkedSourceRow(
                source = linked,
                pill = linkedPill(linked, checkStatus(linked, intake, ability, checking), hook),
                canChange = canEdit,
                changeEnabled = canAct,
                changing = changing,
                onChange = { changing = !changing },
            )
            if (changing && canEdit) {
                choices.filter { it.choice != FormChoice.CSV }.forEach { state ->
                    key(state.choice) {
                        SettingsDivider()
                        val selected = choiceKind(state.choice) == linked.kind
                        ChoiceRow(
                            state,
                            // The linked reception link is not chosen again: its row only shows it is the one.
                            enabled = canAct && !(selected && state.choice == FormChoice.WEBHOOK),
                            busy = state.choice == FormChoice.WEBHOOK && hookBusy,
                            selected = selected,
                            reason = if (state.choice == FormChoice.WEBHOOK && linked.kind != OnboardingSourceKind.WEBHOOK) hookReason else null,
                            onClick = { choose(state.choice) },
                        )
                    }
                }
                // The button's own 12 dp padding: its text starts on the rows' text edge.
                Box(Modifier.fillMaxWidth().padding(start = SettingsKitDefaults.RowHorizontalPadding - 12.dp, end = 8.dp, top = 4.dp, bottom = 4.dp)) {
                    TextButton(onClick = { dialog = FormDialog.ConfirmRemove }, enabled = canAct) {
                        Text(
                            stringResource(Res.string.onboarding_form_remove),
                            color = if (canAct) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurface.copy(alpha = 0.38f),
                        )
                    }
                }
            }

            if (linked.kind == OnboardingSourceKind.WEBHOOK) {
                SettingsDivider()
                HookSection(
                    address = if (showHookAddress) hookAddress else null,
                    hook = hook,
                    waitingForTest = linked.questions.isEmpty(),
                    canRenew = canAct,
                    onRetry = { hookReload++ },
                    onNewLink = { if (canAct) dialog = FormDialog.NewHookLink },
                )
            }

            if (isGoogle(linked.kind)) {
                SettingsDivider()
                val alive = serverAlive(server, now)
                SettingsSwitchRow(
                    title = stringResource(Res.string.onboarding_form_server_check),
                    // Without a live server the line says why it cannot be turned on; it can always be turned off.
                    subtitle = stringResource(
                        when (serverSwitchLine(server, now, serverCheck)) {
                            ServerSwitchLine.HINT -> Res.string.onboarding_form_server_check_hint
                            ServerSwitchLine.NEEDS_SERVER -> Res.string.onboarding_form_needs_server
                            ServerSwitchLine.SILENT -> Res.string.onboarding_form_server_silent
                        },
                    ),
                    checked = serverCheck,
                    enabled = canAct && (serverCheck || alive),
                    onCheckedChange = { viewModel.setOnboardingServerCheck(it) },
                    subtitleMaxLines = 3,
                )
                val note = server
                if (serverCheck && note != null && note.runAt > 0L) {
                    SettingsDivider()
                    ServerAccountSection(note, linked, alive)
                }
            }

            // Last check: the shared state of Task 7, then this device's own problem, if any.
            SettingsDivider()
            val consentHere = ability == CheckAbility.CONSENT_NEEDED && googleSupported && canEdit
            val status = checkStatus(linked, intake, ability, checking)
            val shared = checkLine(status, ability, linked.kind, isOrgAdmin = canEdit, serverKnown = serverAlive(server, now))
                // The consent row below says what to do: the line only names the state.
                ?.let { if (it.kind == CheckLineKind.CONSENT) it.copy(actionable = false) else it }
            val localCode = localProblem?.takeIf { it.sourceKey == onboardingSourceKey(linked) }?.code.orEmpty()
            val local = localCheckLine(status, ability, localCode, linked.kind, canEdit)
                ?.takeUnless { consentHere && it.kind == CheckLineKind.CONSENT }
            val sharedLine: Pair<String, Boolean>? = if (shared == null) {
                null
            } else {
                val done = status as? CheckStatus.Done
                val text = if (shared.kind == CheckLineKind.DONE) checkedAgoShort(shared.at, now) else blockCheckText(shared)
                val count = if (done != null && shared.kind == CheckLineKind.DONE) newAnswersText(done.created) else null
                (if (count != null) stringResource(Res.string.onboarding_form_check_line, text, count) else text) to shared.error
            }
            val localLine: Pair<String, Boolean>? = if (local == null) null else blockCheckText(local) to local.error
            val lines = listOfNotNull(sharedLine, localLine)
            InfoRow(
                title = stringResource(
                    if (linked.kind == OnboardingSourceKind.WEBHOOK) Res.string.onboarding_form_last_received else Res.string.onboarding_form_last_check,
                ),
                lines = lines,
                trailing = if (ability == CheckAbility.CAN_CHECK) {
                    {
                        SettingsOutlinedButton(
                            onClick = { viewModel.checkOnboardingForm() },
                            enabled = enabled && !checking,
                            contentPadding = PaddingValues(start = 12.dp, end = 16.dp),
                        ) {
                            if (checking) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                            } else {
                                Icon(Icons.Filled.Sync, contentDescription = null, modifier = Modifier.size(18.dp))
                            }
                            Spacer(Modifier.width(8.dp))
                            Text(stringResource(Res.string.onboarding_check_now))
                        }
                    }
                } else {
                    null
                },
            )

            if (consentHere) {
                SettingsDivider()
                InfoRow(
                    title = stringResource(Res.string.onboarding_form_consent_title),
                    lines = listOf(
                        if (consentRefused) {
                            stringResource(Res.string.onboarding_form_consent_refused) to true
                        } else {
                            stringResource(Res.string.onboarding_form_consent) to false
                        },
                    ),
                    trailing = {
                        FilledTonalButton(
                            onClick = {
                                consentBusy = true
                                consentRefused = false
                                scope.launch {
                                    try {
                                        consentRefused = !viewModel.requestOnboardingConsent()
                                    } finally {
                                        consentBusy = false
                                    }
                                }
                            },
                            enabled = canAct && !consentBusy,
                        ) {
                            if (consentBusy) {
                                CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp, color = LocalContentColor.current)
                                Spacer(Modifier.width(8.dp))
                            }
                            Text(stringResource(Res.string.onboarding_form_authorise))
                        }
                    },
                )
            }

            if (linked.kind == OnboardingSourceKind.GOOGLE_SHEETS && !linked.timestamped) {
                SettingsDivider()
                WarningRow(stringResource(Res.string.onboarding_form_no_timestamp))
            }

            // Only the organisation admin re-imports: hidden for everyone else rather than shown dimmed.
            if (canEdit && (linked.kind == OnboardingSourceKind.GOOGLE_FORMS || linked.kind == OnboardingSourceKind.GOOGLE_SHEETS)) {
                SettingsDivider()
                val canReimport = canAct && ability == CheckAbility.CAN_CHECK && !checking && !reimportBusy
                SettingsRow(
                    title = stringResource(Res.string.onboarding_form_reimport),
                    // Where this device cannot read Google, the hint still says that hand-corrected values never change.
                    subtitle = stringResource(
                        when {
                            !googleSupported -> Res.string.onboarding_form_reimport_hint_computer
                            // Dimmed for a reason the row says.
                            ability == CheckAbility.CONSENT_NEEDED -> Res.string.onboarding_form_reimport_needs_consent
                            else -> Res.string.onboarding_form_reimport_hint
                        },
                    ),
                    subtitleMaxLines = 3,
                    // Not available now: no chevron promising a next step.
                    onClick = if (canReimport) ({ dialog = FormDialog.ConfirmReimport }) else null,
                    enabled = canReimport,
                    trailing = if (reimportBusy) {
                        { CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp) }
                    } else {
                        null
                    },
                )
            }

            SettingsDivider()
            // Without its tile, so its text lines up with the rows above it.
            ChoiceRow(
                state = choices.first { it.choice == FormChoice.CSV },
                enabled = canAct,
                busy = csvBusy,
                tile = false,
                onClick = { choose(FormChoice.CSV) },
            )
        }
        if (!canEdit) AdminOnlyLine()
    }

    val close = { dialog = null }
    when (val shown = dialog) {
        null -> Unit
        // Keyed: switching from Forms to Sheets starts a fresh dialog with the pasted address.
        is FormDialog.Link -> key(shown) {
            LinkSourceDialog(
                kind = shown.kind,
                initialAddress = shown.address,
                link = { address, onWriting ->
                    if (shown.kind == OnboardingSourceKind.GOOGLE_SHEETS) {
                        viewModel.linkOnboardingSheet(address, onWriting)
                    } else {
                        viewModel.linkOnboardingForm(address, onWriting)
                    }
                },
                onLinked = { done -> dialog = FormDialog.Linked(done, shown.kind) },
                onSwitch = { kind, address -> dialog = FormDialog.Link(kind, address) },
                onDismiss = close,
            )
        }
        is FormDialog.ConfirmChange -> FormConfirmDialog(
            text = stringResource(Res.string.onboarding_form_change_confirm),
            confirmLabel = stringResource(Res.string.onboarding_form_change),
            destructive = false,
            onConfirm = { dialog = FormDialog.Link(shown.kind) },
            onDismiss = close,
        )
        FormDialog.ConfirmRemove -> {
            val failed = stringResource(Res.string.onboarding_form_error_removed)
            FormConfirmDialog(
                text = stringResource(Res.string.onboarding_form_remove_confirm),
                confirmLabel = stringResource(Res.string.remove),
                destructive = true,
                onConfirm = {
                    close()
                    scope.launch { if (!viewModel.unlinkOnboardingForm()) dialog = FormDialog.Message(failed) }
                },
                onDismiss = close,
            )
        }
        FormDialog.ConfirmReimport -> FormConfirmDialog(
            text = stringResource(Res.string.onboarding_form_reimport_confirm),
            confirmLabel = stringResource(Res.string.onboarding_form_reimport_go),
            destructive = false,
            onConfirm = {
                close()
                reimportBusy = true
                viewModel.reimportOnboardingForm { result ->
                    reimportBusy = false
                    dialog = FormDialog.ReimportResult(result)
                }
            },
            onDismiss = close,
        )
        is FormDialog.Linked -> LinkedDialog(shown.done, kindName(shown.kind), onDismiss = close)
        is FormDialog.CsvResult -> CsvResultDialog(shown.outcome, onDismiss = close)
        is FormDialog.ReimportResult -> ReimportResultDialog(shown.result, onDismiss = close)
        is FormDialog.Message -> FormMessageDialog(shown.text, onDismiss = close)
        FormDialog.ConfirmHookChange -> FormConfirmDialog(
            text = stringResource(Res.string.onboarding_form_change_confirm),
            confirmLabel = stringResource(Res.string.onboarding_form_change),
            destructive = false,
            onConfirm = {
                close()
                if (canAct && hook == HookState.AVAILABLE && !hookBusy) createHook()
            },
            onDismiss = close,
        )
        FormDialog.NewHookLink -> NewHookLinkDialog(
            onConfirm = { forget ->
                close()
                hookBusy = true
                scope.launch {
                    try {
                        // Worded from the secret the server holds after the attempt, never from a later step's result.
                        when (val outcome = viewModel.rotateOnboardingHook(forget)) {
                            is HookRotation.Done -> {
                                hookAddress = HookAddress.Read(HookAddressRead.Shown(outcome.address))
                                if (outcome.forgetFailed) dialog = FormDialog.Message(hookForgetFailed)
                            }
                            is HookRotation.Unchanged -> {
                                hookAddress = HookAddress.Read(HookAddressRead.Shown(outcome.address))
                                dialog = FormDialog.Message(hookNewFailed)
                            }
                            HookRotation.Unknown -> {
                                hookAddress = HookAddress.Read(HookAddressRead.Unreadable)
                                dialog = FormDialog.Message(hookNewUnknown)
                            }
                            HookRotation.Refused -> dialog = FormDialog.Message(hookNewFailed)
                        }
                    } finally {
                        hookBusy = false
                    }
                }
            },
            onDismiss = close,
        )
    }
}

/** Why the reception link cannot be chosen now; null when it can. */
@Composable
private fun hookReasonText(state: HookState): String? = when (state) {
    HookState.AVAILABLE -> null
    HookState.NO_SERVER -> stringResource(Res.string.onboarding_form_needs_server)
    HookState.SERVER_SILENT -> stringResource(Res.string.onboarding_form_server_silent)
    HookState.REFUSED -> stringResource(Res.string.onboarding_form_hook_refused)
    HookState.UNKNOWN -> stringResource(Res.string.onboarding_form_hook_unknown)
}

/**
 * The linked reception link: for the organisation admin, the address to paste with a copy button ([address] null for
 * anyone else), then what is missing (the server's state, a first test answer), « Aide » and « Nouvelle adresse ».
 */
@Composable
private fun HookSection(
    address: HookAddress?,
    hook: HookState,
    waitingForTest: Boolean,
    canRenew: Boolean,
    onRetry: () -> Unit,
    onNewLink: () -> Unit,
) {
    var help by remember { mutableStateOf(false) }
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        if (address != null) {
            Text(
                stringResource(Res.string.onboarding_form_hook_address),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            when (val read = (address as? HookAddress.Read)?.read) {
                null -> CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
                HookAddressRead.Unreadable -> Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        stringResource(Res.string.onboarding_form_hook_unreadable),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.weight(1f),
                    )
                    TextButton(onClick = onRetry) { Text(stringResource(Res.string.onboarding_retry)) }
                }
                // No secret on the server: reading again cannot help, « Nouvelle adresse » below makes one.
                HookAddressRead.Absent -> Text(
                    stringResource(Res.string.onboarding_form_hook_absent),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
                is HookAddressRead.Shown -> CopyField(read.address, monospace = true, sensitive = true)
            }
        }
        // The address keeps working while the server is silent: the line only says what is wrong.
        when (hook) {
            HookState.REFUSED -> StateLine(stringResource(Res.string.onboarding_form_hook_refused), LinkedPill.FAILED)
            HookState.SERVER_SILENT -> StateLine(stringResource(Res.string.onboarding_form_server_silent), LinkedPill.FAILED)
            else -> Unit
        }
        if (waitingForTest) {
            Text(
                stringResource(Res.string.onboarding_form_hook_test),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            // Pulled back by its own padding: « Aide » starts on the text edge.
            TextButton(onClick = { help = !help }, contentPadding = PaddingValues(horizontal = 8.dp), modifier = Modifier.offset(x = (-8).dp)) {
                Text(stringResource(Res.string.onboarding_form_hook_help))
                Spacer(Modifier.width(4.dp))
                Icon(if (help) Icons.Filled.ExpandLess else Icons.Filled.ExpandMore, contentDescription = null, modifier = Modifier.size(18.dp))
            }
            Spacer(Modifier.weight(1f))
            if (address != null) {
                SettingsOutlinedButton(onClick = onNewLink, enabled = canRenew) { Text(stringResource(Res.string.onboarding_form_hook_new)) }
            }
        }
        AnimatedVisibility(visible = help, enter = defaultEnter(adminMotionOn()), exit = defaultExit(adminMotionOn())) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp), modifier = Modifier.padding(start = 8.dp)) {
                listOf(
                    Res.string.onboarding_form_hook_help_tools,
                    Res.string.onboarding_form_hook_help_site,
                    Res.string.onboarding_form_hook_help_limit,
                ).forEach { line ->
                    Text(stringResource(line), style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
            }
        }
    }
}

/**
 * The server's account to share the form or sheet with, with a copy button and the one sentence that says how, then
 * the server's own last reading of this form and whether some of its answers could not be saved.
 */
@Composable
private fun ServerAccountSection(server: OnboardingServerInfo, source: OnboardingFormSource, alive: Boolean) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 14.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        val read = serverRead(server, source, alive)
        if (server.account.isNotBlank()) {
            Text(
                stringResource(Res.string.onboarding_form_server_account),
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            CopyField(server.account, monospace = false, sensitive = false)
            // Once the server reads the form, sharing is done: the hint would read as a contradiction.
            if (read != ServerRead.Reads) {
                Text(
                    stringResource(
                        if (source.kind == OnboardingSourceKind.GOOGLE_SHEETS) Res.string.onboarding_form_share_sheets else Res.string.onboarding_form_share_forms,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        val line = when (read) {
            ServerRead.Silent -> stringResource(Res.string.onboarding_form_server_silent)
            ServerRead.NotYet -> stringResource(Res.string.onboarding_form_server_waiting)
            ServerRead.Reads -> stringResource(Res.string.onboarding_form_server_reads)
            is ServerRead.Problem -> when (read.problem) {
                ServerProblem.NO_ACCESS -> stringResource(Res.string.onboarding_form_server_no_access)
                ServerProblem.API_DISABLED -> stringResource(Res.string.onboarding_form_server_api, kindName(source.kind))
                ServerProblem.NO_TOKEN -> stringResource(Res.string.onboarding_form_server_token, read.code)
                ServerProblem.OTHER -> stringResource(Res.string.onboarding_form_server_other, read.code)
            }
        }
        StateLine(
            line,
            when (read) {
                ServerRead.Reads -> LinkedPill.CONNECTED
                ServerRead.NotYet -> LinkedPill.WAITING
                else -> LinkedPill.FAILED
            },
        )
        if (server.failedWriteRuns > 0) {
            Text(
                stringResource(Res.string.onboarding_form_server_write_failed),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
    }
}

/**
 * [text] on a tinted field with « Copier », which turns into « Copié » for two seconds; under [CopyStackWidth] the
 * button goes under the text. [sensitive]: the copy is marked sensitive where the platform allows (Android 13+).
 */
@Composable
private fun CopyField(text: String, monospace: Boolean, sensitive: Boolean) {
    val plainCopy = LocalClipboardManager.current
    val sensitiveCopy = rememberSensitiveCopy()
    var copied by remember(text) { mutableStateOf(false) }
    LaunchedEffect(copied) {
        if (copied) {
            delay(2_000L)
            copied = false
        }
    }
    val button: @Composable () -> Unit = {
        FilledTonalButton(
            onClick = {
                if (sensitive) sensitiveCopy(text) else plainCopy.setText(AnnotatedString(text))
                copied = true
            },
            contentPadding = PaddingValues(start = 12.dp, end = 14.dp),
        ) {
            Icon(if (copied) Icons.Filled.Check else Icons.Outlined.ContentCopy, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(6.dp))
            Text(stringResource(if (copied) Res.string.onboarding_copied else Res.string.onboarding_copy))
        }
    }
    // Break points after / . @ for the eye only: no selection here, so the copied value is always [text].
    val shown: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            displayBreaks(text),
            style = MaterialTheme.typography.bodyMedium,
            fontFamily = if (monospace) FontFamily.Monospace else null,
            color = MaterialTheme.colorScheme.onSurface,
            modifier = modifier,
        )
    }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.surfaceContainerHighest, RoundedCornerShape(10.dp)),
    ) {
        if (maxWidth < CopyStackWidth) {
            // Narrow: the address takes the whole width, the button sits under it at the end.
            Column(Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 10.dp, bottom = 6.dp)) {
                shown(Modifier.fillMaxWidth().padding(end = 6.dp))
                Box(Modifier.fillMaxWidth().padding(top = 4.dp), contentAlignment = Alignment.CenterEnd) { button() }
            }
        } else {
            Row(
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 6.dp, top = 6.dp, bottom = 6.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                shown(Modifier.weight(1f))
                Spacer(Modifier.width(8.dp))
                button()
            }
        }
    }
}

/** Under this width a copy field puts its button under the text. */
private val CopyStackWidth = 480.dp

/** « À l'instant », « Il y a 2 min »: the short age of the last check, under the title « Dernière vérification ». */
@Composable
private fun checkedAgoShort(at: Long, now: Long): String {
    val (sentence, count) = checkAgeSentence(checkAge(at, now))
    val n = count.coerceAtMost(Int.MAX_VALUE.toLong()).toInt()
    return when (sentence) {
        CheckAgeSentence.NOW -> stringResource(Res.string.onboarding_form_ago_now)
        CheckAgeSentence.MINUTES_ONE -> stringResource(Res.string.onboarding_form_ago_minutes_one)
        CheckAgeSentence.MINUTES_MANY -> stringResource(Res.string.onboarding_form_ago_minutes_many, n)
        CheckAgeSentence.HOURS_ONE -> stringResource(Res.string.onboarding_form_ago_hours_one)
        CheckAgeSentence.HOURS_MANY -> stringResource(Res.string.onboarding_form_ago_hours_many, n)
        CheckAgeSentence.DAYS_ONE -> stringResource(Res.string.onboarding_form_ago_days_one)
        CheckAgeSentence.DAYS_MANY -> stringResource(Res.string.onboarding_form_ago_days_many, n)
    }
}

/**
 * The board's sentence for a check line, except where the board sends the admin to the settings: here they already
 * are, so the line points at « Changer » instead.
 */
@Composable
private fun blockCheckText(line: CheckLine): String = when {
    line.actionable && line.kind == CheckLineKind.ERROR_TAB -> stringResource(Res.string.onboarding_form_state_tab)
    line.actionable && line.kind == CheckLineKind.ERROR_ADDRESS -> stringResource(Res.string.onboarding_form_state_address)
    else -> onboardingCheckText(line)
}

@Composable
private fun newAnswersText(count: Int): String = when (count) {
    0 -> stringResource(Res.string.onboarding_form_new_none)
    1 -> stringResource(Res.string.onboarding_form_new_one)
    else -> stringResource(Res.string.onboarding_form_new_many, count)
}

@Composable
internal fun kindName(kind: OnboardingSourceKind): String = stringResource(
    when (kind) {
        OnboardingSourceKind.GOOGLE_FORMS -> Res.string.onboarding_form_google_forms
        OnboardingSourceKind.GOOGLE_SHEETS -> Res.string.onboarding_form_google_sheets
        OnboardingSourceKind.WEBHOOK -> Res.string.onboarding_form_webhook
        OnboardingSourceKind.CSV, OnboardingSourceKind.MANUAL -> Res.string.onboarding_form_csv
    },
)

private fun kindIcon(kind: OnboardingSourceKind): ImageVector = when (kind) {
    OnboardingSourceKind.GOOGLE_FORMS -> Icons.AutoMirrored.Outlined.Assignment
    OnboardingSourceKind.GOOGLE_SHEETS -> Icons.Outlined.TableChart
    OnboardingSourceKind.WEBHOOK -> Icons.Outlined.Link
    OnboardingSourceKind.CSV, OnboardingSourceKind.MANUAL -> Icons.Outlined.UploadFile
}

private fun choiceKind(choice: FormChoice): OnboardingSourceKind = when (choice) {
    FormChoice.GOOGLE_FORMS -> OnboardingSourceKind.GOOGLE_FORMS
    FormChoice.GOOGLE_SHEETS -> OnboardingSourceKind.GOOGLE_SHEETS
    FormChoice.WEBHOOK -> OnboardingSourceKind.WEBHOOK
    FormChoice.CSV -> OnboardingSourceKind.CSV
}

/** The icon of a source on a rounded tile, as in the mockup; [strong] for the linked form. */
@Composable
private fun SourceTile(icon: ImageVector, strong: Boolean) {
    val scheme = MaterialTheme.colorScheme
    Box(
        modifier = Modifier
            .size(TileSize)
            .background(if (strong) scheme.primaryContainer else scheme.secondaryContainer, RoundedCornerShape(10.dp)),
        contentAlignment = Alignment.Center,
    ) {
        Icon(
            icon,
            contentDescription = null,
            tint = if (strong) scheme.onPrimaryContainer else scheme.onSecondaryContainer,
            modifier = Modifier.size(22.dp),
        )
    }
}

/**
 * One way to bring sign-ups in: tile, name, what it is (or why it cannot be chosen here), and a chevron. A blocked
 * choice, or any choice while [enabled] is false, is dimmed and does nothing.
 */
@Composable
private fun ChoiceRow(
    state: FormChoiceState,
    enabled: Boolean,
    busy: Boolean,
    selected: Boolean = false,
    /** Says why a choice blocked by [ChoiceBlock.NEEDS_SERVER] cannot be taken, instead of the generic line. */
    reason: String? = null,
    /** False under a linked form, where the rows around it have no tile either. */
    tile: Boolean = true,
    onClick: () -> Unit,
) {
    val active = enabled && state.blocked == null && !busy
    val title = stringResource(
        when (state.choice) {
            FormChoice.GOOGLE_FORMS -> Res.string.onboarding_form_google_forms
            FormChoice.GOOGLE_SHEETS -> Res.string.onboarding_form_google_sheets
            FormChoice.WEBHOOK -> Res.string.onboarding_form_webhook
            FormChoice.CSV -> Res.string.onboarding_form_csv
        },
    )
    val subtitle = if (state.blocked == ChoiceBlock.NEEDS_SERVER && reason != null) reason else stringResource(
        when (state.blocked) {
            ChoiceBlock.COMPUTER_ONLY -> Res.string.onboarding_form_computer_only
            ChoiceBlock.NEEDS_SERVER -> Res.string.onboarding_form_needs_server
            // The admin line closes the block; the choice keeps saying what it is.
            ChoiceBlock.NOT_ADMIN, null -> when (state.choice) {
                FormChoice.GOOGLE_FORMS -> Res.string.onboarding_form_google_forms_hint
                FormChoice.GOOGLE_SHEETS -> Res.string.onboarding_form_google_sheets_hint
                FormChoice.WEBHOOK -> Res.string.onboarding_form_webhook_hint
                FormChoice.CSV -> Res.string.onboarding_form_csv_hint
            }
        },
    )
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = active, role = Role.Button, onClick = onClick)
            .heightIn(min = SettingsKitDefaults.RowMinHeight)
            .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // Dimmed: the tile and the name. The line under them stays readable: for a blocked choice it says why.
        val dim = Modifier.alpha(if (active || busy || selected) 1f else SettingsKitDefaults.DisabledAlpha)
        Row(modifier = Modifier.weight(1f), verticalAlignment = Alignment.CenterVertically) {
            if (tile) {
                Box(dim) { SourceTile(kindIcon(choiceKind(state.choice)), strong = selected) }
                Spacer(Modifier.width(14.dp))
            }
            Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    modifier = dim,
                )
                Text(
                    subtitle,
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = if (state.blocked != null) Modifier else dim,
                )
            }
        }
        Spacer(Modifier.width(12.dp))
        if (busy) {
            CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
        } else if (selected) {
            // The kind linked now, as the mockup's active tile. Still a choice: another form of the same kind.
            Icon(
                Icons.Filled.Check,
                contentDescription = stringResource(Res.string.onboarding_form_connected),
                tint = MaterialTheme.colorScheme.primary,
                modifier = Modifier.size(20.dp),
            )
        } else if (state.blocked == null) {
            // A blocked choice has no chevron: nothing happens on a tap.
            Icon(
                Icons.AutoMirrored.Filled.KeyboardArrowRight,
                contentDescription = null,
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.size(20.dp).alpha(if (active) 1f else SettingsKitDefaults.DisabledAlpha),
            )
        }
    }
}

/** The linked form: tile, title (the kind's name when it has none), « Google Forms, 9 questions », « Connecté », « Changer ». */
@Composable
private fun LinkedSourceRow(
    source: OnboardingFormSource,
    pill: LinkedPill,
    canChange: Boolean,
    changeEnabled: Boolean,
    changing: Boolean,
    onChange: () -> Unit,
) {
    val name = kindName(source.kind)
    val title = source.title.ifBlank { name }
    // Without a title the kind is the title: the line under it gives only the count, and nothing before a question.
    val count = source.questions.size
    val summary = when {
        source.title.isNotBlank() -> formSummaryText(name, count)
        count == 0 -> null
        count == 1 -> stringResource(Res.string.onboarding_form_questions_one)
        else -> stringResource(Res.string.onboarding_form_questions_many, count)
    }
    val pillView: @Composable () -> Unit = { LinkedStatePill(pill) }
    val change: @Composable () -> Unit = {
        if (canChange) {
            TextButton(onClick = onChange, enabled = changeEnabled) {
                Text(stringResource(if (changing) Res.string.close else Res.string.onboarding_form_change))
            }
        }
    }
    BoxWithConstraints(Modifier.fillMaxWidth()) {
        val compact = maxWidth < SourceCompactWidth
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = 8.dp, top = 14.dp, bottom = 14.dp),
            verticalAlignment = if (compact) Alignment.Top else Alignment.CenterVertically,
        ) {
            SourceTile(kindIcon(source.kind), strong = true)
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    title,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.SemiBold,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                )
                if (summary != null) {
                    Text(summary, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
                }
                if (compact) {
                    // The pill takes the width it needs (all of it if it must), « Changer » stays at the end.
                    Row(
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.SpaceBetween,
                        modifier = Modifier.fillMaxWidth().padding(top = 6.dp),
                    ) {
                        Box(Modifier.weight(1f, fill = false)) { pillView() }
                        change()
                    }
                }
            }
            if (!compact) {
                Spacer(Modifier.width(12.dp))
                pillView()
                Spacer(Modifier.width(4.dp))
                change()
            }
        }
    }
}

/**
 * « Connecté », green with a check as in the mockup, only when nothing says otherwise: « Erreur » in the error colours
 * after a failed check (its line says why), « En attente » on a reception link that has received
 * nothing yet.
 */
@Composable
private fun LinkedStatePill(pill: LinkedPill) {
    val scheme = MaterialTheme.colorScheme
    val (container, content) = when (pill) {
        LinkedPill.CONNECTED -> pillColors(PillTone.OK).let { it.container to it.content }
        LinkedPill.WAITING -> pillColors(PillTone.NEUTRAL).let { it.container to it.content }
        LinkedPill.FAILED -> scheme.errorContainer to scheme.onErrorContainer
    }
    val icon = when (pill) {
        LinkedPill.CONNECTED -> Icons.Filled.Check
        LinkedPill.WAITING -> Icons.Outlined.Schedule
        LinkedPill.FAILED -> Icons.Outlined.ErrorOutline
    }
    Row(
        modifier = Modifier
            .background(container, RoundedCornerShape(8.dp))
            .padding(start = 8.dp, end = 10.dp, top = 4.dp, bottom = 4.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(icon, contentDescription = null, tint = content, modifier = Modifier.size(16.dp))
        Spacer(Modifier.width(4.dp))
        Text(
            stringResource(
                when (pill) {
                    LinkedPill.CONNECTED -> Res.string.onboarding_form_connected
                    LinkedPill.WAITING -> Res.string.onboarding_form_pill_waiting
                    LinkedPill.FAILED -> Res.string.onboarding_form_pill_failed
                },
            ),
            style = MaterialTheme.typography.labelMedium,
            fontWeight = FontWeight.Medium,
            color = content,
            maxLines = 2,
            overflow = TextOverflow.Ellipsis,
        )
    }
}

/** A status line in the colour and with the icon of the matching pill: ok, waiting, or a problem. */
@Composable
private fun StateLine(text: String, state: LinkedPill) {
    val color = when (state) {
        LinkedPill.CONNECTED -> pillColors(PillTone.OK).content
        LinkedPill.WAITING -> MaterialTheme.colorScheme.onSurfaceVariant
        LinkedPill.FAILED -> MaterialTheme.colorScheme.error
    }
    val icon = when (state) {
        LinkedPill.CONNECTED -> Icons.Filled.Check
        LinkedPill.WAITING -> Icons.Outlined.Schedule
        LinkedPill.FAILED -> Icons.Outlined.ErrorOutline
    }
    Row(verticalAlignment = Alignment.Top) {
        Icon(icon, contentDescription = null, tint = color, modifier = Modifier.padding(top = 2.dp).size(16.dp))
        Spacer(Modifier.width(6.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = color)
    }
}

/**
 * A row whose lines below the title are states; a line marked true is in the error colour. Under [CopyStackWidth] the
 * [trailing] button goes under the lines, at the end, so a long line is not squeezed into short ones.
 */
@Composable
private fun InfoRow(title: String, lines: List<Pair<String, Boolean>>, trailing: (@Composable () -> Unit)?) {
    val texts: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                title,
                style = MaterialTheme.typography.bodyLarge,
                fontWeight = FontWeight.Medium,
                color = MaterialTheme.colorScheme.onSurface,
            )
            lines.forEach { (text, error) ->
                Text(
                    text,
                    style = MaterialTheme.typography.bodyMedium,
                    color = if (error) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
    }
    BoxWithConstraints(
        Modifier
            .fillMaxWidth()
            .heightIn(min = SettingsKitDefaults.RowMinHeight)
            .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = SettingsKitDefaults.RowVerticalPadding),
        contentAlignment = Alignment.CenterStart,
    ) {
        if (trailing != null && maxWidth < CopyStackWidth) {
            Column(Modifier.fillMaxWidth()) {
                texts(Modifier.fillMaxWidth())
                Box(Modifier.fillMaxWidth().padding(top = 8.dp), contentAlignment = Alignment.CenterEnd) { trailing() }
            }
        } else {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                texts(Modifier.weight(1f))
                if (trailing != null) {
                    Spacer(Modifier.width(16.dp))
                    trailing()
                }
            }
        }
    }
}

/** A warning about the linked sheet, with an amber sign. */
@Composable
private fun WarningRow(text: String) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 12.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = pillColors(PillTone.ATTENTION).content,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** The block's last line for anyone but the organisation admin. */
@Composable
private fun AdminOnlyLine() {
    Text(
        stringResource(Res.string.onboarding_settings_admin_only),
        style = MaterialTheme.typography.bodySmall,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(
            start = SettingsKitDefaults.RowHorizontalPadding,
            end = SettingsKitDefaults.RowHorizontalPadding,
            top = 4.dp,
            bottom = 14.dp,
        ),
    )
}

/** Why the block's actions are off while the fields were written by a newer app (as the « Champs » block says). */
@Composable
internal fun FieldsLockedLine() {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = SettingsKitDefaults.RowHorizontalPadding, top = 12.dp, bottom = 4.dp),
        verticalAlignment = Alignment.Top,
    ) {
        Icon(
            Icons.Outlined.WarningAmber,
            contentDescription = null,
            tint = pillColors(PillTone.ATTENTION).content,
            modifier = Modifier.size(20.dp),
        )
        Spacer(Modifier.width(12.dp))
        Text(
            stringResource(Res.string.onboarding_fields_locked),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}
