package com.eventmanager.app.data.utils

import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.AccountTransferType
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.affectsAccountLedger
import com.eventmanager.app.data.models.jobReferenceKey

/** A reversal the reconciler wants written: [amount] is negative. */
data class PlannedShiftReversal(
    val original: AccountTransfer,
    val amount: Double,
    val sourceReference: String,
)

data class ShiftCreditPlan(
    val credits: List<ShiftCreditEntry>,
    val reversals: List<PlannedShiftReversal>,
) {
    val isEmpty: Boolean get() = credits.isEmpty() && reversals.isEmpty()
}

/**
 * Compares what a volunteer should have been credited for their shifts with what the ledger
 * holds, and plans the transfers that close the gap.
 *
 * The ledger is append-only, so nothing is ever deleted: a credit that is no longer deserved
 * (shift cancelled, moved, duplicate bonus) gets a reversal, and a credit that is deserved again
 * after having been reversed gets a new generation (`<ref>#2`, `<ref>#3`, ...).
 *
 * The Galaxie bonus is paid on the day a volunteer reaches three contributions within 30 days,
 * and at most once per 30 days (`galaxie30:<volunteerId>:<yyyy-MM-dd>`, see [GalaxieRule]).
 *
 * Until 3.5.x it was one per calendar month (`galaxie_bonus:<volunteerId>:<yyyy-MM>`), and before
 * that one per shift (`galaxie_bonus:<jobKey>`). Those rows are never created any more, but the
 * ones in the ledger are still judged by the calendar-month rule that paid them: a deserved one
 * is kept and counts as the bonus of its day, the others are reversed. The new prefix keeps
 * devices that still run the monthly rule from reversing the rolling bonuses.
 */
object ShiftCreditReconciler {
    private const val EPSILON = 0.005
    private const val SHIFT_PREFIX = "shift_credit:"
    private const val ORION_PREFIX = "orion_wallet:"
    private const val GALAXIE_PREFIX = "galaxie_bonus:"
    private const val GALAXIE_ROLLING_PREFIX = "galaxie30:"
    private const val ORION_MANDATE_MS = 365L * 24L * 60L * 60L * 1000L
    private const val REVERSAL_PREFIX = "reversal:"
    private val generationSuffix = Regex("#\\d+$")

    fun galaxieMonthReference(volunteerId: String, monthKey: String): String =
        "$GALAXIE_PREFIX$volunteerId:$monthKey"

    /** Reference of the rolling bonus earned on the event day starting at [day]. */
    fun galaxieRollingReference(volunteerId: String, day: Long): String {
        val cal = java.util.Calendar.getInstance(DateTimeUtils.GENEVA_TIMEZONE).apply { timeInMillis = day }
        val month = (cal.get(java.util.Calendar.MONTH) + 1).toString().padStart(2, '0')
        val dayOfMonth = cal.get(java.util.Calendar.DAY_OF_MONTH).toString().padStart(2, '0')
        return "$GALAXIE_ROLLING_PREFIX$volunteerId:${cal.get(java.util.Calendar.YEAR)}-$month-$dayOfMonth"
    }

    private fun isGalaxieReference(reference: String): Boolean =
        reference.startsWith(GALAXIE_PREFIX) || reference.startsWith(GALAXIE_ROLLING_PREFIX)

    fun monthKey(timestamp: Long, offsetHours: Int): String {
        val cal = java.util.Calendar.getInstance().apply {
            timeInMillis = DateTimeUtils.getStartOfDayWithOffset(timestamp, offsetHours)
        }
        val year = cal.get(java.util.Calendar.YEAR)
        val month = cal.get(java.util.Calendar.MONTH) + 1
        return "$year-${month.toString().padStart(2, '0')}"
    }

