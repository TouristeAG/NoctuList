package com.eventmanager.app.ui.components.driveimport

import com.eventmanager.app.data.drive.MatchConfidence
import com.eventmanager.app.data.drive.MentionMatch
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer

/**
 * One editable line of the import review list. Mirrors the fields of the manual add-shift dialog
 * so an imported shift is indistinguishable from a hand-entered one.
 */
data class DriveImportRow(
    val key: String,
    /** The Google mention this row came from; null for a row added by hand in the add-shift dialog. */
    val match: MentionMatch? = null,
    val volunteer: Volunteer?,
    val jobTypeConfig: JobTypeConfig?,
    val shiftTime: ShiftTime = ShiftTime.BEFORE_MIDNIGHT,
    val dateTime: Long,
    val notes: String = "",
    /** Only read for a meeting of a volunteer whose Orion mandate is running. */
    val outsideOrionMandate: Boolean = true,
) {
    val label: String? get() = match?.mention?.rawLabel

    /** Profité/pas profité only exists for regular shifts, exactly as in the manual dialog. */
    val showsShiftTime: Boolean
        get() = jobTypeConfig?.let { it.requiresShiftTime && it.novaJobType == NovaJobType.DEFAULT_SHIFT } == true

    val isReady: Boolean get() = volunteer != null && jobTypeConfig != null

    fun toJob(venueName: String, sharedDateTime: Long?, orionMandateChoice: Boolean = false): Job? {
        val volunteer = volunteer ?: return null
        val config = jobTypeConfig ?: return null
        return Job(
            volunteerId = volunteer.id,
            jobType = JobType.OTHER,
            jobTypeName = config.name,
            venueName = venueName,
            date = sharedDateTime ?: dateTime,
            shiftTime = if (showsShiftTime) shiftTime else ShiftTime.BEFORE_MIDNIGHT,
            outsideOrionMandate = outsideOrionMandate.takeIf { orionMandateChoice },
            notes = notes,
        )
    }
}

object DriveImportRowFactory {

    /**
     * The default shift type for an imported document is a Stellar "meeting": planning documents
     * and minutes ("PV") are what this feature is for. Falls back to nothing, forcing a choice,
     * rather than silently picking an unrelated type.
     */
    fun defaultJobTypeConfig(configs: List<JobTypeConfig>): JobTypeConfig? {
        val active = configs.filter { it.isActive }
        return active.firstOrNull {
            it.novaJobType == NovaJobType.MEETING &&
                it.benefitSystemType == com.eventmanager.app.data.models.BenefitSystemType.STELLAR
        }
    }

    /**
     * A hand-entered row of the add-shift dialog. It reuses the previous card's shift type, since several
     * volunteers added together usually did the same job, but never its volunteer or notes.
     */
    fun manualRow(key: String, previous: DriveImportRow?, defaultDateTime: Long): DriveImportRow =
        DriveImportRow(
            key = key,
            volunteer = null,
            jobTypeConfig = previous?.jobTypeConfig,
            dateTime = defaultDateTime,
        )

    fun build(
        matches: List<MentionMatch>,
        configs: List<JobTypeConfig>,
        defaultDateTime: Long,
    ): List<DriveImportRow> {
        val default = defaultJobTypeConfig(configs)
        return matches.mapIndexed { index, match ->
            DriveImportRow(
                key = "${index}_${match.mention.dedupeKey}",
                match = match,
                volunteer = match.selectedVolunteer,
                jobTypeConfig = default,
                dateTime = defaultDateTime,
            )
        }
    }
}

/** What the volunteer search matches: name, abbreviation, e-mail and badge UID (badge readers type it). */
internal fun volunteerSearchText(volunteer: Volunteer): String =
    "${volunteer.name} ${volunteer.lastNameAbbreviation} ${volunteer.email} ${volunteer.nfcCardUid}".trim()

/** Drives the colour and wording of the badge next to each matched volunteer. */
fun MatchConfidence.isActionRequired(): Boolean =
    this == MatchConfidence.AMBIGUOUS || this == MatchConfidence.UNMATCHED
