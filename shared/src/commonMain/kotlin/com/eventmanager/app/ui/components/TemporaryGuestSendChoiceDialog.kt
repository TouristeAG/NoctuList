package com.eventmanager.app.ui.components

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Email
import androidx.compose.material.icons.filled.Groups
import androidx.compose.material.icons.filled.Person
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminChoiceTile
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.adminEntrance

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

