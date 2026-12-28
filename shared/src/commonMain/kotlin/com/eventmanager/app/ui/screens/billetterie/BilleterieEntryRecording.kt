package com.eventmanager.app.ui.screens.billetterie

import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import com.eventmanager.app.data.entries.entryPersonId
import com.eventmanager.app.data.entries.guestListEntry
import com.eventmanager.app.data.entries.temporaryGuestEntry
import com.eventmanager.app.data.entries.volunteerFreeEntry
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.EntryVia
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.sync.settingsManagerFor
import com.eventmanager.app.data.utils.GuestListOccupancy
import com.eventmanager.app.platform.LocalPlatformContext
import com.eventmanager.app.ui.screens.BilleterieScanResult
import com.eventmanager.app.ui.utils.GuestListDefaultZoneId
import com.eventmanager.app.ui.viewmodel.EventManagerViewModel
import java.time.Instant
import java.time.format.DateTimeFormatter
import java.util.Locale

/**
 * Records a verdict that lets the person in at once (free entry, guest on the list) and returns it with
 * the time this person already came in tonight, if they did. Call it once, where the scan produces the
 * verdict: never from a composition. Other verdicts come back unchanged (they record on their action).
 */
fun EventManagerViewModel.recordGrantedVerdict(result: BilleterieScanResult, via: EntryVia): BilleterieScanResult = when (result) {
    is BilleterieScanResult.FreeEntry -> {
        val previous = lastEntryTonight(result.volunteer.id)
        val invites = GuestListOccupancy.friendInvitesFromBenefit(result.benefitStatus.benefits)
        recordEntry(volunteerFreeEntry(result.volunteer, invites, via))
        result.copy(previousEntryAt = previous?.at)
    }
    is BilleterieScanResult.GuestFound -> {
        val guest = result.guest
        val volunteer = guest.volunteerId?.takeIf { guest.isVolunteerBenefit }?.let { id -> volunteers.value.firstOrNull { it.id == id } }
        val previous = lastEntryTonight(entryPersonId(guest, volunteer))
        recordEntry(if (guest.isTemporaryGuest) temporaryGuestEntry(guest, via) else guestListEntry(guest, volunteer, via))
        result.copy(previousEntryAt = previous?.at)
    }
    else -> result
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
                recordEntry(volunteerFreeEntry(volunteer, GuestListOccupancy.friendInvitesFromBenefit(status.benefits), via))
            }
        }
    }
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
