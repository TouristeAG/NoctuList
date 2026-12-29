package com.eventmanager.app.ui.components

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.*
import org.jetbrains.compose.resources.stringResource

import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Warning
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.utils.VolunteerActivityManager
import com.eventmanager.app.ui.utils.*
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminTone
import com.eventmanager.app.ui.components.admin.AdminFieldShape
import com.eventmanager.app.ui.components.admin.adminTextFieldColors
import androidx.compose.material.icons.outlined.Delete
import com.eventmanager.app.ui.components.admin.AdminDialogButton
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminFieldColor
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.ui.draw.clip

@Composable
fun CleanupInactiveVolunteersDialog(
    volunteers: List<Volunteer>,
    jobs: List<Job> = emptyList(),
    onConfirm: (Int) -> Unit, // Int represents years of inactivity
    onDismiss: () -> Unit
) {
    val platformContext = LocalPlatformContext.current
    var selectedYears by remember { mutableStateOf(4) } // Default to 4 years
    val jobsByVolunteer = remember(jobs) {
        VolunteerActivityManager.groupJobsByVolunteerId(jobs)
    }

    // Calculate volunteers that would be deleted based on selected years
    // For volunteers who have worked: check days since last shift (from jobs when needed)
    // For volunteers who never worked: check days since last profile modification
    val volunteersToDelete = remember(selectedYears, volunteers, jobsByVolunteer) {
        volunteers.filter { volunteer ->
            val daysSinceLastActivity = VolunteerActivityManager.getDaysSinceLastActivity(
                volunteer,
                jobsByVolunteer[volunteer.id],
            )
            daysSinceLastActivity != null && daysSinceLastActivity >= (selectedYears * 365L)
        }
    }
    
    var deleteEntries by remember { mutableStateOf(true) }
    val historyIds = remember(volunteersToDelete) { volunteersToDelete.map { it.id } }

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.cleanup_inactive_volunteers),
        icon = Icons.Default.Warning,
        iconTone = AdminTone.Danger,
        scrollable = false,
        actions = {
            CancelAction(text = stringResource(Res.string.cancel))
            Action(text = stringResource(Res.string.delete_volunteers, volunteersToDelete.size,
                                    if (volunteersToDelete.size != 1) "s" else ""
                                ), onClick = {
                close {
                    onConfirm(selectedYears)
                    if (deleteEntries) com.eventmanager.app.ui.components.entries.deleteEntryHistoryOf(historyIds)
                }
            }, kind = AdminButtonKind.Danger, enabled = volunteersToDelete.isNotEmpty())
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(18.dp)) {
            Column(verticalArrangement = Arrangement.spacedBy(6.dp)) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(
                        text = stringResource(Res.string.cleanup_inactive_for).trimEnd(' ', ':'),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        modifier = Modifier.weight(1f),
                    )
                    Text(
                        text = stringResource(Res.string.cleanup_years_value, selectedYears),
                        style = MaterialTheme.typography.titleSmall,
                        fontWeight = FontWeight.Bold,
                        color = MaterialTheme.colorScheme.primary,
                    )
                }
                Slider(
                    value = selectedYears.toFloat(),
                    onValueChange = { selectedYears = it.toInt() },
                    valueRange = 1f..10f,
                    steps = 8, // 1 to 10 years
                    modifier = Modifier.fillMaxWidth(),
                )
            }

            if (volunteersToDelete.isNotEmpty()) {
                Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    ActivityGroupLabel(stringResource(Res.string.cleanup_to_delete_count, volunteersToDelete.size))
                    LazyColumn(
                        modifier = Modifier.fillMaxWidth().heightIn(max = 240.dp),
                    ) {
                        item(key = "to-delete") {
                            ActivityPeopleGroup(volunteersToDelete.map { it to volunteerActivityLabel(it, jobsByVolunteer[it.id]) })
                        }
                    }
                }
            } else {
                Text(
                    text = stringResource(Res.string.cleanup_no_volunteers_found, selectedYears),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AdminShapes.row)
                        .background(adminFieldColor())
                        .padding(14.dp),
                )
            }

            if (volunteersToDelete.isNotEmpty()) {
                com.eventmanager.app.ui.components.entries.EntryHistoryCheckbox(historyIds, deleteEntries, { deleteEntries = it }, several = true)
            }

            if (volunteersToDelete.isNotEmpty()) {
                Row(
                    modifier = Modifier
                        .fillMaxWidth()
                        .clip(AdminShapes.row)
                        .background(MaterialTheme.colorScheme.errorContainer.copy(alpha = 0.55f))
                        .border(1.dp, MaterialTheme.colorScheme.errorContainer, AdminShapes.row)
                        .padding(horizontal = 14.dp, vertical = 12.dp),
                    horizontalArrangement = Arrangement.spacedBy(10.dp),
                ) {
                    Icon(Icons.Default.Warning, contentDescription = null, tint = MaterialTheme.colorScheme.error, modifier = Modifier.size(18.dp))
                    Text(
                        text = stringResource(Res.string.cleanup_warning, volunteersToDelete.size,
                            if (volunteersToDelete.size != 1) "s" else ""
                        ),
                        style = MaterialTheme.typography.bodyMedium,
                        fontWeight = FontWeight.SemiBold,
                        color = MaterialTheme.colorScheme.onErrorContainer,
                    )
                }
            }
        }
    }
}
