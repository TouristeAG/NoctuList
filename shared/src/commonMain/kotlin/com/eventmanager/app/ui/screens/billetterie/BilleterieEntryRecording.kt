package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.SystemUpdate
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import com.eventmanager.app.data.entries.entryPersonId
import com.eventmanager.app.data.entries.guestListEntry
import com.eventmanager.app.data.entries.plusOneEntry
import com.eventmanager.app.data.entries.temporaryGuestEntry
import com.eventmanager.app.data.entries.volunteerFreeEntry
import com.eventmanager.app.data.entries.volunteerRepeatEntry
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.EntryReason
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Guest
import com.eventmanager.app.data.models.entryVenueValue
import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.models.listVenueValue
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.update.RequiredUpdateLock
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.resources.Res
import com.eventmanager.app.resources.update_required_message
import com.eventmanager.app.ui.screens.BilleterieScanResult
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale
import org.jetbrains.compose.resources.stringResource

/**
 * Records a verdict that lets the person in at once (free entry, guest on the list) and returns it with
 * the time this person already came in tonight, if they did. Call it once, where the scan produces the
 * verdict: never from a composition. A single entry verdict only gets that time (it records when the
 * entry is spent, or with [recordRepeatEntry]). Other verdicts come back unchanged.
 */
fun EventManagerViewModel.recordGrantedVerdict(result: BilleterieScanResult, via: EntryVia): BilleterieScanResult = when (result) {
    is BilleterieScanResult.FreeEntry -> {
        val previous = lastEntryTonight(result.volunteer.id)
        recordEntry(volunteerFreeEntry(result.volunteer, via))
        result.copy(previousEntryAt = previous?.at)
    }
    is BilleterieScanResult.GuestFound -> {
        val guest = result.guest
        val volunteer = guest.volunteerId?.takeIf { guest.isVolunteerBenefit }?.let { id -> volunteers.value.firstOrNull { it.id == id } }
        val previous = lastEntryTonight(entryPersonId(guest, volunteer))
        recordEntry(if (guest.isTemporaryGuest) temporaryGuestEntry(guest, via) else guestListEntry(guest, volunteer, via))
        result.copy(previousEntryAt = previous?.at)
    }
    is BilleterieScanResult.TicketsAvailable ->
        result.copy(previousEntryAt = lastEntryTonight(result.volunteer.id)?.at)
    else -> result
}

/**
 * A volunteer already in tonight, back at the door: let in again without spending a single entry.
 * Kept as one person, a repeat of their first pass.
 */
fun EventManagerViewModel.recordRepeatEntry(volunteer: Volunteer, via: EntryVia) {
    val previous = lastEntryTonight(volunteer.id)
    recordEntry(volunteerRepeatEntry(volunteer, previous?.reason ?: EntryReason.UNIQUE_ENTRY, via))
}

/** True while the mandatory-update lock pauses every write: the door must not show an entry as done. */
@Composable
fun billeterieWritesPaused(): Boolean {
    val paused by RequiredUpdateLock.engaged.collectAsState()
    return paused
}

/** Shown instead of an entry action while writes are paused: the app must be updated first. */
@Composable
fun BilleterieWritesPausedNote(onDark: Boolean, modifier: Modifier = Modifier) {
    val scheme = MaterialTheme.colorScheme
    Row(
        modifier
            .fillMaxWidth()
            .clip(RoundedCornerShape(20.dp))
            .background(if (onDark) Color.Black.copy(alpha = 0.28f) else scheme.errorContainer)
            .padding(16.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Icon(
            Icons.Default.SystemUpdate,
            contentDescription = null,
            tint = if (onDark) Color.White else scheme.onErrorContainer,
            modifier = Modifier.size(24.dp),
        )
        Text(
            stringResource(Res.string.update_required_message),
            style = MaterialTheme.typography.bodyLarge,
            color = if (onDark) Color.White else scheme.onErrorContainer,
        )
    }
}

/**
 * "Marquer comme entré·e" on a Guest List fiche of a person let in: a permanent guest, a volunteer's
 * benefit row, or a volunteer with free entry tonight. Temporary guests and single entries record
 * through their own validation.
 */
fun EventManagerViewModel.recordGrantedFiche(
    subject: FicheSubject,
    jobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
    via: EntryVia,
) {
    val guest = subject.guest
    val volunteer = subject.volunteer
    when {
        guest != null && guest.isTemporaryGuest -> Unit
        guest != null -> recordEntry(guestListEntry(guest, volunteer, via))
        volunteer != null -> {
            val status = BenefitCalculator.calculateVolunteerBenefitStatus(
                volunteer = volunteer,
                jobs = jobs,
                jobTypeConfigs = jobTypeConfigs,
                offsetHours = offsetHours,
            )
            if (status.benefits.freeEntry) {
                recordEntry(volunteerFreeEntry(volunteer, via))
            }
        }
    }
}

/**
 * One +1 of a person already in, from their allowed +n: [guest] is their Guest List row when they
 * have one, else [volunteer]. Call it from the tap that lets the +1 in, never from a composition.
 */
fun EventManagerViewModel.recordPlusOne(guest: Guest?, volunteer: Volunteer?, via: EntryVia) {
    val hostId = entryPersonId(guest, volunteer)
    if (hostId.isBlank()) return
    val venue = guest?.let { if (it.isTemporaryGuest) it.listVenueValue() else it.entryVenueValue() }.orEmpty()
    recordEntry(
        plusOneEntry(
            hostId = hostId,
            hostName = volunteer?.fullName?.takeIf { it.isNotBlank() } ?: guest?.fullName.orEmpty(),
            orgId = guest?.firebaseOrgId?.ifBlank { null } ?: volunteer?.firebaseOrgId.orEmpty(),
            via = via,
            venueName = venue,
        ),
    )
}

/** [at] as a clock time in the time format of the settings. */
@Composable
fun billeterieEntryTime(at: Long): String {
    val platformContext = LocalPlatformContext.current
    val pattern = remember(platformContext) { settingsManagerFor(platformContext).getTimeFormat() }
    return remember(at, pattern) {
        val time = Instant.ofEpochMilli(at).atZone(GuestListDefaultZoneId)
        runCatching { time.format(DateTimeFormatter.ofPattern(pattern, Locale.getDefault())) }
            .getOrElse { time.format(DateTimeFormatter.ofPattern("HH:mm")) }
    }
}
