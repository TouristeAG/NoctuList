package com.eventmanager.app.ui.screens.cloakroom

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
 * Reports cards of the venue lost by their numbers, one or several at once ("4, 12, 20-25"), and
 * lists the venue's lost cards to reactivate. The comment goes on every card reported.
 */
@Composable
fun CloakroomLostCardDialog(
    venueCards: List<CloakroomCard>,
    onDeclare: (List<CloakroomCard>, String) -> Unit,
    onReactivate: (CloakroomCard) -> Unit,
    onDismiss: () -> Unit,
) {
    var numbersText by remember { mutableStateOf("") }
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
                textStyle = MaterialTheme.typography.titleLarge.copy(fontWeight = FontWeight.Bold),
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
        OutlinedTextField(
            value = comment,
            onValueChange = { comment = it },
            label = { Text(stringResource(Res.string.cloakroom_comment_label)) },
            maxLines = 3,
            modifier = Modifier.fillMaxWidth(),
        )
        if (lostCards.isNotEmpty()) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                Text(
                    stringResource(Res.string.cloakroom_currently_lost),
                    style = MaterialTheme.typography.titleSmall,
                    fontWeight = FontWeight.SemiBold,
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

@Composable
private fun LostCardRow(card: CloakroomCard, onReactivate: () -> Unit) {
    Surface(
        modifier = Modifier.fillMaxWidth(),
        shape = RoundedCornerShape(14.dp),
        color = MaterialTheme.colorScheme.surfaceContainerLow,
    ) {
        Row(
            modifier = Modifier.padding(start = 16.dp, end = 8.dp, top = 8.dp, bottom = 8.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 8.dp), verticalArrangement = Arrangement.spacedBy(2.dp)) {
                Text(
                    card.number.toString(),
                    style = MaterialTheme.typography.titleLarge,
                    fontWeight = FontWeight.Bold,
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
            TextButton(onClick = onReactivate) { Text(stringResource(Res.string.cloakroom_reactivate)) }
        }
    }
}
