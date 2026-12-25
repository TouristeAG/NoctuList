package com.eventmanager.app.ui.components.richdoc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.hoverable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsHoveredAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.TableChart
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.focusProperties
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

private const val PICKER_SIZE = 8

/**
 * The table tool: outside a table, a grid to pick the size of a new one ("3 × 4"); inside one,
 * the row, column and header actions.
 */
@Composable
fun RichTableMenu(model: RichDocEditorModel) {
    var open by remember { mutableStateOf(false) }
    val inTable = model.activeCell != null
    val label = stringResource(Res.string.richdoc_table)
    Box {
        RichTooltip(label) {
            IconButton(
                onClick = { open = true },
                enabled = model.active != null,
                modifier = Modifier.size(40.dp).focusProperties { canFocus = false },
            ) { Icon(Icons.Default.TableChart, contentDescription = label, modifier = Modifier.size(20.dp)) }
        }
        DropdownMenu(expanded = open, onDismissRequest = { open = false }) {
            if (!inTable) {
                SizePicker { rows, cols ->
                    open = false
                    model.insertTable(rows, cols)
                }
            } else {
                val header = (model.activeCell?.let { model.segments.getOrNull(it.segment) } as? DocSegment.Table)?.header?.value == true
                val groups = listOf(
                    listOf(
                        Res.string.richdoc_row_above to { model.addRow(below = false) },
                        Res.string.richdoc_row_below to { model.addRow(below = true) },
                        Res.string.richdoc_col_left to { model.addColumn(right = false) },
                        Res.string.richdoc_col_right to { model.addColumn(right = true) },
                    ),
                    listOf(
                        Res.string.richdoc_row_remove to { model.removeRow() },
                        Res.string.richdoc_col_remove to { model.removeColumn() },
                        Res.string.richdoc_table_remove to { model.removeTable() },
                    ),
                )
                DropdownMenuItem(
                    text = { Text(stringResource(Res.string.richdoc_header_row)) },
                    trailingIcon = { if (header) Icon(Icons.Default.Check, contentDescription = null) },
                    onClick = {
                        open = false
                        model.toggleHeader()
                    },
                )
                for (group in groups) {
                    HorizontalDivider()
                    for ((text, action) in group) {
                        DropdownMenuItem(
                            text = { Text(stringResource(text)) },
                            onClick = {
                                open = false
                                action()
                            },
                        )
                    }
                }
            }
        }
    }
}

/** Up to 8 × 8: hovering (or tapping) a square shows the size, a click inserts it. */
@Composable
private fun SizePicker(onPick: (rows: Int, cols: Int) -> Unit) {
    var rows by remember { mutableStateOf(1) }
    var cols by remember { mutableStateOf(1) }
    val colors = MaterialTheme.colorScheme
    Column(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        Text(stringResource(Res.string.richdoc_table_insert), style = MaterialTheme.typography.labelLarge)
        for (r in 1..PICKER_SIZE) {
            Row(horizontalArrangement = Arrangement.spacedBy(4.dp)) {
                for (c in 1..PICKER_SIZE) {
                    val interaction = remember { MutableInteractionSource() }
                    val hovered by interaction.collectIsHoveredAsState()
                    LaunchedEffect(hovered) {
                        if (hovered) {
                            rows = r
                            cols = c
                        }
                    }
                    val lit = r <= rows && c <= cols
                    Box(
                        Modifier
                            .size(22.dp)
                            .background(if (lit) colors.primaryContainer else colors.surface, RoundedCornerShape(3.dp))
                            .border(1.dp, if (lit) colors.primary else colors.outlineVariant, RoundedCornerShape(3.dp))
                            .hoverable(interaction)
                            .clickable { onPick(r, c) },
                    )
                }
            }
        }
        Text("$rows × $cols", style = MaterialTheme.typography.bodyMedium, color = colors.onSurfaceVariant)
    }
}
