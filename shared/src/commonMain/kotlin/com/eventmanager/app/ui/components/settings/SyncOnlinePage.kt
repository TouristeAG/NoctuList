package com.eventmanager.app.ui.components.settings

import com.eventmanager.app.ui.components.settings.nav.SettingsChildId
import com.eventmanager.app.ui.components.settings.nav.settingsAnchor
import com.eventmanager.app.ui.components.settings.nav.settingsChildTitle
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.AssistChip
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.TextButton
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.portal.DomainCheck
import com.eventmanager.app.portal.PortalGoogleAddressTemplate
import com.eventmanager.app.portal.TemplateCheck
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.components.domainCheckMessages
import com.eventmanager.app.ui.components.portalServerLastRun
import com.eventmanager.app.ui.components.settings.benefits.BenefitsInfoEditorDialog
import com.eventmanager.app.ui.components.settings.certificate.CertificateEditorDialog
import kotlinx.coroutines.launch
import kotlin.coroutines.cancellation.CancellationException
import org.jetbrains.compose.resources.stringResource

/**
 * Fonctions en ligne page (Firebase), one block per subject so each setting is easy to find:
 * public site, guests, NoctuSpace, Google sign-in, NoctuSpace documents, photos and Drive.
 * Every control here changes a setting of the whole organization, so only org admins can use
 * them; others see a read-only notice. Blocks that only act through NoctuSpace say so while it is off.
 */
@Composable
fun SyncOnlinePage(b: SyncSettingsBindings, showTitle: Boolean = true) {
    val canEdit = b.isOrgAdmin
    SettingsPage(
        showTitle = showTitle,
        title = stringResource(Res.string.sync_online_page_title),
        subtitle = stringResource(Res.string.sync_online_page_subtitle),
        readOnlyNotice = syncPageNoticeText(b),
    ) {
        Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.OnlineSite)) { PublicSiteBlock(b) }
        Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.OnlineGuests)) { GuestsBlock(b, canEdit) }
        Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.OnlinePortal)) { PortalBlock(b, canEdit) }
        Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.OnlineGoogle)) { GoogleBlock(b, canEdit) }
        Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.OnlineDocuments)) { DocumentsBlock(b, canEdit) }
        Column(Modifier.fillMaxWidth().settingsAnchor(SettingsChildId.OnlineMedia)) { MediaBlock(b, canEdit) }
    }
}

/** Joins "name\nexplanation" pairs into one help text. */
private fun helpOf(vararg parts: Pair<String, String>?): String =
    parts.filterNotNull().joinToString("\n\n") { (name, body) -> "$name\n$body" }

/** Shown in a block whose settings only work through NoctuSpace while NoctuSpace is off. */
@Composable
private fun NeedsPortalRow() {
    Text(
        stringResource(Res.string.sync_online_needs_portal),
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.fillMaxWidth().padding(
            horizontal = SettingsKitDefaults.RowHorizontalPadding,
            vertical = SettingsKitDefaults.RowVerticalPadding,
        ),
    )
}

