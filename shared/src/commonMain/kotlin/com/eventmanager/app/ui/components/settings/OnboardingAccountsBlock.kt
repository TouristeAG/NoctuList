package com.eventmanager.app.ui.components.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import com.eventmanager.app.onboarding.PrefillField
import com.eventmanager.app.onboarding.ReviewNotice
import com.eventmanager.app.onboarding.prefillSummary
import com.eventmanager.app.onboarding.reviewNotice
import com.eventmanager.app.portal.PortalGoogleAddressTemplate
import com.eventmanager.app.portal.TemplateCheck
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.settings.nav.SettingsPageId
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.StringResource
import org.jetbrains.compose.resources.stringResource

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
    val active = canEdit && enabled
    var choosing by remember { mutableStateOf(false) }
    val workspaceOn by viewModel.onboardingWorkspaceEnabled.collectAsState()
    val workspaceTemplate by viewModel.onboardingWorkspaceTemplate.collectAsState()
    val workspaceMail by viewModel.onboardingWorkspaceMail.collectAsState()
    val domains by viewModel.volunteerPortalGoogleDomains.collectAsState()
    var editingAddress by remember { mutableStateOf(false) }
    var editingMail by remember { mutableStateOf(false) }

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
            TextButton(onClick = { choosing = true }, enabled = active) {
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
                        onCheckedChange = { viewModel.setOnboardingPrefillEnabled(it) },
                        enabled = active,
                    )
                }
            },
        )
        if (compact) {
            Row(Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding - 12.dp)) { choose() }
        }
        SettingsDivider()
        val open: @Composable () -> Unit = {
            TextButton(onClick = { viewModel.requestSettingsPage(SettingsPageId.Online) }) {
                Text(stringResource(Res.string.onboarding_accounts_open_online))
            }
        }
        SettingsRow(
            title = stringResource(Res.string.signup_review_setting),
            subtitle = reviewValue,
            trailing = if (compact) null else open,
        )
        if (compact) {
            Row(Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding - 12.dp)) { open() }
        }
        WorkspaceSettingsRows(
            on = workspaceOn,
            template = workspaceTemplate,
            mailCustom = workspaceMail.isNotBlank(),
            active = active,
            compact = compact,
            onToggle = { viewModel.setOnboardingWorkspaceEnabled(it) },
            onEditAddress = { editingAddress = true },
            onEditMail = { editingMail = true },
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
        var draft by remember { mutableStateOf(prefillFields) }
        AlertDialog(
            onDismissRequest = { choosing = false },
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
                            Text(names.getValue(field), style = MaterialTheme.typography.bodyLarge)
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    viewModel.setOnboardingPrefillFields(draft)
                    choosing = false
                }) { Text(stringResource(Res.string.save)) }
            },
            dismissButton = {
                TextButton(onClick = { choosing = false }) { Text(stringResource(Res.string.cancel)) }
            },
        )
    }
}

/** A row of the Workspace settings: the value under the title, « Modifier » at the end, or under it on a phone. */
@Composable
private fun EditRow(title: String, value: String, enabled: Boolean, compact: Boolean, onEdit: () -> Unit) {
    val edit: @Composable () -> Unit = {
        TextButton(onClick = onEdit, enabled = enabled) { Text(stringResource(Res.string.edit)) }
    }
    SettingsDivider()
    SettingsRow(title = title, subtitle = value, enabled = enabled, trailing = if (compact) null else edit)
    if (compact) {
        Row(Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding - 12.dp)) { edit() }
    }
}

/**
 * The address rule of the Workspace accounts, with a live example. Empty keeps the NoctuSpace rule; a rule is
 * saved only when it gives a valid address on a verified domain.
 */
@Composable
private fun WorkspaceAddressDialog(initial: String, domains: List<String>, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(initial) }
    val check = PortalGoogleAddressTemplate.check(input, domains)
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_workspace_setting_address_title)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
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
private fun WorkspaceMailDialog(initial: String, original: String, onSave: (String) -> Unit, onDismiss: () -> Unit) {
    var input by remember { mutableStateOf(initial.ifBlank { original }) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_workspace_setting_mail)) },
        text = {
            Column(Modifier.fillMaxWidth(), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedTextField(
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

/** The switch « Créer des comptes Google Workspace » and, when on, its address rule and welcome mail. */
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
) {
    SettingsDivider()
    SettingsSwitchRow(
        title = stringResource(Res.string.onboarding_workspace_setting),
        subtitle = null,
        checked = on,
        enabled = active,
        onCheckedChange = onToggle,
    )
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
    }
}
