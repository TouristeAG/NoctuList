package com.eventmanager.app.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.layout.layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eventmanager.app.onboarding.PrefillField
import com.eventmanager.app.onboarding.ReviewNotice
import com.eventmanager.app.onboarding.prefillSummary
import com.eventmanager.app.onboarding.reviewNotice
import com.eventmanager.app.portal.PortalGoogleAddressTemplate
import com.eventmanager.app.portal.ReviewReadiness
import com.eventmanager.app.portal.TemplateCheck
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.settings.nav.SettingsPageId
import com.eventmanager.app.ui.screens.onboarding.WorkspaceGroupPickerDialog
import com.eventmanager.app.ui.screens.onboarding.WorkspaceUnitPickerDialog
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource
import kotlinx.coroutines.launch

private fun prefillNameRes(field: PrefillField): StringResource = when (field) {
    PrefillField.FIRST_NAME -> Res.string.onboarding_prefill_first_name
    PrefillField.LAST_NAME -> Res.string.onboarding_prefill_last_name
    PrefillField.EMAIL -> Res.string.onboarding_prefill_email
    PrefillField.PHONE -> Res.string.onboarding_prefill_phone
    PrefillField.BIRTH_DATE -> Res.string.onboarding_prefill_birth_date
    PrefillField.GENDER -> Res.string.onboarding_prefill_gender
}

/**
 * The block « Comptes » of the Intégration settings: what the form for a NoctuList account is prefilled with by
 * default, and where validation stands (it is set in « Fonctions en ligne », because it also applies to the
 * forms made from the Volunteers screen).
 */
@Composable
internal fun OnboardingAccountsBlock(viewModel: EventManagerViewModel, canEdit: Boolean, enabled: Boolean, compact: Boolean) {
    val prefillOn by viewModel.onboardingPrefillEnabled.collectAsState()
    val prefillFields by viewModel.onboardingPrefillFields.collectAsState()
    val reviewOn by viewModel.volunteerSignupReviewEnabled.collectAsState()
    val readiness by viewModel.signupReviewReadiness.collectAsState()
    LaunchedEffect(Unit) { viewModel.refreshSignupReviewReadiness() }
    var choosing by remember { mutableStateOf(false) }
    val workspaceOn by viewModel.onboardingWorkspaceEnabled.collectAsState()
    val workspaceTemplate by viewModel.onboardingWorkspaceTemplate.collectAsState()
    val workspaceMail by viewModel.onboardingWorkspaceMail.collectAsState()
    val domains by viewModel.volunteerPortalGoogleDomains.collectAsState()
    var editingAddress by remember { mutableStateOf(false) }
    var editingMail by remember { mutableStateOf(false) }
    val workspaceGroups by viewModel.onboardingWorkspaceGroups.collectAsState()
    val workspaceUnit by viewModel.onboardingWorkspaceOrgUnit.collectAsState()
    var editingGroups by remember { mutableStateOf(false) }
    var editingUnit by remember { mutableStateOf(false) }
    var googleAccount by remember { mutableStateOf(viewModel.workspaceGoogleAccount()) }
    val scope = rememberCoroutineScope()

    OnboardingAccountsBlockContent(
        prefillOn = prefillOn,
        prefillFields = prefillFields,
        reviewOn = reviewOn,
        readiness = readiness,
        workspaceOn = workspaceOn,
        workspaceTemplate = workspaceTemplate,
        workspaceMailCustom = workspaceMail.isNotBlank(),
        canEdit = canEdit,
        enabled = enabled,
        compact = compact,
        onPrefillChange = { viewModel.setOnboardingPrefillEnabled(it) },
        onChoose = { choosing = true },
        onOpenOnline = { viewModel.requestSettingsPage(SettingsPageId.Online) },
        onWorkspaceChange = { viewModel.setOnboardingWorkspaceEnabled(it) },
        onEditAddress = { editingAddress = true },
        onEditMail = { editingMail = true },
        workspaceGroups = workspaceGroups.map { it.name },
        workspaceUnit = workspaceUnit,
        // The lists come from Google: only a computer signed in with Google can read them.
        workspaceDirectory = viewModel.workspaceCreationSupported(),
        onEditGroups = { editingGroups = true },
        onEditUnit = { editingUnit = true },
        workspaceSimulation = remember { if (viewModel.workspaceSimulated) viewModel.workspaceSimulationDomains() else null },
        workspaceGoogleAccount = googleAccount,
        onChangeGoogleAccount = {
            scope.launch {
                viewModel.requestWorkspaceConsent()
                googleAccount = viewModel.workspaceGoogleAccount()
            }
        },
    )

    if (editingGroups) {
        WorkspaceGroupPickerDialog(
            viewModel = viewModel,
            initial = workspaceGroups,
            onSave = { viewModel.setOnboardingWorkspaceGroups(it); editingGroups = false },
            onDismiss = { editingGroups = false },
        )
    }
    if (editingUnit) {
        WorkspaceUnitPickerDialog(
            viewModel = viewModel,
            initial = workspaceUnit,
            onChoose = { viewModel.setOnboardingWorkspaceOrgUnit(it); editingUnit = false },
            onDismiss = { editingUnit = false },
        )
    }

    if (editingAddress) {
        WorkspaceAddressDialog(
            initial = workspaceTemplate,
            domains = domains,
            onSave = { viewModel.setOnboardingWorkspaceTemplate(it); editingAddress = false },
            onDismiss = { editingAddress = false },
        )
    }
    if (editingMail) {
        WorkspaceMailDialog(
            initial = workspaceMail,
            original = stringResource(Res.string.onboarding_workspace_mail_default),
            onSave = { viewModel.setOnboardingWorkspaceMail(it); editingMail = false },
            onDismiss = { editingMail = false },
        )
    }
    if (choosing) {
        PrefillChoiceDialog(
            initial = prefillFields,
            onSave = {
                viewModel.setOnboardingPrefillFields(it)
                choosing = false
            },
            onDismiss = { choosing = false },
        )
    }
}

