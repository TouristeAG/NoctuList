package com.eventmanager.app.ui.components.settings

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.ArrowDropDown
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.filled.KeyboardArrowDown
import androidx.compose.material.icons.filled.KeyboardArrowUp
import androidx.compose.material.icons.filled.Star
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.Edit
import androidx.compose.material.icons.outlined.StarOutline
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.IconToggleButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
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
import androidx.compose.ui.layout.layout
import androidx.compose.ui.draw.clip
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import kotlin.math.ceil
import com.eventmanager.app.data.utils.NanoIdGenerator
import com.eventmanager.app.onboarding.OnboardingBoard
import com.eventmanager.app.onboarding.OnboardingCheck
import com.eventmanager.app.onboarding.OnboardingColumn
import com.eventmanager.app.onboarding.OnboardingField
import com.eventmanager.app.onboarding.FieldOrigin
import com.eventmanager.app.onboarding.OnboardingFormSource
import com.eventmanager.app.onboarding.fieldOrigin
import com.eventmanager.app.onboarding.OnboardingLimits
import com.eventmanager.app.onboarding.OnboardingService
import com.eventmanager.app.onboarding.OnboardingSourceKind
import com.eventmanager.app.onboarding.OnboardingStatus
import com.eventmanager.app.onboarding.OnboardingTarget
import com.eventmanager.app.onboarding.addCheck
import com.eventmanager.app.onboarding.displayLabel
import com.eventmanager.app.onboarding.addColumn
import com.eventmanager.app.onboarding.addManualField
import com.eventmanager.app.onboarding.moveItem
import com.eventmanager.app.onboarding.removeCheck
import com.eventmanager.app.onboarding.renameColumn
import com.eventmanager.app.onboarding.renameField
import com.eventmanager.app.onboarding.setTarget
import com.eventmanager.app.onboarding.unusedReceivedFields
import com.eventmanager.app.resources.*
import com.eventmanager.app.ui.screens.onboarding.OnboardingColumnDeleteDialog
import com.eventmanager.app.ui.screens.onboarding.OnboardingColumnNameDialog
import com.eventmanager.app.ui.screens.onboarding.onboardingReadOnlyMessage
import com.eventmanager.app.ui.screens.onboarding.OnboardingLoad
import com.eventmanager.app.ui.screens.onboarding.OnboardingNoService
import com.eventmanager.app.ui.screens.onboarding.OnboardingRulesIcon
import com.eventmanager.app.ui.screens.onboarding.onboardingRulesOutdatedText
import com.eventmanager.app.ui.screens.onboarding.rememberOnboardingNoService
import com.eventmanager.app.ui.screens.onboarding.rememberOnboardingLoad
import com.eventmanager.app.ui.screens.onboarding.rememberOnboardingReadOnlyReason
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.stringResource

/** Choices of the archive deletion, in months; 0 means never. */
private val ARCHIVE_MONTHS = listOf(0, 6, 12, 24)

/** Width of the "En avant" and "Actif" columns of the fields block, so headers sit over their controls. */
private val FieldToggleWidth = 72.dp
private val FieldTargetWidth = 176.dp

/** An inactive field stays listed but reads as set aside. */
private const val InactiveFieldAlpha = 0.6f
private val IconSlot = 40.dp

/** Under this width the field and column rows take two lines. */
private val CompactWidth = 520.dp

/**
 * The Intégration settings: fields, columns, follow-up boxes and archive deletion. Every change is
 * saved at once. Fields and archive deletion need [canEditOrganisation]; columns and boxes can be
 * changed by anyone who can use the board. Nothing can be changed while the app needs an update or
 * the server cannot be reached. The page does not scroll by itself.
 */
@Composable
fun OnboardingSettingsContent(viewModel: EventManagerViewModel, canEditOrganisation: Boolean, modifier: Modifier = Modifier) {
    val service by viewModel.onboardingService.collectAsState()
    val readOnly = rememberOnboardingReadOnlyReason(viewModel)
    val archiveMonths by viewModel.onboardingArchiveMonths.collectAsState()
    val current = service
    val noService = rememberOnboardingNoService(viewModel, waiting = current == null)
    Column(modifier.fillMaxWidth()) {
        if (current == null) {
            when (noService) {
                OnboardingNoService.LOADING -> LoadingLine()
                OnboardingNoService.UNAVAILABLE -> UnavailableLine()
                OnboardingNoService.RULES_OUTDATED -> SettingsNotice(
                    onboardingRulesOutdatedText(isOrgAdmin = canEditOrganisation),
                    icon = OnboardingRulesIcon,
                )
            }
        } else {
            ServiceSettings(
                viewModel = viewModel,
                service = current,
                canEditOrganisation = canEditOrganisation,
                readOnlyNotice = readOnly?.let { stringResource(onboardingReadOnlyMessage(it)) },
                archiveMonths = archiveMonths,
                onArchiveMonths = viewModel::setOnboardingArchiveMonths,
            )
        }
    }
}

