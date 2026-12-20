package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.outlined.Search
import androidx.compose.material.icons.outlined.WarningAmber
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Checkbox
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.eventmanager.app.onboarding.WORKSPACE_PENDING_GROUPS
import com.eventmanager.app.onboarding.workspace.DirectoryError
import com.eventmanager.app.onboarding.workspace.DirectoryResult
import com.eventmanager.app.onboarding.workspace.WorkspaceConsent
import com.eventmanager.app.onboarding.workspace.WorkspaceGroup
import com.eventmanager.app.onboarding.workspace.WorkspaceOrgUnit
import com.eventmanager.app.onboarding.workspace.filterGroups
import com.eventmanager.app.onboarding.workspace.groupChoice
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.onboarding_accounts_choose
import com.eventmanager.app.resources.onboarding_workspace_consent
import com.eventmanager.app.resources.onboarding_workspace_consent_again
import com.eventmanager.app.resources.onboarding_workspace_group_gone
import com.eventmanager.app.resources.onboarding_workspace_groups_after_consent
import com.eventmanager.app.resources.onboarding_workspace_groups_empty
import com.eventmanager.app.resources.onboarding_workspace_groups_error
import com.eventmanager.app.resources.onboarding_workspace_groups_loading
import com.eventmanager.app.resources.onboarding_workspace_groups_no_access
import com.eventmanager.app.resources.onboarding_workspace_groups_no_match
import com.eventmanager.app.resources.onboarding_workspace_groups_search
import com.eventmanager.app.resources.onboarding_workspace_retry
import com.eventmanager.app.resources.onboarding_workspace_setting_groups
import com.eventmanager.app.resources.onboarding_workspace_unit
import com.eventmanager.app.resources.onboarding_workspace_unit_root
import com.eventmanager.app.resources.onboarding_workspace_unit_root_name
import com.eventmanager.app.resources.onboarding_workspace_units_error
import com.eventmanager.app.resources.onboarding_workspace_units_loading
import com.eventmanager.app.resources.onboarding_workspace_units_no_access
import com.eventmanager.app.resources.save
import com.eventmanager.app.ui.components.settings.PillTone
import com.eventmanager.app.ui.components.settings.pillColors
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import org.jetbrains.compose.resources.stringResource

/** A list read from Google, as a window shows it. */
internal sealed interface DirectoryLoad<out T> {
    /** Google's consent does not cover it yet: nothing is asked before the admin allows it. */
    data object Waiting : DirectoryLoad<Nothing>
    data object Loading : DirectoryLoad<Nothing>

    /** The admin allowed Google, but not this part (a scope unticked on Google's page). */
    data object NoAccess : DirectoryLoad<Nothing>
    data class Failed(val status: Int) : DirectoryLoad<Nothing>
    data class Ready<T>(val items: T) : DirectoryLoad<T>
}

/** Google's answer as a window state; a consent that does not cover the call reads as [DirectoryLoad.NoAccess]. */
internal fun <T> DirectoryResult<T>?.toLoad(): DirectoryLoad<T> = when (this) {
    null -> DirectoryLoad.Failed(0)
    is DirectoryResult.Ok -> DirectoryLoad.Ready(value)
    is DirectoryResult.Failed -> if (error == DirectoryError.NO_CONSENT) DirectoryLoad.NoAccess else DirectoryLoad.Failed(status)
}

/** The groups ticked by default come first, each part in its own order: what is chosen is seen without scrolling. */
internal fun defaultsFirst(groups: List<WorkspaceGroup>, first: Set<String>): List<WorkspaceGroup> =
    groups.sortedBy { it.email.lowercase() !in first }

/** More groups than this get a search field. */
internal const val GROUP_SEARCH_FROM = 8

/** "/" reads as « Toute l'organisation (/) », any other unit as its path. */
@Composable
internal fun unitLabel(path: String): String =
    if (path.trim() == "/" || path.isBlank()) stringResource(Res.string.onboarding_workspace_unit_root) else path.trim()

