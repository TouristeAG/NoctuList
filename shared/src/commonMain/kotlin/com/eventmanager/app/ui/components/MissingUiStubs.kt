package com.eventmanager.app.ui.components

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import com.eventmanager.app.ui.components.admin.AdminChoiceTile
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.adminEntrance
import androidx.compose.material.icons.outlined.Delete
import androidx.compose.material.icons.Icons

@Composable
fun DeleteVolunteerDialog(
    volunteer: Volunteer,
    shiftCount: Int,
    onConfirm: (deleteShifts: Boolean) -> Unit,
    onDismiss: () -> Unit
) {
    val platformContext = LocalPlatformContext.current
    var deleteShifts by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    var deleteEntries by androidx.compose.runtime.remember { androidx.compose.runtime.mutableStateOf(false) }
    val historyIds = androidx.compose.runtime.remember(volunteer.id) { listOf(volunteer.id) }
    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.delete_volunteer_title),
        icon = Icons.Outlined.Delete,
        iconTone = AdminTone.Danger,
        actions = {
            CancelAction(text = stringResource(Res.string.cancel))
            Action(text = stringResource(Res.string.delete), onClick = {
                close {
                    onConfirm(deleteShifts)
                    if (deleteEntries) com.eventmanager.app.ui.components.entries.deleteEntryHistoryOf(historyIds)
                }
            }, kind = AdminButtonKind.Danger)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text(stringResource(Res.string.delete_volunteer_confirm, volunteer.fullName))
            if (shiftCount > 0) {
                Row(verticalAlignment = androidx.compose.ui.Alignment.CenterVertically) {
                    Checkbox(checked = deleteShifts, onCheckedChange = { deleteShifts = it })
                    Text(stringResource(Res.string.delete_volunteer_also_delete_shifts_other, shiftCount))
                }
            }
            com.eventmanager.app.ui.components.entries.EntryHistoryCheckbox(historyIds, deleteEntries, { deleteEntries = it })
        }
    }
}