@Composable
private fun UnavailableLine(text: String = stringResource(Res.string.onboarding_unavailable)) {
    Text(
        text,
        style = MaterialTheme.typography.bodyMedium,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(horizontal = 4.dp),
    )
}

/** A small spinner, one line high, while the board's data arrives. */
@Composable
private fun LoadingLine() {
    Box(Modifier.fillMaxWidth().height(24.dp).padding(horizontal = 4.dp), contentAlignment = Alignment.CenterStart) {
        CircularProgressIndicator(modifier = Modifier.size(20.dp), strokeWidth = 2.dp)
    }
}

/** A dialog the page can show. */
private sealed interface SettingsDialog {
    data object AddField : SettingsDialog
    data class RenameField(val field: OnboardingField) : SettingsDialog
    data class DeleteField(val field: OnboardingField) : SettingsDialog
    data object AddColumn : SettingsDialog
    data class RenameColumn(val column: OnboardingColumn) : SettingsDialog
    data class DeleteColumn(val column: OnboardingColumn) : SettingsDialog
    data object AddCheck : SettingsDialog
    data class RemoveCheck(val check: OnboardingCheck) : SettingsDialog

    /** The received fields of the reception link that hold no answer, to remove after a confirmation. */
    data class RemoveUnused(val count: Int) : SettingsDialog
    data class Message(val text: String) : SettingsDialog
}