/** A small spinner and a line, while Google answers. */
@Composable
internal fun LoadingLine(text: String, modifier: Modifier = Modifier) {
    Row(modifier, verticalAlignment = Alignment.CenterVertically) {
        CircularProgressIndicator(Modifier.size(16.dp), strokeWidth = 2.dp)
        Spacer(Modifier.width(10.dp))
        Text(text, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

/** A line saying why a list is not there, with « Réessayer » when trying again can help. */
@Composable
internal fun ProblemLine(text: String, onRetry: (() -> Unit)?, retryLabel: String = stringResource(Res.string.onboarding_workspace_retry)) {
    val color = pillColors(PillTone.ATTENTION).content
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        IconLine(text = text, icon = Icons.Outlined.WarningAmber, color = color, modifier = Modifier.weight(1f), style = MaterialTheme.typography.bodyMedium)
        if (onRetry != null) {
            Spacer(Modifier.width(4.dp))
            TextButton(onClick = onRetry, contentPadding = PaddingValues(horizontal = 12.dp, vertical = 6.dp)) {
                Text(retryLabel, style = MaterialTheme.typography.labelLarge, fontWeight = FontWeight.SemiBold)
            }
        }
    }
}

/**
 * The groups as checkboxes: the name, the address under it. A search field above when there are more than
 * [GROUP_SEARCH_FROM]; the list scrolls inside [maxHeight]. Once [WORKSPACE_PENDING_GROUPS] are ticked, the others
 * cannot be. [gone] are defaults Google no longer has: shown at the end, ticked when they are in [ticked], and
 * only [onToggle] can untick them (the window never offers them).
 */
@Composable
internal fun GroupChecklist(
    groups: List<WorkspaceGroup>,
    ticked: Set<String>,
    query: String,
    enabled: Boolean,
    maxHeight: Dp,
    onQuery: (String) -> Unit,
    onToggle: (WorkspaceGroup) -> Unit,
    gone: List<WorkspaceGroup> = emptyList(),
    goneSelectable: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    Column(Modifier.fillMaxWidth()) {
        if (groups.size > GROUP_SEARCH_FROM) {
            OutlinedTextField(
                value = query,
                onValueChange = onQuery,
                placeholder = { Text(stringResource(Res.string.onboarding_workspace_groups_search)) },
                leadingIcon = { androidx.compose.material3.Icon(Icons.Outlined.Search, contentDescription = null, modifier = Modifier.size(20.dp)) },
                singleLine = true,
                enabled = enabled,
                modifier = Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, top = 10.dp, bottom = 4.dp),
            )
        }
        val shown = filterGroups(groups, query)
        val full = ticked.size >= WORKSPACE_PENDING_GROUPS
        Column(Modifier.fillMaxWidth().heightIn(max = maxHeight).verticalScroll(rememberScrollState()).padding(vertical = 4.dp)) {
            if (shown.isEmpty() && groups.isNotEmpty()) {
                Text(
                    stringResource(Res.string.onboarding_workspace_groups_no_match),
                    style = MaterialTheme.typography.bodyMedium,
                    color = scheme.onSurfaceVariant,
                    modifier = Modifier.padding(horizontal = 16.dp, vertical = 10.dp),
                )
            }
            shown.forEach { group ->
                val on = group.email.lowercase() in ticked
                GroupRow(group, on, enabled && (on || !full), tag = null, onToggle = { onToggle(group) })
            }
            if (query.isBlank()) {
                gone.forEach { group ->
                    val on = goneSelectable && group.email.lowercase() in ticked
                    GroupRow(
                        group,
                        on,
                        enabled && goneSelectable,
                        tag = stringResource(Res.string.onboarding_workspace_group_gone),
                        onToggle = { onToggle(group) },
                    )
                }
            }
        }
    }
}

@Composable
private fun GroupRow(group: WorkspaceGroup, checked: Boolean, enabled: Boolean, tag: String?, onToggle: () -> Unit) {
    val scheme = MaterialTheme.colorScheme
    Row(
        Modifier
            .fillMaxWidth()
            .toggleable(value = checked, enabled = enabled, role = Role.Checkbox, onValueChange = { onToggle() })
            .padding(start = 4.dp, end = 16.dp, top = 2.dp, bottom = 2.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Checkbox(checked = checked, onCheckedChange = null, enabled = enabled, modifier = Modifier.padding(12.dp).size(20.dp))
        Spacer(Modifier.width(4.dp))
        Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
            Text(
                group.name,
                style = MaterialTheme.typography.bodyMedium,
                fontWeight = FontWeight.Medium,
                color = if (tag == null) scheme.onSurface else scheme.onSurfaceVariant,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Text(
                tag?.let { "${group.email} · $it" } ?: group.email,
                style = MaterialTheme.typography.bodySmall,
                color = if (tag == null) scheme.onSurfaceVariant else pillColors(PillTone.ATTENTION).content,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
        }
    }
}

/** What a picker shows before the list: the consent to give, a load going on, or why the list is not there. */
@Composable
private fun PickerState(
    load: DirectoryLoad<*>,
    loadingText: String,
    noAccessText: String,
    errorText: @Composable (Int) -> String,
    onConsent: () -> Unit,
    onRetry: () -> Unit,
) {
    when (load) {
        DirectoryLoad.Waiting -> Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(
                stringResource(Res.string.onboarding_workspace_consent_again),
                style = MaterialTheme.typography.bodyMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            TextButton(onClick = onConsent, contentPadding = PaddingValues(horizontal = 0.dp, vertical = 8.dp)) {
                Text(stringResource(Res.string.onboarding_workspace_consent), fontWeight = FontWeight.SemiBold)
            }
        }
        DirectoryLoad.Loading -> LoadingLine(loadingText, Modifier.padding(vertical = 8.dp))
        DirectoryLoad.NoAccess -> ProblemLine(noAccessText, onConsent, stringResource(Res.string.onboarding_workspace_consent))
        is DirectoryLoad.Failed -> ProblemLine(errorText(load.status), onRetry)
        is DirectoryLoad.Ready<*> -> Unit
    }
}

/**
 * Loads a list from Google for a picker: asks the consent first when it does not cover groups and units yet. The
 * returned load follows [attempt]; [retry] loads again, [consent] asks Google then loads.
 */
@Composable
private fun <T> rememberDirectoryLoad(
    viewModel: EventManagerViewModel,
    load: suspend () -> DirectoryResult<T>?,
): Triple<DirectoryLoad<T>, () -> Unit, () -> Unit> {
    var attempt by remember { mutableIntStateOf(0) }
    var asking by remember { mutableStateOf(false) }
    var state by remember {
        mutableStateOf<DirectoryLoad<T>>(
            if (viewModel.workspaceConsentLevel() == WorkspaceConsent.FULL) DirectoryLoad.Loading else DirectoryLoad.Waiting,
        )
    }
    LaunchedEffect(attempt, asking) {
        if (asking) {
            viewModel.requestWorkspaceConsent()
            asking = false
            attempt++
            return@LaunchedEffect
        }
        if (viewModel.workspaceConsentLevel() != WorkspaceConsent.FULL) {
            state = if (attempt == 0) DirectoryLoad.Waiting else DirectoryLoad.NoAccess
            return@LaunchedEffect
        }
        state = DirectoryLoad.Loading
        state = load().toLoad()
    }
    return Triple(state, { attempt++ }, { asking = true })
}

/**
 * « Groupes par défaut »: Google's groups with the current defaults ticked; a default Google no longer has stays
 * listed (ticked) so it can be removed. Saved with each group's address and name.
 */
@Composable
internal fun WorkspaceGroupPickerDialog(
    viewModel: EventManagerViewModel,
    initial: List<WorkspaceGroup>,
    onSave: (List<WorkspaceGroup>) -> Unit,
    onDismiss: () -> Unit,
) {
    val (load, retry, consent) = rememberDirectoryLoad(viewModel) { viewModel.loadWorkspaceGroups() }
    WorkspaceGroupPicker(load, initial, onRetry = retry, onConsent = consent, onSave = onSave, onDismiss = onDismiss)
}

/** [WorkspaceGroupPickerDialog] as plain state. */
@Composable
internal fun WorkspaceGroupPicker(
    load: DirectoryLoad<List<WorkspaceGroup>>,
    initial: List<WorkspaceGroup>,
    onRetry: () -> Unit,
    onConsent: () -> Unit,
    onSave: (List<WorkspaceGroup>) -> Unit,
    onDismiss: () -> Unit,
) {
    var ticked by remember { mutableStateOf(initial.map { it.email.lowercase() }.toSet()) }
    var query by remember { mutableStateOf("") }
    val ready = (load as? DirectoryLoad.Ready)?.items
    val choice = remember(ready, initial) { groupChoice(ready.orEmpty(), initial) }
    val ordered = remember(choice) { defaultsFirst(choice.groups, choice.ticked) }
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_workspace_setting_groups)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                PickerState(
                    load = load,
                    loadingText = stringResource(Res.string.onboarding_workspace_groups_loading),
                    noAccessText = stringResource(Res.string.onboarding_workspace_groups_no_access),
                    errorText = { stringResource(Res.string.onboarding_workspace_groups_error, it) },
                    onConsent = onConsent,
                    onRetry = onRetry,
                )
                if (ready != null) {
                    if (choice.groups.isEmpty() && choice.gone.isEmpty()) {
                        Text(
                            stringResource(Res.string.onboarding_workspace_groups_empty),
                            style = MaterialTheme.typography.bodyMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    } else {
                        GroupChecklist(
                            groups = ordered,
                            ticked = ticked,
                            query = query,
                            enabled = true,
                            maxHeight = 360.dp,
                            onQuery = { query = it },
                            onToggle = { group ->
                                val key = group.email.lowercase()
                                ticked = if (key in ticked) ticked - key else ticked + key
                            },
                            gone = choice.gone,
                            goneSelectable = true,
                        )
                    }
                }
            }
        },
        confirmButton = {
            TextButton(
                onClick = {
                    val kept = (choice.groups + choice.gone).filter { it.email.lowercase() in ticked }
                    onSave(kept)
                },
                enabled = ready != null,
            ) { Text(stringResource(Res.string.save)) }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}

/** « Unité d'organisation »: Google's units, the root first, one to pick. */
@Composable
internal fun WorkspaceUnitPickerDialog(
    viewModel: EventManagerViewModel,
    initial: String,
    onChoose: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val (load, retry, consent) = rememberDirectoryLoad(viewModel) { viewModel.loadWorkspaceOrgUnits() }
    WorkspaceUnitPicker(load, initial, onRetry = retry, onConsent = consent, onChoose = onChoose, onDismiss = onDismiss)
}

/** [WorkspaceUnitPickerDialog] as plain state. A unit is shown by its name, its path under it, indented by depth. */
@Composable
internal fun WorkspaceUnitPicker(
    load: DirectoryLoad<List<WorkspaceOrgUnit>>,
    initial: String,
    onRetry: () -> Unit,
    onConsent: () -> Unit,
    onChoose: (String) -> Unit,
    onDismiss: () -> Unit,
) {
    val units = (load as? DirectoryLoad.Ready)?.items
    var selected by remember(units) {
        mutableStateOf(units?.firstOrNull { it.path.equals(initial.trim(), ignoreCase = true) }?.path)
    }
    val scheme = MaterialTheme.colorScheme
    AlertDialog(
        onDismissRequest = onDismiss,
        title = { Text(stringResource(Res.string.onboarding_workspace_unit)) },
        text = {
            Column(Modifier.fillMaxWidth()) {
                PickerState(
                    load = load,
                    loadingText = stringResource(Res.string.onboarding_workspace_units_loading),
                    noAccessText = stringResource(Res.string.onboarding_workspace_units_no_access),
                    errorText = { stringResource(Res.string.onboarding_workspace_units_error, it) },
                    onConsent = onConsent,
                    onRetry = onRetry,
                )
                if (units != null) {
                    Column(Modifier.fillMaxWidth().heightIn(max = 380.dp).verticalScroll(rememberScrollState())) {
                        units.forEach { unit ->
                            val root = unit.path == "/"
                            val depth = if (root) 0 else unit.path.count { it == '/' } - 1
                            val on = selected == unit.path
                            Row(
                                Modifier
                                    .fillMaxWidth()
                                    .selectable(selected = on, role = Role.RadioButton, onClick = { selected = unit.path })
                                    .padding(start = (depth * 20).dp, top = 2.dp, bottom = 2.dp, end = 8.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                RadioButton(selected = on, onClick = null, modifier = Modifier.padding(12.dp).size(20.dp))
                                Spacer(Modifier.width(4.dp))
                                Column(Modifier.weight(1f).padding(vertical = 6.dp)) {
                                    Text(
                                        if (root) stringResource(Res.string.onboarding_workspace_unit_root_name) else unit.name.ifBlank { unit.path },
                                        style = MaterialTheme.typography.bodyMedium,
                                        fontWeight = FontWeight.Medium,
                                        color = scheme.onSurface,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                    Text(
                                        unit.path,
                                        style = MaterialTheme.typography.bodySmall,
                                        color = scheme.onSurfaceVariant,
                                        maxLines = 1,
                                        overflow = TextOverflow.Ellipsis,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        },
        confirmButton = {
            TextButton(onClick = { selected?.let(onChoose) }, enabled = selected != null) {
                Text(stringResource(Res.string.onboarding_accounts_choose))
            }
        },
        dismissButton = { TextButton(onClick = onDismiss) { Text(stringResource(Res.string.cancel)) } },
    )
}
