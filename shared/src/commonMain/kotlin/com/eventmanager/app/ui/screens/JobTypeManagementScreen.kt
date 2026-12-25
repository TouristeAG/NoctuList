package com.eventmanager.app.ui.screens
import com.eventmanager.app.ui.utils.rankStringResource
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.HelpOutline
import androidx.compose.material.icons.filled.*
import androidx.compose.material3.*
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.window.Dialog
import androidx.compose.ui.window.DialogProperties
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.BenefitSystemType
import com.eventmanager.app.data.models.ManualRewards
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.MAX_GUEST_LIST_ACCESS_DAYS
import com.eventmanager.app.ui.components.BenefitsSystemHelpDialog
import com.eventmanager.app.ui.components.SearchBarWithFilter
import com.eventmanager.app.ui.utils.*
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminConfirmDialog
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminEmptyState
import com.eventmanager.app.ui.components.admin.AdminFilterPill
import com.eventmanager.app.ui.components.admin.PillSearchField
import com.eventmanager.app.ui.components.admin.adminListPadding
import com.eventmanager.app.ui.screens.catalog.*

private enum class JobTypeFilter { All, Shift, Orion, Inactive }

/** The fields of the edit panel, for a new type ([base] null) or an existing one. */
private class JobTypeDraft(private val base: JobTypeConfig?) {
    var name by mutableStateOf(base?.name.orEmpty())
    var description by mutableStateOf(base?.description.orEmpty())
    var isShiftJob by mutableStateOf(base?.isShiftJob ?: true)
    var isOrionJob by mutableStateOf(base?.isOrionJob ?: false)
    var requiresShiftTime by mutableStateOf(base?.requiresShiftTime ?: true)
    var novaJobType by mutableStateOf(base?.novaJobType ?: NovaJobType.DEFAULT_SHIFT)
    var benefitSystemType by mutableStateOf(base?.benefitSystemType ?: BenefitSystemType.STELLAR)
    var manualRewards by mutableStateOf(base?.manualRewards ?: ManualRewards())
    var guestListMode by mutableStateOf((base?.guestListAccessDays ?: 0).coerceIn(0, 2))
    var guestListDaysText by mutableStateOf(
        base?.guestListAccessDays?.takeIf { it >= 2 }?.toString() ?: "2"
    )

    fun toConfig(): JobTypeConfig {
        val values = (base ?: JobTypeConfig(name = name))
        return values.copy(
            name = name,
            description = description,
            isShiftJob = isShiftJob,
            isOrionJob = isOrionJob,
            requiresShiftTime = if (novaJobType == NovaJobType.DEFAULT_SHIFT) requiresShiftTime else false,
            novaJobType = if (isShiftJob) novaJobType else NovaJobType.DEFAULT_SHIFT,
            benefitSystemType = benefitSystemType,
            manualRewards = if (benefitSystemType == BenefitSystemType.MANUAL) manualRewards else null,
            guestListAccessDays = guestListAccessDaysToStore(guestListMode, guestListDaysText),
        )
    }
}