@Composable
private fun ServiceSettings(
    viewModel: EventManagerViewModel,
    service: OnboardingService,
    canEditOrganisation: Boolean,
    readOnlyNotice: String?,
    archiveMonths: Int,
    onArchiveMonths: (Int) -> Unit,
) {
    // Same waiting as the board: a first visit through the settings creates the default board.
    val load = rememberOnboardingLoad(service)
    val board by service.board.collectAsState()
    val fields by service.fields.collectAsState()
    val people by service.people.collectAsState()
    val fieldsLocked by service.fieldsLocked.collectAsState()
    val source by service.source.collectAsState()
    val duplicatesOn by viewModel.onboardingDuplicatesEnabled.collectAsState()
    val shownBoard = board
    if (load == OnboardingLoad.LOADING) {
        LoadingLine()
        return
    }
    if (load == OnboardingLoad.UNAVAILABLE || shownBoard == null) {
        UnavailableLine()
        return
    }

    val writable = readOnlyNotice == null
    val boardEditable = writable
    val orgEditable = writable && canEditOrganisation
    // A stored list this version cannot read (damaged, or from a newer version) is never replaced.
    val fieldsEditable = orgEditable && !fieldsLocked
    val scope = rememberCoroutineScope()
    val write: (suspend () -> Boolean) -> Unit = { block -> scope.launch { block() } }
    var dialog by remember { mutableStateOf<SettingsDialog?>(null) }
    // Only the reception link's own fields: a Google form's questions come back at every check.
    val unused = remember(fields, people, source) {
        if (source?.kind == OnboardingSourceKind.WEBHOOK) unusedReceivedFields(fields, people).size else 0
    }
    val unusedFailed = stringResource(Res.string.onboarding_settings_fields_unused_failed)

    SettingsPage(
        title = stringResource(Res.string.onboarding_title),
        subtitle = "",
        readOnlyNotice = readOnlyNotice,
        // The host (desktop header, Android category card) already shows the space's name.
        showTitle = false,
    ) {
        OnboardingFormBlock(viewModel = viewModel, service = service, canEdit = canEditOrganisation, enabled = writable, fieldsLocked = fieldsLocked)
        FieldsBlock(
            fields = fields,
            source = source,
            enabled = fieldsEditable,
            showAdminLine = !canEditOrganisation,
            onChange = { next -> if (fieldsEditable && next != fields) write { service.saveFields(next) } },
            onRename = { if (fieldsEditable) dialog = SettingsDialog.RenameField(it) },
            onDelete = { if (fieldsEditable && it.sourceKey.isBlank()) dialog = SettingsDialog.DeleteField(it) },
            onAdd = { if (fieldsEditable && fields.size < OnboardingLimits.FIELDS) dialog = SettingsDialog.AddField },
            unused = if (canEditOrganisation) unused else 0,
            onRemoveUnused = { if (fieldsEditable && unused > 0) dialog = SettingsDialog.RemoveUnused(unused) },
            locked = fieldsLocked && canEditOrganisation,
        )
        ColumnsBlock(
            board = shownBoard,
            enabled = boardEditable,
            onMove = { from, to ->
                if (boardEditable) {
                    val moved = moveItem(shownBoard.columns, from, to)
                    if (moved != shownBoard.columns) write { service.saveBoard(shownBoard.copy(columns = moved)) }
                }
            },
            onRename = { if (boardEditable) dialog = SettingsDialog.RenameColumn(it) },
            onDelete = { column ->
                if (boardEditable && column.id != shownBoard.arrivalColumnId) {
                    val count = people.count { it.status == OnboardingStatus.ACTIVE && it.columnId == column.id }
                    if (count > 0) {
                        dialog = SettingsDialog.DeleteColumn(column)
                    } else {
                        write { service.deleteColumn(column.id) }
                    }
                }
            },
            onAdd = {
                if (boardEditable && shownBoard.columns.size < OnboardingLimits.COLUMNS) dialog = SettingsDialog.AddColumn
            },
        )
        ChecksBlock(
            checks = shownBoard.checks,
            enabled = boardEditable,
            onRemove = { if (boardEditable) dialog = SettingsDialog.RemoveCheck(it) },
            onAdd = { if (boardEditable && shownBoard.checks.size < OnboardingLimits.CHECKS) dialog = SettingsDialog.AddCheck },
        )
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            OnboardingAccountsBlock(
                viewModel = viewModel,
                canEdit = canEditOrganisation,
                enabled = writable,
                compact = maxWidth < CompactWidth,
            )
        }
        DataBlock(
            duplicatesOn = duplicatesOn,
            onDuplicates = { if (orgEditable) viewModel.setOnboardingDuplicatesEnabled(it) },
            months = archiveMonths,
            enabled = orgEditable,
            showAdminLine = !canEditOrganisation,
            onPick = { if (orgEditable) onArchiveMonths(it) },
        )
    }

    val close = { dialog = null }
    when (val shown = dialog) {
        null -> Unit
        is SettingsDialog.RemoveUnused -> ConfirmDialog(
            text = if (shown.count == 1) {
                stringResource(Res.string.onboarding_settings_fields_unused_confirm_one)
            } else {
                stringResource(Res.string.onboarding_settings_fields_unused_confirm_many, shown.count)
            },
            // The same verb as the action and its question.
            confirmLabel = stringResource(Res.string.remove),
            onConfirm = {
                close()
                scope.launch {
                    if (viewModel.removeOnboardingUnusedFields() == null) dialog = SettingsDialog.Message(unusedFailed)
                }
            },
            onDismiss = close,
        )
        is SettingsDialog.Message -> FormMessageDialog(shown.text, onDismiss = close)
        SettingsDialog.AddField -> OnboardingColumnNameDialog(
            title = stringResource(Res.string.onboarding_settings_field_add),
            initialName = "",
            confirmLabel = stringResource(Res.string.onboarding_add),
            onConfirm = { label ->
                close()
                addManualField(fields, label, "f_" + NanoIdGenerator.generateGuestFormId())
                    ?.let { next -> write { service.saveFields(next) } }
            },
            onDismiss = close,
        )
        is SettingsDialog.RenameField -> OnboardingColumnNameDialog(
            title = stringResource(Res.string.onboarding_column_rename),
            initialName = shown.field.label,
            confirmLabel = stringResource(Res.string.save),
            onConfirm = { label ->
                close()
                renameField(fields, shown.field.id, label)
                    ?.takeIf { it != fields }
                    ?.let { next -> write { service.saveFields(next) } }
            },
            onDismiss = close,
        )
        is SettingsDialog.DeleteField -> ConfirmDialog(
            text = stringResource(Res.string.onboarding_settings_field_delete_confirm, shown.field.label),
            confirmLabel = stringResource(Res.string.delete),
            onConfirm = {
                close()
                val next = fields.filter { it.id != shown.field.id }
                if (next != fields) write { service.saveFields(next) }
            },
            onDismiss = close,
        )
        SettingsDialog.AddColumn -> OnboardingColumnNameDialog(
            title = stringResource(Res.string.onboarding_column_add),
            initialName = "",
            confirmLabel = stringResource(Res.string.onboarding_add),
            onConfirm = { name ->
                close()
                addColumn(shownBoard, name, "c_" + NanoIdGenerator.generateGuestFormId())
                    ?.let { next -> write { service.saveBoard(next) } }
            },
            onDismiss = close,
        )
        is SettingsDialog.RenameColumn -> OnboardingColumnNameDialog(
            title = stringResource(Res.string.onboarding_column_rename),
            initialName = shown.column.name,
            confirmLabel = stringResource(Res.string.save),
            onConfirm = { name ->
                close()
                renameColumn(shownBoard, shown.column.id, name)
                    ?.takeIf { it != shownBoard }
                    ?.let { next -> write { service.saveBoard(next) } }
            },
            onDismiss = close,
        )
        is SettingsDialog.DeleteColumn -> OnboardingColumnDeleteDialog(
            arrivalName = shownBoard.columns.firstOrNull { it.id == shownBoard.arrivalColumnId }?.name.orEmpty(),
            onConfirm = {
                close()
                write { service.deleteColumn(shown.column.id) }
            },
            onDismiss = close,
        )
        SettingsDialog.AddCheck -> OnboardingColumnNameDialog(
            title = stringResource(Res.string.onboarding_settings_check_add),
            initialName = "",
            confirmLabel = stringResource(Res.string.onboarding_add),
            onConfirm = { name ->
                close()
                addCheck(shownBoard, name, "k_" + NanoIdGenerator.generateGuestFormId())
                    ?.let { next -> write { service.saveBoard(next) } }
            },
            onDismiss = close,
        )
        is SettingsDialog.RemoveCheck -> ConfirmDialog(
            text = stringResource(Res.string.onboarding_settings_check_delete_confirm, shown.check.name),
            confirmLabel = stringResource(Res.string.remove),
            onConfirm = {
                close()
                write { service.saveBoard(removeCheck(shownBoard, shown.check.id)) }
            },
            onDismiss = close,
        )
    }
}

