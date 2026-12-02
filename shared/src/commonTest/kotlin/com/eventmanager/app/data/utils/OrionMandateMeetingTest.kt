package com.eventmanager.app.data.utils

import com.eventmanager.app.data.models.AccountHolderType
import com.eventmanager.app.data.models.AccountTransfer
import com.eventmanager.app.data.models.AccountTransferType
import com.eventmanager.app.data.models.BenefitCalculator
import com.eventmanager.app.data.models.Job
import com.eventmanager.app.data.models.JobType
import com.eventmanager.app.data.models.JobTypeConfig
import com.eventmanager.app.data.models.NovaJobType
import com.eventmanager.app.data.models.ShiftTime
import com.eventmanager.app.data.models.Volunteer
import com.eventmanager.app.data.models.jobReferenceKey
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class OrionMandateMeetingTest {
    private val hour = 60L * 60L * 1000L
    private val day = 24L * hour
    private val configs = listOf(
        JobTypeConfig(name = "BAR", isShiftJob = true),
        JobTypeConfig(name = "REUNION", isShiftJob = true, novaJobType = NovaJobType.MEETING),
        JobTypeConfig(name = "COMITE", isShiftJob = false, isOrionJob = true),
    )

    private val march = java.util.Calendar.getInstance().apply {
        set(2026, java.util.Calendar.MARCH, 2, 20, 0, 0); set(java.util.Calendar.MILLISECOND, 0)
    }.timeInMillis
    private val now = march + 45 * day

    private fun job(type: String, date: Long, outside: Boolean? = null, lastModified: Long = date) = Job(
        volunteerId = "v1",
        jobType = JobType.OTHER,
        jobTypeName = type,
        venueName = "Main",
        date = date,
        shiftTime = ShiftTime.BEFORE_MIDNIGHT,
        outsideOrionMandate = outside,
        lastModified = lastModified,
    )

    private val mandate = job("COMITE", march - 30 * day)
    private fun meeting(outside: Boolean?, date: Long = march + 6 * day) = job("REUNION", date, outside)

    private fun plan(jobs: List<Job>, transfers: List<AccountTransfer> = emptyList()) =
        ShiftCreditReconciler.plan("v1", jobs, transfers, configs, 0, now)

    private fun List<ShiftCreditEntry>.shiftCreditsFor(j: Job) =
        filter { it.sourceReference.startsWith("shift_credit:") && it.jobReferenceKey == jobReferenceKey(j) }

    private fun asTransfer(entry: ShiftCreditEntry, createdAt: Long = march + 7 * day) = AccountTransfer(
        holderType = AccountHolderType.VOLUNTEER,
        holderId = "v1",
        holderName = "Ada",
        amount = entry.amount,
        type = AccountTransferType.SHIFT_CREDIT,
        sourceReference = entry.sourceReference,
        jobReferenceKey = entry.jobReferenceKey,
        jobDate = entry.jobDate,
        createdAt = createdAt,
    )

    // --- Account credit ---------------------------------------------------------------------

    @Test
    fun meetingInsideTheMandate_earnsNoCredit() {
        val m = meeting(outside = false)
        assertTrue(plan(listOf(mandate, m)).credits.shiftCreditsFor(m).isEmpty())
    }

    @Test
    fun meetingOutsideTheMandate_earnsItsCredit() {
        val m = meeting(outside = true)
        assertEquals(1, plan(listOf(mandate, m)).credits.shiftCreditsFor(m).size)
    }

    @Test
    fun meetingWithoutAChoice_keepsTheHistoricalCredit() {
        val m = meeting(outside = null)
        assertEquals(1, plan(listOf(mandate, m)).credits.shiftCreditsFor(m).size)
    }

    @Test
    fun movingAMeetingInsideTheMandate_reversesTheCreditAlreadyPaid() {
        val paid = plan(listOf(mandate, meeting(outside = true))).credits.map { asTransfer(it) }
        val m = meeting(outside = false)

        val result = plan(listOf(mandate, m), paid)

        val reversal = result.reversals.single { it.original.jobReferenceKey == jobReferenceKey(m) }
        assertEquals(-reversal.original.amount, reversal.amount, 0.001)
        assertTrue(result.credits.shiftCreditsFor(m).isEmpty())
    }

    // --- Galaxie monthly count --------------------------------------------------------------

    private fun galaxieCount(meetingChoice: Boolean?): Int {
        val jobs = listOf(
            mandate,
            job("BAR", march),
            job("BAR", march + 3 * day),
            meeting(meetingChoice),
        )
        return plan(jobs).credits.count { it.sourceReference.startsWith("galaxie_bonus:") }
    }

    @Test
    fun galaxieBonus_countsOnlyMeetingsOutsideTheMandate() {
        assertEquals(1, galaxieCount(true))
        assertEquals(0, galaxieCount(false))
        assertEquals(0, galaxieCount(null))
    }

    // --- Future entry -----------------------------------------------------------------------

    @Test
    fun newMeeting_getsItsFutureEntryOnlyWhenOutsideTheMandate() {
        val outside = withInitialBenefitFutureEntries(meeting(true), configs, orionActive = true)
        assertEquals(1, outside.benefitFutureEntriesRemaining)
        assertEquals(1, outside.benefitFutureEntryInvites)

        assertNull(withInitialBenefitFutureEntries(meeting(false), configs, orionActive = true).benefitFutureEntriesRemaining)
        assertNull(withInitialBenefitFutureEntries(meeting(null), configs, orionActive = true).benefitFutureEntriesRemaining)
        assertEquals(1, withInitialBenefitFutureEntries(meeting(null), configs, orionActive = false).benefitFutureEntriesRemaining)
    }

    @Test
    fun futureEntryOfAMeetingOutsideTheMandate_isUsableWhileOrion() {
        val config = configs.first { it.name == "REUNION" }
        val stored = meeting(true).copy(benefitFutureEntriesRemaining = 1, benefitFutureEntryInvites = 1)

        assertEquals(1, effectiveBenefitFutureEntriesRemaining(stored, config, now, 0, meetingNovaBenefitsExcludedForOrion = true))
        assertEquals(
            0,
            effectiveBenefitFutureEntriesRemaining(
                stored.copy(outsideOrionMandate = null), config, now, 0, meetingNovaBenefitsExcludedForOrion = true,
            ),
        )
        assertEquals(
            0,
            effectiveBenefitFutureEntriesRemaining(
                stored.copy(outsideOrionMandate = false), config, now, 0, meetingNovaBenefitsExcludedForOrion = false,
            ),
        )
    }

    @Test
    fun benefitStatus_poolsTheEntryOfAMeetingOutsideTheMandate() {
        val volunteer = Volunteer(id = "v1", name = "Ada", lastNameAbbreviation = "L", email = "", phoneNumber = "", dateOfBirth = "")
        fun pool(m: Job) = BenefitCalculator.calculateVolunteerBenefitStatusFromVolunteerJobs(
            volunteer, listOf(mandate, m), configs, now, 0,
        ).activeBenefits.sumOf { it.futureEventEntriesRemaining ?: 0 }

        assertEquals(1, pool(meeting(true).copy(benefitFutureEntriesRemaining = 1, benefitFutureEntryInvites = 1)))
        assertEquals(0, pool(meeting(null).copy(benefitFutureEntriesRemaining = 1, benefitFutureEntryInvites = 1)))
    }

    // --- Editing the choice -----------------------------------------------------------------

    @Test
    fun flippingTheChoice_grantsOrWithdrawsTheEntryAndStampsTheEdit() {
        val legacy = meeting(null)

        val movedOutside = withOrionMandateChangeApplied(legacy, legacy.copy(outsideOrionMandate = true), configs, now)
        assertEquals(1, movedOutside.benefitFutureEntriesRemaining)
        assertEquals(now, movedOutside.lastModified)

        val movedInside = withOrionMandateChangeApplied(movedOutside, movedOutside.copy(outsideOrionMandate = false), configs, now + 1)
        assertNull(movedInside.benefitFutureEntriesRemaining)
        assertNull(movedInside.benefitFutureEntryInvites)
    }

    @Test
    fun editWithoutTouchingTheChoice_leavesTheShiftAsIs() {
        val m = meeting(null)
        val edited = m.copy(notes = "PV")
        assertEquals(edited, withOrionMandateChangeApplied(m, edited, configs, now))
    }

    @Test
    fun movingBackOutside_paysTheReversedCreditAgain() {
        val outside = meeting(true)
        val paid = plan(listOf(mandate, outside)).credits.map { asTransfer(it) }
        val inside = withOrionMandateChangeApplied(outside, outside.copy(outsideOrionMandate = false), configs, march + 8 * day)
        val reversals = plan(listOf(mandate, inside), paid).reversals.map {
            AccountTransfer(
                holderType = AccountHolderType.VOLUNTEER,
                holderId = "v1",
                holderName = "Ada",
                amount = it.amount,
                type = AccountTransferType.SHIFT_REVERSAL,
                sourceReference = it.sourceReference,
                createdAt = march + 9 * day,
            )
        }
        val backOutside = withOrionMandateChangeApplied(inside, inside.copy(outsideOrionMandate = true), configs, march + 10 * day)

        val result = plan(listOf(mandate, backOutside), paid + reversals)

        assertEquals(1, result.credits.shiftCreditsFor(backOutside).size)
        assertEquals(1, backOutside.benefitFutureEntriesRemaining)
    }

    // --- When the form asks ---------------------------------------------------------------

    @Test
    fun theChoiceIsOfferedOnlyForMeetingsOfAnActiveOrionMember() {
        val meetingConfig = configs.first { it.name == "REUNION" }
        val barConfig = configs.first { it.name == "BAR" }
        val jobs = listOf(mandate)

        assertTrue(orionMandateChoiceApplies("v1", meetingConfig, march, jobs, configs, 0))
        assertFalse(orionMandateChoiceApplies("v1", barConfig, march, jobs, configs, 0))
        assertFalse(orionMandateChoiceApplies("v2", meetingConfig, march, jobs, configs, 0))
        assertFalse(orionMandateChoiceApplies("v1", meetingConfig, march + 400 * day, jobs, configs, 0), "mandate over")
        assertFalse(orionMandateChoiceApplies("v1", meetingConfig, march - 60 * day, jobs, configs, 0), "before the mandate")
    }
}