@Composable
fun JobTypeManagementScreen(
    jobTypeConfigs: List<JobTypeConfig>,
    onAddJobTypeConfig: (JobTypeConfig) -> Unit,
    onUpdateJobTypeConfig: (JobTypeConfig) -> Unit,
    onDeleteJobTypeConfig: (JobTypeConfig) -> Unit,
    onUpdateJobTypeConfigStatus: (Long, Boolean) -> Unit,
    onBack: () -> Unit = {}
) {
    var searchText by remember { mutableStateOf("") }
    var filter by remember { mutableStateOf(JobTypeFilter.All) }
    var creating by remember { mutableStateOf(false) }
    var editingId by remember { mutableStateOf<Long?>(null) }
    var confirmDelete by remember { mutableStateOf<JobTypeConfig?>(null) }
    val editing = jobTypeConfigs.firstOrNull { it.id == editingId }

    val filtered = remember(jobTypeConfigs, searchText, filter) {
        jobTypeConfigs.filter { config ->
            val matchesSearch = searchText.isBlank() ||
                config.name.contains(searchText.trim(), ignoreCase = true) ||
                config.description.contains(searchText.trim(), ignoreCase = true)
            val matchesFilter = when (filter) {
                JobTypeFilter.All -> true
                JobTypeFilter.Shift -> config.isShiftJob
                JobTypeFilter.Orion -> config.isOrionJob
                JobTypeFilter.Inactive -> !config.isActive
            }
            matchesSearch && matchesFilter
        }
    }

    fun closePanel() {
        creating = false
        editingId = null
    }

    val panelKey: Any? = if (creating) "new" else editing?.id
    val draft = remember(panelKey) { JobTypeDraft(if (creating) null else editing) }
    val panel = if (panelKey == null) null else CatalogPanel(
        title = if (creating) stringResource(Res.string.add_shift_type_title_full) else editing?.name.orEmpty(),
        key = panelKey,
        onClose = ::closePanel,
        footer = {
            if (!creating && editing != null) {
                AdminDialogButton(
                    text = stringResource(Res.string.delete),
                    onClick = { confirmDelete = editing },
                    kind = AdminButtonKind.Text,
                    icon = Icons.Default.Delete,
                )
                Spacer(Modifier.weight(1f))
            }
            AdminDialogButton(
                text = stringResource(if (creating) Res.string.add_shift_type else Res.string.save),
                onClick = {
                    val config = draft.toConfig()
                    if (creating) onAddJobTypeConfig(config) else onUpdateJobTypeConfig(config)
                    closePanel()
                },
                enabled = draft.name.isNotBlank(),
            )
        },
    ) {
        JobTypeDialogFields(
            name = draft.name,
            onNameChange = { draft.name = it },
            description = draft.description,
            onDescriptionChange = { draft.description = it },
            benefitSystemType = draft.benefitSystemType,
            onBenefitSystemTypeChange = { draft.benefitSystemType = it },
            isShiftJob = draft.isShiftJob,
            onShiftJobChange = { checked ->
                draft.isShiftJob = checked
                if (checked) draft.isOrionJob = false
            },
            isOrionJob = draft.isOrionJob,
            onOrionJobChange = { checked ->
                draft.isOrionJob = checked
                if (checked) { draft.isShiftJob = false; draft.requiresShiftTime = false }
            },
            requiresShiftTime = draft.requiresShiftTime,
            onRequiresShiftTimeChange = { draft.requiresShiftTime = it },
            novaJobType = draft.novaJobType,
            onNovaJobTypeChange = { newType ->
                draft.novaJobType = newType
                draft.requiresShiftTime = newType == NovaJobType.DEFAULT_SHIFT
            },
            manualRewards = draft.manualRewards,
            onManualRewardsChange = { draft.manualRewards = it },
            guestListMode = draft.guestListMode,
            onGuestListModeChange = { draft.guestListMode = it },
            guestListDaysText = draft.guestListDaysText,
            onGuestListDaysTextChange = { draft.guestListDaysText = it.filter { c -> c.isDigit() }.take(4) },
            isCompact = true,
        )
    }

    CatalogScaffold(
        title = stringResource(Res.string.shift_types_title),
        onBack = onBack,
        count = jobTypeConfigs.size,
        addLabel = stringResource(Res.string.add_shift_type),
        onAdd = {
            editingId = null
            creating = true
        },
        toolbar = {
            PillSearchField(
                value = searchText,
                onValueChange = { searchText = it },
                placeholder = stringResource(Res.string.search_shift_types_placeholder),
                modifier = Modifier.fillMaxWidth(),
            )
            CatalogFilterRow {
                AdminFilterPill(stringResource(Res.string.filter_all), filter == JobTypeFilter.All, { filter = JobTypeFilter.All })
                AdminFilterPill(
                    stringResource(Res.string.filter_shift_types),
                    filter == JobTypeFilter.Shift,
                    { filter = JobTypeFilter.Shift },
                    count = jobTypeConfigs.count { it.isShiftJob },
                )
                AdminFilterPill(
                    rankStringResource(Res.string.filter_orion_types),
                    filter == JobTypeFilter.Orion,
                    { filter = JobTypeFilter.Orion },
                    count = jobTypeConfigs.count { it.isOrionJob },
                )
                val inactive = jobTypeConfigs.count { !it.isActive }
                if (inactive > 0 || filter == JobTypeFilter.Inactive) {
                    AdminFilterPill(
                        stringResource(Res.string.catalog_filter_inactive),
                        filter == JobTypeFilter.Inactive,
                        { filter = JobTypeFilter.Inactive },
                        count = inactive,
                    )
                }
            }
        },
        panel = panel,
    ) {
        if (filtered.isEmpty()) {
            AdminEmptyState(stringResource(Res.string.catalog_no_match), Modifier.fillMaxWidth().padding(top = 32.dp))
        } else {
            LazyColumn(
                verticalArrangement = Arrangement.spacedBy(CatalogDefaults.RowSpacing),
                contentPadding = adminListPadding(),
                modifier = Modifier.fillMaxWidth().weight(1f),
            ) {
                items(items = filtered, key = { it.id }) { config ->
                    JobTypeRow(
                        config = config,
                        selected = !creating && config.id == editingId,
                        onClick = {
                            creating = false
                            editingId = config.id
                        },
                        onToggleStatus = { onUpdateJobTypeConfigStatus(config.id, it) },
                    )
                }
            }
        }
    }

    confirmDelete?.let { config ->
        AdminConfirmDialog(
            title = stringResource(Res.string.catalog_delete_title, config.name),
            confirmLabel = stringResource(Res.string.delete),
            danger = true,
            onConfirm = {
                onDeleteJobTypeConfig(config)
                confirmDelete = null
                closePanel()
            },
            onDismiss = { confirmDelete = null },
        )
    }
}