/** Guest list forms, how requests are validated, and the guest spaces of NoctuSpace. */
@Composable
private fun GuestsBlock(b: SyncSettingsBindings, canEdit: Boolean) {
    val title = settingsChildTitle(SettingsChildId.OnlineGuests)
    val guestForms = stringResource(Res.string.sync_online_guest_forms)
    val tempCredits = stringResource(Res.string.temp_guest_credits_setting_title)
    val help = helpOf(
        guestForms to stringResource(Res.string.guest_form_settings_body),
        if (b.temporaryGuestCreditsAvailable) tempCredits to stringResource(Res.string.temp_guest_credits_setting_description) else null,
    )
    val portalOn = b.volunteerPortalEnabled
    SettingsBlock(title = title, help = HelpContent(title = title, body = help)) {
        SettingsSwitchRow(
            title = guestForms,
            subtitle = null,
            checked = b.guestFormsEnabled,
            enabled = canEdit,
            onCheckedChange = b.onGuestFormsEnabledChange,
            expanded = {
                if (b.ticketingSpaceEnabled) {
                    SettingsSwitchRow(
                        title = stringResource(Res.string.sync_online_billeterie_validates),
                        subtitle = null,
                        checked = b.guestFormsBilleterieValidateEnabled,
                        enabled = canEdit,
                        onCheckedChange = b.onGuestFormsBilleterieValidateEnabledChange,
                    )
                }
                SettingsSwitchRow(
                    title = stringResource(Res.string.sync_online_portal_validates),
                    subtitle = null,
                    checked = b.guestFormsPortalValidateEnabled,
                    enabled = canEdit && b.temporaryGuestPortalEnabled,
                    onCheckedChange = b.onGuestFormsPortalValidateEnabledChange,
                )
            },
        )
        if (b.temporaryGuestCreditsAvailable) {
            SettingsDivider()
            SettingsSwitchRow(
                title = tempCredits,
                subtitle = null,
                checked = b.temporaryGuestCreditsEnabled,
                enabled = canEdit,
                onCheckedChange = b.onTemporaryGuestCreditsEnabledChange,
            )
        }
        SettingsDivider()
        if (!portalOn) {
            NeedsPortalRow()
        } else {
            SettingsSwitchRow(
                title = stringResource(Res.string.portal_guest_space_enabled),
                subtitle = null,
                checked = b.guestPortalEnabled,
                enabled = canEdit,
                onCheckedChange = b.onGuestPortalEnabledChange,
            )
            if (b.temporaryGuestCreditsAvailable) {
                SettingsDivider()
                SettingsSwitchRow(
                    title = stringResource(Res.string.portal_temp_guest_space_enabled),
                    subtitle = null,
                    checked = b.temporaryGuestPortalEnabled,
                    enabled = canEdit,
                    onCheckedChange = b.onTemporaryGuestPortalEnabledChange,
                )
            }
        }
    }
}

/** The volunteer portal itself: on or off, its link, what it shows, and who gets in. */
@Composable
private fun PortalBlock(b: SyncSettingsBindings, canEdit: Boolean) {
    val title = settingsChildTitle(SettingsChildId.OnlinePortal)
    val portal = stringResource(Res.string.portal_settings_title)
    SettingsBlock(title = title, help = HelpContent(title = title, body = helpOf(portal to stringResource(Res.string.portal_settings_body)))) {
        SettingsSwitchRow(
            title = portal,
            subtitle = null,
            checked = b.volunteerPortalEnabled,
            enabled = canEdit,
            onCheckedChange = b.onVolunteerPortalEnabledChange,
        )
        if (b.volunteerPortalEnabled) PortalDetails(b, canEdit)
    }
}

/** Shown under the portal switch once NoctuSpace is on. */
@Composable
private fun PortalDetails(b: SyncSettingsBindings, canEdit: Boolean) {
    if (b.volunteerPortalUrl.isNotBlank()) {
        Column(
            modifier = Modifier.fillMaxWidth().padding(
                horizontal = SettingsKitDefaults.RowHorizontalPadding,
                vertical = SettingsKitDefaults.RowVerticalPadding,
            ),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            Text(
                stringResource(Res.string.sync_online_portal_link),
                style = MaterialTheme.typography.bodyLarge,
                color = MaterialTheme.colorScheme.onSurface,
            )
            CopyField(b.volunteerPortalUrl)
        }
    }
    SettingsDivider()
    SettingsSwitchRow(
        title = stringResource(Res.string.portal_show_logo),
        subtitle = stringResource(Res.string.sync_online_logo_hint),
        checked = b.volunteerPortalShowLogo,
        enabled = canEdit,
        onCheckedChange = b.onVolunteerPortalShowLogoChange,
    )
    SettingsDivider()
    SettingsSwitchRow(
        title = stringResource(Res.string.volunteer_portal_qr_enabled),
        subtitle = null,
        checked = b.volunteerPortalQrEnabled,
        enabled = canEdit,
        onCheckedChange = b.onVolunteerPortalQrEnabledChange,
    )
    SettingsDivider()
    SettingsSwitchRow(
        title = stringResource(Res.string.portal_auto_access_title),
        subtitle = null,
        checked = b.volunteerPortalAutoAccess,
        enabled = canEdit,
        onCheckedChange = b.onVolunteerPortalAutoAccessChange,
    )
    SettingsDivider()
    SignupReviewOption(b, canEdit)
}

