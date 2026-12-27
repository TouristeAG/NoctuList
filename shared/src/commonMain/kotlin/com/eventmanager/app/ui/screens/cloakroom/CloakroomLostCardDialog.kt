package com.eventmanager.app.ui.screens.cloakroom

import com.eventmanager.app.ui.components.admin.adminTween
import androidx.compose.animation.animateColorAsState
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.gestures.awaitEachGesture
import androidx.compose.foundation.gestures.awaitFirstDown
import androidx.compose.foundation.gestures.awaitLongPressOrCancellation
import androidx.compose.foundation.gestures.drag
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyHorizontalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material.icons.filled.AddCard
import androidx.compose.material.icons.filled.CheckCircle
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.Icon
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.changedToUpIgnoreConsumed
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.disabled
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import com.eventmanager.app.data.cloakroom.setCloakroomNumberSelected
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.ReportProblem
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.cloakroom.CloakroomCardState
import com.eventmanager.app.data.cloakroom.cloakroomLossSelection
import com.eventmanager.app.data.cloakroom.formatCloakroomNumbers
import com.eventmanager.app.data.cloakroom.state
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.cloakroom_comment_label
import com.eventmanager.app.resources.cloakroom_currently_lost
import com.eventmanager.app.resources.cloakroom_loss_skipped
import com.eventmanager.app.resources.cloakroom_loss_to_report
import com.eventmanager.app.resources.cloakroom_numbers_example
import com.eventmanager.app.resources.cloakroom_lost_dialog_title
import com.eventmanager.app.resources.cloakroom_numbers_label
import com.eventmanager.app.resources.cloakroom_reactivate
import com.eventmanager.app.resources.cloakroom_report_lost_confirm
import com.eventmanager.app.resources.cloakroom_report_lost_many
import org.jetbrains.compose.resources.stringResource

/**
 * Reports cards of the venue lost, one or several at once. The numbers are typed ("4, 12, 20-25")
 * or picked in the grid under the field; both show the same selection. The comment goes on every
 * card reported. The venue's lost cards are listed at the end, to reactivate.
 */
@Composable
fun CloakroomLostCardDialog(
    venueCards: List<CloakroomCard>,
    onDeclare: (List<CloakroomCard>, String) -> Unit,
    onReactivate: (CloakroomCard) -> Unit,
    onDismiss: () -> Unit,
    initialNumbers: String = "",
) {
    var numbersText by remember { mutableStateOf(initialNumbers) }
    var comment by remember { mutableStateOf("") }
    val selection = remember(venueCards, numbersText) { cloakroomLossSelection(venueCards, numbersText) }
    val lostCards = remember(venueCards) {
        venueCards.filter { it.state == CloakroomCardState.LOST }.sortedBy { it.number }
    }
    val count = selection.cards.size

    CloakroomDialogShell(
        title = stringResource(Res.string.cloakroom_lost_dialog_title),
        onDismiss = onDismiss,
        confirmLabel = if (count > 1) {
            stringResource(Res.string.cloakroom_report_lost_many, count)
        } else {
            stringResource(Res.string.cloakroom_report_lost_confirm)
        },
        confirmIcon = Icons.Default.ReportProblem,
        confirmEnabled = count > 0,
        onConfirm = { if (count > 0) onDeclare(selection.cards, comment.trim()) },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
            OutlinedTextField(
                value = numbersText,
                onValueChange = { value -> numbersText = value.filter { it in '0'..'9' || it in NUMBER_LIST_SEPARATORS } },
                label = { Text(stringResource(Res.string.cloakroom_numbers_label)) },
                supportingText = { Text(stringResource(Res.string.cloakroom_numbers_example)) },
                isError = count == 0 && selection.skipped.isNotEmpty(),
                maxLines = 3,
                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Black),
                shape = com.eventmanager.app.ui.components.admin.AdminFieldShape,
                colors = com.eventmanager.app.ui.components.admin.adminTextFieldColors(),
                keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
                modifier = Modifier.fillMaxWidth(),
            )
            if (count > 0) {
                Text(
                    stringResource(
                        Res.string.cloakroom_loss_to_report,
                        count,
                        formatCloakroomNumbers(selection.cards.map { it.number }),
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    fontWeight = FontWeight.SemiBold,
                )
            }
            if (selection.skipped.isNotEmpty()) {
                Text(
                    stringResource(Res.string.cloakroom_loss_skipped, formatCloakroomNumbers(selection.skipped)),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.error,
                )
            }
        }
        CloakroomNumberPicker(
            cards = venueCards,
            selected = remember(selection) { selection.cards.mapTo(mutableSetOf()) { it.number } },
            onSelect = { number, picked -> numbersText = setCloakroomNumberSelected(numbersText, number, picked) },
        )
        OutlinedTextField(
            value = comment,
            onValueChange = { comment = it },
            label = { Text(stringResource(Res.string.cloakroom_comment_label)) },
            maxLines = 3,
            shape = com.eventmanager.app.ui.components.admin.AdminFieldShape,
            colors = com.eventmanager.app.ui.components.admin.adminTextFieldColors(),
            modifier = Modifier.fillMaxWidth(),
        )
        if (lostCards.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.cloakroom_currently_lost),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.ExtraBold,
                )
                lostCards.forEach { card ->
                    LostCardRow(card = card, onReactivate = { onReactivate(card) })
                }
            }
        }
    }
}

