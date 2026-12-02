package com.eventmanager.app.data.guestlist

import com.eventmanager.app.data.models.VolunteerRank
import java.time.LocalDate
import kotlinx.serialization.Serializable

enum class GuestListEntryKind { VOLUNTEER, PERMANENT_GUEST, TEMPORARY_GUEST, EXTERNAL }

sealed interface GuestListValidity {
    data object Full : GuestListValidity

    /** Access days inside the period, sorted; never every day of the period. */
    data class Days(val days: List<LocalDate>) : GuestListValidity

    data class UniqueEntries(val remaining: Int) : GuestListValidity
}

data class GuestListEntry(
    /** "v:<volunteer.id>", "g:<guest.nanoId>" or "x:<external.id>". */
    val id: String,
    /** "$name $lastNameAbbreviation".trim() */
    val name: String,
    val kind: GuestListEntryKind,
    /** List name (temporary guest) or typed type (external), otherwise "". */
    val typeLabel: String,
    val plusOnes: Int,
    val validity: GuestListValidity,
    val remark: String,
    /** VOLUNTEER, or EXTERNAL of type VOLUNTEER. */
    val countsAsVolunteer: Boolean,
)

@Serializable
enum class GuestListExternalType { GUEST, VOLUNTEER, CUSTOM }

@Serializable
data class GuestListExternalPerson(
    val id: String,
    val name: String,
    val plusOnes: Int = 0,
    val type: GuestListExternalType = GuestListExternalType.GUEST,
    val customType: String = "",
    val remark: String = "",
    val included: Boolean = true,
)

data class GuestListSelection(
    val startDay: LocalDate,
    val endDay: LocalDate,
    /** null = every venue. */
    val venueName: String?,
    val includeTemporary: Boolean,
    val includePermanent: Boolean,
    val includeVolunteers: Boolean,
    /** ETOILE never appears here: it is handled as NOVA. */
    val ranks: Set<VolunteerRank>,
    val includeUniqueEntries: Boolean,
    val includePartial: Boolean,
    val externals: List<GuestListExternalPerson>,
    val excludedIds: Set<String>,
)

data class GuestListTotals(val people: Int, val plusOnes: Int, val volunteers: Int, val guests: Int)