@Composable
private fun GoogleBlock(b: SyncSettingsBindings, canEdit: Boolean) {
    val title = settingsChildTitle(SettingsChildId.OnlineGoogle)
    SettingsBlock(title = title) {
        if (!b.volunteerPortalEnabled) NeedsPortalRow() else PortalGoogleOptions(b, canEdit)
    }
}

@Composable
private fun DocumentsBlock(b: SyncSettingsBindings, canEdit: Boolean) {
    val title = settingsChildTitle(SettingsChildId.OnlineDocuments)
    SettingsBlock(title = title) {
        if (!b.volunteerPortalEnabled) {
            NeedsPortalRow()
        } else {
            CertificateOptions(b, canEdit)
            SettingsDivider()
            BenefitsInfoOptions(b, canEdit)
        }
    }
}

/** Profile photos and the Google Drive import. */
@Composable
private fun MediaBlock(b: SyncSettingsBindings, canEdit: Boolean) {
    val title = settingsChildTitle(SettingsChildId.OnlineMedia)
    val photos = stringResource(Res.string.sync_online_profile_photos)
    val drive = stringResource(Res.string.sync_online_drive_import)
    val help = helpOf(
        photos to stringResource(Res.string.profile_photos_settings_body),
        drive to stringResource(Res.string.drive_import_settings_description),
    )
    SettingsBlock(title = title, help = HelpContent(title = title, body = help)) {
        SettingsSwitchRow(
            title = photos,
            subtitle = stringResource(Res.string.sync_online_photos_hint),
            checked = b.profilePhotosEnabled,
            enabled = canEdit,
            onCheckedChange = b.onProfilePhotosEnabledChange,
        )
        SettingsDivider()
        // Surfaced here rather than blocking sign-in: an organization whose Cloud project lacks the
        // APIs still signs in, it just cannot import.
        val scopeError = b.settingsManager.getDriveImportScopeError()
        SettingsSwitchRow(
            title = drive,
            subtitle = null,
            checked = b.driveImportEnabled,
            enabled = canEdit,
            onCheckedChange = b.onDriveImportEnabledChange,
            expanded = if (scopeError.isBlank()) null else {
                {
                    Text(
                        stringResource(Res.string.drive_import_settings_scope_error, scopeError),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.error,
                        modifier = Modifier.padding(
                            horizontal = SettingsKitDefaults.RowHorizontalPadding,
                            vertical = 8.dp,
                        ),
                    )
                }
            },
        )
    }
}

@Composable
private fun PublicSiteBlock(b: SyncSettingsBindings) {
    val title = stringResource(Res.string.sync_online_site_title)
    SettingsBlock(
        title = title,
        help = HelpContent(title = title, body = stringResource(Res.string.sync_online_site_help)),
    ) {
        if (b.guestFormSiteOrigin.isBlank()) {
            SettingsRow(title = stringResource(Res.string.sync_online_site_not_published))
            SettingsDivider()
            SettingsRow(
                title = stringResource(Res.string.sync_firebase_guide_title),
                onClick = b.onOpenFirebaseGuide,
            )
        } else {
            Column(
                modifier = Modifier.fillMaxWidth().padding(
                    horizontal = SettingsKitDefaults.RowHorizontalPadding,
                    vertical = SettingsKitDefaults.RowVerticalPadding,
                ),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                CopyField(b.guestFormSiteOrigin)
                val lastRun = portalServerLastRun(b.portalServerStatus)
                if (lastRun != null) {
                    // Two lines: with the date the text does not fit on one line on a phone.
                    StatusPill(stringResource(Res.string.sync_online_processing_active, lastRun), PillTone.OK, maxLines = 2)
                } else {
                    StatusPill(stringResource(Res.string.sync_online_processing_inactive), PillTone.NEUTRAL)
                }
            }
        }
    }
}

/**
 * The volunteer certificate: one switch, and a button that opens the editor (usable while the switch is off).
 * Turning the switch on before any template was saved opens the editor.
 */