/** The block « Comptes » as plain state, apart from the view model. */
@Composable
internal fun OnboardingAccountsBlockContent(
    prefillOn: Boolean,
    prefillFields: Set<PrefillField>,
    reviewOn: Boolean,
    readiness: ReviewReadiness?,
    workspaceOn: Boolean,
    workspaceTemplate: String,
    workspaceMailCustom: Boolean,
    canEdit: Boolean,
    enabled: Boolean,
    compact: Boolean,
    onPrefillChange: (Boolean) -> Unit,
    onChoose: () -> Unit,
    onOpenOnline: () -> Unit,
    onWorkspaceChange: (Boolean) -> Unit,
    onEditAddress: () -> Unit,
    onEditMail: () -> Unit,
    workspaceGroups: List<String> = emptyList(),
    workspaceUnit: String = "/",
    workspaceDirectory: Boolean = false,
    onEditGroups: () -> Unit = {},
    onEditUnit: () -> Unit = {},
    /** The simulated Workspace's domains when it acts on this computer, null otherwise. */
    workspaceSimulation: List<String>? = null,
    /** The Google account the Workspace accounts are created with on this computer, null while none was chosen. */
    workspaceGoogleAccount: String? = null,
    onChangeGoogleAccount: () -> Unit = {},
) {
    val active = canEdit && enabled
    val names = PrefillField.entries.associateWith { stringResource(prefillNameRes(it)) }
    val summary = prefillSummary(prefillFields, { names.getValue(it) }, stringResource(Res.string.onboarding_accounts_prefill_none))
    val title = stringResource(Res.string.onboarding_accounts)
    val reviewValue = when {
        !reviewOn -> stringResource(Res.string.onboarding_accounts_review_off)
        reviewNotice(true, readiness) == ReviewNotice.WILL_WAIT -> stringResource(Res.string.onboarding_accounts_review_on)
        else -> stringResource(Res.string.onboarding_accounts_review_waiting)
    }

    SettingsBlock(
        title = title,
        help = HelpContent(
            title = title,
            body = stringResource(Res.string.onboarding_accounts_help) + "\n\n" + stringResource(Res.string.onboarding_workspace_help),
        ),
    ) {
        val choose: @Composable () -> Unit = {
            TextButton(onClick = onChoose, enabled = active) {
                Text(stringResource(Res.string.onboarding_accounts_choose))
            }
        }
        SettingsRow(
            title = stringResource(Res.string.onboarding_accounts_prefill),
            subtitle = summary,
            enabled = active,
            trailing = {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    if (!compact) {
                        choose()
                        Spacer(Modifier.width(8.dp))
                    }
                    Switch(
                        checked = prefillOn,
                        onCheckedChange = onPrefillChange,
                        enabled = active,
                    )
                }
            },
        )
        if (compact) {
            UnderRowButton { choose() }
        }
        SettingsDivider()
        val open: @Composable () -> Unit = {
            TextButton(onClick = onOpenOnline, modifier = if (compact) Modifier else EndAligned) {
                Text(stringResource(Res.string.onboarding_accounts_open_online))
            }
        }
        SettingsRow(
            title = stringResource(Res.string.signup_review_setting),
            subtitle = reviewValue,
            trailing = if (compact) null else open,
        )
        if (compact) {
            UnderRowButton { open() }
        }
        WorkspaceSettingsRows(
            on = workspaceOn,
            template = workspaceTemplate,
            mailCustom = workspaceMailCustom,
            active = active,
            compact = compact,
            onToggle = onWorkspaceChange,
            onEditAddress = onEditAddress,
            onEditMail = onEditMail,
            groups = workspaceGroups,
            unit = workspaceUnit,
            directory = workspaceDirectory,
            onEditGroups = onEditGroups,
            onEditUnit = onEditUnit,
            simulation = workspaceSimulation,
            googleAccount = workspaceGoogleAccount,
            onChangeGoogleAccount = onChangeGoogleAccount,
        )
        if (!canEdit) {
            Text(
                stringResource(Res.string.onboarding_settings_admin_only),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(
                    start = SettingsKitDefaults.RowHorizontalPadding,
                    end = SettingsKitDefaults.RowHorizontalPadding,
                    bottom = 14.dp,
                ),
            )
        }
    }
}

