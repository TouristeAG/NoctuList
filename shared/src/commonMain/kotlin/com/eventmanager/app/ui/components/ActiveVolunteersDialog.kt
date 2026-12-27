package com.eventmanager.app.ui.components

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.utils.VolunteerActivityManager
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.activity_active_label
import com.eventmanager.app.resources.activity_days_ago
import com.eventmanager.app.resources.activity_inactive_label
import com.eventmanager.app.resources.activity_months_ago
import com.eventmanager.app.resources.activity_one_month_ago
import com.eventmanager.app.resources.activity_one_year_ago
import com.eventmanager.app.resources.activity_status_never_worked
import com.eventmanager.app.resources.activity_today
import com.eventmanager.app.resources.activity_years_ago
import com.eventmanager.app.resources.activity_yesterday
import com.eventmanager.app.resources.close
import com.eventmanager.app.resources.volunteer_activity_status
import com.eventmanager.app.ui.components.admin.AdminButtonKind
import com.eventmanager.app.ui.components.admin.AdminDialog
import com.eventmanager.app.ui.components.admin.AdminShapes
import com.eventmanager.app.ui.components.admin.adminBorderColor
import com.eventmanager.app.ui.components.admin.adminFieldColor
import org.jetbrains.compose.resources.stringResource

@Composable
fun ActiveVolunteersDialog(
    volunteers: List<Volunteer>,
    jobs: List<Job> = emptyList(),
    onDismiss: () -> Unit,
) {
    // Activity is derived from shifts (same as dashboard), not the stored isActive / lastShiftDate alone.
    val jobsByVolunteer = remember(jobs) {
        VolunteerActivityManager.groupJobsByVolunteerId(jobs)
    }
    val activeVolunteers = remember(volunteers, jobsByVolunteer) {
        volunteers.filter { VolunteerActivityManager.isVolunteerActive(it, jobsByVolunteer[it.id]) }
    }
    val inactiveVolunteers = remember(volunteers, jobsByVolunteer) {
        volunteers.filter { !VolunteerActivityManager.isVolunteerActive(it, jobsByVolunteer[it.id]) }
    }
    val activeLabel = stringResource(Res.string.activity_active_label)
    val inactiveLabel = stringResource(Res.string.activity_inactive_label)

    AdminDialog(
        onDismissRequest = onDismiss,
        title = stringResource(Res.string.volunteer_activity_status),
        maxWidth = 520.dp,
        scrollable = false,
        actions = {
            Action(text = stringResource(Res.string.close), onClick = { close { onDismiss() } }, kind = AdminButtonKind.Primary)
        },
    ) {
        Column(verticalArrangement = Arrangement.spacedBy(16.dp)) {
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                ActivityCountTile(activeVolunteers.size, activeLabel, MaterialTheme.colorScheme.primary, Modifier.weight(1f))
                ActivityCountTile(inactiveVolunteers.size, inactiveLabel, MaterialTheme.colorScheme.onSurfaceVariant, Modifier.weight(1f))
            }
            LazyColumn(
                modifier = Modifier.fillMaxWidth().heightIn(max = 380.dp),
                verticalArrangement = Arrangement.spacedBy(8.dp),
            ) {
                if (activeVolunteers.isNotEmpty()) {
                    item(key = "active-label") { ActivityGroupLabel(activeLabel) }
                    item(key = "active-list") {
                        ActivityPeopleGroup(activeVolunteers.map { it to volunteerActivityLabel(it, jobsByVolunteer[it.id]) })
                    }
                }
                if (inactiveVolunteers.isNotEmpty()) {
                    item(key = "inactive-label") { ActivityGroupLabel(inactiveLabel, top = 8) }
                    item(key = "inactive-list") {
                        ActivityPeopleGroup(inactiveVolunteers.map { it to volunteerActivityLabel(it, jobsByVolunteer[it.id]) })
                    }
                }
            }
        }
    }
}

/** When the volunteer last worked, in words ("Hier", "Il y a 3 jours"). */
@Composable
internal fun volunteerActivityLabel(volunteer: Volunteer, volunteerJobs: List<Job>?): String {
    val days = VolunteerActivityManager.getDaysSinceLastShift(volunteer, volunteerJobs)
        ?: return stringResource(Res.string.activity_status_never_worked)
    return when {
        days <= 0L -> stringResource(Res.string.activity_today)
        days == 1L -> stringResource(Res.string.activity_yesterday)
        days < 30L -> stringResource(Res.string.activity_days_ago, days.toInt())
        days < 60L -> stringResource(Res.string.activity_one_month_ago)
        days < 365L -> stringResource(Res.string.activity_months_ago, (days / 30).toInt())
        days < 730L -> stringResource(Res.string.activity_one_year_ago)
        else -> stringResource(Res.string.activity_years_ago, (days / 365).toInt())
    }
}

@Composable
private fun ActivityCountTile(count: Int, label: String, color: Color, modifier: Modifier) {
    Column(
        modifier = modifier.clip(AdminShapes.row).background(adminFieldColor()).padding(horizontal = 16.dp, vertical = 14.dp),
    ) {
        Text(count.toString(), style = MaterialTheme.typography.headlineMedium, fontWeight = FontWeight.Black, color = color)
        Text(label, style = MaterialTheme.typography.bodyMedium, color = MaterialTheme.colorScheme.onSurfaceVariant)
    }
}

@Composable
internal fun ActivityGroupLabel(text: String, top: Int = 0) {
    Text(
        text,
        style = MaterialTheme.typography.labelLarge,
        fontWeight = FontWeight.ExtraBold,
        color = MaterialTheme.colorScheme.onSurfaceVariant,
        modifier = Modifier.padding(start = 4.dp, top = top.dp),
    )
}

/** People in one rounded block, one row each: initials, full name, and a line under it. */
@Composable
internal fun ActivityPeopleGroup(people: List<Pair<Volunteer, String>>) {
    Column(Modifier.fillMaxWidth().clip(AdminShapes.row).background(adminFieldColor())) {
        people.forEachIndexed { index, (volunteer, detail) ->
            if (index > 0) HorizontalDivider(Modifier.padding(horizontal = 14.dp), color = adminBorderColor().copy(alpha = 0.4f))
            Row(
                modifier = Modifier.fillMaxWidth().padding(horizontal = 14.dp, vertical = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Box(
                    Modifier.size(40.dp).clip(CircleShape).background(MaterialTheme.colorScheme.secondary),
                    contentAlignment = Alignment.Center,
                ) {
                    Text(
                        personInitials(volunteer.fullName),
                        style = MaterialTheme.typography.labelLarge,
                        fontWeight = FontWeight.ExtraBold,
                        color = MaterialTheme.colorScheme.onSecondary,
                    )
                }
                Column(Modifier.weight(1f)) {
                    Text(volunteer.fullName, style = MaterialTheme.typography.titleSmall, fontWeight = FontWeight.ExtraBold, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(detail, style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, maxLines = 1)
                }
            }
        }
    }
}

private fun personInitials(name: String): String =
    name.split(' ').filter { it.isNotBlank() }.take(2).joinToString("") { it.first().uppercase() }.ifEmpty { "?" }