@Composable
private fun CertificateOptions(b: SyncSettingsBindings, canEdit: Boolean) {
    var editing by remember { mutableStateOf(false) }
    SettingsSwitchRow(
        title = stringResource(Res.string.certificate_enabled),
        subtitle = null,
        checked = b.volunteerPortalCertificateEnabled,
        enabled = canEdit,
        onCheckedChange = { on ->
            b.onVolunteerPortalCertificateEnabledChange(on)
            // Volunteers only get the certificate once a template is saved: ask for it right away.
            if (on && !b.certificateEditor.hasSavedTemplate()) editing = true
        },
    )
    TextButton(
        onClick = { editing = true },
        enabled = canEdit,
        modifier = Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding - 12.dp),
    ) { Text(stringResource(Res.string.certificate_edit)) }
    if (editing) {
        val host = b.certificateEditor
        val initial = remember { host.template() }
        val volunteers by host.volunteers.collectAsState()
        val jobs by host.jobs.collectAsState()
        val jobTypes by host.jobTypes.collectAsState()
        val logo by host.logo.collectAsState()
        val jobsByVolunteer = remember(jobs) { jobs.groupBy { it.volunteerId } }
        CertificateEditorDialog(
            initial = initial,
            association = remember { host.associationName() },
            logoBase64 = logo,
            volunteers = volunteers,
            jobTypes = jobTypes,
            jobsOf = { jobsByVolunteer[it.id].orEmpty() },
            gmailAddress = remember { host.gmailAddress() },
            onSave = {
                host.save(it)
                editing = false
            },
            onDismiss = { editing = false },
            onOpenLogoSettings = host.onOpenLogoSettings,
        )
    }
}

@Composable
private fun BenefitsInfoOptions(b: SyncSettingsBindings, canEdit: Boolean) {
    var editing by remember { mutableStateOf(false) }
    SettingsSwitchRow(
        title = stringResource(Res.string.benefits_info_enabled),
        subtitle = null,
        checked = b.volunteerPortalBenefitsInfoEnabled,
        enabled = canEdit,
        onCheckedChange = { on ->
            b.onVolunteerPortalBenefitsInfoEnabledChange(on)
            // The link appears in NoctuSpace only once a text is saved: ask for it right away.
            if (on && !b.benefitsInfoEditor.hasSaved()) editing = true
        },
    )
    TextButton(
        onClick = { editing = true },
        enabled = canEdit,
        modifier = Modifier.padding(horizontal = SettingsKitDefaults.RowHorizontalPadding - 12.dp),
    ) { Text(stringResource(Res.string.benefits_info_edit)) }
    if (editing) {
        val host = b.benefitsInfoEditor
        val initial = remember { host.doc() }
        BenefitsInfoEditorDialog(
            initial = initial,
            onSave = {
                host.save(it)
                editing = false
            },
            onDismiss = { editing = false },
        )
    }
}

/**
 * Google sign-in for volunteers: every Google account, or only the association's verified
 * Workspace domains. In the second mode the team's own domains are offered as one-click
 * suggestions that run the same check as typing; with no domain, Google sign-in stays closed.
 */
@Composable
private fun PortalGoogleOptions(b: SyncSettingsBindings, canEdit: Boolean) {
    SettingsSwitchRow(
        title = stringResource(Res.string.portal_google_title),
        subtitle = null,
        checked = b.volunteerPortalGoogleEnabled,
        enabled = canEdit,
        onCheckedChange = b.onVolunteerPortalGoogleEnabledChange,
    )
    if (!b.volunteerPortalGoogleEnabled) return
    Column(
        modifier = Modifier.fillMaxWidth().padding(
            start = SettingsKitDefaults.RowHorizontalPadding,
            end = SettingsKitDefaults.RowHorizontalPadding,
            bottom = SettingsKitDefaults.RowVerticalPadding,
        ),
    ) {
        ChoiceCards(
            options = listOf(
                ChoiceOption(stringResource(Res.string.portal_google_scope_all), ""),
                ChoiceOption(stringResource(Res.string.portal_google_scope_internal), ""),
            ),
            selected = if (b.volunteerPortalGoogleAnyAccount) 0 else 1,
            enabled = canEdit,
            onSelect = { b.onVolunteerPortalGoogleAnyAccountChange(it == 0) },
        )
    }
    // In "any account" mode the list only serves the address rule below, which needs a verified domain.
    PortalGoogleDomainOptions(b, canEdit)
    PortalGoogleAutoOptions(b, canEdit)
}