/** « Choisir »: which answers of the card prefill the form by default. */
@Composable
internal fun PrefillChoiceDialog(initial: Set<PrefillField>, onSave: (Set<PrefillField>) -> Unit, onDismiss: () -> Unit) {
    var draft by remember { mutableStateOf(initial) }
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_accounts_prefill)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                PrefillField.entries.forEach { field ->
                    val checked = field in draft
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .toggleable(
                                value = checked,
                                role = Role.Checkbox,
                                onValueChange = { on -> draft = if (on) draft + field else draft - field },
                            )
                            .padding(vertical = 6.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Checkbox(checked = checked, onCheckedChange = null)
                        Spacer(Modifier.width(12.dp))
                        Text(stringResource(prefillNameRes(field)), style = MaterialTheme.typography.bodyLarge)
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { onSave(draft) }) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}

/** A text button at a row's end: its text ends on the switches' edge, past its own 12 dp padding. */
private val EndAligned = Modifier.offset(x = 12.dp)

/**
 * A text button under its row on a phone: its text starts on the rows' text edge and sits 12 dp up, in the row's
 * bottom padding, so it reads with its row rather than with the next one.
 */
@Composable
private fun UnderRowButton(content: @Composable () -> Unit) {
    Row(
        Modifier
            .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding - 12.dp)
            .layout { measurable, constraints ->
                val placeable = measurable.measure(constraints)
                val up = 12.dp.roundToPx()
                layout(placeable.width, (placeable.height - up).coerceAtLeast(0)) { placeable.place(0, -up) }
            },
    ) { content() }
}

/** A row of the Workspace settings: the value under the title, « Modifier » at the end, or under it on a phone. */
@Composable
private fun EditRow(title: String, value: String, enabled: Boolean, compact: Boolean, onEdit: () -> Unit, label: String? = null) {
    val edit: @Composable () -> Unit = {
        TextButton(onClick = onEdit, enabled = enabled, modifier = if (compact) Modifier else EndAligned) {
            Text(label ?: stringResource(Res.string.edit))
        }
    }
    SettingsDivider()
    SettingsRow(title = title, subtitle = value, enabled = enabled, trailing = if (compact) null else edit)
    if (compact) {
        UnderRowButton { edit() }
    }
}

/**
 * The address rule of the Workspace accounts, with a live example. Empty keeps the NoctuSpace rule; a rule is
 * saved only when it gives a valid address on a verified domain.
 */