    /** Every credit the volunteer's current shifts entitle them to, as of [now]. */
    fun expectedCredits(
        volunteerId: String,
        volunteerJobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>,
        offsetHours: Int,
        now: Long,
    ): List<ShiftCreditEntry> {
        val jobs = volunteerJobs
            .filter { it.volunteerId == volunteerId }
            .distinctBy { jobReferenceKey(it) }
            .sortedWith(compareBy<Job> { it.date }.thenBy { jobReferenceKey(it) })
        val entries = mutableListOf<ShiftCreditEntry>()

        // Base credit and the one-off Orion wallet: same rules as a single added shift.
        for (job in jobs) {
            if (!ShiftCreditCalculator.isJobDayReached(job, offsetHours, now)) continue
            entries += ShiftCreditCalculator.creditsForAddedJob(job, jobs, jobTypeConfigs, offsetHours)
                .filterNot { it.sourceReference.startsWith(GALAXIE_PREFIX) }
        }

        val contributions = galaxieContributions(jobs, jobTypeConfigs, offsetHours, now)
        entries += rollingGalaxieBonuses(volunteerId, contributions, mutableListOf())
        return entries.distinctBy { it.sourceReference }
    }

    /** A shift that counts toward Galaxie, with the start of its event day. */
    private class Contribution(val job: Job, val day: Long)

    private fun List<Contribution>.countInWindow(anchorDay: Long): Int =
        count { GalaxieRule.inWindow(it.day, anchorDay) }

    /**
     * Shifts of [jobs] that count toward Galaxie as of [now], oldest first. A meeting is left out
     * when it is part of an Orion mandate; one never marked either way follows the Orion status
     * the volunteer had on the day of the meeting.
     */
    private fun galaxieContributions(
        jobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>,
        offsetHours: Int,
        now: Long,
    ): List<Contribution> {
        val ctx = BenefitCalculator.CalculationContext(jobTypeConfigs, now, offsetHours)
        if (ctx.shiftJobTypeNames.isEmpty()) return emptyList()
        val mandateStarts = jobs
            .filter { ctx.orionJobTypeNames.contains(it.jobTypeName) }
            .map { DateTimeUtils.getStartOfDayWithOffset(it.date, offsetHours) }
        fun orionOn(job: Job): Boolean =
            mandateStarts.any { job.date >= it && job.date < it + ORION_MANDATE_MS }

        return jobs
            .filter {
                ctx.shiftJobTypeNames.contains(it.jobTypeName) &&
                    ShiftCreditCalculator.isJobDayReached(it, offsetHours, now)
            }
            .filterNot {
                ctx.meetingJobTypeNames.contains(it.jobTypeName) && it.meetingPerksSuppressed(orionOn(it))
            }
            .map { Contribution(it, DateTimeUtils.getStartOfDayWithOffset(it.date, offsetHours)) }
            .sortedWith(compareBy<Contribution> { it.day }.thenBy { it.job.date }.thenBy { jobReferenceKey(it.job) })
    }

    /**
     * Walks the contributions in order and pays a bonus on each day that completes three within
     * 30 days, unless a bonus day in [takenDays] is less than 30 days away. Every day it pays is
     * added to [takenDays].
     */
    private fun rollingGalaxieBonuses(
        volunteerId: String,
        contributions: List<Contribution>,
        takenDays: MutableList<Long>,
    ): List<ShiftCreditEntry> = contributions.mapNotNull { contribution ->
        val day = contribution.day
        if (contributions.countInWindow(day) < GalaxieRule.REQUIRED_CONTRIBUTIONS) return@mapNotNull null
        if (takenDays.any { GalaxieRule.withinWindowOfEachOther(it, day) }) return@mapNotNull null
        takenDays += day
        ShiftCreditEntry(
            amount = ShiftCreditCalculator.GALAXIE_BONUS_CHF,
            sourceReference = galaxieRollingReference(volunteerId, day),
            description = "Galaxie bonus drink",
            jobReferenceKey = jobReferenceKey(contribution.job),
            jobTypeName = contribution.job.jobTypeName,
            jobDate = contribution.job.date,
        )
    }