/** Verified Workspace domains, with the team's own domains offered as one-click suggestions. */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun PortalGoogleDomainOptions(b: SyncSettingsBindings, canEdit: Boolean) {
    val domains = b.volunteerPortalGoogleDomains
    val hasDomain = domains.isNotEmpty()
    val messageFor = domainCheckMessages()
    // Suggestions that turned out not to be Google Workspace domains are not offered again here.
    var rejected by remember { mutableStateOf(emptySet<String>()) }
    var checking by remember { mutableStateOf<String?>(null) }
    var suggestionError by remember { mutableStateOf<String?>(null) }

    val suggestions = portalGoogleDomainSuggestions(b.allowedEmailDomains, domains).filterNot { it in rejected }
    Column(
        modifier = Modifier.fillMaxWidth().padding(
            start = SettingsKitDefaults.RowHorizontalPadding,
            end = SettingsKitDefaults.RowHorizontalPadding,
            bottom = SettingsKitDefaults.RowVerticalPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        Text(
            stringResource(Res.string.portal_google_domains_label),
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (!hasDomain && !b.volunteerPortalGoogleAnyAccount) {
            Text(
                stringResource(Res.string.portal_google_needs_domain),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
        }
        DomainChips(
            domains = domains,
            enabled = canEdit,
            onRemove = b.onRemoveVolunteerPortalGoogleDomain,
            onAdd = { typed -> messageFor(b.onAddVolunteerPortalGoogleDomain(typed)) },
        )
        if (canEdit && suggestions.isNotEmpty()) {
            FlowRow(
                horizontalArrangement = Arrangement.spacedBy(8.dp),
                verticalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                suggestions.forEach { domain ->
                    AssistChip(
                        onClick = {
                            checking = domain
                            suggestionError = null
                            b.scope.launch {
                                val outcome = try {
                                    b.onAddVolunteerPortalGoogleDomain(domain)
                                } catch (e: CancellationException) {
                                    throw e
                                } catch (e: Exception) {
                                    DomainCheck.ERROR
                                }
                                checking = null
                                suggestionError = messageFor(outcome)
                                if (outcome == DomainCheck.OTHER || outcome == DomainCheck.NOT_FOUND) {
                                    rejected = rejected + domain
                                }
                            }
                        },
                        enabled = checking == null,
                        label = { Text(stringResource(Res.string.sync_online_use_domain, domain)) },
                        leadingIcon = if (checking == domain) {
                            { CircularProgressIndicator(modifier = Modifier.size(16.dp), strokeWidth = 2.dp) }
                        } else {
                            null
                        },
                    )
                }
            }
        }
        suggestionError?.let { error ->
            Text(error, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.error)
        }
    }
}

/**
 * Builds the Google address of each newly opened portal access from a rule. The rule is saved
 * only when it gives a valid address on the sample name (and, in "association accounts only"
 * mode, uses a verified domain); the switch stays off until a rule is saved.
 */
@Composable
private fun PortalGoogleAutoOptions(b: SyncSettingsBindings, canEdit: Boolean) {
    var input by remember(b.volunteerPortalGoogleTemplate) { mutableStateOf(b.volunteerPortalGoogleTemplate) }
    val check = PortalGoogleAddressTemplate.check(input, b.volunteerPortalGoogleDomains)
    val saved = input.trim() == b.volunteerPortalGoogleTemplate
    val storedUsable = b.volunteerPortalGoogleTemplate.isNotBlank()

    SettingsSwitchRow(
        title = stringResource(Res.string.portal_google_auto_title),
        subtitle = stringResource(Res.string.portal_google_auto_desc),
        checked = b.volunteerPortalGoogleAuto,
        enabled = canEdit && (storedUsable || b.volunteerPortalGoogleAuto),
        onCheckedChange = b.onVolunteerPortalGoogleAutoChange,
    )
    Column(
        modifier = Modifier.fillMaxWidth().padding(
            start = SettingsKitDefaults.RowHorizontalPadding,
            end = SettingsKitDefaults.RowHorizontalPadding,
            bottom = SettingsKitDefaults.RowVerticalPadding,
        ),
        verticalArrangement = Arrangement.spacedBy(6.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            SettingsTextField(
                value = input,
                onValueChange = { input = it },
                label = { Text(stringResource(Res.string.portal_google_template_label)) },
                placeholder = { Text(stringResource(Res.string.portal_google_template_placeholder)) },
                singleLine = true,
                enabled = canEdit,
                isError = check == TemplateCheck.INVALID || check == TemplateCheck.DOMAIN,
                modifier = Modifier.weight(1f),
            )
            TextButton(
                onClick = { b.onVolunteerPortalGoogleTemplateChange(input.trim()) },
                enabled = canEdit && !saved && check == TemplateCheck.OK,
            ) { Text(stringResource(Res.string.portal_google_template_save)) }
        }
        Text(
            stringResource(Res.string.portal_google_template_help),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        when (check) {
            TemplateCheck.OK -> {
                val sample = PortalGoogleAddressTemplate.render(
                    input,
                    PortalGoogleAddressTemplate.SAMPLE_FIRST,
                    PortalGoogleAddressTemplate.SAMPLE_LAST,
                ).orEmpty()
                Text(
                    stringResource(
                        Res.string.portal_google_template_preview,
                        "${PortalGoogleAddressTemplate.SAMPLE_FIRST} ${PortalGoogleAddressTemplate.SAMPLE_LAST}",
                        sample,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurface,
                )
            }
            TemplateCheck.INVALID -> Text(
                stringResource(Res.string.portal_google_template_invalid),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            TemplateCheck.DOMAIN -> Text(
                stringResource(Res.string.portal_google_template_domain),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.error,
            )
            TemplateCheck.EMPTY -> if (!storedUsable) Text(
                stringResource(Res.string.portal_google_template_empty),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
    }
}

/** The validation switch, with the reason it is not active yet when the site or the rules cannot honour it. */
@Composable
private fun SignupReviewOption(b: SyncSettingsBindings, canEdit: Boolean) {
    val warmup = com.eventmanager.app.ui.platform.LocalPageWarmup.current
    androidx.compose.runtime.LaunchedEffect(Unit) { if (!warmup) b.onSignupReviewShown() }
    SignupReviewRows(b.signupReviewEnabled, b.signupReviewNotice, canEdit, b.onSignupReviewEnabledChange)
}

/** The validation switch and its notice line, as plain state. */
@Composable
internal fun SignupReviewRows(
    on: Boolean,
    reviewNotice: com.eventmanager.app.onboarding.ReviewNotice,
    canEdit: Boolean,
    onChange: (Boolean) -> Unit,
) {
    SettingsSwitchRow(
        title = stringResource(Res.string.signup_review_setting),
        subtitle = stringResource(Res.string.signup_review_setting_hint),
        checked = on,
        enabled = canEdit,
        onCheckedChange = onChange,
    )
    val notice = if (on) reviewNotice else com.eventmanager.app.onboarding.ReviewNotice.OFF
    val line = when (notice) {
        com.eventmanager.app.onboarding.ReviewNotice.SITE_OUTDATED -> stringResource(Res.string.signup_review_setting_old_site)
        com.eventmanager.app.onboarding.ReviewNotice.RULES_OUTDATED ->
            stringResource(Res.string.signup_review_setting_old_rules, com.eventmanager.app.data.remote.NOCTULIST_FIRESTORE_RULES_VERSION)
        com.eventmanager.app.onboarding.ReviewNotice.UNKNOWN -> stringResource(Res.string.signup_review_setting_unknown)
        else -> null
    }
    if (line != null) {
        val outdated = notice != com.eventmanager.app.onboarding.ReviewNotice.UNKNOWN
        Text(
            line,
            style = MaterialTheme.typography.bodySmall,
            color = if (outdated) MaterialTheme.colorScheme.error else MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier.padding(start = SettingsKitDefaults.RowHorizontalPadding, end = SettingsKitDefaults.RowHorizontalPadding, bottom = 10.dp),
        )
    }
}