/** What may be typed between two numbers; the number keyboards do not all offer the same keys. */
private const val NUMBER_LIST_SEPARATORS = " ,;.-–—"

private const val PICKER_ROWS = 3
private val PICKER_TILE_WIDTH = 64.dp
private val PICKER_TILE_HEIGHT = 52.dp
private val PICKER_SPACING = 8.dp

/**
 * Every number of the venue in a few rows that scroll sideways, with the look of the admin grid.
 * A tap picks or unpicks a card in use. A long press then a drag does the same to every card the
 * finger crosses, like picking photos in a gallery. Numbers without a card or already lost are
 * shown but cannot be picked.
 */
@Composable
private fun CloakroomNumberPicker(
    cards: List<CloakroomCard>,
    selected: Set<Int>,
    onSelect: (number: Int, picked: Boolean) -> Unit,
) {
    val sorted = remember(cards) { cards.sortedBy { it.number } }
    val pickable = remember(cards) {
        cards.filter { it.state == CloakroomCardState.ACTIVE }.mapTo(mutableSetOf()) { it.number }
    }
    val gridState = rememberLazyGridState()
    val haptics = LocalHapticFeedback.current
    val currentSelected by rememberUpdatedState(selected)
    val currentPickable by rememberUpdatedState(pickable)
    val currentOnSelect by rememberUpdatedState(onSelect)

    fun numberAt(position: Offset): Int? =
        gridState.layoutInfo.visibleItemsInfo.firstOrNull { item ->
            position.x >= item.offset.x && position.x < item.offset.x + item.size.width &&
                position.y >= item.offset.y && position.y < item.offset.y + item.size.height
        }?.let { it.key as? Int }?.takeIf { it in currentPickable }

    LazyHorizontalGrid(
        rows = GridCells.Fixed(PICKER_ROWS),
        state = gridState,
        modifier = Modifier
            .fillMaxWidth()
            .height(PICKER_TILE_HEIGHT * PICKER_ROWS + PICKER_SPACING * (PICKER_ROWS - 1))
            .pointerInput(Unit) {
                awaitEachGesture {
                    val down = awaitFirstDown(requireUnconsumed = false)
                    val longPress = awaitLongPressOrCancellation(down.id)
                    if (longPress == null) {
                        // Lifted without moving: a tap. Anything else was a scroll.
                        val lifted = currentEvent.changes.all { it.changedToUpIgnoreConsumed() }
                        val moved = (currentEvent.changes.firstOrNull()?.position ?: down.position) - down.position
                        if (lifted && moved.getDistance() <= viewConfiguration.touchSlop) {
                            numberAt(down.position)?.let { currentOnSelect(it, it !in currentSelected) }
                        }
                        return@awaitEachGesture
                    }
                    // The card under the long press decides whether the drag picks or unpicks.
                    val first = numberAt(longPress.position)
                    val picking = first == null || first !in currentSelected
                    haptics.performHapticFeedback(HapticFeedbackType.LongPress)
                    var last: Int? = null
                    fun apply(position: Offset) {
                        val number = numberAt(position) ?: return
                        if (number == last) return
                        last = number
                        if ((number in currentSelected) != picking) currentOnSelect(number, picking)
                    }
                    apply(longPress.position)
                    drag(longPress.id) { change ->
                        apply(change.position)
                        change.consume()
                    }
                }
            },
        horizontalArrangement = Arrangement.spacedBy(PICKER_SPACING),
        verticalArrangement = Arrangement.spacedBy(PICKER_SPACING),
    ) {
        items(sorted, key = { it.number }) { card ->
            val isPickable = card.number in pickable
            val isSelected = card.number in selected
            CloakroomPickerTile(
                card = card,
                selected = isSelected,
                modifier = Modifier
                    .width(PICKER_TILE_WIDTH)
                    .semantics {
                        role = Role.Checkbox
                        this.selected = isSelected
                        if (isPickable) {
                            onClick {
                                onSelect(card.number, !isSelected)
                                true
                            }
                        } else {
                            disabled()
                        }
                    },
            )
        }
    }
}

