package com.eventmanager.app.ui.screens.onboarding

import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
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
import androidx.compose.material.icons.automirrored.outlined.DriveFileMove
import androidx.compose.material.icons.filled.Close
import androidx.compose.material.icons.outlined.Archive
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.outlined.ErrorOutline
import androidx.compose.material.icons.outlined.Inbox
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.IconButtonDefaults
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.onboarding.OnboardingColumn
import com.eventmanager.app.ui.components.admin.popOn
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.onboarding_archive
import com.eventmanager.app.resources.onboarding_bulk_failed_one
import com.eventmanager.app.resources.onboarding_bulk_failed_other
import com.eventmanager.app.resources.onboarding_delete
import com.eventmanager.app.resources.onboarding_move
import com.eventmanager.app.resources.onboarding_move_to
import com.eventmanager.app.resources.onboarding_selected_none
import com.eventmanager.app.resources.onboarding_selected_one
import com.eventmanager.app.resources.onboarding_selected_other
import com.eventmanager.app.resources.onboarding_selection_close
import org.jetbrains.compose.resources.stringResource

private val BarShape = RoundedCornerShape(16.dp)

/** « 3 sélectionnées », « 1 sélectionnée », « Aucune sélectionnée ». */
@Composable
internal fun selectedCountText(count: Int): String = when (count) {
    0 -> stringResource(Res.string.onboarding_selected_none)
    1 -> stringResource(Res.string.onboarding_selected_one, count)
    else -> stringResource(Res.string.onboarding_selected_other, count)
}

/** « 1 personne n'a pas pu être modifiée », « 3 personnes n'ont pas pu être modifiées ». */
@Composable
internal fun bulkFailedText(count: Int): String =
    if (count == 1) stringResource(Res.string.onboarding_bulk_failed_one) else stringResource(Res.string.onboarding_bulk_failed_other, count)

/**
 * The bar of the selection mode, above the board: leave, how many are picked, then « Déplacer »
 * (a menu of the columns), « Archiver » and « Supprimer », disabled while nothing is picked. On a
 * phone the three actions are icons. [failed], when above 0, adds the line of the cards a bulk
 * action could not change. It takes the keyboard focus, so Escape leaves the mode.
 */
@Composable
internal fun OnboardingSelectionBar(
    compact: Boolean,
    count: Int,
    columns: List<OnboardingColumn>,
    arrivalColumnId: String,
    failed: Int,
    onClose: () -> Unit,
    onMove: (columnId: String) -> Unit,
    onArchive: () -> Unit,
    onDelete: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val scheme = MaterialTheme.colorScheme
    val focus = remember { FocusRequester() }
    LaunchedEffect(Unit) { runCatching { focus.requestFocus() } }
    val any = count > 0
    Surface(
        modifier = modifier
            .fillMaxWidth()
            .focusRequester(focus)
            .onKeyEvent { event ->
                if (event.type == KeyEventType.KeyDown && event.key == Key.Escape) {
                    onClose()
                    true
                } else {
                    false
                }
            }
            .focusable(),
        shape = BarShape,
        color = scheme.secondaryContainer,
        contentColor = scheme.onSecondaryContainer,
    ) {
        Column {
            Row(
                modifier = Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(start = 4.dp, end = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                IconButton(onClick = onClose, modifier = Modifier.size(44.dp)) {
                    Icon(
                        Icons.Filled.Close,
                        contentDescription = stringResource(Res.string.onboarding_selection_close),
                        modifier = Modifier.size(20.dp),
                    )
                }
                Spacer(Modifier.width(4.dp))
                // The count pops at each change, like every other count of the admin pages.
                Box(Modifier.weight(1f)) {
                    Text(
                        selectedCountText(count),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.SemiBold,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.popOn(count),
                    )
                }
                Row(horizontalArrangement = Arrangement.spacedBy(if (compact) 0.dp else 4.dp)) {
                    MoveAction(
                        compact = compact,
                        enabled = any,
                        columns = columns,
                        arrivalColumnId = arrivalColumnId,
                        onMove = onMove,
                    )
                    BarAction(
                        compact = compact,
                        icon = Icons.Outlined.Archive,
                        label = stringResource(Res.string.onboarding_archive),
                        enabled = any,
                        onClick = onArchive,
                    )
                    BarAction(
                        compact = compact,
                        icon = Icons.Outlined.Delete,
                        label = stringResource(Res.string.onboarding_delete),
                        enabled = any,
                        danger = true,
                        onClick = onDelete,
                    )
                }
            }
            if (failed > 0) {
                Row(
                    modifier = Modifier.padding(start = 16.dp, end = 16.dp, bottom = 12.dp),
                    verticalAlignment = Alignment.CenterVertically,
                ) {
                    Icon(Icons.Outlined.ErrorOutline, contentDescription = null, tint = scheme.error, modifier = Modifier.size(18.dp))
                    Spacer(Modifier.width(8.dp))
                    Text(bulkFailedText(failed), style = MaterialTheme.typography.bodyMedium, color = scheme.error)
                }
            }
        }
    }
}

@Composable
private fun BarAction(
    compact: Boolean,
    icon: ImageVector,
    label: String,
    enabled: Boolean,
    onClick: () -> Unit,
    danger: Boolean = false,
) {
    val scheme = MaterialTheme.colorScheme
    val tint = if (danger) scheme.error else scheme.onSecondaryContainer
    if (compact) {
        IconButton(
            onClick = onClick,
            enabled = enabled,
            modifier = Modifier.size(44.dp),
            colors = IconButtonDefaults.iconButtonColors(contentColor = tint),
        ) {
            Icon(icon, contentDescription = label, modifier = Modifier.size(20.dp))
        }
    } else {
        TextButton(
            onClick = onClick,
            enabled = enabled,
            colors = ButtonDefaults.textButtonColors(contentColor = tint),
            contentPadding = PaddingValues(start = 12.dp, end = 14.dp),
        ) {
            Icon(icon, contentDescription = null, modifier = Modifier.size(18.dp))
            Spacer(Modifier.width(8.dp))
            Text(label, maxLines = 1)
        }
    }
}

/** « Déplacer » and its menu of every column, the arrival one marked with its icon. */
@Composable
private fun MoveAction(
    compact: Boolean,
    enabled: Boolean,
    columns: List<OnboardingColumn>,
    arrivalColumnId: String,
    onMove: (String) -> Unit,
) {
    var open by remember { mutableStateOf(false) }
    Box {
        BarAction(
            compact = compact,
            icon = Icons.AutoMirrored.Outlined.DriveFileMove,
            label = stringResource(Res.string.onboarding_move),
            enabled = enabled,
            onClick = { open = true },
        )
        DropdownMenu(expanded = open && enabled, onDismissRequest = { open = false }) {
            Text(
                stringResource(Res.string.onboarding_move_to),
                style = MaterialTheme.typography.labelMedium,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 6.dp),
            )
            columns.forEach { column ->
                DropdownMenuItem(
                    text = { Text(column.name, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                    trailingIcon = if (column.id == arrivalColumnId) {
                        { Icon(Icons.Outlined.Inbox, contentDescription = null, tint = MaterialTheme.colorScheme.primary, modifier = Modifier.size(18.dp)) }
                    } else {
                        null
                    },
                    onClick = {
                        open = false
                        onMove(column.id)
                    },
                )
            }
        }
    }
}
