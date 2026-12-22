package com.eventmanager.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Card
import androidx.compose.material3.CardDefaults
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.AdminChoiceTile
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.adminEntrance
import androidx.compose.material.icons.outlined.Delete

/** Which QR codes an artist mail should carry. */
enum class TemporaryGuestSendScope {
    /** Every guest sharing the artist / date / venue batch, in a single mail. */
    WholeBatch,

    /** Only the guest whose panel is open. */
    SinglePerson,
}

/**
 * Asks whether to mail the artist their whole guest list or just one person's QR code. Only
 * offers the grouped option when the batch actually holds several people, so a one-person guest
 * list skips a pointless question.
 */
@Composable
fun TemporaryGuestSendChoiceDialog(
    artistName: String,
    batchSize: Int,
    onChoose: (TemporaryGuestSendScope) -> Unit,
    onDismiss: () -> Unit,
) {
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.temp_guest_send_choice_title),
        icon = Icons.Default.Email,
        actions = {
            CancelAction(text = stringResource(Res.string.cancel))

        },
    ) {
        val dialog = this
        Column(verticalArrangement = Arrangement.spacedBy(12.dp)) {
            AdminChoiceTile(
                icon = Icons.Default.Groups,
                title = stringResource(Res.string.temp_guest_send_choice_all, artistName),
                description = stringResource(Res.string.temp_guest_send_choice_all_description, batchSize),
                onClick = { dialog.close { onChoose(TemporaryGuestSendScope.WholeBatch) } },
                modifier = Modifier.adminEntrance(1),
            )
            AdminChoiceTile(
                icon = Icons.Default.Person,
                title = stringResource(Res.string.temp_guest_send_choice_single),
                description = stringResource(Res.string.temp_guest_send_choice_single_description),
                onClick = { dialog.close { onChoose(TemporaryGuestSendScope.SinglePerson) } },
                tone = AdminTone.Neutral,
                modifier = Modifier.adminEntrance(2),
            )
        }
    }
}

@OptIn(androidx.compose.material3.ExperimentalMaterial3Api::class)
/** Asks for the address an artist mail should go to. */
@Composable
fun TemporaryGuestEmailPromptDialog(
    value: String,
    onValueChange: (String) -> Unit,
    onConfirm: () -> Unit,
    onDismiss: () -> Unit,
) {
    val valid = value.isNotBlank() && value.contains("@")
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.guest_email_input_title),
        icon = Icons.Default.Email,
        actions = {
            CancelAction(text = stringResource(Res.string.cancel))
            Action(text = stringResource(Res.string.continue_button), onClick = { close { onConfirm() } }, kind = AdminButtonKind.Primary, enabled = valid)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Text(
                text = stringResource(Res.string.temp_guest_contact_email_hint),
                style = MaterialTheme.typography.bodyMedium,
            )
            OutlinedTextField(
                value = value,
                onValueChange = onValueChange,
                label = { Text(stringResource(Res.string.guest_email)) },
                singleLine = true,
                modifier = Modifier.fillMaxWidth(),
                shape = AdminFieldShape,
                colors = adminTextFieldColors(),
            )
        }
    }
}