@Composable
private fun FieldsBlock(
    fields: List<OnboardingField>,
    source: OnboardingFormSource?,
    enabled: Boolean,
    showAdminLine: Boolean,
    onChange: (List<OnboardingField>) -> Unit,
    onRename: (OnboardingField) -> Unit,
    onDelete: (OnboardingField) -> Unit,
    onAdd: () -> Unit,
    unused: Int,
    onRemoveUnused: () -> Unit,
    /** The stored fields were written by a newer app: the block says why it is off. */
    locked: Boolean,
) {
    SettingsBlock(title = stringResource(Res.string.onboarding_settings_fields)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < CompactWidth
            Column(Modifier.fillMaxWidth()) {
                if (locked) FieldsLockedLine()
                if (fields.isNotEmpty()) FieldsHeader(compact)
                fields.forEach { field ->
                    // Keyed by field, so an open menu stays on its field when the list changes elsewhere.
                    key(field.id) {
                        SettingsDivider()
                        FieldRow(
                            field = field,
                            origin = fieldOrigin(field, source),
                            compact = compact,
                            enabled = enabled,
                            onTarget = { onChange(setTarget(fields, field.id, it)) },
                            onPrimary = { on -> onChange(fields.map { if (it.id == field.id) it.copy(primary = on) else it }) },
                            onActive = { on -> onChange(fields.map { if (it.id == field.id) it.copy(active = on) else it }) },
                            onRename = { onRename(field) },
                            onDelete = { onDelete(field) },
                        )
                    }
                }
                SettingsDivider()
                AddRow(
                    label = stringResource(Res.string.onboarding_settings_field_add),
                    enabled = enabled && fields.size < OnboardingLimits.FIELDS,
                    onClick = onAdd,
                )
                if (unused > 0) {
                    SettingsDivider()
                    UnusedFieldsRow(unused, compact, enabled, onRemoveUnused)
                }
                if (showAdminLine) AdminLine()
            }
        }
    }
}

/**
 * Titles over the columns of the field rows: the question, the NoctuList field it fills, the star and
 * the switch. Narrow, where a row takes two lines, only the star and the switch are titled.
 */
@Composable
private fun FieldsHeader(compact: Boolean) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = 8.dp, top = 10.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        if (compact) {
            Spacer(Modifier.weight(1f))
        } else {
            HeaderText(stringResource(Res.string.onboarding_settings_field_question), Modifier.weight(1f), TextAlign.Start)
            Spacer(Modifier.width(8.dp))
            HeaderText(stringResource(Res.string.onboarding_settings_field_target), Modifier.width(FieldTargetWidth), TextAlign.Start)
        }
        HeaderText(stringResource(Res.string.onboarding_settings_field_primary), Modifier.width(FieldToggleWidth))
        HeaderText(stringResource(Res.string.onboarding_settings_field_active), Modifier.width(FieldToggleWidth))
        if (!compact) Spacer(Modifier.width(IconSlot))
    }
}

