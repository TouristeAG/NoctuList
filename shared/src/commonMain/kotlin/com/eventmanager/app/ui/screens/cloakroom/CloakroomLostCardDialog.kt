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
import com.eventmanager.app.data.cloakroom.CloakroomLossTarget
import com.eventmanager.app.data.cloakroom.findCloakroomLossTarget
import com.eventmanager.app.data.cloakroom.state
import com.eventmanager.app.data.models.CloakroomCard
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.cancel
import com.eventmanager.app.resources.cloakroom_comment_label
import com.eventmanager.app.resources.cloakroom_currently_lost
import com.eventmanager.app.resources.cloakroom_error_already_lost
import com.eventmanager.app.resources.cloakroom_error_no_card
import com.eventmanager.app.resources.cloakroom_error_unknown_number
import com.eventmanager.app.resources.cloakroom_lost_dialog_title
import com.eventmanager.app.resources.cloakroom_number_label
import com.eventmanager.app.resources.cloakroom_reactivate
import com.eventmanager.app.resources.cloakroom_report_lost_confirm
import org.jetbrains.compose.resources.stringResource

/** Reports a card of the venue lost by its number, and lists the venue's lost cards to reactivate. */
@Composable
fun CloakroomLostCardDialog(
    venueCards: List<CloakroomCard>,
    onDeclare: (CloakroomCard, String) -> Unit,
    onReactivate: (CloakroomCard) -> Unit,
    onDismiss: () -> Unit,
) {
    var numberText by remember { mutableStateOf("") }
    var comment by remember { mutableStateOf("") }
    val target = remember(venueCards, numberText) { findCloakroomLossTarget(venueCards, numberText) }
    val lostCards = remember(venueCards) {
        venueCards.filter { it.state == CloakroomCardState.LOST }.sortedBy { it.number }
    }
    val error = when (target) {
        CloakroomLossTarget.UnknownNumber -> stringResource(Res.string.cloakroom_error_unknown_number)
        CloakroomLossTarget.NoCard -> stringResource(Res.string.cloakroom_error_no_card)
        CloakroomLossTarget.AlreadyLost -> stringResource(Res.string.cloakroom_error_already_lost)
        CloakroomLossTarget.NotANumber,
        is CloakroomLossTarget.Ok -> null
    }

    CloakroomDialogShell(
        title = stringResource(Res.string.cloakroom_lost_dialog_title),
        onDismiss = onDismiss,
        confirmLabel = stringResource(Res.string.cloakroom_report_lost_confirm),
        confirmIcon = Icons.Default.ReportProblem,
        confirmEnabled = target is CloakroomLossTarget.Ok,
        onConfirm = { (target as? CloakroomLossTarget.Ok)?.let { onDeclare(it.card, comment.trim()) } },
    ) {
        OutlinedTextField(
            value = numberText,
            onValueChange = { value -> numberText = value.filter { it in '0'..'9' } },
            label = { Text(stringResource(Res.string.cloakroom_number_label)) },
            singleLine = true,
            isError = error != null,
            supportingText = error?.let { { Text(it) } },
            textStyle = MaterialTheme.typography.headlineSmall.copy(fontWeight = FontWeight.Bold),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Number),
            modifier = Modifier.fillMaxWidth(),
        )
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