@Composable
private fun CloakroomPickerTile(card: CloakroomCard, selected: Boolean, modifier: Modifier = Modifier) {
    val state = card.state
    val colorScheme = MaterialTheme.colorScheme
    val container by animateColorAsState(
        when {
            selected -> colorScheme.primary
            state == CloakroomCardState.ACTIVE -> com.eventmanager.app.ui.components.admin.adminFieldColor()
            state == CloakroomCardState.LOST -> colorScheme.errorContainer
            else -> colorScheme.surface
        },
        adminTween(180),
    )
    val content = when {
        selected -> colorScheme.onPrimary
        state == CloakroomCardState.ACTIVE -> colorScheme.onSurface
        state == CloakroomCardState.LOST -> colorScheme.onErrorContainer.copy(alpha = 0.6f)
        else -> colorScheme.onSurfaceVariant.copy(alpha = 0.5f)
    }
    Surface(
        modifier = modifier.fillMaxHeight(),
        shape = com.eventmanager.app.ui.components.admin.AdminShapes.tile,
        color = container,
        contentColor = content,
        border = if (state == CloakroomCardState.EMPTY) BorderStroke(1.dp, colorScheme.outlineVariant) else null,
    ) {
        Box {
            Text(
                card.number.toString(),
                style = MaterialTheme.typography.titleLarge,
                fontWeight = FontWeight.Black,
                maxLines = 1,
                modifier = Modifier.align(Alignment.Center),
            )
            val corner = when {
                selected -> Icons.Default.CheckCircle
                state == CloakroomCardState.LOST -> Icons.Default.Warning
                state == CloakroomCardState.EMPTY -> Icons.Default.AddCard
                else -> null
            }
            if (corner != null) {
                Icon(
                    corner,
                    contentDescription = null,
                    tint = if (state == CloakroomCardState.LOST && !selected) colorScheme.error else content,
                    modifier = Modifier.align(Alignment.TopEnd).padding(5.dp).size(13.dp),
                )
            }
        }
    }
}

@Composable
private fun LostCardRow(card: CloakroomCard, onReactivate: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = com.eventmanager.app.ui.components.admin.AdminShapes.row,
        color = com.eventmanager.app.ui.components.admin.adminFieldColor(),
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    card.number.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Black,
                )
                val comment = card.lostComment.trim()
                if (comment.isNotEmpty()) {
                    Text(
                        comment,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 2,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
            }
            com.eventmanager.app.ui.components.admin.AdminDialogButton(
                text = stringResource(Res.string.cloakroom_reactivate),
                onClick = onReactivate,
                kind = com.eventmanager.app.ui.components.admin.AdminButtonKind.Secondary,
            )
        }
    }
}