/** A shift type in the list: name, description, what it gives, and its on/off switch. */
@Composable
private fun JobTypeRow(
    config: JobTypeConfig,
    selected: Boolean,
    onClick: () -> Unit,
    onToggleStatus: (Boolean) -> Unit,
) {
    CatalogRow(
        title = config.name,
        subtitle = config.description,
        selected = selected,
        dimmed = !config.isActive,
        onClick = onClick,
        tags = {
            if (config.isShiftJob) CatalogTag(stringResource(Res.string.shift_job), CatalogTagTone.Primary)
            if (config.isOrionJob) CatalogTag(rankStringResource(Res.string.orion_job), CatalogTagTone.Accent)
            if (config.isShiftJob && config.novaJobType != NovaJobType.DEFAULT_SHIFT) {
                CatalogTag(novaJobTypeLabel(config.novaJobType))
            }
            if (config.requiresShiftTime) CatalogTag(stringResource(Res.string.requires_time))
            if (config.benefitSystemType == BenefitSystemType.MANUAL) {
                CatalogTag(stringResource(Res.string.manual_rewards), CatalogTagTone.Positive)
            }
            if (config.guestListAccessDays > 0) {
                CatalogTag(
                    if (config.guestListAccessDays >= 2) {
                        stringResource(Res.string.job_type_guest_list_days, config.guestListAccessDays)
                    } else {
                        stringResource(Res.string.job_type_guest_list_shift_day)
                    }
                )
            }
        },
        trailing = {
            Switch(checked = config.isActive, onCheckedChange = onToggleStatus)
        },
    )
}

