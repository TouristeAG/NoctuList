package com.eventmanager.app.ui.screens.volunteers

import com.eventmanager.app.data.models.fullName
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.VolunteerRank
import com.eventmanager.app.data.utils.VolunteerActivityManager
import com.eventmanager.app.ui.screens.shifts.ShiftsData
import java.time.LocalDate

/** Whether a volunteer can sign in to the portal. */
internal enum class PortalState { None, Pending, Active }

/** One line of the list, with everything the table shows already worked out. */
internal data class VolunteerRow(
    val volunteer: Volunteer,
    val rank: VolunteerRank?,
    val active: Boolean,
    val lastNight: LocalDate?,
    /** Shifts whose event day falls in the last 30 days, today included. */
    val recentShifts: Int,
    val balance: Double,
    val hasCard: Boolean,
    val portal: PortalState,
) {
    fun matches(query: String): Boolean {
        val q = query.trim().lowercase()
        if (q.isEmpty()) return true
        val v = volunteer
        if (v.fullName.lowercase().contains(q) || v.email.lowercase().contains(q)) return true
        if (v.nfcCardUid.isNotBlank() && v.nfcCardUid.lowercase().contains(q)) return true
        val digits = q.filter { it.isDigit() }
        return digits.length >= 3 && v.phoneNumber.filter { it.isDigit() }.contains(digits)
    }
}

/** The list's filters. [group] separates status, ranks and access with a small gap. */
internal enum class VolunteerFilter(val group: Int, val rank: VolunteerRank? = null, val alwaysShown: Boolean = false) {
    All(0, alwaysShown = true),
    Active(0, alwaysShown = true),
    Inactive(0, alwaysShown = true),
    Nova(1, VolunteerRank.NOVA),
    Galaxie(1, VolunteerRank.GALAXIE),
    Orion(1, VolunteerRank.ORION),
    Veteran(1, VolunteerRank.VETERAN),
    Special(1, VolunteerRank.SPECIAL),
    NoRank(1),
    NoCard(2),
    NoPortal(2);

    fun accepts(row: VolunteerRow): Boolean = when (this) {
        All -> true
        Active -> row.active
        Inactive -> !row.active
        NoRank -> row.rank == null
        NoCard -> !row.hasCard
        NoPortal -> row.portal == PortalState.None
        Nova -> row.rank == VolunteerRank.NOVA || row.rank == VolunteerRank.ETOILE
        else -> row.rank == rank
    }
}

/**
 * The page's data, computed once per change of volunteers, shifts or balances.
 * Ranks come from the same calculation as the Shifts page, so both pages always agree.
 */
internal class VolunteersModel(
    data: ShiftsData,
    balances: Map<String, Double>,
    /** False when the volunteer portal is off: access columns and filters then ignore it. */
    val portalFeature: Boolean,
) {
    val today: LocalDate = data.today

    val rows: List<VolunteerRow> = data.volunteers
        .sortedBy { it.fullName.lowercase() }
        .map { v ->
            val jobs = data.jobsOf(v.id)
            val nights = jobs.map { data.nightOf(it) }
            VolunteerRow(
                volunteer = v,
                rank = data.rankOf(v.id),
                active = VolunteerActivityManager.isVolunteerActive(v, jobs),
                lastNight = nights.maxOrNull(),
                recentShifts = nights.count { !it.isAfter(today) && it.isAfter(today.minusDays(30)) },
                balance = balances[v.id] ?: 0.0,
                hasCard = v.nfcCardUid.isNotBlank(),
                portal = when {
                    !portalFeature || !v.portalEnabled || v.portalRevoked -> PortalState.None
                    v.portalUid.isBlank() && v.portalGoogleUid.isBlank() -> PortalState.Pending
                    else -> PortalState.Active
                },
            )
        }

    private val counts: Map<VolunteerFilter, Int> =
        VolunteerFilter.entries.associateWith { f -> rows.count { f.accepts(it) } }

    fun count(filter: VolunteerFilter): Int =
        if (filter == VolunteerFilter.NoPortal && !portalFeature) 0 else counts[filter] ?: 0
}