@Composable
private fun HeaderText(text: String, modifier: Modifier, align: TextAlign = TextAlign.Center) {
    Text(
        text,
        style = MaterialTheme.typography.labelMedium,
        fontWeight = FontWeight.SemiBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        textAlign = align,
        maxLines = 1,
        overflow = TextOverflow.Ellipsis,
        modifier = modifier,
    )
}

@Composable
private fun FieldRow(
    field: OnboardingField,
    origin: FieldOrigin,
    compact: Boolean,
    enabled: Boolean,
    onTarget: (OnboardingTarget) -> Unit,
    onPrimary: (Boolean) -> Unit,
    onActive: (Boolean) -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val deletable = field.sourceKey.isBlank()
    val dim = if (field.active) 1f else InactiveFieldAlpha
    val label: @Composable (Modifier) -> Unit = { modifier ->
        // A long question wraps on a second line before it is cut, never leaving a "?" alone there.
        TightText(
            displayLabel(field.label),
            modifier = modifier.alpha((if (enabled) 1f else SettingsKitDefaults.DisabledAlpha) * dim),
        )
    }
    // The field's name with its pencil, then a small line: the form's question when it says more than the name,
    // « Rempli à la main » for a field without one. The same in both layouts.
    val note = when (origin) {
        FieldOrigin.Manual -> stringResource(Res.string.onboarding_settings_field_manual)
        is FieldOrigin.Question -> displayLabel(origin.text)
        FieldOrigin.SameAsName -> null
    }
    val name: @Composable (Modifier) -> Unit = { modifier ->
        Column(modifier) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                label(Modifier.weight(1f, fill = false))
                RowIcon(Icons.Outlined.Edit, stringResource(Res.string.onboarding_column_rename), enabled, onRename)
            }
            if (note != null) {
                Text(
                    note,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier
                        .padding(bottom = 6.dp)
                        .alpha((if (enabled) 1f else SettingsKitDefaults.DisabledAlpha) * dim),
                )
            }
        }
    }
    val target: @Composable (Modifier) -> Unit = { modifier ->
        MenuButton(
            selected = field.target,
            options = OnboardingTarget.entries,
            label = { targetName(it) },
            enabled = enabled,
            onPick = onTarget,
            fillWidth = true,
            modifier = modifier.alpha(dim),
        )
    }
    val toggles: @Composable () -> Unit = {
        Box(Modifier.width(FieldToggleWidth), contentAlignment = Alignment.Center) {
            StarToggle(field.primary, enabled, onPrimary)
        }
        Box(Modifier.width(FieldToggleWidth), contentAlignment = Alignment.Center) {
            Switch(checked = field.active, onCheckedChange = onActive, enabled = enabled)
        }
    }
    val delete: @Composable () -> Unit = {
        if (deletable) {
            RowIcon(Icons.Outlined.Delete, stringResource(Res.string.delete), enabled, onDelete)
        } else {
            Spacer(Modifier.width(IconSlot))
        }
    }
    if (compact) {
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = 8.dp, top = 6.dp, bottom = 8.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                name(Modifier.weight(1f))
                delete()
            }
            Row(verticalAlignment = Alignment.CenterVertically) {
                target(Modifier.weight(1f))
                toggles()
            }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .heightIn(min = SettingsKitDefaults.RowMinHeight)
                .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            name(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            target(Modifier.width(FieldTargetWidth))
            toggles()
            delete()
        }
    }
}

/**
 * A field label of up to two lines, as wide as its longest line: a wrapped label is otherwise as wide as the
 * room it was given, and the rename pencil after it would sit far from the text.
 */
@Composable
private fun TightText(text: String, modifier: Modifier = Modifier) {
    // Written by onTextLayout during the Text's own measure, read right after it in the same pass.
    val widest = remember { floatArrayOf(-1f) }
    Text(
        text,
        style = MaterialTheme.typography.bodyLarge,
        fontWeight = FontWeight.Medium,
        color = MaterialTheme.colorScheme.onSurface,
        maxLines = 2,
        overflow = TextOverflow.Ellipsis,
        onTextLayout = { result ->
            widest[0] = (0 until result.lineCount).maxOfOrNull { result.getLineRight(it) } ?: -1f
        },
        modifier = modifier.layout { measurable, constraints ->
            val placeable = measurable.measure(constraints)
            val width = if (widest[0] < 0f) {
                placeable.width
            } else {
                ceil(widest[0]).toInt().coerceIn(constraints.minWidth, placeable.width)
            }
            layout(width, placeable.height) { placeable.place(0, 0) }
        },
    )
}