@Composable
private fun ManualAutomaticBenefitsConflictWarning(
    isOrionJob: Boolean,
    isShiftJob: Boolean,
    modifier: Modifier = Modifier
) {
    if (!isOrionJob && !isShiftJob) return
    Column(modifier = modifier) {
        if (isOrionJob) {
            Text(
                text = rankStringResource(Res.string.manual_rewards_warning_orion_automatic_enabled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
        }
        if (isShiftJob) {
            if (isOrionJob) {
                Spacer(modifier = Modifier.height(6.dp))
            }
            Text(
                text = rankStringResource(Res.string.manual_rewards_warning_nova_stellar_automatic_enabled),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.error,
                fontWeight = FontWeight.SemiBold
            )
        }
    }
}

// ─────────────────────────────────────────────────────────────────────────────
// Shared private helpers used by both Add and Edit dialogs
// ─────────────────────────────────────────────────────────────────────────────

/** Mode 0 = none, 1 = shift day, 2 = N days from the shift day (stored as 1 when N < 2). */
private fun guestListAccessDaysToStore(mode: Int, daysText: String): Int = when (mode) {
    0 -> 0
    1 -> 1
    else -> (daysText.toIntOrNull() ?: 1).coerceIn(1, MAX_GUEST_LIST_ACCESS_DAYS)
}

@Composable
private fun GuestListAccessDaysCard(
    mode: Int,
    onModeChange: (Int) -> Unit,
    daysText: String,
    onDaysTextChange: (String) -> Unit
) {
    // N = 1 is stored as the shift day, so the label says so instead of "1 days".
    val shownDays = (daysText.toIntOrNull() ?: 2).coerceIn(1, MAX_GUEST_LIST_ACCESS_DAYS)
    CatalogSection(title = stringResource(Res.string.job_type_guest_list_title), framed = false) {
        CatalogSegmented(
            options = listOf(
                0 to stringResource(Res.string.job_type_guest_list_none),
                1 to stringResource(Res.string.job_type_guest_list_shift_day),
                2 to stringResource(Res.string.job_type_guest_list_several_days),
            ),
            selected = mode,
            onSelect = onModeChange,
        )
        if (mode == 2) {
            Spacer(modifier = Modifier.height(8.dp))
            OutlinedTextField(
                value = daysText,
                onValueChange = onDaysTextChange,
                label = { Text(stringResource(Res.string.job_type_guest_list_days_field)) },
                supportingText = {
                    Text(
                        if (shownDays >= 2) stringResource(Res.string.job_type_guest_list_days, shownDays)
                        else stringResource(Res.string.job_type_guest_list_shift_day)
                    )
                },
                singleLine = true,
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth()
            )
        }
    }
}

@Composable
private fun JobTypeDialogFields(
    name: String,
    onNameChange: (String) -> Unit,
    description: String,
    onDescriptionChange: (String) -> Unit,
    benefitSystemType: BenefitSystemType,
    onBenefitSystemTypeChange: (BenefitSystemType) -> Unit,
    isShiftJob: Boolean,
    onShiftJobChange: (Boolean) -> Unit,
    isOrionJob: Boolean,
    onOrionJobChange: (Boolean) -> Unit,
    requiresShiftTime: Boolean,
    onRequiresShiftTimeChange: (Boolean) -> Unit,
    novaJobType: NovaJobType = NovaJobType.DEFAULT_SHIFT,
    onNovaJobTypeChange: (NovaJobType) -> Unit = {},
    manualRewards: ManualRewards,
    onManualRewardsChange: (ManualRewards) -> Unit,
    guestListMode: Int,
    onGuestListModeChange: (Int) -> Unit,
    guestListDaysText: String,
    onGuestListDaysTextChange: (String) -> Unit,
    @Suppress("UNUSED_PARAMETER") isCompact: Boolean
) {
    var showStellarInfoDialog by remember { mutableStateOf(false) }

    OutlinedTextField(
        value = name,
        onValueChange = onNameChange,
        label = { Text(stringResource(Res.string.shift_type_name_label)) },
        placeholder = { Text(stringResource(Res.string.shift_type_name_placeholder)) },
        modifier = Modifier.fillMaxWidth()
    )

    OutlinedTextField(
        value = description,
        onValueChange = onDescriptionChange,
        label = { Text(stringResource(Res.string.description_label)) },
        placeholder = { Text(stringResource(Res.string.description_placeholder)) },
        modifier = Modifier.fillMaxWidth()
    )

    CatalogSection(
        title = stringResource(Res.string.benefit_system_label),
        trailing = {
            IconButton(onClick = { showStellarInfoDialog = true }, modifier = Modifier.size(32.dp)) {
                Icon(
                    Icons.AutoMirrored.Filled.HelpOutline,
                    contentDescription = stringResource(Res.string.benefits_help_dialog_title),
                    modifier = Modifier.size(18.dp),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant
                )
            }
        },
        framed = false,
    ) {
        CatalogSegmented(
            options = listOf(
                BenefitSystemType.STELLAR to rankStringResource(Res.string.stellar_benefits),
                BenefitSystemType.MANUAL to stringResource(Res.string.manual_rewards),
            ),
            selected = benefitSystemType,
            onSelect = onBenefitSystemTypeChange,
        )
    }

    GuestListAccessDaysCard(
        mode = guestListMode,
        onModeChange = onGuestListModeChange,
        daysText = guestListDaysText,
        onDaysTextChange = onGuestListDaysTextChange
    )

    CatalogSection(
        title = if (benefitSystemType == BenefitSystemType.STELLAR)
            stringResource(Res.string.stellar_config_label)
        else
            stringResource(Res.string.manual_rewards_config_label),
    ) {
            if (benefitSystemType == BenefitSystemType.STELLAR) {
                SwitchRow(
                    label = rankStringResource(Res.string.shift_job_label),
                    checked = isShiftJob,
                    onCheckedChange = onShiftJobChange
                )

                Spacer(modifier = Modifier.height(8.dp))

                SwitchRow(
                    label = rankStringResource(Res.string.orion_job_label),
                    checked = isOrionJob,
                    onCheckedChange = onOrionJobChange
                )

                if (isShiftJob) {
                    Spacer(modifier = Modifier.height(12.dp))

                    Text(
                        text = rankStringResource(Res.string.nova_job_type_label),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.SemiBold
                    )

                    Spacer(modifier = Modifier.height(4.dp))

                    NovaJobType.values().forEach { njt ->
                        Row(
                            modifier = Modifier
                                .fillMaxWidth()
                                .clickable { onNovaJobTypeChange(njt) }
                                .padding(vertical = 4.dp),
                            verticalAlignment = Alignment.CenterVertically
                        ) {
                            RadioButton(
                                selected = novaJobType == njt,
                                onClick = { onNovaJobTypeChange(njt) }
                            )
                            Spacer(modifier = Modifier.width(8.dp))
                            Text(
                                text = novaJobTypeLabel(njt),
                                style = MaterialTheme.typography.bodyMedium
                            )
                        }
                    }

                    if (novaJobType == NovaJobType.DEFAULT_SHIFT) {
                        Spacer(modifier = Modifier.height(8.dp))
                        SwitchRow(
                            label = stringResource(Res.string.requires_shift_time_label),
                            checked = requiresShiftTime,
                            onCheckedChange = onRequiresShiftTimeChange
                        )
                    }
                }
            } else {
                ManualAutomaticBenefitsConflictWarning(
                    isOrionJob = isOrionJob,
                    isShiftJob = isShiftJob,
                    modifier = Modifier.fillMaxWidth()
                )
                if (isOrionJob || isShiftJob) {
                    Spacer(modifier = Modifier.height(12.dp))
                }
                NumberField(
                    value = manualRewards.durationDays,
                    label = stringResource(Res.string.duration_days_label),
                    onValueChange = { onManualRewardsChange(manualRewards.copy(durationDays = it ?: 1)) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                AmountField(
                    value = manualRewards.creditedAmountChf(),
                    label = stringResource(Res.string.manual_account_credit_label),
                    onValueChange = {
                        onManualRewardsChange(
                            manualRewards.copy(accountCreditChf = it, freeDrinks = 0)
                        )
                    }
                )
                Text(
                    text = stringResource(Res.string.manual_account_credit_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(
                    value = manualRewards.barDiscountPercentage,
                    label = stringResource(Res.string.manual_discount_percent_label),
                    onValueChange = { onManualRewardsChange(manualRewards.copy(barDiscountPercentage = it ?: 0)) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                SwitchRow(
                    label = stringResource(Res.string.free_entry_label),
                    checked = manualRewards.freeEntry,
                    onCheckedChange = { onManualRewardsChange(manualRewards.copy(freeEntry = it)) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(
                    value = manualRewards.invites,
                    label = stringResource(Res.string.duration_invites_label),
                    onValueChange = { onManualRewardsChange(manualRewards.copy(invites = it ?: 0)) }
                )
                Text(
                    text = stringResource(Res.string.duration_invites_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(
                    value = manualRewards.futureSingleUseEntries,
                    label = stringResource(Res.string.future_single_use_entries_label),
                    onValueChange = { onManualRewardsChange(manualRewards.copy(futureSingleUseEntries = (it ?: 0).coerceAtLeast(0))) }
                )
                Spacer(modifier = Modifier.height(8.dp))
                NumberField(
                    value = manualRewards.futureSingleUseEntryInvites,
                    label = stringResource(Res.string.future_entry_invites_label),
                    onValueChange = { onManualRewardsChange(manualRewards.copy(futureSingleUseEntryInvites = (it ?: 0).coerceAtLeast(0))) }
                )
                Text(
                    text = stringResource(Res.string.future_entry_invites_helper),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant
                )
                Spacer(modifier = Modifier.height(8.dp))
                OutlinedTextField(
                    value = manualRewards.otherNotes,
                    onValueChange = { onManualRewardsChange(manualRewards.copy(otherNotes = it)) },
                    label = { Text(stringResource(Res.string.other_notes_label)) },
                    placeholder = { Text(stringResource(Res.string.other_notes_placeholder)) },
                    modifier = Modifier.fillMaxWidth(),
                    maxLines = 3
                )
            }
    }

    if (showStellarInfoDialog) {
        BenefitsSystemHelpDialog(onDismiss = { showStellarInfoDialog = false })
    }
}

@Composable
private fun novaJobTypeLabel(njt: NovaJobType): String = when (njt) {
    NovaJobType.DEFAULT_SHIFT -> stringResource(Res.string.nova_type_default_shift)
    NovaJobType.MEETING -> stringResource(Res.string.nova_type_meeting)
    NovaJobType.GRAPHIC_DESIGNER_EVENT -> stringResource(Res.string.nova_type_graphic_designer_event)
    NovaJobType.PHOTOGRAPHER_VIDEOGRAPHER -> stringResource(Res.string.nova_type_photographer_videographer)
    NovaJobType.GRAPHIC_DESIGNER_ASSOCIATION -> stringResource(Res.string.nova_type_graphic_designer_association)
}

@Composable
private fun SwitchRow(label: String, checked: Boolean, onCheckedChange: (Boolean) -> Unit) {
    Row(
        modifier = Modifier.fillMaxWidth(),
        horizontalArrangement = Arrangement.SpaceBetween,
        verticalAlignment = Alignment.CenterVertically
    ) {
        Text(label, modifier = Modifier.weight(1f).padding(end = 8.dp))
        Switch(checked = checked, onCheckedChange = onCheckedChange)
    }
}

@Composable
private fun NumberField(value: Int, label: String, onValueChange: (Int?) -> Unit) {
    OutlinedTextField(
        value = value.toString(),
        onValueChange = { onValueChange(it.toIntOrNull()) },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number)
    )
}

@Composable
private fun AmountField(value: Double, label: String, onValueChange: (Double) -> Unit) {
    var text by remember { mutableStateOf(formatCreditAmount(value)) }
    OutlinedTextField(
        value = text,
        onValueChange = { raw ->
            val sanitized = sanitizeCreditAmountInput(raw)
            text = sanitized
            onValueChange(sanitized.toDoubleOrNull()?.coerceAtLeast(0.0) ?: 0.0)
        },
        label = { Text(label) },
        modifier = Modifier.fillMaxWidth(),
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
        singleLine = true
    )
}

internal fun formatCreditAmount(value: Double): String {
    if (value <= 0.0) return "0"
    val cents = kotlin.math.round(value * 100.0).toLong()
    val major = cents / 100
    val minor = (cents % 100).toInt()
    return if (minor == 0) major.toString() else "$major.${minor.toString().padStart(2, '0')}"
}

private fun sanitizeCreditAmountInput(raw: String): String {
    val builder = StringBuilder()
    var dotSeen = false
    var fractionDigits = 0
    for (ch in raw.replace(',', '.')) {
        when {
            ch.isDigit() && !dotSeen -> builder.append(ch)
            ch.isDigit() && fractionDigits < 2 -> {
                builder.append(ch)
                fractionDigits++
            }
            ch == '.' && !dotSeen -> {
                dotSeen = true
                builder.append(ch)
            }
        }
    }
    return builder.toString()
}
