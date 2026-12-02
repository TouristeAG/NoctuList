package com.eventmanager.app.data.utils

import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.BenefitSystemType
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.ShiftTime

/*
 * A meeting held by an Orion member is either part of the mandate (already rewarded by the Orion
 * package, so it earns nothing) or outside of it (rewarded like anyone else's meeting).
 * [Job.outsideOrionMandate] records that choice:
 *
 *  - true  : outside the mandate. Credit, future entry, same-day drink and Galaxie count all apply.
 *  - false : part of the mandate. None of them apply.
 *  - null  : never chosen (non-Orion volunteers, and shifts saved before the choice existed).
 *            Keeps the historical rule: the credit is paid, the perks are hidden while Orion.
 */

fun isStellarMeetingConfig(config: JobTypeConfig?): Boolean =
    config != null &&
        config.benefitSystemType == BenefitSystemType.STELLAR &&
        config.isShiftJob &&
        config.novaJobType == NovaJobType.MEETING

/** Perks of a meeting shift: future entry, same-day drink, Galaxie contribution. */
fun Job.meetingPerksSuppressed(orionActive: Boolean): Boolean = when (outsideOrionMandate) {
    true -> false
    false -> true
    null -> orionActive
}

/** Account credit of a meeting shift. */
fun Job.meetingCreditSuppressed(): Boolean = outsideOrionMandate == false

/** Whether the add/edit shift forms must ask if this meeting is outside the Orion mandate. */
fun orionMandateChoiceApplies(
    volunteerId: String?,
    config: JobTypeConfig?,
    shiftDate: Long,
    allJobs: List<Job>,
    jobTypeConfigs: List<JobTypeConfig>,
    offsetHours: Int,
): Boolean {
    if (volunteerId == null || !isStellarMeetingConfig(config)) return false
    return BenefitCalculator.isVolunteerOrionActive(
        allJobs.filter { it.volunteerId == volunteerId },
        jobTypeConfigs,
        currentTime = shiftDate,
        offsetHours = offsetHours,
    )
}

/** Sets the future entries a freshly created shift starts with. Leaves an already tracked job alone. */
fun withInitialBenefitFutureEntries(
    job: Job,
    configs: List<JobTypeConfig>,
    orionActive: Boolean,
): Job {
    if (job.benefitFutureEntriesRemaining != null) return job
    val config = configs.find { it.name == job.jobTypeName } ?: return job
    if (config.benefitSystemType == BenefitSystemType.MANUAL) {
        val n = config.manualRewards?.futureSingleUseEntries ?: 0
        if (n > 0) {
            val inv = config.manualRewards?.futureSingleUseEntryInvites ?: 1
            return job.copy(benefitFutureEntriesRemaining = n, benefitFutureEntryInvites = inv)
        }
        return job
    }
    if (config.benefitSystemType == BenefitSystemType.STELLAR && config.isShiftJob) {
        val entries = when (config.novaJobType) {
            NovaJobType.DEFAULT_SHIFT -> {
                if (job.shiftTime != ShiftTime.AFTER_MIDNIGHT) return job
                1
            }
            NovaJobType.MEETING -> {
                if (job.meetingPerksSuppressed(orionActive)) return job
                1
            }
            NovaJobType.PHOTOGRAPHER_VIDEOGRAPHER -> 1
            NovaJobType.GRAPHIC_DESIGNER_EVENT -> 1
            NovaJobType.GRAPHIC_DESIGNER_ASSOCIATION -> 2
        }
        return job.copy(benefitFutureEntriesRemaining = entries, benefitFutureEntryInvites = 1)
    }
    return job
}

/**
 * When an edit flips the mandate choice of a meeting, its future entry follows: granted when the
 * meeting moves outside the mandate, withdrawn when it moves inside. The timestamp is bumped so
 * the credit reconciler treats it as a real edit and may pay a reversed credit again.
 */
fun withOrionMandateChangeApplied(
    previous: Job?,
    updated: Job,
    configs: List<JobTypeConfig>,
    now: Long = System.currentTimeMillis(),
): Job {
    if (previous == null || previous.outsideOrionMandate == updated.outsideOrionMandate) return updated
    val config = configs.find { it.name == updated.jobTypeName }
    if (!isStellarMeetingConfig(config)) return updated
    val stamped = updated.copy(lastModified = maxOf(now, updated.lastModified + 1))
    return when (updated.outsideOrionMandate) {
        true -> withInitialBenefitFutureEntries(stamped, configs, orionActive = false)
        false -> stamped.copy(benefitFutureEntriesRemaining = null, benefitFutureEntryInvites = null)
        null -> stamped
    }
}
