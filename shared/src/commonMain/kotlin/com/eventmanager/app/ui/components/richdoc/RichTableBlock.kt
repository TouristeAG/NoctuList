package com.eventmanager.app.ui.components.richdoc

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.isShiftPressed
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onPreviewKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.mohamedrejeb.richeditor.model.RichTextState

/** Columns never get narrower than this; a wider table scrolls sideways. */
private val MIN_CELL_WIDTH = 96.dp

/**
 * A table of the page: a hairline grid of editors. The header row is bold on a tinted background.
 * Tab and Shift+Tab move between cells; Tab in the last cell adds a row.
 */
@Composable
internal fun RichTableBlock(model: RichDocEditorModel, table: DocSegment.Table, modifier: Modifier = Modifier) {
    val colors = MaterialTheme.colorScheme
    val line = colors.outline.copy(alpha = 0.6f)
    val widths = table.widths.toList()
    BoxWithConstraints(modifier.fillMaxWidth()) {
        val needed = MIN_CELL_WIDTH * table.columns
        val scrolls = maxWidth < needed
        val gridModifier = if (scrolls) {
            Modifier.horizontalScroll(rememberScrollState()).width(needed)
        } else {
            Modifier.fillMaxWidth()
        }
        Column(gridModifier.border(0.5.dp, line)) {
            table.rows.forEachIndexed { r, row ->
                val header = r == 0 && table.header.value
                Row(Modifier.fillMaxWidth().height(IntrinsicSize.Min)) {
                    row.forEachIndexed { c, cell ->
                        val active = model.active === cell
                        Box(
                            Modifier
                                .weight(widths.getOrNull(c)?.coerceAtLeast(0.01f) ?: 1f)
                                .fillMaxHeight()
                                .then(if (header) Modifier.background(colors.surfaceVariant.copy(alpha = 0.6f)) else Modifier)
                                .border(if (active) 1.5.dp else 0.5.dp, if (active) colors.primary else line)
                                .padding(horizontal = 8.dp, vertical = 6.dp),
                        ) {
                            RichDocTextField(
                                state = cell,
                                model = model,
                                modifier = Modifier.fillMaxWidth().heightIn(min = 22.dp).cellKeys(model, cell),
                                bold = header,
                            )
                        }
                    }
                }
            }
        }
    }
}

private fun Modifier.cellKeys(model: RichDocEditorModel, cell: RichTextState): Modifier = onPreviewKeyEvent { event ->
    if (event.type != KeyEventType.KeyDown || event.key != Key.Tab) return@onPreviewKeyEvent false
    if (model.active !== cell) {
        model.active = cell
        model.activeCell = model.cellOf(cell)
    }
    model.nextCell(backwards = event.isShiftPressed)
    true
}