/** The "highlighted" star: primary when on, outline when off, and the standard disabled colour when it cannot change. */
@Composable
private fun StarToggle(on: Boolean, enabled: Boolean, onChange: (Boolean) -> Unit) {
    val scheme = MaterialTheme.colorScheme
    IconToggleButton(
        checked = on,
        onCheckedChange = onChange,
        enabled = enabled,
        modifier = Modifier.size(IconSlot),
        colors = IconButtonDefaults.iconToggleButtonColors(
            contentColor = scheme.outline,
            checkedContentColor = scheme.primary,
            disabledContentColor = scheme.onSurface.copy(alpha = 0.38f),
        ),
    ) {
        Icon(
            if (on) Icons.Filled.Star else Icons.Outlined.StarOutline,
            contentDescription = stringResource(Res.string.onboarding_settings_field_primary),
            modifier = Modifier.size(20.dp),
        )
    }
}

@Composable
private fun targetName(target: OnboardingTarget): String = stringResource(
    when (target) {
        OnboardingTarget.FIRST_NAME -> Res.string.onboarding_field_first_name
        OnboardingTarget.LAST_NAME -> Res.string.onboarding_field_last_name
        OnboardingTarget.FULL_NAME -> Res.string.onboarding_target_full_name
        OnboardingTarget.EMAIL -> Res.string.onboarding_field_email
        OnboardingTarget.PHONE -> Res.string.onboarding_field_phone
        OnboardingTarget.BIRTH_DATE -> Res.string.onboarding_target_birth_date
        OnboardingTarget.AGE -> Res.string.onboarding_target_age
        OnboardingTarget.GENDER -> Res.string.onboarding_target_gender
        OnboardingTarget.CUSTOM -> Res.string.onboarding_settings_field_custom
    },
)

@Composable
private fun ColumnsBlock(
    board: OnboardingBoard,
    enabled: Boolean,
    onMove: (from: Int, to: Int) -> Unit,
    onRename: (OnboardingColumn) -> Unit,
    onDelete: (OnboardingColumn) -> Unit,
    onAdd: () -> Unit,
) {
    SettingsBlock(title = stringResource(Res.string.onboarding_settings_columns)) {
        BoxWithConstraints(Modifier.fillMaxWidth()) {
            val compact = maxWidth < CompactWidth
            Column(Modifier.fillMaxWidth()) {
                board.columns.forEachIndexed { index, column ->
                    key(column.id) {
                        if (index > 0) SettingsDivider()
                        ColumnRow(
                            column = column,
                            arrival = column.id == board.arrivalColumnId,
                            compact = compact,
                            enabled = enabled,
                            canMoveUp = index > 0,
                            canMoveDown = index < board.columns.lastIndex,
                            onUp = { onMove(index, index - 1) },
                            onDown = { onMove(index, index + 1) },
                            onRename = { onRename(column) },
                            onDelete = { onDelete(column) },
                        )
                    }
                }
                if (board.columns.isNotEmpty()) SettingsDivider()
                AddRow(
                    label = stringResource(Res.string.onboarding_column_add),
                    enabled = enabled && board.columns.size < OnboardingLimits.COLUMNS,
                    onClick = onAdd,
                )
            }
        }
    }
}