    /** Months that earned a bonus under the calendar-month rule. Only used to judge old ledger rows. */
    private fun calendarMonthBonuses(
        volunteerId: String,
        jobs: List<Job>,
        jobTypeConfigs: List<JobTypeConfig>,
        offsetHours: Int,
        now: Long,
    ): List<ShiftCreditEntry> {
        val ctx = BenefitCalculator.CalculationContext(jobTypeConfigs, now, offsetHours)
        if (ctx.shiftJobTypeNames.isEmpty()) return emptyList()

        val reached = jobs.filter {
            ctx.shiftJobTypeNames.contains(it.jobTypeName) &&
                ShiftCreditCalculator.isJobDayReached(it, offsetHours, now)
        }
        return reached.groupBy { monthKey(it.date, offsetHours) }.mapNotNull { (month, monthJobs) ->
            val monthEnd = DateTimeUtils.getEndOfMonthWithOffset(
                DateTimeUtils.getStartOfDayWithOffset(monthJobs.first().date, offsetHours),
                offsetHours,
            )
            // Orion status as it stood in that month, so a later rank change does not rewrite history.
            val isOrion = BenefitCalculator.isVolunteerOrionActive(
                jobs, jobTypeConfigs, currentTime = minOf(now, monthEnd), offsetHours = offsetHours
            )
            val contributions = monthJobs.filterNot {
                ctx.meetingJobTypeNames.contains(it.jobTypeName) && it.meetingPerksSuppressed(isOrion)
            }
            val third = contributions.getOrNull(2) ?: return@mapNotNull null
            ShiftCreditEntry(
                amount = ShiftCreditCalculator.GALAXIE_BONUS_CHF,
                sourceReference = galaxieMonthReference(volunteerId, month),
                description = "Galaxie monthly bonus drink",
                jobReferenceKey = jobReferenceKey(third),
                jobTypeName = third.jobTypeName,
                jobDate = third.date,
            )
        }
    }