@Composable
internal fun WorkspaceAddressDialog(initial: String, domains: List<String>, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(initial) }
    val check = PortalGoogleAddressTemplate.check(input, domains)
    val scheme = MaterialTheme.colorScheme
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_workspace_setting_address_title)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsTextField(
                    value = input,
                    onValueChange = { input = it },
                    label = { Text(stringResource(Res.string.portal_google_template_label)) },
                    placeholder = { Text(stringResource(Res.string.portal_google_template_placeholder)) },
                    singleLine = true,
                    isError = check == TemplateCheck.INVALID || check == TemplateCheck.DOMAIN,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(Res.string.portal_google_template_help),
                    style = MaterialTheme.typography.bodySmall,
                    color = scheme.onSurfaceVariant,
                )
                when (check) {
                    TemplateCheck.OK -> Text(
                        stringResource(
                            Res.string.portal_google_template_preview,
                            "${PortalGoogleAddressTemplate.SAMPLE_FIRST} ${PortalGoogleAddressTemplate.SAMPLE_LAST}",
                            PortalGoogleAddressTemplate.render(
                                input,
                                PortalGoogleAddressTemplate.SAMPLE_FIRST,
                                PortalGoogleAddressTemplate.SAMPLE_LAST,
                            ).orEmpty(),
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurface,
                    )
                    TemplateCheck.INVALID -> Text(
                        stringResource(Res.string.portal_google_template_invalid),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.error,
                    )
                    TemplateCheck.DOMAIN -> Text(
                        stringResource(Res.string.portal_google_template_domain),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.error,
                    )
                    TemplateCheck.EMPTY -> Text(
                        stringResource(Res.string.onboarding_workspace_setting_address_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = scheme.onSurfaceVariant,
                    )
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = { onSave(input.trim()) },
                enabled = check == TemplateCheck.OK || check == TemplateCheck.EMPTY,
            ) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** The welcome mail: the text, the four placeholders, and « Rétablir le texte d'origine ». */
@Composable
internal fun WorkspaceMailDialog(initial: String, original: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(initial.ifBlank { original }) }
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_workspace_setting_mail)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                SettingsTextField(
                    value = input,
                    onValueChange = { input = it },
                    minLines = 8,
                    maxLines = 14,
                    modifier = Modifier.fillMaxWidth(),
                )
                Text(
                    stringResource(Res.string.onboarding_workspace_setting_mail_placeholders),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                TextButton(
                    onClick = { input = original },
                    enabled = input != original,
                    contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp),
                ) { Text(stringResource(Res.string.onboarding_workspace_setting_mail_restore)) }
            }
        },
        confirmButton = {
            // The built-in text is saved as "": it then follows the app's language.
            TextButton(onClick = { onSave(if (input.trim() == original.trim() || input.isBlank()) "" else input) }) {
                Text(stringResource(Res.string.save))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/**
 * The switch « Créer des comptes Google Workspace » and, when on, its address rule, welcome mail, default groups
 * and unit. The last two are read from Google, so they change only on a computer signed in with Google
 * ([directory]).
 */
@Composable
internal fun WorkspaceSettingsRows(
    on: Boolean,
    template: String,
    mailCustom: Boolean,
    active: Boolean,
    compact: Boolean,
    onToggle: (Boolean) -> Unit,
    onEditAddress: () -> Unit,
    onEditMail: () -> Unit,
    groups: List<String> = emptyList(),
    unit: String = "/",
    directory: Boolean = false,
    onEditGroups: () -> Unit = {},
    onEditUnit: () -> Unit = {},
    /** The simulated Workspace's domains when it acts on this computer: a band under the switch says so. */
    simulation: List<String>? = null,
    /** The Google account the accounts are created with on this computer; null while none was chosen. */
    googleAccount: String? = null,
    onChangeGoogleAccount: () -> Unit = {},
) {
    SettingsDivider()
    SettingsSwitchRow(
        title = stringResource(Res.string.onboarding_workspace_setting),
        subtitle = null,
        checked = on,
        enabled = active,
        onCheckedChange = onToggle,
    )
    if (simulation != null) {
        com.eventmanager.app.ui.screens.onboarding.WorkspaceSimulationBanner(
            simulation,
            Modifier.padding(start = SettingsKitDefaults.RowHorizontalPadding, end = SettingsKitDefaults.RowHorizontalPadding, bottom = 12.dp),
            note = stringResource(Res.string.onboarding_workspace_sim_settings_local),
        )
    }
    if (on) {
        EditRow(
            title = stringResource(Res.string.onboarding_workspace_setting_address),
            value = template.ifBlank { stringResource(Res.string.onboarding_workspace_setting_as_noctuspace) },
            enabled = active,
            compact = compact,
            onEdit = onEditAddress,
        )
        EditRow(
            title = stringResource(Res.string.onboarding_workspace_setting_mail),
            value = stringResource(
                if (mailCustom) Res.string.onboarding_workspace_setting_mail_custom else Res.string.onboarding_workspace_setting_mail_default,
            ),
            enabled = active,
            compact = compact,
            onEdit = onEditMail,
        )
        EditRow(
            title = stringResource(Res.string.onboarding_workspace_setting_groups),
            value = when (groups.size) {
                0 -> stringResource(Res.string.onboarding_workspace_setting_groups_none)
                1 -> groups.first()
                2 -> stringResource(Res.string.onboarding_workspace_setting_groups_more_one, groups.first())
                else -> stringResource(Res.string.onboarding_workspace_setting_groups_more_many, groups.first(), groups.size - 1)
            },
            enabled = active && directory,
            compact = compact,
            onEdit = onEditGroups,
        )
        EditRow(
            title = stringResource(Res.string.onboarding_workspace_unit),
            value = com.eventmanager.app.ui.screens.onboarding.unitLabel(unit),
            enabled = active && directory,
            compact = compact,
            onEdit = onEditUnit,
        )
        if (directory) {
            // Its own Google sign-in, apart from the one of the Drive import and the forms: which account, and a way to change it.
            EditRow(
                title = stringResource(Res.string.onboarding_workspace_setting_google),
                value = googleAccount ?: stringResource(Res.string.onboarding_workspace_setting_google_none),
                enabled = active && simulation == null,
                compact = compact,
                onEdit = onChangeGoogleAccount,
                label = stringResource(Res.string.onboarding_workspace_unit_change),
            )
        }
    }
}