@Composable
private fun ColumnRow(
    column: OnboardingColumn,
    arrival: Boolean,
    compact: Boolean,
    enabled: Boolean,
    canMoveUp: Boolean,
    canMoveDown: Boolean,
    onUp: () -> Unit,
    onDown: () -> Unit,
    onRename: () -> Unit,
    onDelete: () -> Unit,
) {
    val pill: @Composable () -> Unit = {
        StatusPill(stringResource(Res.string.onboarding_settings_arrival), PillTone.ATTENTION)
    }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .heightIn(min = SettingsKitDefaults.RowMinHeight)
            .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = 8.dp, top = 6.dp, bottom = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(
            modifier = Modifier
                .weight(1f)
                .alpha(if (enabled) 1f else SettingsKitDefaults.DisabledAlpha),
            verticalArrangement = Arrangement.spacedBy(4.dp),
        ) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                Text(
                    column.name,
                    style = MaterialTheme.typography.bodyLarge,
                    fontWeight = FontWeight.Medium,
                    color = MaterialTheme.colorScheme.onSurface,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (arrival && !compact) pill()
            }
            if (arrival && compact) pill()
        }
        RowIcon(Icons.Filled.KeyboardArrowUp, stringResource(Res.string.onboarding_settings_move_up), enabled && canMoveUp, onUp)
        RowIcon(Icons.Filled.KeyboardArrowDown, stringResource(Res.string.onboarding_settings_move_down), enabled && canMoveDown, onDown)
        RowIcon(Icons.Outlined.Edit, stringResource(Res.string.onboarding_column_rename), enabled, onRename)
        // The arrival column always stays: new answers land in it.
        if (arrival) {
            Spacer(Modifier.width(IconSlot))
        } else {
            RowIcon(Icons.Outlined.Delete, stringResource(Res.string.onboarding_column_delete), enabled, onDelete)
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun ChecksBlock(
    checks: List<OnboardingCheck>,
    enabled: Boolean,
    onRemove: (OnboardingCheck) -> Unit,
    onAdd: () -> Unit,
) {
    SettingsBlock(title = stringResource(Res.string.onboarding_settings_checks)) {
        FlowRow(
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = SettingsKitDefaults.RowHorizontalPadding, vertical = 14.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            checks.forEach { check ->
                CheckChip(check.name, if (enabled) ({ onRemove(check) }) else null)
            }
            if (enabled && checks.size < OnboardingLimits.CHECKS) AddChip(onAdd)
        }
    }
}

private val ChipHeight = 32.dp
private val ChipShape = RoundedCornerShape(8.dp)

/** A follow-up box: an inert name, and when [onRemove] is set, an × that is its own control. */
@Composable
private fun CheckChip(name: String, onRemove: (() -> Unit)?) {
    val scheme = MaterialTheme.colorScheme
    Surface(shape = ChipShape, color = Color.Transparent, border = BorderStroke(1.dp, scheme.outlineVariant)) {
        Row(Modifier.height(ChipHeight), verticalAlignment = Alignment.CenterVertically) {
            Text(
                name,
                style = MaterialTheme.typography.labelLarge,
                color = scheme.onSurface,
                maxLines = 1,
                modifier = Modifier.padding(start = 12.dp, end = if (onRemove != null) 0.dp else 12.dp),
            )
            if (onRemove != null) {
                IconButton(onClick = onRemove, modifier = Modifier.size(32.dp)) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = "${stringResource(Res.string.remove)} $name",
                        tint = scheme.onSurfaceVariant,
                        modifier = Modifier.size(16.dp),
                    )
                }
            }
        }
    }
}

/** The chip that adds a follow-up box, as in the mockup: dashed outline, primary text. */
@Composable
private fun AddChip(onClick: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    val stroke = scheme.outlineVariant
    Row(
        modifier = Modifier
            .height(ChipHeight)
            .clip(ChipShape)
            .drawBehind {
                val width = 1.dp.toPx()
                drawRoundRect(
                    color = stroke,
                    topLeft = Offset(width / 2, width / 2),
                    size = Size(size.width - width, size.height - width),
                    cornerRadius = CornerRadius(8.dp.toPx() - width / 2),
                    style = Stroke(width = width, pathEffect = PathEffect.dashPathEffect(floatArrayOf(4.dp.toPx(), 3.dp.toPx()))),
                )
            }
            .clickable(role = Role.Button, onClick = onClick)
            .padding(start = 8.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(Icons.Filled.Add, contentDescription = null, tint = scheme.primary, modifier = Modifier.size(18.dp))
        Spacer(Modifier.width(6.dp))
        Text(stringResource(Res.string.add), style = MaterialTheme.typography.labelLarge, color = scheme.primary)
    }
}

@Composable
internal fun DataBlock(duplicatesOn: Boolean, onDuplicates: (Boolean) -> Unit, months: Int, enabled: Boolean, showAdminLine: Boolean, onPick: (Int) -> Unit) {
    SettingsBlock(title = stringResource(Res.string.onboarding_settings_data)) {
        SettingsSwitchRow(
            title = stringResource(Res.string.onboarding_duplicates_setting),
            subtitle = stringResource(Res.string.onboarding_duplicates_setting_hint),
            checked = duplicatesOn,
            enabled = enabled,
            onCheckedChange = onDuplicates,
        )
        SettingsDivider()
        // A value set elsewhere that is not one of the choices stays shown as it is.
        val options = if (months in ARCHIVE_MONTHS) ARCHIVE_MONTHS else (ARCHIVE_MONTHS + months).sorted()
        SettingsRow(
            title = stringResource(Res.string.onboarding_settings_archives_delete),
            enabled = enabled,
            trailing = {
                MenuButton(
                    selected = months,
                    options = options,
                    label = { archiveName(it) },
                    enabled = enabled,
                    onPick = onPick,
                )
            },
        )
        if (showAdminLine) AdminLine()
    }
}

@Composable
private fun archiveName(months: Int): String =
    if (months <= 0) {
        stringResource(Res.string.onboarding_archives_never)
    } else {
        stringResource(Res.string.onboarding_archives_after_months, months)
    }

/** The last line of a block whose rows only an org admin can change. */
@Composable
private fun AdminLine() {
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

/** The add button that closes a block, as in the mockup: a text button with a plus. */
/** How many received fields hold no answer, and the action that removes them (with their questions). */
@Composable
private fun UnusedFieldsRow(count: Int, compact: Boolean, enabled: Boolean, onClick: () -> Unit) {
    val sentence: @Composable (Modifier) -> Unit = { modifier ->
        Text(
            if (count == 1) {
                stringResource(Res.string.onboarding_settings_fields_unused_one)
            } else {
                stringResource(Res.string.onboarding_settings_fields_unused_many, count)
            },
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = modifier,
        )
    }
    val action: @Composable () -> Unit = {
        TextButton(onClick = onClick, enabled = enabled) { Text(stringResource(Res.string.onboarding_settings_fields_unused)) }
    }
    if (compact) {
        // Narrow: the long action would squeeze the sentence into a column; it goes under it.
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = 8.dp, top = 10.dp, bottom = 4.dp),
        ) {
            sentence(Modifier.padding(end = 8.dp))
            Box(Modifier.offset(x = (-12).dp)) { action() }
        }
    } else {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = SettingsKitDefaults.RowHorizontalPadding, end = 8.dp, top = 6.dp, bottom = 6.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            sentence(Modifier.weight(1f))
            Spacer(Modifier.width(8.dp))
            action()
        }
    }
}