    /**
     * @param transfers every ledger row of this volunteer.
     * @param reverseCreatedBefore when set, only credits created before this instant may be
     *   reversed. Background runs use it so a credit synced from another device is not reversed
     *   before the shift it belongs to has arrived here too.
     */
    fun plan(
        volunteerId: String,
        volunteerJobs: List<Job>,
        transfers: List<AccountTransfer>,
        jobTypeConfigs: List<JobTypeConfig>,
        offsetHours: Int,
        now: Long,
        reverseCreatedBefore: Long? = null,
    ): ShiftCreditPlan {
        val expected = expectedCredits(volunteerId, volunteerJobs, jobTypeConfigs, offsetHours, now)
        val ledger = Ledger(transfers.filter { it.holderId == volunteerId })
        val currentJobKeys = volunteerJobs.map { jobReferenceKey(it) }.toSet()
        val ctx = BenefitCalculator.CalculationContext(jobTypeConfigs, now, offsetHours)
        // Meetings marked as part of an Orion mandate: the shift still exists but earns no credit.
        val mandateMeetingKeys = volunteerJobs
            .filter { ctx.meetingJobTypeNames.contains(it.jobTypeName) && it.meetingCreditSuppressed() }
            .map { jobReferenceKey(it) }
            .toSet()

        val credits = mutableListOf<ShiftCreditEntry>()
        val reversals = mutableListOf<PlannedShiftReversal>()

        fun mayReverse(credit: AccountTransfer): Boolean =
            reverseCreatedBefore == null || credit.createdAt < reverseCreatedBefore

        // A credit that was reversed is paid again only when the shift was saved after that
        // reversal (really re-added). A shift restored by sync with its old timestamp stays
        // reversed: someone took that money back on purpose or by a delete we cannot tell apart.
        fun mayCreditAgain(family: List<AccountTransfer>, lastEdit: Long): Boolean {
            val reversedAt = ledger.lastReversalAt(family) ?: return true
            return lastEdit > reversedAt
        }
        fun lastEditOf(jobKey: String): Long =
            volunteerJobs.filter { jobReferenceKey(it) == jobKey }.maxOfOrNull { it.lastModified } ?: 0L

        fun reverse(credit: AccountTransfer) {
            if (!mayReverse(credit)) return
            val net = ledger.netOf(credit)
            if (net <= EPSILON) return
            reversals += PlannedShiftReversal(credit, -net, ledger.nextReversalReference(credit.sourceReference))
        }

        // --- Base shift credits and Orion wallet -------------------------------------------
        val expectedByBase = expected
            .filterNot { isGalaxieReference(it.sourceReference) }
            .associateBy { it.sourceReference }
        val activeByBase = ledger.activeCredits
            .filter { it.sourceReference.startsWith(SHIFT_PREFIX) || it.sourceReference.startsWith(ORION_PREFIX) }
            .groupBy { baseReference(it.sourceReference) }
        val allByBase = ledger.allCredits.groupBy { baseReference(it.sourceReference) }

        // Shifts whose credit stays reversed: they no longer count toward the monthly bonus either.
        val withheldJobKeys = mutableSetOf<String>()

        for ((base, entry) in expectedByBase) {
            val active = activeByBase[base].orEmpty().sortedBy { it.createdAt }
            if (active.isEmpty()) {
                if (mayCreditAgain(allByBase[base].orEmpty(), lastEditOf(entry.jobReferenceKey))) {
                    credits += entry.copy(sourceReference = ledger.nextCreditReference(base))
                } else if (base.startsWith(SHIFT_PREFIX)) {
                    withheldJobKeys += entry.jobReferenceKey
                }
            } else {
                active.drop(1).forEach(::reverse)
            }
        }
        for ((base, active) in activeByBase) {
            if (expectedByBase.containsKey(base)) continue
            for (credit in active) {
                val stillDeserved = when {
                    // A shift that still exists keeps its credit even if its job type was later
                    // switched off: only a cancelled or edited shift loses it.
                    base.startsWith(SHIFT_PREFIX) ->
                        credit.jobReferenceKey in currentJobKeys && credit.jobReferenceKey !in mandateMeetingKeys
                    // Without Orion job types loaded we cannot tell, so leave the wallet alone.
                    else -> ctx.orionJobTypeNames.isEmpty()
                }
                if (!stillDeserved) reverse(credit)
            }
        }

        // --- Galaxie bonus --------------------------------------------------------------------
        if (ctx.shiftJobTypeNames.isNotEmpty()) {
            val countedJobs = volunteerJobs
                .filter { it.volunteerId == volunteerId && jobReferenceKey(it) !in withheldJobKeys }
                .distinctBy { jobReferenceKey(it) }
                .sortedWith(compareBy<Job> { it.date }.thenBy { jobReferenceKey(it) })
            val contributions = galaxieContributions(countedJobs, jobTypeConfigs, offsetHours, now)
            // Days whose bonus is settled: no other bonus may sit within 30 days of them.
            val takenDays = mutableListOf<Long>()

            // Calendar-month era rows: kept when their month still deserves one, never created.
            val deservedMonths = calendarMonthBonuses(volunteerId, countedJobs, jobTypeConfigs, offsetHours, now)
                .associateBy { it.sourceReference.substringAfterLast(':') }
            val activeByMonth = ledger.activeCredits
                .filter { it.sourceReference.startsWith(GALAXIE_PREFIX) }
                .groupBy { galaxieMonthOf(it, offsetHours) }
            for ((month, active) in activeByMonth) {
                val deserved = deservedMonths[month]
                if (deserved == null) {
                    active.forEach(::reverse)
                    continue
                }
                val kept = active.minByOrNull { it.createdAt } ?: continue
                takenDays += DateTimeUtils.getStartOfDayWithOffset(kept.jobDate ?: deserved.jobDate, offsetHours)
                active.filter { it !== kept }.forEach(::reverse)
            }

            // Rolling rows already in the ledger keep their day as long as it still holds three.
            val activeRolling = ledger.activeCredits
                .filter { it.sourceReference.startsWith(GALAXIE_ROLLING_PREFIX) }
                .groupBy { baseReference(it.sourceReference) }
            val allRolling = ledger.allCredits
                .filter { it.sourceReference.startsWith(GALAXIE_ROLLING_PREFIX) }
                .groupBy { baseReference(it.sourceReference) }
            val dayByReference = contributions.associate { galaxieRollingReference(volunteerId, it.day) to it.day }
            for ((base, active) in activeRolling.entries.sortedBy { it.key }) {
                val day = dayByReference[base]
                val deserved = day != null &&
                    contributions.countInWindow(day) >= GalaxieRule.REQUIRED_CONTRIBUTIONS &&
                    takenDays.none { GalaxieRule.withinWindowOfEachOther(it, day) }
                if (day == null || !deserved) {
                    active.forEach(::reverse)
                    continue
                }
                takenDays += day
                active.sortedBy { it.createdAt }.drop(1).forEach(::reverse)
            }

            for (entry in rollingGalaxieBonuses(volunteerId, contributions, takenDays)) {
                val day = dayByReference.getValue(entry.sourceReference)
                val windowLastEdit = contributions
                    .filter { GalaxieRule.inWindow(it.day, day) }
                    .maxOfOrNull { it.job.lastModified } ?: 0L
                if (mayCreditAgain(allRolling[entry.sourceReference].orEmpty(), windowLastEdit)) {
                    credits += entry.copy(sourceReference = ledger.nextCreditReference(entry.sourceReference))
                }
            }
        }

        return ShiftCreditPlan(credits, reversals)
    }