@Composable
private fun AddRow(label: String, enabled: Boolean, onClick: () -> Unit) {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(horizontal = 8.dp, vertical = 6.dp),
    ) {
        TextButton(onClick = onClick, enabled = enabled, contentPadding = PaddingValues(start = 8.dp, end = 12.dp)) {
            Icon(Icons.Filled.Add, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label)
        }
    }
}

@Composable
private fun RowIcon(
    icon: androidx.compose.ui.graphics.vector.ImageVector,
    description: String,
    enabled: Boolean,
    onClick: () -> Unit,
) {
    IconButton(
        onClick = onClick,
        enabled = enabled,
        modifier = Modifier.size(IconSlot),
        colors = IconButtonDefaults.iconButtonColors(contentColor = MaterialTheme.colorScheme.onSurfaceVariant),
    ) {
        Icon(icon, contentDescription = description, modifier = Modifier.size(20.dp))
    }
}

/** A value picked from a short list, shown as an outlined field with an arrow, as in the mockup. */
@Composable
private fun <T> MenuButton(
    selected: T,
    options: List<T>,
    label: @Composable (T) -> String,
    enabled: Boolean,
    onPick: (T) -> Unit,
    modifier: Modifier = Modifier,
    fillWidth: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    var open by remember { mutableStateOf(false) }
    Box(modifier) {
        Surface(
            shape = ChipShape,
            color = Color.Transparent,
            border = BorderStroke(1.dp, scheme.outlineVariant),
            contentColor = scheme.onSurface,
            modifier = (if (fillWidth) Modifier.fillMaxWidth() else Modifier)
                .alpha(if (enabled) 1f else SettingsKitDefaults.DisabledAlpha)
                .clip(ChipShape)
                .clickable(enabled = enabled, role = Role.DropdownList) { open = true },
        ) {
            Row(
                modifier = Modifier.heightIn(min = 36.dp).padding(start = 10.dp, end = 4.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    label(selected),
                    style = MaterialTheme.typography.labelLarge,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = fillWidth),
                )
                Icon(
                    Icons.Filled.ArrowDropDown,
                    contentDescription = null,
                    tint = scheme.onSurfaceVariant,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        com.eventmanager.app.ui.components.admin.AdminMenu(expanded = open, onDismissRequest = { open = false }) {
            options.forEach { option ->
                DropdownMenuItem(
                    text = { Text(label(option)) },
                    onClick = {
                        open = false
                        if (option != selected) onPick(option)
                    },
                )
            }
        }
    }
}

/** A short yes-or-cancel question; the confirm button is in the error colour. */
@Composable
private fun ConfirmDialog(text: String, confirmLabel: String, onConfirm: () -> Unit, onDismiss: () -> Unit) {
    SettingsAlertDialog(
        onDismissRequest = onDismiss,
        text = { Text(text, style = MaterialTheme.typography.bodyMedium) },
        confirmButton = {
            TextButton(onClick = onConfirm) { Text(confirmLabel, color = MaterialTheme.colorScheme.error) }
        },
        dismissButton = {
            TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) }
        },
    )
}