    private fun baseReference(sourceReference: String): String =
        sourceReference.replace(generationSuffix, "")

    private fun galaxieMonthOf(credit: AccountTransfer, offsetHours: Int): String? {
        val body = baseReference(credit.sourceReference).removePrefix(GALAXIE_PREFIX)
        // Current format: <volunteerId>:<yyyy-MM>. Legacy format: <jobReferenceKey>, which has '|'.
        if (!body.contains('|')) return body.substringAfterLast(':')
        val date = credit.jobDate ?: body.split('|').getOrNull(2)?.toLongOrNull() ?: return null
        return monthKey(date, offsetHours)
    }

    private class Ledger(transfers: List<AccountTransfer>) {
        private val allReferences = transfers.map { it.sourceReference }.toSet()
        private val counted = transfers.filter { it.affectsAccountLedger() }
        private val reversalRowsByTarget: Map<String, List<AccountTransfer>> = counted
            .filter { it.type == AccountTransferType.SHIFT_REVERSAL }
            .groupBy { reversalTarget(it.sourceReference) }
        private val reversalsByTarget: Map<String, Double> =
            reversalRowsByTarget.mapValues { (_, rows) -> rows.sumOf { it.amount } }

        val allCredits: List<AccountTransfer> = counted
            .filter { it.type == AccountTransferType.SHIFT_CREDIT }

        fun lastReversalAt(credits: List<AccountTransfer>): Long? = credits
            .flatMap { reversalRowsByTarget[it.sourceReference].orEmpty() }
            .maxOfOrNull { it.createdAt }

        val activeCredits: List<AccountTransfer> = allCredits.filter { netOf(it) > EPSILON }

        fun netOf(credit: AccountTransfer): Double =
            credit.amount + (reversalsByTarget[credit.sourceReference] ?: 0.0)

        fun nextCreditReference(base: String): String {
            if (base !in allReferences) return base
            var generation = 2
            while ("$base#$generation" in allReferences) generation++
            return "$base#$generation"
        }

        /** A partial reversal (balance floor) is completed later under `reversal:<ref>~2`. */
        fun nextReversalReference(creditReference: String): String {
            val first = "$REVERSAL_PREFIX$creditReference"
            if (first !in allReferences) return first
            var attempt = 2
            while ("$first~$attempt" in allReferences) attempt++
            return "$first~$attempt"
        }

        private fun reversalTarget(reversalReference: String): String =
            reversalReference.removePrefix(REVERSAL_PREFIX).replace(Regex("~\\d+$"), "")
    }
}
